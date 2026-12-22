package dev.nerdytech.jellyglance.work

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Stream

/**
 * Admins: a heads-up when a stream starts converting video, which is what loads the server.
 * Audio-only conversions are cheap and don't count. One notification per stream and title, gone
 * when the stream ends or plays directly again.
 */
object TranscodeNotifier {
    private const val PREFS = "transcode-alerts"
    private const val TAG = "transcode"

    private fun key(st: Stream) = st.sessionId + "|" + st.title + st.subtitle
    private fun idFor(st: Stream) = StreamNotifier.idFor(st.sessionId)

    fun check(context: Context, streams: List<Stream>) {
        val app = context.applicationContext as JellyGlanceApp
        val s = app.settings.value
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nm = NotificationManagerCompat.from(context)
        val shown = prefs.getStringSet("shown", emptySet()).orEmpty()
        val heavy = if (s.transcodeAlerts && s.signedIn && s.access.isAdmin) streams.filter { it.videoTranscode } else emptyList()
        val now = heavy.associateBy(::key)
        // Ended, or back to playing directly: take the warning away.
        (shown - now.keys).forEach { k -> nm.cancel(TAG, StreamNotifier.idFor(k.substringBefore('|'))) }
        if (RichNotify.canNotify(context)) now.filterKeys { it !in shown }.values.forEach { post(context, it, s.access.isAdmin && !s.readOnly) }
        prefs.edit().putStringSet("shown", now.keys).apply()
    }

    /** Takes every transcode warning away (signed out, alerts off). */
    fun clear(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nm = NotificationManagerCompat.from(context)
        prefs.getStringSet("shown", emptySet()).orEmpty().forEach { k -> nm.cancel(TAG, StreamNotifier.idFor(k.substringBefore('|'))) }
        prefs.edit().remove("shown").apply()
    }

    internal fun post(context: Context, st: Stream, admin: Boolean) {
        val from = st.resolution.ifBlank { context.getString(R.string.notif_transcode_original) }
        val conversion = listOf(from, st.transcodeTo.ifBlank { context.getString(R.string.notif_transcode_lower) }).joinToString(" → ")
        val rows = listOfNotNull(
            CardNotify.Row(R.drawable.ic_np_person, context.viewerOn(st.viewer, st.device.ifBlank { st.client })),
            CardNotify.Row(R.drawable.ic_np_transcode, conversion),
            st.transcodeReason.ifBlank { null }?.let { CardNotify.Row(R.drawable.ic_nt_warning, context.getString(R.string.notif_transcode_why, it)) },
            CardNotify.Row(R.drawable.ic_nt_report, if (st.hardware.isNotBlank()) context.getString(R.string.notif_transcode_hardware, st.hardware) else context.getString(R.string.notif_transcode_software)),
        )
        val title = listOf(st.title, st.subtitle).filter { it.isNotBlank() }.joinToString(" · ")
        val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_TRANSCODES)
            .setSmallIcon(R.drawable.ic_stat_jelly)
            .setContentIntent(StreamNotifier.openStreams(context, idFor(st)))
            .setOnlyAlertOnce(true).setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
        RichNotify.hush(context, b)
        b.setTimeoutAfter(6 * 60 * 60_000L)
        if (admin) {
            b.addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_stream_stop), StreamNotifier.action(context, st, "stop", mutable = false)).setAuthenticationRequired(true).build())
        }
        CardNotify.apply(
            context, b, CardNotify.AMBER, R.drawable.ic_np_transcode,
            title = context.getString(if (st.resolution == "4K") R.string.notif_transcode_title_4k else R.string.notif_transcode_title, st.title),
            text = "${st.viewer} · $conversion",
            headline = context.getString(if (st.resolution == "4K") R.string.notif_transcode_4k else R.string.notif_transcode_headline),
            caption = title,
            rows = rows,
        )
        RichNotify.post(context, idFor(st), b.build(), dev.nerdytech.jellyglance.data.AlertLog.TRANSCODE, "streams", tag = TAG)
    }
}
