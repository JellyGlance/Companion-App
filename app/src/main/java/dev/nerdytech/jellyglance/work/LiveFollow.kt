package dev.nerdytech.jellyglance.work

import android.content.Context
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Stream

/**
 * "Follow live": one stream pinned as an ongoing notification, on the lock screen too, with a
 * progress bar and a countdown to the end that ticks between checks. Each check brings it up to
 * date; it goes when the stream ends or on Stop following. Android 16 may promote it to a live update.
 */
object LiveFollow {
    private const val PREFS = "live-follow"
    private const val NOTIFICATION_ID = 1012

    fun follow(context: Context, sessionId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("session", sessionId).apply()
        SyncWorker.runNow(context)
    }

    fun stop(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("session").apply()
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    fun following(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("session", null)

    /** Brings the pinned notification up to date with this check's streams. */
    suspend fun update(context: Context, streams: List<Stream>) {
        val id = following(context) ?: return
        val st = streams.firstOrNull { it.sessionId == id } ?: return stop(context)
        if (!RichNotify.canNotify(context)) return
        val baseUrl = (context.applicationContext as JellyGlanceApp).settings.value.baseUrl
        val poster = RichNotify.image(context, dev.nerdytech.jellyglance.data.Models.posterUrl(baseUrl, st.posterId, 240), 160, 240)
        val title = listOf(st.title, st.subtitle).filter { it.isNotBlank() }.joinToString(" · ")
        val who = context.viewerOn(st.viewer, st.device.ifBlank { st.client })
        val paused = context.getString(R.string.notif_stream_paused)
        val leftMs = ((st.runtimeTicks - st.positionTicks) / 10_000).coerceAtLeast(0)
        val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_STREAMS)
            .setSmallIcon(R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
            .setContentTitle(title)
            .setContentText(listOf(who, if (st.paused) paused else st.methodLabel).filter { it.isNotBlank() }.joinToString(" · "))
            .setSubText(if (st.paused) paused else context.getString(R.string.notif_follow_live))
            .setLargeIcon(poster)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(StreamNotifier.openStreams(context, NOTIFICATION_ID))
            .addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_follow_stop), stopIntent(context)).build())
            // Android 16 promotes ongoing progress like this to a live update; earlier versions ignore it.
            .addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
        st.progress?.let { b.setProgress(1000, (it * 1000).toInt(), false) }
        if (!st.paused && leftMs > 0) {
            // Counts down to the end in real time between checks.
            b.setWhen(System.currentTimeMillis() + leftMs).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
        } else {
            b.setShowWhen(false)
        }
        try { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, b.build()) } catch (_: SecurityException) {}
    }

    private fun stopIntent(context: Context) = android.app.PendingIntent.getBroadcast(
        context, NOTIFICATION_ID,
        android.content.Intent(context, StreamActionReceiver::class.java).setAction("dev.nerdytech.jellyglance.STREAM_ACTION")
            .putExtra("sessionId", "-").putExtra("action", "unfollow"),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
