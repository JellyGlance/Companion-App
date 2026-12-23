package dev.nerdytech.jellyglance.data

import dev.nerdytech.jellyglance.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException

/** A failure the UI can explain in one line. */
class ApiException(
    val kind: Kind,
    val detail: String = "",
    /** With RATE_LIMITED: how long JellyGlance asked us to wait. */
    val retryAfterMs: Long = 0,
    /** JellyGlance's machine-readable error code (1.4.5+), e.g. SESSION_REVOKED; "" from older servers. */
    val code: String = "",
) : Exception(detail.ifBlank { kind.message }) {
    enum class Kind(val short: String, val message: String) {
        NOT_CONFIGURED("Setup", "Not configured yet: enter your JellyGlance URL."),
        BAD_URL("URL", "Invalid server URL. Include http:// or https://."),
        AUTH("Auth", "Authentication failed: check the API key."),
        FORBIDDEN("Forbidden", "You don't have permission for that on this JellyGlance server."),
        MISSING("Missing", "Route not found: check the URL and your JellyGlance version."),
        UNAVAILABLE("Unavailable", "JellyGlance could not load that widget (503)."),
        HTTP("HTTP", "JellyGlance returned an error."),
        NOT_JSON("Not JSON", "The response was not JSON: check the URL points at JellyGlance."),
        TLS("TLS", "TLS certificate error. Turn on \"Allow self-signed certificates\" if this is expected."),
        TIMEOUT("Timeout", "Timed out reaching JellyGlance."),
        OFFLINE("Offline", "Can't reach JellyGlance."),
        RATE_LIMITED("Busy", "JellyGlance is getting too many requests. Trying again shortly."),
    }
}

/**
 * Read-only mode: every call that changes something on the server is refused here, whichever screen,
 * widget or notification it comes from. Reads that happen to be POSTs (statistics, item details) still go.
 */
object ReadOnly {
    const val MESSAGE = "Read-only mode is on. Turn it off in Settings > Privacy & security to make changes."
    private val READ_POSTS = listOf("/stats/", "/auth/", "/api/get")
    private val WRITE_GETS = listOf("/startTask", "/stopTask", "/beginBackup", "/beginSync")

    fun blocks(method: String, route: String): Boolean {
        val path = route.substringBefore('?')
        return if (method.startsWith("GET")) WRITE_GETS.any { path.endsWith(it) }
        else path != "/api/login-sessions/current" && READ_POSTS.none { path.startsWith(it) }
    }
}

/** Minimal JellyGlance client: GET widget routes and POST control actions with x-api-token. */
class JellyGlanceApi(
    private val settings: () -> AppSettings,
    /** Called when the server rejects the session token, so the app can fall back to the API key. */
    private val onSessionRejected: () -> Unit = {},
) {

    /** [lenient] accepts a plain-text reply (some JellyGlance routes answer "OK" instead of JSON). */
    suspend fun get(route: String, override: AppSettings? = null, useSession: Boolean = true, lenient: Boolean = false): Any? =
        withSessionFallback(useSession, override) { session ->
            retryIfBriefWait { request(if (lenient) "GET-TEXT" else "GET", route, null, override, session) }
        }

    /** A read that was rate limited with a short wait is tried once more after that wait. */
    private suspend fun retryIfBriefWait(call: suspend () -> Any?): Any? = try {
        call()
    } catch (e: ApiException) {
        if (e.kind != ApiException.Kind.RATE_LIMITED || e.retryAfterMs !in 1..MAX_INLINE_RETRY_MS) throw e
        delay(e.retryAfterMs)
        call()
    }

    suspend fun post(route: String, body: JSONObject): Any? =
        withSessionFallback(true, null) { session -> request("POST", route, body.toString(), null, session) }

    /** PUT and DELETE for admin routes; a non-JSON reply is fine. */
    suspend fun request(method: String, route: String, body: JSONObject?): Any? =
        withSessionFallback(true, null) { session -> request(method, route, body?.toString(), null, session) }

    /** The server address requests currently go to. */
    fun currentBaseUrl(): String = settings().baseUrl

    /**
     * Ends [s]'s session on the server too (newer servers list and revoke sessions), so a copied token
     * stops working. Best effort: older servers don't have the route, and signing out never waits on it.
     */
    suspend fun endSession(s: AppSettings) {
        if (!s.signedIn) return
        runCatching { request("DELETE", "/api/login-sessions/current", null, s, session = true) }
    }

    /** Swaps the current session for a fresh one (POST /auth/refresh). No API key fallback. */
    suspend fun renewSession(): Any? = request("POST", "/auth/refresh", JSONObject().put("client", Auth.APP_CLIENT).toString(), null, session = true)

    /** Unauthenticated calls to the /auth routes, for signing in. */
    suspend fun auth(route: String, body: JSONObject?, baseUrl: String? = null): Any? {
        val s = settings().let { if (baseUrl != null) it.copy(baseUrl = baseUrl) else it }.copy(apiKey = "", sessionToken = "")
        return request(if (body == null) "GET" else "POST", route, body?.toString(), s, false)
    }

    private suspend fun withSessionFallback(useSession: Boolean, override: AppSettings?, call: suspend (Boolean) -> Any?): Any? {
        val s = override ?: settings()
        val session = useSession && s.signedIn
        return try {
            call(session)
        } catch (e: ApiException) {
            if (!session || e.kind != ApiException.Kind.AUTH) throw e
            onSessionRejected()
            if (s.apiKey.isBlank()) throw ApiException(ApiException.Kind.AUTH, "Your JellyGlance session expired. Sign in again.")
            call(false)
        }
    }

    suspend fun stopSession(sessionId: String) {
        post(Catalogue.STOP_STREAM, JSONObject().put("sessionId", sessionId))
    }

    /** Pauses or resumes a stream through JellyGlance (Jellyfin's Playing/Pause and Playing/Unpause). */
    suspend fun pauseSession(sessionId: String, paused: Boolean) {
        post("/api/widgets/sessions/pause", JSONObject().put("sessionId", sessionId).put("paused", paused))
    }

    /** Pops a message up over playback on a Jellyfin client (header shows as "JellyGlance"). */
    suspend fun sendSessionMessage(sessionId: String, text: String) {
        post("/api/sessions/message", JSONObject().put("sessionId", sessionId).put("header", "JellyGlance").put("text", text))
    }

    /** Shows [text] on screen, then stops the stream after [delayMs]. */
    suspend fun stopWithMessage(sessionId: String, text: String, delayMs: Long = 5000) {
        post("/api/sessions/stop-with-message", JSONObject().put("sessionId", sessionId).put("header", "JellyGlance").put("text", text).put("delayMs", delayMs))
    }

    suspend fun pauseDownload(id: String, paused: Boolean) {
        post(Catalogue.PAUSE_DOWNLOAD, JSONObject().put("id", id).put("paused", paused))
    }

    /** action is approve, decline or retry. */
    suspend fun requestAction(requestId: String, sourceId: String, action: String) {
        val body = JSONObject().put("requestId", requestId).put("action", action)
        if (sourceId.isNotBlank()) body.put("sourceId", sourceId)
        post(Catalogue.REQUEST_ACTION, body)
    }

    /** Re-sends a test message through a webhook. Returns whether it was delivered. */
    suspend fun retryWebhook(webhookId: String): Boolean =
        (post("/webhooks/retry/" + java.net.URLEncoder.encode(webhookId, "UTF-8"), JSONObject()) as? Map<*, *>)?.get("ok") == true

    suspend fun refreshItem(itemId: String) {
        post("/api/widgets/repair/refresh", JSONObject().put("itemId", itemId).put("recursive", true))
    }

    private suspend fun request(method: String, route: String, body: String?, override: AppSettings?, session: Boolean = false): Any? = withContext(Dispatchers.IO) {
        val s = override ?: settings()
        val base = s.baseUrl.trim().trimEnd('/')
        if (base.isBlank()) throw ApiException(ApiException.Kind.NOT_CONFIGURED)
        if (s.readOnly && ReadOnly.blocks(method, route)) throw ApiException(ApiException.Kind.FORBIDDEN, ReadOnly.MESSAGE)
        val url = try {
            URL(base + (if (route.startsWith('/')) route else "/$route")).also {
                if (it.protocol != "http" && it.protocol != "https") throw IOException()
            }
        } catch (e: Exception) {
            throw ApiException(ApiException.Kind.BAD_URL)
        }

        // While JellyGlance has asked us to back off, don't send it anything (polls and widgets included).
        RateLimit.remainingMs(base).takeIf { it > 0 }?.let { wait ->
            throw ApiException(ApiException.Kind.RATE_LIMITED, RateLimit.message(wait), wait)
        }

        val conn = url.openConnection() as HttpURLConnection
        try {
            if (conn is HttpsURLConnection && s.insecure) {
                val trust = PinnedTrust.forSettings(s)
                conn.sslSocketFactory = trust.socketFactory
                conn.hostnameVerifier = trust
            }
            conn.requestMethod = if (method == "GET-TEXT") "GET" else method
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "jellyglance-android/${BuildConfig.VERSION_NAME}")
            // Which app and version is calling, so the server can log it (and later warn about old versions).
            conn.setRequestProperty("X-Client", CLIENT_HEADER)
            if (session) conn.setRequestProperty("Authorization", "Bearer " + s.sessionToken)
            else if (s.apiKey.isNotBlank()) conn.setRequestProperty("x-api-token", s.apiKey.trim())
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code == 429) {
                val wait = RateLimit.parseRetryAfter(conn.getHeaderField("Retry-After"), conn.getHeaderField("RateLimit-Reset"))
                RateLimit.backOff(base, wait)
                throw ApiException(ApiException.Kind.RATE_LIMITED, RateLimit.message(wait), wait)
            }
            failureFor(code, text)?.let { throw it }
            if (text.isBlank()) return@withContext null
            try {
                toKotlin(JSONTokener(text).nextValue())
            } catch (e: Exception) {
                if (method == "GET") throw ApiException(ApiException.Kind.NOT_JSON) else null
            }
        } catch (e: ApiException) {
            CrashReporter.note("$method ${route.substringBefore('?')} -> ${e.kind}${e.detail.takeIf { it.isNotBlank() }?.let { ": " + it.take(120) } ?: ""}")
            throw e
        } catch (e: SSLException) {
            if (generateSequence<Throwable>(e) { it.cause }.any { it.message?.contains(PinnedTrust.CHANGED) == true }) {
                throw ApiException(ApiException.Kind.TLS, "This server's certificate has changed since you first connected. If you replaced it, turn \"Allow self-signed certificates\" off and on again in Settings to trust the new one.")
            }
            throw ApiException(ApiException.Kind.TLS, e.message ?: "")
        } catch (e: SocketTimeoutException) {
            throw ApiException(ApiException.Kind.TIMEOUT)
        } catch (e: UnknownHostException) {
            throw ApiException(ApiException.Kind.OFFLINE, "Unknown host ${url.host}")
        } catch (e: ConnectException) {
            throw ApiException(ApiException.Kind.OFFLINE, "Connection refused by ${url.host}")
        } catch (e: IOException) {
            throw ApiException(ApiException.Kind.OFFLINE, e.message ?: "")
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** Reads rate limited for up to this long wait and retry once; longer waits show "Busy". */
        const val MAX_INLINE_RETRY_MS = 5_000L

        /** "companion/1.0.10" (a debug build keeps its "-debug" suffix). */
        val CLIENT_HEADER = "companion/" + BuildConfig.VERSION_NAME
        private val OWN_AUTH_FAILURE = Regex("invalid token|authentication failed|invalid api key|no api keys|session was signed out", RegexOption.IGNORE_CASE)
        private val ACCOUNT_DISABLED = Regex("disabled in JellyGlance", RegexOption.IGNORE_CASE)

        /**
         * What a non-2xx answer means. Only AUTH signs the user out, so it is kept for answers that
         * really mean "this sign-in is no longer valid":
         * - a 401 from JellyGlance's own authenticate() (server.js): bad or expired token, wrong or
         *   missing API key. JellyGlance passes some upstream 401s through (Wizarr, Seerr), so other
         *   401 bodies are ordinary errors.
         * - the 403 JellyGlance sends when the account has been disabled, and the 403 older servers
         *   send for a wrong API key.
         * Every other 403 is "signed in, but not allowed to do that" (an admin-only widget or route)
         * and must not sign anyone out.
         */
        fun failureFor(code: Int, text: String): ApiException? {
            val msg = serverMessage(text)
            // Newer servers say what went wrong with a code; that wins over reading the message.
            val errorCode = runCatching { JSONObject(text).optString("code") }.getOrDefault("")
            if (code !in 200..299 && errorCode.isNotBlank()) when (errorCode) {
                "AUTH_INVALID", "SESSION_EXPIRED", "SESSION_REVOKED", "ACCOUNT_DISABLED" -> return ApiException(ApiException.Kind.AUTH, msg, code = errorCode)
                "FORBIDDEN", "NOT_LINKED", "READ_ONLY_DEMO" -> return ApiException(ApiException.Kind.FORBIDDEN, msg, code = errorCode)
                "NOT_FOUND" -> return ApiException(ApiException.Kind.MISSING, msg, code = errorCode)
                "UNAVAILABLE", "SEERR_UNAVAILABLE", "JELLYFIN_UNREACHABLE" -> return ApiException(ApiException.Kind.UNAVAILABLE, msg, code = errorCode)
                else -> Unit // BAD_REQUEST, INTERNAL, RATE_LIMITED and anything new: the status decides, below.
            }
            return when {
                code in 200..299 -> null
                code == 401 && isOwnAuthFailure(text) -> ApiException(ApiException.Kind.AUTH, msg)
                code == 401 -> ApiException(ApiException.Kind.HTTP, msg.ifBlank { "The service behind JellyGlance refused the request (401)" })
                code == 403 && (ACCOUNT_DISABLED.containsMatchIn(msg) || msg.equals("Invalid API key", ignoreCase = true)) -> ApiException(ApiException.Kind.AUTH, msg)
                code == 403 -> ApiException(ApiException.Kind.FORBIDDEN, msg)
                code == 404 -> ApiException(ApiException.Kind.MISSING)
                code == 503 -> ApiException(ApiException.Kind.UNAVAILABLE)
                else -> ApiException(ApiException.Kind.HTTP, msg.ifBlank { "HTTP $code" })
            }
        }

        /** The 401 bodies JellyGlance's own authenticate() sends (server.js), or an empty 401. */
        fun isOwnAuthFailure(text: String): Boolean {
            val msg = serverMessage(text)
            return text.isBlank() || msg.isBlank() || OWN_AUTH_FAILURE.containsMatchIn(msg)
        }

        /** JellyGlance errors come back as {error}, {errorMessage} or {message}. */
        fun serverMessage(text: String): String = runCatching {
            val o = JSONObject(text)
            o.optString("errorMessage").ifBlank { o.optString("error") }.ifBlank { o.optString("message") }
        }.getOrDefault("")

        /** org.json -> plain Kotlin maps, lists and primitives. */
        fun toKotlin(v: Any?): Any? = when (v) {
            null, JSONObject.NULL -> null
            is JSONObject -> LinkedHashMap<String, Any?>().also { m -> v.keys().forEach { k -> m[k] = toKotlin(v.opt(k)) } }
            is JSONArray -> List(v.length()) { toKotlin(v.opt(it)) }
            is Int -> v.toDouble()
            is Long -> v.toDouble()
            is Float -> v.toDouble()
            is Number -> v.toDouble()
            else -> v
        }
    }
}

/**
 * JellyGlance's rate limits (express-rate-limit, utils/security.js) answer 429 with Retry-After
 * and RateLimit-Reset. This remembers the wait per server so the app, its widgets and background
 * work stop calling until it has passed.
 */
object RateLimit {
    /** Used when a 429 carries no usable header. */
    const val DEFAULT_WAIT_MS = 30_000L
    private const val MAX_WAIT_MS = 10 * 60_000L

    private val until = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun backOff(server: String, waitMs: Long, now: Long = System.currentTimeMillis()) {
        until.merge(server, now + waitMs) { a, b -> maxOf(a, b) }
    }

    fun remainingMs(server: String, now: Long = System.currentTimeMillis()): Long {
        val end = until[server] ?: return 0
        if (end <= now) { until.remove(server, end); return 0 }
        return end - now
    }

    fun clear() = until.clear()

    /** Retry-After is seconds or an HTTP date; RateLimit-Reset is seconds. */
    fun parseRetryAfter(retryAfter: String?, rateLimitReset: String?, now: Long = System.currentTimeMillis()): Long {
        val fromSeconds = { v: String? -> v?.trim()?.toLongOrNull()?.takeIf { it >= 0 }?.let { it * 1000 } }
        val fromDate = { v: String? ->
            runCatching { java.time.ZonedDateTime.parse(v!!.trim(), java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - now }
                .getOrNull()?.coerceAtLeast(0)
        }
        val ms = fromSeconds(retryAfter) ?: fromDate(retryAfter) ?: fromSeconds(rateLimitReset) ?: DEFAULT_WAIT_MS
        return ms.coerceIn(1_000L, MAX_WAIT_MS)
    }

    fun message(waitMs: Long): String {
        val seconds = (waitMs + 999) / 1000
        val wait = if (seconds >= 120) "${(seconds + 59) / 60} minutes" else "$seconds seconds"
        return "JellyGlance is getting too many requests. Try again in $wait."
    }
}
