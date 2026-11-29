package dev.nerdytech.jellyglance.work

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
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

        // Streams that ended: take their notification away.
        val live = streams.map { it.sessionId }.toSet()
        (shown - live).forEach { nm.cancel(idFor(it)) }

        val fresh = byKey.filterKeys { it !in seen }.values
        val admin = s.signedIn && s.sessionRole in setOf("Owner", "Admin")
        val sent = if (RichNotify.canNotify(context)) fresh.filter { notify(context, s.baseUrl, it, admin) }.map { it.sessionId } else emptyList()
        val stillShown = (shown intersect live) + sent
        prefs.edit().putStringSet("streams", byKey.keys).putStringSet("streamIds", stillShown).apply()

        if (stillShown.size > 1 && RichNotify.canNotify(context)) {
            val playing = streams.filter { it.sessionId in stillShown }
            val inbox = NotificationCompat.InboxStyle().setSummaryText("${playing.size} streams")
            playing.take(6).forEach { inbox.addLine("${it.viewer} · ${it.title}") }
            val summary = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_STREAMS)
                .setSmallIcon(R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
                .setContentTitle("${playing.size} people are watching")
                .setStyle(inbox).setGroup(GROUP).setGroupSummary(true)
                .setContentIntent(openStreams(context, SUMMARY_ID)).setAutoCancel(true)
                .build()
            try { nm.notify(SUMMARY_ID, summary) } catch (_: SecurityException) {}
        } else {
            nm.cancel(SUMMARY_ID)
        }
    }

    /** Clears every stream notification (alerts turned off or signed out). */
    suspend fun clearAll(context: Context): Unit = lock.withLock {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nm = NotificationManagerCompat.from(context)
        prefs.getStringSet("streamIds", emptySet())?.forEach { nm.cancel(idFor(it)) }
        nm.cancel(SUMMARY_ID)
        prefs.edit().remove("streamIds").apply()
    }

    private fun openStreams(context: Context, requestCode: Int) = PendingIntent.getActivity(
        context, requestCode,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, "streams"),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, st: Stream, what: String, mutable: Boolean) = PendingIntent.getBroadcast(
        context, (st.sessionId + what).hashCode(),
        Intent(context, StreamActionReceiver::class.java).setAction(ACTION)
            .putExtra("sessionId", st.sessionId).putExtra("title", st.title).putExtra("viewer", st.viewer).putExtra("action", what),
        // Inline replies need a mutable intent so Android can attach the typed text.
        (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE) or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** "S2E5 · Name", device, how it plays, quality and how far in. */
    fun details(st: Stream): String = listOfNotNull(
        st.device.ifBlank { st.client }.ifBlank { null },
        st.methodLabel.ifBlank { null },
        st.resolution.ifBlank { null },
        st.progress?.let { "${(it * 100).toInt()}% in" },
        "Paused".takeIf { st.paused },
    ).joinToString(" · ")

    private suspend fun notify(context: Context, baseUrl: String, st: Stream, admin: Boolean): Boolean {
        val id = idFor(st.sessionId)
        val poster = RichNotify.image(context, Models.posterUrl(baseUrl, st.posterId, 240), 160, 240)
        val face = RichNotify.image(context, Models.userImageUrl(baseUrl, st.userId, 160), 96, 96)
        // Episodes have a wide still of their own; films use their backdrop.
        val wide = if (st.posterId != null && st.posterId != st.itemId) Models.posterUrl(baseUrl, st.itemId, 720)
        else st.itemId?.let { "${baseUrl.trimEnd('/')}/proxy/Items/Images/Backdrop?id=${java.net.URLEncoder.encode(it, "UTF-8")}&fillWidth=720&quality=85" }
        val picture = RichNotify.image(context, wide, 720, 405)

        val title = "${st.viewer} is watching ${st.title}"
        val line = listOf(st.subtitle, details(st)).filter { it.isNotBlank() }.joinToString("\n")
        val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_STREAMS)
            .setSmallIcon(R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
            .setContentTitle(title)
            .setContentText(st.subtitle.ifBlank { details(st) })
            .setSubText(st.device.ifBlank { st.client }.ifBlank { null })
            .setLargeIcon(RichNotify.posterWithFace(poster, face))
            .setContentIntent(openStreams(context, id))
            .setGroup(GROUP)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
        if (picture != null) {
            b.setStyle(NotificationCompat.BigPictureStyle().bigPicture(picture).setSummaryText(line.replace("\n", " · ")))
        } else {
            b.setStyle(NotificationCompat.BigTextStyle().bigText(line))
            st.progress?.let { b.setProgress(100, (it * 100).toInt(), false) }
        }
        if (admin) {
            if (st.canMessage != false) {
                val input = RemoteInput.Builder(REPLY_KEY).setLabel("Message to ${st.viewer}").build()
                b.addAction(
                    NotificationCompat.Action.Builder(0, "Message", action(context, st, "message", mutable = true))
                        .addRemoteInput(input).setAllowGeneratedReplies(false).setAuthenticationRequired(true).build(),
                )
            }
            // Unlock first: nobody should stop a stream from a locked phone.
            b.addAction(NotificationCompat.Action.Builder(0, "Stop", action(context, st, "stop", mutable = false)).setAuthenticationRequired(true).build())
        }
        return try { NotificationManagerCompat.from(context).notify(id, b.build()); true } catch (_: SecurityException) { false }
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
                        r.isFailure -> "Couldn't ${if (action == "stop") "stop" else "message"} $viewer: ${r.exceptionOrNull()?.message ?: "error"}"
                        action == "stop" -> "Stopping $title for $viewer"
                        else -> "Message sent to $viewer"
                    },
                )
            } finally {
                done.finish()
            }
        }
    }
}
