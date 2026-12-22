package dev.nerdytech.jellyglance.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Latest response for one route, plus the recent numeric history used for trend lines. */
data class RouteState(
    val data: Any? = null,
    val flat: Flat? = null,
    val error: ApiException? = null,
    val updatedAt: Long = 0L,
    val loading: Boolean = false,
    val history: Map<String, List<Double>> = emptyMap(),
    /** Loaded from the on-disk copy, not fetched this session. */
    val cached: Boolean = false,
)

class Repository(
    private val api: JellyGlanceApi,
    private val cacheDir: java.io.File? = null,
    /** The current account (see cacheAccount); data is cached and shown per account. */
    private val account: () -> String = { "" },
) {
    @Volatile private var loadedFor = account()
    private val _routes = MutableStateFlow<Map<String, RouteState>>(loadDisk(loadedFor))
    val routes: StateFlow<Map<String, RouteState>> = _routes.asStateFlow()

    /** Optional routes the key turned out not to be allowed to read; skipped until settings change. */
    private val blocked = mutableSetOf<String>()

    suspend fun refresh(routes: Collection<String>) = coroutineScope {
        routes.distinct().filter { it !in blocked }.map { async { refresh(it) } }.awaitAll()
        Unit
    }

    /** Switches to the current account's data when the account changed (sign in, sign out, session rejected). */
    @Synchronized
    fun useAccount() {
        val now = account()
        if (now == loadedFor) return
        loadedFor = now
        blocked.clear()
        _routes.value = loadDisk(now)
    }

    suspend fun refresh(route: String): RouteState {
        useAccount()
        val owner = loadedFor
        if (route in blocked) return _routes.value[route] ?: RouteState()
        _routes.update { it + (route to (it[route] ?: RouteState()).copy(loading = true)) }
        val next = try {
            val data = api.get(route)
            // Answered for an account that is no longer the current one: don't show or keep it.
            if (account() != owner) return RouteState()
            val flat = Fields.flatten(data)
            val prev = _routes.value[route]
            val hist = (prev?.history ?: emptyMap()).toMutableMap()
            flat.leaves.forEach { l -> l.num?.let { hist[l.path] = ((hist[l.path] ?: emptyList()) + it).takeLast(HISTORY) } }
            flat.lists.forEach { l -> hist[l.path] = ((hist[l.path] ?: emptyList()) + l.items.size.toDouble()).takeLast(HISTORY) }
            saveDisk(owner, route, data)
            RouteState(data, flat, null, System.currentTimeMillis(), false, hist)
        } catch (e: ApiException) {
            if (account() != owner) return RouteState(error = e)
            if (route in OPTIONAL && e.kind in setOf(ApiException.Kind.AUTH, ApiException.Kind.FORBIDDEN, ApiException.Kind.MISSING, ApiException.Kind.NOT_JSON)) {
                blocked += route
                _routes.update { it - route }
                return RouteState(error = e)
            }
            // Keep the time of the last good answer while its data is still shown, so "showing data from" stays true.
            (_routes.value[route] ?: RouteState()).let { prev -> prev.copy(error = e, loading = false, updatedAt = if (prev.data != null) prev.updatedAt else System.currentTimeMillis()) }
        }
        _routes.update { it + (route to next) }
        return next
    }

    /** Data pushed by the live socket (no request needed); keeps the same shape as a fetched route. */
    fun push(route: String, data: Any?) {
        val prev = _routes.value[route]
        _routes.update { it + (route to RouteState(data, Fields.flatten(data), null, System.currentTimeMillis(), false, prev?.history ?: emptyMap())) }
    }

    @Synchronized
    fun clear() {
        loadedFor = account()
        blocked.clear()
        _routes.value = emptyMap()
        cacheDir?.listFiles()?.forEach { it.delete() }
    }

    // Offline cache: the last good response per account and route, so the app shows something without a connection.
    private fun fileFor(account: String, route: String) = cacheDir?.let { java.io.File(it, sha256(account + "\n" + route).take(32) + ".json") }

    private fun saveDisk(account: String, route: String, data: Any?) {
        val f = fileFor(account, route) ?: return
        runCatching {
            cacheDir!!.mkdirs()
            f.writeText(org.json.JSONObject().put("account", account).put("route", route).put("data", org.json.JSONObject.wrap(data)).toString())
        }
    }

    private fun loadDisk(account: String): Map<String, RouteState> = runCatching {
        cacheDir?.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
            runCatching {
                val j = org.json.JSONObject(f.readText())
                // Copies saved before the cache was kept per account can't be told apart, so drop them.
                if (!j.has("account")) { f.delete(); return@runCatching null }
                if (j.getString("account") != account) return@runCatching null
                val data = JellyGlanceApi.toKotlin(j.opt("data"))
                j.getString("route") to RouteState(data, Fields.flatten(data), null, f.lastModified(), false, cached = true)
            }.getOrNull()
        }.toMap()
    }.getOrDefault(emptyMap())

    /** Live sessions when the key allows it, otherwise the Now Playing widget. */
    fun nowPlaying(routes: Map<String, RouteState>): NowPlaying? {
        val np = routes[Catalogue.LIVE_SESSIONS]?.data?.let { Models.liveSessions(it) }
            ?: routes[Catalogue.NOW_PLAYING]?.takeIf { it.flat != null }?.let { Models.nowPlaying(it.data) }
        return np?.let(::steady)
    }

    /** When each stream was first seen, so the list keeps its order (newest first) as Jellyfin reshuffles sessions by activity. */
    private val firstSeen = mutableMapOf<String, Long>()
    private var seenCounter = 0L

    @Synchronized
    private fun steady(np: NowPlaying): NowPlaying {
        fun key(s: Stream) = s.sessionId.ifBlank { s.title + "|" + s.viewer }
        val keys = np.streams.map(::key)
        firstSeen.keys.retainAll(keys.toSet())
        // Jellyfin lists the most active first; seeing them in reverse keeps that order on the first load.
        keys.asReversed().forEach { firstSeen.getOrPut(it) { ++seenCounter } }
        return np.copy(streams = np.streams.sortedByDescending { firstSeen[key(it)] })
    }

    companion object {
        const val HISTORY = 30
        val OPTIONAL = setOf(Catalogue.LIVE_SESSIONS, Catalogue.FULL_REQUESTS, Catalogue.FULL_CALENDAR, Catalogue.WEBHOOK_HISTORY)
    }
}
