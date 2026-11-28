package dev.nerdytech.jellyglance.data

import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONArray
import java.net.URI

/**
 * Live session updates: the JellyGlance server pushes the current Jellyfin sessions over
 * Socket.IO (event "sessions"), so Streams and Home change as soon as someone presses play,
 * instead of waiting for the next poll. Only connected while the app is on screen.
 */
class LiveUpdates(private val settings: () -> AppSettings, private val repository: Repository) {
    @Volatile private var socket: Socket? = null
    @Volatile private var connectedTo: String = ""

    val connected: Boolean get() = socket?.connected() == true

    @Synchronized
    fun start() {
        val s = settings()
        if (!s.signedIn || s.baseUrl.isBlank()) { stop(); return }
        // Any change to the server, credentials or certificate trust rebuilds the connection.
        val key = s.baseUrl + "|" + s.apiKey + "|" + s.sessionToken + "|" + s.insecure
        if (socket != null && connectedTo == key) return
        stop()
        runCatching {
            val uri = URI(s.baseUrl.trimEnd('/'))
            val basePath = uri.path.orEmpty().trimEnd('/')
            val builder = IO.Options.builder()
                .setPath("$basePath/socket.io")
                .setAuth(mapOf("token" to s.sessionToken))
                .setTransports(arrayOf(io.socket.engineio.client.transports.WebSocket.NAME))
                .setReconnection(true)
            // Same trust choice as the REST client: self-signed certificates only when the user allowed them.
            var trusted: okhttp3.OkHttpClient? = null
            if (s.insecure) {
                val trustAll = object : javax.net.ssl.X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) = Unit
                    override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) = Unit
                    override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
                }
                val ssl = javax.net.ssl.SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustAll), java.security.SecureRandom()) }
                val client = okhttp3.OkHttpClient.Builder()
                    .sslSocketFactory(ssl.socketFactory, trustAll)
                    .hostnameVerifier { _, _ -> true }
                    .build()
                trusted = client
            }
            val opts = builder.build()
            trusted?.let { opts.callFactory = it; opts.webSocketFactory = it }
            val origin = "${uri.scheme}://${uri.authority}"
            lateinit var created: Socket
            created = IO.socket(URI(origin), opts).apply {
                on("sessions") { args ->
                    val list = args.firstOrNull() as? JSONArray ?: return@on
                    // Same filter as the web: only sessions that are playing something.
                    val playing = JSONArray()
                    for (i in 0 until list.length()) list.optJSONObject(i)?.takeIf { it.has("NowPlayingItem") }?.let { playing.put(it) }
                    val data = JellyGlanceApi.toKotlin(playing)
                    // Check and publish together under stop()'s lock, so a replaced or stopped
                    // connection can never write after sign-out or a server change.
                    synchronized(this@LiveUpdates) {
                        if (socket === created && connectedTo == key) repository.push(Catalogue.LIVE_SESSIONS, data)
                    }
                }
                on(Socket.EVENT_CONNECT) { android.util.Log.i("JellyGlanceLive", "Live updates connected") }
                on(Socket.EVENT_CONNECT_ERROR) { args ->
                    android.util.Log.w("JellyGlanceLive", "Live updates couldn't connect: ${args.firstOrNull()}")
                    CrashReporter.note("live socket: ${args.firstOrNull()}")
                }
            }
            socket = created
            connectedTo = key
            created.connect()
        }.onFailure { android.util.Log.w("JellyGlanceLive", "Live updates failed", it); CrashReporter.note("live socket failed: ${it.message}") }
    }

    /** Re-checks the settings while connected (e.g. self-signed certificates turned off) and reconnects if needed. */
    @Synchronized
    fun refresh() {
        if (socket != null) start()
    }

    @Synchronized
    fun stop() {
        socket?.let { it.off(); it.disconnect(); it.close() }
        socket = null
        connectedTo = ""
    }
}
