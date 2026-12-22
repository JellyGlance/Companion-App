package dev.nerdytech.jellyglance.work

import android.content.Context
import androidx.core.app.NotificationCompat
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.widget.WidgetExtras

/**
 * Disk space for the Storage widget, and the low-space alert: once when free space drops under the
 * chosen share (or the forecast says it fills within a month), then not again until it recovers.
 * The forecast changes slowly, so it's read at most every half hour.
 */
object StorageWatch {
    private const val NOTIFICATION_ID = 1013
    private const val EVERY_MS = 30 * 60_000L
    private const val PREFS = "storage-watch"

    suspend fun check(context: Context, force: Boolean = false) {
        val app = context.applicationContext as JellyGlanceApp
        val s = app.settings.value
        if (!s.signedIn) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - p.getLong("at", 0) < EVERY_MS) return
        val r = runCatching { app.insights.runway() }.getOrNull() ?: return
        p.edit().putLong("at", now).apply()
        WidgetExtras.saveStorage(context, r)

        val low = isLow(r.freeBytes, r.totalBytes, r.daysUntilFull, r.beyondYear, s.lowSpacePercent)
        if (!low) { p.edit().putBoolean("alerted", false).apply(); return }
        if (!s.lowSpaceAlert || p.getBoolean("alerted", false) || !RichNotify.canNotify(context)) return
        p.edit().putBoolean("alerted", true).apply()
        post(context, r.freeBytes, r.totalBytes, r.daysUntilFull.takeIf { !r.beyondYear })
    }

    /** Under [percent] free, or full within 30 days by the forecast. */
    fun isLow(free: Double, total: Double, days: Int?, beyondYear: Boolean, percent: Int): Boolean =
        (total > 0 && free / total * 100 < percent) || (!beyondYear && days != null && days in 0..30)

    private fun post(context: Context, free: Double, total: Double, days: Int?) {
        val pct = if (total > 0) (free / total * 100).toInt() else 0
        val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_jelly)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(StreamNotifier.openTab(context, NOTIFICATION_ID, "dashboard"))
            .setAutoCancel(true)
        CardNotify.apply(
            context, b, CardNotify.RED, R.drawable.ic_nt_warning,
            title = context.getString(R.string.storage_alert_title, Fields.fmtBytes(free), pct),
            text = days?.let { context.resources.getQuantityString(R.plurals.storage_alert_days, it, it) } ?: context.getString(R.string.storage_alert_text, Fields.fmtBytes(total)),
            headline = context.getString(R.string.storage_alert_headline),
            caption = context.getString(R.string.storage_alert_caption),
            rows = listOfNotNull(
                CardNotify.Row(R.drawable.ic_w_health, context.getString(R.string.storage_free_of, Fields.fmtBytes(free), Fields.fmtBytes(total))),
                days?.let { CardNotify.Row(R.drawable.ic_nt_timer, context.resources.getQuantityString(R.plurals.storage_alert_days, it, it)) },
            ),
        )
        RichNotify.post(context, NOTIFICATION_ID, b.build(), dev.nerdytech.jellyglance.data.AlertLog.STORAGE, "dashboard")
    }
}
