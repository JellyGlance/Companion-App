package dev.nerdytech.jellyglance.work

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.RemoteInput
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Models
import dev.nerdytech.jellyglance.data.Stream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * "Now playing" alerts: one notification per stream with the poster, the viewer's picture,
 * episode, device, quality and progress. Admins get Message (typed in the notification) and
 * Stop. Notifications for streams that have ended are removed, and several are grouped.
 */
object StreamNotifier {
    private const val PREFS = "alerts"
    private const val GROUP = "dev.nerdytech.jellyglance.STREAMS"
    private const val SUMMARY_ID = 1002
    private const val ACTION = "dev.nerdytech.jellyglance.STREAM_ACTION"
    const val REPLY_KEY = "message"
    private const val RESULT_TAG = "result"
    private const val ENDED_TAG = "ended"

    fun idFor(sessionId: String) = 40_000 + (sessionId.hashCode() and 0x7FFF)

    /** The periodic and one-off syncs can overlap; one at a time keeps "streamIds" accurate. */
    private val lock = Mutex()

    suspend fun check(context: Context, streams: List<Stream>): Unit = lock.withLock {
        val app = context.applicationContext as JellyGlanceApp
        val s = app.settings.value
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("streams", emptySet()) ?: emptySet()
        val shown = prefs.getStringSet("streamIds", emptySet()) ?: emptySet()
        // Session id plus title, so a new episode in the same session counts as a new stream.
        val byKey = streams.associateBy { it.sessionId + "|" + it.title + it.subtitle }
        val nm = NotificationManagerCompat.from(context)

        // Streams that ended: swap their notification for a short "stopped watching" note.
        val live = streams.map { it.sessionId }.toSet()
        (shown - live).forEach { ended(context, it) }

        val fresh = byKey.filterKeys { it !in seen }.values
        // Read-only mode drops Message and Stop.
        val admin = s.signedIn && s.access.isAdmin && !s.readOnly
        val sent = if (RichNotify.canNotify(context)) fresh.filter { notify(context, s.baseUrl, it, admin) }.map { it.sessionId } else emptyList()
        val stillShown = (shown intersect live) + sent
        prefs.edit().putStringSet("streams", byKey.keys).putStringSet("streamIds", stillShown).apply()

        // The summary lists only stream notifications still in the shade, so it can't outlive them.
        if (RichNotify.canNotify(context)) {
            RichNotify.summarize(context, JellyGlanceApp.CHANNEL_STREAMS, GROUP, SUMMARY_ID, "streams") { context.plural(R.plurals.notif_stream_summary, it) }
        }
    }

    /**
     * "Roffo stopped watching · Tacoma FD", in place of the stream's notification, gone after a
     * few minutes. Outside the streams group so the "streams playing" count stays right. If the
     * notification was already dismissed there's nothing to say.
     */
    private fun ended(context: Context, sessionId: String) {
        val id = idFor(sessionId)
        val nm = NotificationManagerCompat.from(context)
        val old = runCatching {
            context.getSystemService(android.app.NotificationManager::class.java).activeNotifications.firstOrNull { it.id == id && it.tag == null }
        }.getOrNull()
        nm.cancel(id)
        val title = old?.notification?.extras?.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString() ?: return
        val viewer = title.substringBefore(" · ")
        val what = title.substringAfter(" · ", "")
        val n = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_STREAMS)
            .setSmallIcon(R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
            .setContentTitle(context.getString(R.string.notif_stream_stopped, viewer))
            .setContentText(what)
            .setGroup("$GROUP.ENDED")
            .setOnlyAlertOnce(true).setAutoCancel(true)
            .setTimeoutAfter(5 * 60_000L)
            .setContentIntent(openStreams(context, id))
            .build()
        RichNotify.post(context, id, n, dev.nerdytech.jellyglance.data.AlertLog.STREAM_ENDED, "streams", tag = ENDED_TAG)
    }

    /** Clears every stream notification (alerts turned off or signed out). */
    suspend fun clearAll(context: Context): Unit = lock.withLock {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nm = NotificationManagerCompat.from(context)
        prefs.getStringSet("streamIds", emptySet())?.forEach { nm.cancel(idFor(it)); nm.cancel(ENDED_TAG, idFor(it)) }
        nm.cancel(SUMMARY_ID)
        prefs.edit().remove("streamIds").apply()
    }

    /** Opens the app on [tab] ("activity", "requests", ...). */
    internal fun openTab(context: Context, requestCode: Int, tab: String): PendingIntent = PendingIntent.getActivity(
        context, requestCode,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, tab),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun openStreams(context: Context, requestCode: Int) = PendingIntent.getActivity(
        context, requestCode,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, "streams"),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun action(context: Context, st: Stream, what: String, mutable: Boolean) = PendingIntent.getBroadcast(
        context, (st.sessionId + what).hashCode(),
        Intent(context, StreamActionReceiver::class.java).setAction(ACTION)
            .putExtra("sessionId", st.sessionId).putExtra("title", st.title).putExtra("viewer", st.viewer).putExtra("action", what),
        // Inline replies need a mutable intent so Android can attach the typed text.
        (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE) or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** How it plays and the quality ("Direct play · 1080p"), or "Paused". */
    fun details(context: Context, st: Stream): String = listOfNotNull(
        context.getString(R.string.notif_stream_paused).takeIf { st.paused },
        st.methodLabel.ifBlank { null },
        st.resolution.ifBlank { null },
    ).joinToString(" · ")

    /** A picture for the kind of device, from its name and the Jellyfin client (when the client has no logo). */
    fun deviceIcon(st: Stream): Int {
        val d = (st.device + " " + st.client).lowercase()
        fun has(vararg w: String) = w.any { it in d }
        return when {
            has("cast", "chromecast") -> R.drawable.ic_np_cast
            has("xbox", "playstation", "ps4", "ps5", "nintendo", "switch") -> R.drawable.ic_np_console
            has("tv", "shield", "roku", "fire stick", "firestick", "kodi", "tizen", "webos", "bravia", "living room", "bedroom") -> R.drawable.ic_np_tv
            has("ipad", "tablet", "galaxy tab") -> R.drawable.ic_np_tablet
            has("iphone", "ios", "android", "phone", "pixel", "mobile") -> R.drawable.ic_np_phone
            has("web", "chrome", "firefox", "safari", "edge", "opera", "browser") -> R.drawable.ic_np_web
            else -> R.drawable.ic_np_computer
        }
    }

    private fun methodIcon(st: Stream) = when {
        st.paused -> R.drawable.ic_np_pause
        st.transcoding -> R.drawable.ic_np_transcode
        st.method.contains("directstream", true) -> R.drawable.ic_np_stream
        else -> R.drawable.ic_np_play
    }

    /** 23:10 or 1:02:00. */
    private fun clock(ticks: Long): String {
        val total = ticks / 10_000_000
        val h = total / 3600; val m = (total % 3600) / 60; val sec = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    /**
     * Fills one of the "now playing" layouts. Every line has an icon so who, what, where and how
     * read at a glance: the viewer's picture (or a person icon), the kind of device, and how it plays.
     */
    private fun views(context: Context, layout: Int, st: Stream, face: android.graphics.Bitmap?, poster: android.graphics.Bitmap?): android.widget.RemoteViews {
        val v = android.widget.RemoteViews(context.packageName, layout)
        val device = listOf(st.device, st.client).filter { it.isNotBlank() }.distinct().joinToString(" · ")
        if (face != null) v.setImageViewBitmap(R.id.np_avatar, RichNotify.circle(face))
        else v.setInt(R.id.np_avatar, "setColorFilter", RichNotify.BRAND)
        v.setTextViewText(R.id.np_viewer, st.viewer)
        // The same logo the app shows for this client (Chrome, Android, Roku…); a device-type icon when there's none.
        val mark = dev.nerdytech.jellyglance.ui.components.deviceMark(st.client, st.device)
        if (mark.drawable != null) {
            v.setImageViewResource(R.id.np_device_icon, mark.drawable)
        } else {
            v.setImageViewResource(R.id.np_device_icon, deviceIcon(st))
            val tint = mark.tint.takeIf { it != androidx.compose.ui.graphics.Color.Unspecified }
            v.setInt(R.id.np_device_icon, "setColorFilter", tint?.toArgb() ?: RichNotify.BRAND)
        }
        v.setTextViewText(R.id.np_device, device)
        if (layout == R.layout.notification_stream) {
            v.setTextViewText(R.id.np_what, listOf(st.title, st.subtitle).filter { it.isNotBlank() }.joinToString(" · "))
            return v
        }
        if (poster != null) v.setImageViewBitmap(R.id.np_poster, RichNotify.rounded(poster, 0.06f))
        else v.setViewVisibility(R.id.np_poster, android.view.View.GONE)
        v.setTextViewText(R.id.np_title, st.title)
        if (st.subtitle.isBlank()) v.setViewVisibility(R.id.np_subtitle, android.view.View.GONE)
        else v.setTextViewText(R.id.np_subtitle, st.subtitle)
        v.setImageViewResource(R.id.np_method_icon, methodIcon(st))
        v.setInt(R.id.np_method_icon, "setColorFilter", RichNotify.BRAND)
        v.setTextViewText(R.id.np_method, details(context, st))
        val progress = st.progress
        if (progress == null) {
            v.setViewVisibility(R.id.np_progress_row, android.view.View.GONE)
        } else {
            v.setProgressBar(R.id.np_progress, 1000, (progress * 1000).toInt(), false)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                v.setColorStateList(R.id.np_progress, "setProgressTintList", android.content.res.ColorStateList.valueOf(RichNotify.BRAND))
            }
            v.setTextViewText(
                R.id.np_time,
                if (st.runtimeTicks > 0) "${clock(st.positionTicks)} / ${clock(st.runtimeTicks)}" else "${(progress * 100).toInt()}%",
            )
        }
        return v
    }

    internal suspend fun notify(context: Context, baseUrl: String, st: Stream, admin: Boolean): Boolean {
        val id = idFor(st.sessionId)
        val poster = RichNotify.image(context, Models.posterUrl(baseUrl, st.posterId, 240), 160, 240)
        val face = RichNotify.image(context, Models.userImageUrl(baseUrl, st.userId, 160), 96, 96)

        // Plain text too, for the lock screen, grouped rows, watches and screen readers.
        val device = st.device.ifBlank { st.client }
        val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_STREAMS)
            .setSmallIcon(R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
            .setContentTitle("${st.viewer} · ${st.title}")
            .setContentText(listOf(st.subtitle, device.ifBlank { null }?.let { context.getString(R.string.notif_stream_on_device, it) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views(context, R.layout.notification_stream, st, face, null))
            .setCustomBigContentView(views(context, R.layout.notification_stream_big, st, face, poster))
            .setContentIntent(openStreams(context, id))
            .setGroup(GROUP)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
        RichNotify.hush(context, b)
        // A safety net if checks stop (signed out, server unreachable): no stream runs this long.
        b.setTimeoutAfter(6 * 60 * 60_000L)
        // Anyone can follow a stream live; Message and Stop are for admins.
        b.addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_stream_follow_live), action(context, st, "follow", mutable = false)).build())
        if (admin) {
            if (st.canMessage != false) {
                val input = RemoteInput.Builder(REPLY_KEY).setLabel(context.getString(R.string.notif_stream_message_to, st.viewer)).build()
                b.addAction(
                    NotificationCompat.Action.Builder(0, context.getString(R.string.notif_stream_message), action(context, st, "message", mutable = true))
                        .addRemoteInput(input).setAllowGeneratedReplies(false).setAuthenticationRequired(true).build(),
                )
            }
            // Unlock first: nobody should stop a stream from a locked phone.
            b.addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_stream_stop), action(context, st, "stop", mutable = false)).setAuthenticationRequired(true).build())
        }
        return RichNotify.post(context, id, b.build(), dev.nerdytech.jellyglance.data.AlertLog.STREAM, "streams")
    }

    /**
     * Feedback after Message or Stop, as its own short-lived notification so the stream's
     * notification (and its buttons) stays. Re-posting the stream's notification also ends
     * the "sending" spinner Android shows after an inline reply.
     */
    suspend fun showResult(context: Context, sessionId: String, text: String, streamEnded: Boolean) {
        val nm = NotificationManagerCompat.from(context)
        val id = idFor(sessionId)
        // Under the same lock as check/clearAll, so a cleanup can't run between the lookup and the
        // re-post and leave an untracked stream notification behind.
        lock.withLock {
            val tracked = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet("streamIds", emptySet()).orEmpty()
            if (streamEnded || sessionId !in tracked) nm.cancel(id)
            else try {
                context.getSystemService(android.app.NotificationManager::class.java).activeNotifications
                    .firstOrNull { it.id == id && it.tag == null }?.let { nm.notify(id, it.notification) }
            } catch (_: SecurityException) {}
        }
        val n = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_STREAMS)
            .setSmallIcon(R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
            .setContentTitle(text).setGroup(GROUP).setTimeoutAfter(8000).setAutoCancel(true).setOnlyAlertOnce(true)
            .build()
        try { nm.notify(RESULT_TAG, id, n) } catch (_: SecurityException) {}
        dev.nerdytech.jellyglance.data.AlertLog.add(context, dev.nerdytech.jellyglance.data.AlertLog.ACTION, text, "", "streams")
    }
}

/** Handles Message (inline reply) and Stop on a stream notification. */
class StreamActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as JellyGlanceApp
        val sessionId = intent.getStringExtra("sessionId") ?: return
        val title = intent.getStringExtra("title").orEmpty()
        val viewer = intent.getStringExtra("viewer").orEmpty()
        val action = intent.getStringExtra("action") ?: return
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(StreamNotifier.REPLY_KEY)?.toString()?.trim().orEmpty()
        if (action == "message" && text.isBlank()) return
        if (action == "follow") { LiveFollow.follow(context, sessionId); return }
        if (action == "unfollow") { LiveFollow.stop(context); return }
        val done = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val r = runCatching {
                    when (action) {
                        "message" -> app.api.sendSessionMessage(sessionId, text)
                        // Same as the app's quick stop: a short notice on screen, then the stream ends.
                        "stop" -> app.api.stopWithMessage(sessionId, "This stream was stopped by a server admin.")
                        else -> Unit
                    }
                }
                StreamNotifier.showResult(
                    context, sessionId, streamEnded = r.isSuccess && action == "stop",
                    text = when {
                        r.isFailure -> context.getString(
                            if (action == "stop") R.string.notif_stream_stop_failed else R.string.notif_stream_message_failed,
                            viewer, r.exceptionOrNull()?.message ?: context.getString(R.string.notif_error_fallback),
                        )
                        action == "stop" -> context.getString(R.string.notif_stream_stopping, title, viewer)
                        else -> context.getString(R.string.notif_stream_message_sent, viewer)
                    },
                )
            } finally {
                done.finish()
            }
        }
    }
}
