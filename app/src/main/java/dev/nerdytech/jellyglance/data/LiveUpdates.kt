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
        val key = s.baseUrl + "|" + s.sessionToken
        if (socket != null && connectedTo == key) return
        stop()
        runCatching {
            val uri = URI(s.baseUrl.trimEnd('/'))
            val basePath = uri.path.orEmpty().trimEnd('/')
            val opts = IO.Options.builder()
                .setPath("$basePath/socket.io")
                .setAuth(mapOf("token" to s.sessionToken))
                .setTransports(arrayOf(io.socket.engineio.client.transports.WebSocket.NAME))
                .setReconnection(true)
                .build()
            val origin = "${uri.scheme}://${uri.authority}"
            IO.socket(URI(origin), opts).apply {
                on("sessions") { args ->
                    val list = args.firstOrNull() as? JSONArray ?: return@on
                    // Same filter as the web: only sessions that are playing something.
                    val playing = JSONArray()
                    for (i in 0 until list.length()) list.optJSONObject(i)?.takeIf { it.has("NowPlayingItem") }?.let { playing.put(it) }
                    repository.push(Catalogue.LIVE_SESSIONS, JellyGlanceApi.toKotlin(playing))
                }
                on(Socket.EVENT_CONNECT) { android.util.Log.i("JellyGlanceLive", "Live updates connected") }
                on(Socket.EVENT_CONNECT_ERROR) { args ->
                    android.util.Log.w("JellyGlanceLive", "Live updates couldn't connect: ${args.firstOrNull()}")
                    CrashReporter.note("live socket: ${args.firstOrNull()}")
                }
                connect()
            }.also { socket = it; connectedTo = key }
        }.onFailure { android.util.Log.w("JellyGlanceLive", "Live updates failed", it); CrashReporter.note("live socket failed: ${it.message}") }
    }

    @Synchronized
    fun stop() {
        socket?.let { it.off(); it.disconnect(); it.close() }
        socket = null
        connectedTo = ""
    }
}
