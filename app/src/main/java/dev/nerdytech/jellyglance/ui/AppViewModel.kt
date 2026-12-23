package dev.nerdytech.jellyglance.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.AppSettings
import dev.nerdytech.jellyglance.data.Catalogue
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.data.RouteState
import dev.nerdytech.jellyglance.data.cacheAccount
import dev.nerdytech.jellyglance.work.SyncWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AppViewModel : ViewModel() {
    private val app = JellyGlanceApp.instance
    val settings: StateFlow<AppSettings> = app.settings.flow
    val routes: StateFlow<Map<String, RouteState>> = app.repository.routes

    suspend fun refresh(routes: Collection<String>) = app.repository.refresh(routes)

    fun refreshAsync(routes: Collection<String>) {
        viewModelScope.launch { app.repository.refresh(routes) }
    }

    fun dashboardRoutes(): List<String> =
        (DASHBOARD_ROUTES + settings.value.dashboard.mapNotNull { Catalogue.get(it)?.route }).distinct()

    fun nowPlaying(routes: Map<String, RouteState>) = app.repository.nowPlaying(routes)

    suspend fun pauseDownload(id: String, paused: Boolean): Result<Unit> = action(listOf(route("downloads"), route("stalled"))) {
        app.api.pauseDownload(id, paused)
    }

    suspend fun requestAction(req: dev.nerdytech.jellyglance.data.Models.Request, action: String): Result<Unit> = action(listOf(route("requests"), Catalogue.FULL_REQUESTS)) {
        app.api.requestAction(req.id, req.sourceId, action)
    }

    suspend fun refreshItem(itemId: String): Result<Unit> = action(emptyList()) { app.api.refreshItem(itemId) }

    suspend fun retryWebhook(webhookId: String): Result<Boolean> = try {
        val ok = app.api.retryWebhook(webhookId)
        delay(800)
        app.repository.refresh(listOf(Catalogue.WEBHOOK_HISTORY, route("health")))
        Result.success(ok)
    } catch (e: ApiException) {
        Result.failure(e)
    }

    fun dismiss(issue: dev.nerdytech.jellyglance.data.Issue) = updateSettings { it.copy(dismissed = it.dismissed + (issue.key to issue.latestMs)) }
    fun restore(key: String) = updateSettings { it.copy(dismissed = it.dismissed - key) }

    fun issues(routes: Map<String, RouteState>): List<dev.nerdytech.jellyglance.data.Issue> = dev.nerdytech.jellyglance.data.Issues.build(
        app,
        routes[route("health")]?.data?.let(dev.nerdytech.jellyglance.data.Models::health),
        routes[Catalogue.WEBHOOK_HISTORY]?.data?.let(dev.nerdytech.jellyglance.data.Issues::deliveries),
        routes[route("downloads")]?.data?.let(dev.nerdytech.jellyglance.data.Models::downloads),
    )

    private fun route(id: String) = Catalogue.get(id)!!.route

    private suspend fun action(refresh: List<String>, block: suspend () -> Unit): Result<Unit> = try {
        block()
        delay(600)
        app.repository.refresh(refresh)
        Result.success(Unit)
    } catch (e: ApiException) {
        Result.failure(e)
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val before = settings.value
        app.settings.update(transform)
        val after = settings.value
        if (before.baseUrl != after.baseUrl || before.apiKey != after.apiKey || before.sessionToken != after.sessionToken) {
            // Replace the live socket first, so the old one can't publish into the cleared cache.
            app.live.refresh()
            app.repository.clear()
        }
        if (before.alertMinutes != after.alertMinutes) SyncWorker.schedule(app)
        if (before.instantAlerts != after.instantAlerts || before.configured != after.configured) dev.nerdytech.jellyglance.work.InstantAlerts.sync(app)
        if (before.baseUrl != after.baseUrl || before.apiKey != after.apiKey || before.insecure != after.insecure) SyncWorker.runNow(app)
    }

    fun toggleDashboard(id: String) = updateSettings { s ->
        s.copy(dashboard = if (id in s.dashboard) s.dashboard - id else s.dashboard + id)
    }

    fun moveDashboard(id: String, delta: Int) = updateSettings { s ->
        val list = s.dashboard.toMutableList()
        val i = list.indexOf(id)
        val j = (i + delta).coerceIn(0, list.size - 1)
        if (i >= 0 && i != j) { list.removeAt(i); list.add(j, id) }
        s.copy(dashboard = list)
    }

    fun pin(id: String, path: String?) = updateSettings { s ->
        s.copy(pinned = if (path == null) s.pinned - id else s.pinned + (id to path))
    }

    /** Checks a URL + key before saving them. Returns a short description of the server. */
    suspend fun testConnection(url: String, key: String, insecure: Boolean): Result<String> {
        val current = settings.value
        val base = url.trim().trimEnd('/')
        // The remembered certificate belongs to the saved server; a different address starts fresh.
        val samePin = base == current.baseUrl.trim().trimEnd('/') && insecure && current.insecure
        val probe = current.copy(baseUrl = base, apiKey = key.trim(), insecure = insecure, certPin = if (samePin) current.certPin else "")
        return try {
            val data = app.api.get("/api/jellyfin/status", probe)
            val flat = Fields.flatten(data)
            val version = flat.leaves.firstOrNull { it.key.contains("version", true) }?.value?.toString()
            // The status route is open on some installs; a widget route proves the key works.
            app.api.get(Catalogue.NOW_PLAYING, probe)
            Result.success(if (version != null) app.getString(dev.nerdytech.jellyglance.R.string.common_connected_version, version) else app.getString(dev.nerdytech.jellyglance.R.string.common_connected))
        } catch (e: ApiException) {
            Result.failure(e)
        }
    }

    suspend fun stopStream(sessionId: String): Result<Unit> = try {
        app.api.stopSession(sessionId)
        delay(800)
        app.repository.refresh(listOf(Catalogue.NOW_PLAYING, Catalogue.LIVE_SESSIONS))
        Result.success(Unit)
    } catch (e: ApiException) {
        Result.failure(e)
    }

    suspend fun messageStream(sessionId: String, text: String): Result<Unit> = runCatching { app.api.sendSessionMessage(sessionId, text) }

    suspend fun stopStreamWithMessage(sessionId: String, text: String): Result<Unit> = runCatching {
        app.api.stopWithMessage(sessionId, text)
        delay(6000)
        app.repository.refresh(listOf(Catalogue.NOW_PLAYING, Catalogue.LIVE_SESSIONS))
    }

    val auth get() = app.auth
    val discover get() = app.discover

    private var seerrSource: String? = null

    /** Ratings for a library title from Seerr (IMDb, Rotten Tomatoes...), found by its TMDB id. */
    suspend fun seerrRatings(mediaType: String, tmdbId: String): Map<String, Double> = seerrDetail(mediaType, tmdbId)?.second?.ratings ?: emptyMap()

    /** Seerr's full page for a library title (cast, crew, facts), with the Seerr source it came from; null without Seerr. */
    suspend fun seerrDetail(mediaType: String, tmdbId: String): Pair<String, dev.nerdytech.jellyglance.data.MediaDetail>? {
        val id = tmdbId.toIntOrNull() ?: return null
        val src = seerrSource ?: runCatching { app.discover.rows().first }.getOrNull()?.ifBlank { null }?.also { seerrSource = it } ?: return null
        return runCatching { src to app.discover.detail(src, mediaType, id) }.getOrNull()
    }
    val library get() = app.library
    val admin get() = app.admin

    /** The title the media page shows; set before navigating there. */
    var selectedMedia: dev.nerdytech.jellyglance.data.MediaItem? = null
    /** What each open title / person page shows, by back-stack entry, so going back shows the right one. */
    val mediaPages = mutableMapOf<String, dev.nerdytech.jellyglance.data.MediaItem>()
    var selectedPerson: dev.nerdytech.jellyglance.data.PersonRef? = null
    val personPages = mutableMapOf<String, dev.nerdytech.jellyglance.data.PersonRef>()
    var selectedUser: dev.nerdytech.jellyglance.data.UserRow? = null

    /** Refreshes the request list after a new request so it shows up straight away. */
    fun requestsChanged() = refreshAsync(listOf(route("requests"), Catalogue.FULL_REQUESTS))

    fun saveSession(baseUrl: String, s: dev.nerdytech.jellyglance.data.Auth.Session) = updateSettings {
        dev.nerdytech.jellyglance.work.SessionWatch.signedIn(app)
        it.copy(baseUrl = baseUrl, sessionToken = s.token, sessionUser = s.user, sessionRole = s.role, sessionExp = s.exp, sessionIssued = s.issued, sessionExpired = false, sessionUserId = s.userId, sessionPermissions = null)
    }.also { syncTheme(); refreshAccess(); app.live.start() }

    /** Takes the account's role and permissions from JellyGlance (GET /api/getconfig). */
    fun refreshAccess() = viewModelScope.launch {
        if (!settings.value.signedIn) return@launch
        val access = dev.nerdytech.jellyglance.data.Access.load(app.api) ?: return@launch
        updateSettings { if (it.signedIn && (it.sessionRole != access.role || it.sessionPermissions != access.permissions)) it.copy(sessionRole = access.role, sessionPermissions = access.permissions) else it }
    }

    val me get() = app.me
    val insights get() = app.insights
    val stats get() = app.stats
    val extras get() = app.extras
    val jellyfin get() = app.jellyfin
    val requestAdmin get() = app.requestAdmin
    val parity get() = app.parity

    /** Cached screen data (see JellyGlanceApp.memo); keyed per signed-in user. */
    @Suppress("UNCHECKED_CAST")
    fun <T> cached(key: String): T? = app.memo[cacheKey(key)] as? T
    fun cache(key: String, value: Any?) { if (value != null) app.memo[cacheKey(key)] = value }
    /** Per server and user, so another server or account never sees this one's data. */
    private fun cacheKey(key: String) = settings.value.cacheAccount() + "|" + key
    fun clearCache() = app.memo.clear()

    /** Text another app shared to us (a title or link to request). */
    var sharedText: String? = null

    val updater by lazy { dev.nerdytech.jellyglance.data.Updater(app) }
    private val _update = kotlinx.coroutines.flow.MutableStateFlow<dev.nerdytech.jellyglance.data.Updater.Release?>(null)
    /** A newer release on GitHub, once a check has found one. */
    val update: kotlinx.coroutines.flow.StateFlow<dev.nerdytech.jellyglance.data.Updater.Release?> = _update

    /** Checks GitHub now; [quiet] skips the check when the user turned automatic checks off. */
    /** The last tab request (from a notification, widget or shortcut) that was followed. */
    var handledTab = 0L

    suspend fun checkForUpdate(quiet: Boolean = false): dev.nerdytech.jellyglance.data.Updater.Check? {
        if (quiet && !settings.value.updateChecks) return null
        val r = updater.check()
        _update.value = (r as? dev.nerdytech.jellyglance.data.Updater.Check.Available)?.release
        return r
    }

    fun skipUpdate(version: String) = updateSettings { it.copy(skippedUpdate = version) }

    /** Remembers where Jellyfin lives (taken from an item's Jellyfin link) so it can be linked later. */
    fun rememberJellyfinUrl(itemUrl: String) {
        val base = dev.nerdytech.jellyglance.data.JellyfinRemote.baseFrom(itemUrl)
        if (base.startsWith("http") && settings.value.jellyfinUrl != base) updateSettings { it.copy(jellyfinUrl = base) }
    }

    /** Learns where Jellyfin lives from JellyGlance's config (for device icons and links). */
    fun discoverJellyfinUrl() = viewModelScope.launch {
        if (!settings.value.signedIn || settings.value.jellyfinUrl.isNotBlank()) return@launch
        val host = runCatching { (app.api.get("/api/getconfig") as? Map<*, *>)?.get("JF_HOST") as? String }.getOrNull()?.trim()?.trimEnd('/')
        if (host != null && host.startsWith("http")) updateSettings { if (it.jellyfinUrl.isBlank()) it.copy(jellyfinUrl = host) else it }
    }

    /** Adopts the user's JellyGlance web theme when it exists. */
    fun syncTheme() = viewModelScope.launch {
        runCatching { app.me.theme() }.getOrNull()?.let { colors ->
            val preset = dev.nerdytech.jellyglance.ui.theme.ThemePresets.all.firstOrNull {
                listOf(it.primary, it.secondary, it.background, it.surface) == colors
            }
            updateSettings { s -> if (preset != null) s.copy(themeName = preset.name, serverTheme = emptyList()) else s.copy(themeName = "Server", serverTheme = colors) }
        }
    }

    /** Stream and transcode notifications describe the account that's going away. */
    private fun clearStreamNotifications() = viewModelScope.launch {
        dev.nerdytech.jellyglance.work.StreamNotifier.clearAll(app)
        dev.nerdytech.jellyglance.work.TranscodeNotifier.clear(app)
        dev.nerdytech.jellyglance.work.LiveFollow.stop(app)
    }

    /** Ends this account's session; its saved copy in the server list goes too, so switching back needs a fresh sign-in. */
    /** Revokes the session server-side in the background, with the token captured before it's cleared here. */
    private fun endSessionOnServer() {
        val before = settings.value
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { app.api.endSession(before) }
    }

    fun signOutAccount() {
        endSessionOnServer()
        servers.remove(servers.of(settings.value).key)
        clearCache()
        app.live.stop()
        clearStreamNotifications()
        updateSettings { it.copy(sessionToken = "", sessionUser = "", sessionRole = "", sessionUserId = "", sessionExp = 0, sessionIssued = 0, sessionExpired = false, sessionPermissions = null) }
    }

    /** Recent and saved searches: search everything, and the request search. */
    val searchHistory = dev.nerdytech.jellyglance.data.SearchHistory(app, "search")
    val requestHistory = dev.nerdytech.jellyglance.data.SearchHistory(app, "requests")

    /** Saved servers for the switcher (Settings > Connection). */
    val servers = dev.nerdytech.jellyglance.data.ServerProfiles(app).also { if (app.settings.value.configured) it.save(it.of(app.settings.value)) }

    /** Keeps the current server in the saved list with its latest sign-in. */
    fun saveCurrentServer() {
        val s = settings.value
        if (s.configured) servers.save(servers.of(s))
    }

    /**
     * Notification and widget state belongs to one server: forget it on a switch, so the next
     * check primes quietly instead of announcing the new server's whole backlog.
     */
    private fun forgetServerState() {
        clearStreamNotifications()
        listOf("alerts", "request-alerts", "ready-alerts", "transcode-alerts", "followed-shows", "widget-lists", "widget-extras")
            .forEach { app.getSharedPreferences(it, android.content.Context.MODE_PRIVATE).edit().clear().apply() }
        app.live.stop()
        clearCache()
        app.repository.clear()
    }

    fun switchServer(p: dev.nerdytech.jellyglance.data.ServerProfiles.Profile) {
        saveCurrentServer()
        forgetServerState()
        // The saved server's remembered certificate comes with it.
        app.settings.update(keepPin = true) { servers.apply(it, p) }
        // Health history is kept per server: show the new one's.
        dev.nerdytech.jellyglance.data.HealthLog.load(app)
        app.live.start()
        dev.nerdytech.jellyglance.work.SyncWorker.runNow(app)
    }

    /** Keeps the current server saved and opens setup for another; app-wide preferences stay. */
    fun addServer() {
        saveCurrentServer()
        forgetServerState()
        updateSettings {
            it.copy(
                baseUrl = "", insecure = false, certPin = "", apiKey = "", sessionToken = "", sessionUser = "", sessionRole = "",
                sessionUserId = "", sessionExp = 0, sessionIssued = 0, sessionExpired = false, sessionPermissions = null,
                jellyfinUrl = "", jellyfinToken = "", jellyfinUserId = "",
                dashboard = dev.nerdytech.jellyglance.data.Catalogue.DEFAULT_DASHBOARD, pinned = emptyMap(), homeLayout = emptyList(), followedShows = emptySet(),
            )
        }
    }

    fun removeServer(key: String) = servers.remove(key)

    /** The saved server with this address, if any (first account on it). */
    fun savedServer(url: String): dev.nerdytech.jellyglance.data.ServerProfiles.Profile? {
        val want = url.trim().trimEnd('/').lowercase()
        return servers.all().firstOrNull { it.baseUrl.trim().trimEnd('/').lowercase() == want }
    }

    fun signOut() {
        endSessionOnServer()
        servers.remove(servers.of(settings.value).key)
        app.live.stop()
        clearStreamNotifications()
        clearCache()
        app.settings.clearServer()
        app.repository.clear()
    }
}

/** Routes the fixed dashboard sections read. */
val DASHBOARD_ROUTES = listOf("nowplaying", "health", "sessions", "watch", "catalog", "storage", "downloads", "requests", "issues", "calendar", "recent")
    .map { Catalogue.get(it)!!.route } + Catalogue.LIVE_SESSIONS + Catalogue.FULL_REQUESTS + Catalogue.FULL_CALENDAR + Catalogue.WEBHOOK_HISTORY

/** Refreshes [routes] now and then every [seconds] while the app is in the foreground. */
@Composable
fun PollEffect(routes: List<String>, seconds: Int, refresh: suspend (List<String>) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val current = rememberUpdatedState(refresh)
    LaunchedEffect(routes, seconds) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                current.value(routes)
                delay(seconds.coerceAtLeast(5) * 1000L)
            }
        }
    }
}
