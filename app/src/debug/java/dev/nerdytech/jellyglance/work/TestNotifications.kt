package dev.nerdytech.jellyglance.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.data.Catalogue
import dev.nerdytech.jellyglance.data.Stream
import dev.nerdytech.jellyglance.widget.WidgetLists
import dev.nerdytech.jellyglance.widget.WidgetSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Debug builds only: posts one of every notification so their look can be checked without
 * waiting for the server to be in the right state. Artwork comes from real titles on the
 * server, but request and session ids are fake, so Approve, Decline, Message and Stop fail
 * harmlessly instead of acting on anything real.
 *
 *   adb shell am broadcast -a dev.nerdytech.jellyglance.TEST_NOTIFICATIONS -p <package>
 */
class TestNotifications : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as JellyGlanceApp
        val done = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val s = app.settings.value
                fun step(name: String, block: suspend () -> Unit) = name to block
                val queue = runCatching { app.requestAdmin.queue().requests }.onFailure { Log.w(TAG, "requests", it) }.getOrDefault(emptyList())
                Log.i(TAG, "${queue.size} requests")
                val sample = queue.firstOrNull { it.backdropUrl != null } ?: queue.firstOrNull()
                // --el offline <minutes>: widgets show "can't reach server" from that long ago (0 clears it).
                if (intent.hasExtra("offline")) {
                    delay(8000)
                    val minutes = intent.getLongExtra("offline", 0)
                    context.getSharedPreferences("widget-extras", Context.MODE_PRIVATE).edit().apply {
                        if (minutes > 0) putLong("offlineSince", System.currentTimeMillis() - minutes * 60_000) else remove("offlineSince")
                    }.commit()
                    dev.nerdytech.jellyglance.widget.WidgetLists.updateAll(context)
                    return@launch
                }
                if (intent.getBooleanExtra("widgets", false)) {
                    // The app syncs when it starts, which would put the real data straight back.
                    delay(8000)
                    fillWidgets(app, s.baseUrl, queue)
                    return@launch
                }
                val steps = listOf(
                    step("request") { sample?.let { RequestNotifier.notify(context, s.baseUrl, it.copy(key = "test-request", requestId = "test", status = "pending")) } },
                    step("ready") { sample?.let { ReadyNotifier.notify(context, s.baseUrl, (queue.getOrNull(1) ?: it).copy(key = "test-ready")) } },
                    step("stream") {
                        app.repository.refresh(listOf(Catalogue.get("nowplaying")!!.route, Catalogue.LIVE_SESSIONS))
                        val live = app.repository.nowPlaying(app.repository.routes.value)?.streams?.firstOrNull()
                        val stream = live?.copy(sessionId = "test-stream") ?: Stream(
                            sessionId = "test-stream", viewer = s.sessionUser.ifBlank { "Someone" }, title = sample?.title ?: "Test title",
                            subtitle = "S1E1 · Pilot", client = "Jellyfin Android TV", device = "Living Room Shield", method = "Transcode",
                            itemId = sample?.jellyfinItemId, posterId = sample?.jellyfinItemId, progress = 0.4f,
                            positionTicks = 25L * 60 * 10_000_000, runtimeTicks = 62L * 60 * 10_000_000, resolution = "1080p",
                        )
                        StreamNotifier.notify(context, s.baseUrl, stream, admin = true)
                    },
                    step("transcode") {
                        TranscodeNotifier.post(
                            context,
                            Stream(
                                sessionId = "test-transcode", viewer = "Sam", title = sample?.title ?: "Dune: Part Two", subtitle = "",
                                client = "Jellyfin Android TV", device = "Living Room Shield", method = "Transcode", resolution = "4K",
                                videoTranscode = true, transcodeTo = "1080p · H264", hardware = "NVENC",
                                transcodeReason = "Video codec not supported, Audio codec not supported",
                            ),
                            admin = true,
                        )
                    },
                    step("digest") { DigestWorker.post(context, force = true) },
                    step("week") { DigestWorker.postWeek(context, force = true) },
                    step("follow") {
                        app.repository.nowPlaying(app.repository.routes.value)?.streams?.firstOrNull()?.let { LiveFollow.follow(context, it.sessionId) }
                    },
                    step("alert") { SyncWorker.postProblems(context, listOf("health:radarr" to "Radarr: health check failing", "stalled" to "Stalled downloads: 1 stalled", "issues" to "Issues: 2 open")) },
                    step("session") { SessionWatch.post(context, expiresAt = System.currentTimeMillis() + 25 * 60_000) },
                    step("update") {
                        UpdateWorker.notify(
                            context,
                            dev.nerdytech.jellyglance.data.Updater.Release(
                                version = "9.9.9", name = "9.9.9", url = "", apkUrl = "", apkName = "", apkSize = 0, sha256Url = null, publishedAt = null,
                                notes = "## What's new\n- **Now playing** shows who, what and on which device\n- Ready alerts are grouped\n- Sign-in warning counts down\n\n![shot](x.png)",
                            ),
                        )
                    },
                )
                // Android drops an app's notifications past about five a second, so space them out.
                for ((name, block) in steps) {
                    delay(600)
                    runCatching { block() }.onSuccess { Log.i(TAG, "$name posted") }.onFailure { Log.w(TAG, "$name failed", it) }
                }
            } finally {
                done.finish()
            }
        }
    }

    /**
     * `--ez widgets true`: fills the widgets with several streams on different devices and a few
     * pending requests (real artwork, made-up ids). The next sync puts the real data back.
     */
    private suspend fun fillWidgets(app: JellyGlanceApp, baseUrl: String, queue: List<dev.nerdytech.jellyglance.data.ManagedRequest>) {
        app.repository.refresh(listOf(Catalogue.get("nowplaying")!!.route, Catalogue.LIVE_SESSIONS))
        val live = app.repository.nowPlaying(app.repository.routes.value)?.streams.orEmpty()
        val items = queue.mapNotNull { it.jellyfinItemId }.distinct()
        val min = 60L * 10_000_000
        fun fake(i: Int, viewer: String, title: String, sub: String, client: String, device: String, method: String, res: String, pos: Long, run: Long, paused: Boolean = false) =
            Stream(
                sessionId = "test-$i", viewer = viewer, title = title, subtitle = sub, client = client, device = device, method = method,
                itemId = items.getOrNull(i), posterId = items.getOrNull(i), userId = live.firstOrNull()?.userId,
                progress = pos.toFloat() / run, positionTicks = pos, runtimeTicks = run, paused = paused, resolution = res,
            )
        val streams = live.take(1) + listOf(
            fake(1, "Sam", queue.getOrNull(1)?.title ?: "Dune: Part Two", "", "Jellyfin Android TV", "Living Room Shield", "Transcode", "4K", 104 * min, 166 * min),
            fake(2, "Kim", queue.getOrNull(2)?.title ?: "Severance", "S2E7 · Chikhai Bardo", "Swiftfin", "Kim's iPhone", "DirectStream", "1080p", 12 * min, 48 * min),
            fake(3, "Alex", queue.getOrNull(3)?.title ?: "Andor", "S2E4 · Ever Been to Ghorman?", "Jellyfin for Roku", "Bedroom Roku", "DirectPlay", "1080p", 40 * min, 52 * min, paused = true),
        )
        WidgetLists.saveStreams(app, baseUrl, streams)
        WidgetLists.savePending(app, queue.take(4).map { it.copy(requestId = "test", status = "pending") }, baseUrl)
        WidgetSnapshot.save(app, WidgetSnapshot.load(app).copy(streams = "${streams.size}", topStream = streams.first().let { "${it.title} · ${it.viewer}" }, requests = "4"))
        WidgetLists.updateAll(app)
        Log.i(TAG, "widgets filled with ${streams.size} streams")
    }

    private companion object { const val TAG = "TestNotifications" }
}
