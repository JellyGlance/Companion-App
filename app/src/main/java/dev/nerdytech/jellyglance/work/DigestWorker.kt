package dev.nerdytech.jellyglance.work

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.R
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * The daily digest: once an evening (at the hour picked in Settings), how many plays there were
 * today, who watched, the most watched title, what was added, and the week's top title and viewer.
 * Quiet days send nothing. Runs once, then books the next evening.
 */
class DigestWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val s = (applicationContext as JellyGlanceApp).settings.value
        // Android can hold work back (Doze, no network). Much later, or after midnight, "today" would be the
        // wrong day, so that day's digest is skipped and the next one booked.
        val hour = java.time.LocalTime.now().hour
        val onTime = hour >= s.digestHour && hour < s.digestHour + 3
        if (s.digest && s.configured && onTime) runCatching { post(applicationContext, force = false) }
        if (s.weeklyRecap && s.configured && onTime && LocalDate.now().dayOfWeek == java.time.DayOfWeek.SUNDAY) {
            runCatching { postWeek(applicationContext, force = false) }
        }
        schedule(applicationContext, replace = true)
        return Result.success()
    }

    companion object {
        private const val NAME = "jellyglance-digest"
        private const val NOTIFICATION_ID = 1009
        private const val WEEK_ID = 1011

        /** Books the next run at the digest hour (today if it's still ahead, otherwise tomorrow). */
        fun schedule(context: Context, replace: Boolean = false) {
            val s = (context.applicationContext as JellyGlanceApp).settings.value
            val wm = WorkManager.getInstance(context)
            if (!s.digest && !s.weeklyRecap) { wm.cancelUniqueWork(NAME); return }
            val now = ZonedDateTime.now()
            var next = now.withHour(s.digestHour.coerceIn(0, 23)).withMinute(0).withSecond(0).withNano(0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val req = OneTimeWorkRequestBuilder<DigestWorker>()
                .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniqueWork(NAME, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, req)
        }

        private fun instant(at: String?): Instant? = at?.let { text ->
            runCatching { Instant.parse(text) }.recoverCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()
        }

        private fun hours(context: Context, seconds: Double): String {
            val m = (seconds / 60).toLong()
            return if (m >= 60) context.getString(R.string.notif_digest_hours_minutes, m / 60, m % 60) else context.getString(R.string.notif_digest_minutes, m)
        }

        private fun names(list: List<String>, max: Int = 3) =
            list.take(max).joinToString(", ") + if (list.size > max) " +${list.size - max}" else ""

        /** Everyone's plays since [start], newest first, a page at a time until older ones appear. */
        private suspend fun playsSince(app: JellyGlanceApp, start: Instant, pages: Int): List<dev.nerdytech.jellyglance.data.HistoryRow> {
            val plays = mutableListOf<dev.nerdytech.jellyglance.data.HistoryRow>()
            for (page in 1..pages) {
                val rows = runCatching { app.library.allHistory(page).items }.getOrDefault(emptyList())
                val recent = rows.filter { instant(it.at)?.isAfter(start) == true }
                plays += recent
                if (rows.isEmpty() || recent.size < rows.size) break
            }
            return plays
        }

        /**
         * The weekly recap: the last seven days' plays, watch time per person, the top titles, what
         * was added and the busiest day. [force] posts even on a quiet week (for testing).
         */
        suspend fun postWeek(context: Context, force: Boolean) {
            val app = context.applicationContext as JellyGlanceApp
            if (!RichNotify.canNotify(context)) return
            val zone = ZoneId.systemDefault()
            val start = LocalDate.now(zone).minusDays(6).atStartOfDay(zone).toInstant()
            val plays = playsSince(app, start, pages = 40)
            fun Map<*, *>.items() = (this["items"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
            val added = runCatching { app.api.get("/api/widgets/recent") as? Map<*, *> }.getOrNull()?.items()
                ?.filter { instant(it["added"]?.toString())?.isAfter(start) == true }?.map { it["title"].toString() }.orEmpty()
            if (plays.isEmpty() && added.isEmpty() && !force) return

            val perUser = plays.filter { it.user.isNotBlank() }.groupBy { it.user }.mapValues { (_, v) -> v.sumOf { it.seconds } }
                .entries.sortedByDescending { it.value }
            val topTitles = plays.groupingBy { it.series.ifBlank { it.title } }.eachCount().entries.sortedByDescending { it.value }.take(3)
            val busiest = plays.mapNotNull { instant(it.at)?.atZone(zone)?.dayOfWeek }.groupingBy { it }.eachCount().maxByOrNull { it.value }
            val rows = listOfNotNull(
                perUser.takeIf { it.isNotEmpty() }?.let { u -> CardNotify.Row(R.drawable.ic_np_person, u.take(3).joinToString(" · ") { "${it.key} ${hours(context, it.value)}" }) },
                plays.sumOf { it.seconds }.takeIf { it > 0 }?.let { CardNotify.Row(R.drawable.ic_nt_timer, context.getString(R.string.notif_week_total, hours(context, it))) },
                topTitles.takeIf { it.isNotEmpty() }?.let { t -> CardNotify.Row(R.drawable.ic_nt_sparkle, context.getString(R.string.notif_week_top, t.joinToString(", ") { "${it.key} (${it.value})" })) },
                added.takeIf { it.isNotEmpty() }?.let { CardNotify.Row(R.drawable.ic_w_movie, context.getString(R.string.notif_week_added, names(it))) },
                busiest?.let { CardNotify.Row(R.drawable.ic_np_play, context.getString(R.string.notif_week_busiest, it.key.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()))) },
            )
            val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_DIGEST)
                .setSmallIcon(R.drawable.ic_stat_jelly)
                .setContentIntent(StreamNotifier.openTab(context, WEEK_ID, "activity"))
                .setAutoCancel(true)
            CardNotify.apply(
                context, b, CardNotify.PURPLE, R.drawable.ic_nt_sparkle,
                title = context.getString(
                    R.string.notif_week_title,
                    listOfNotNull(
                        context.plural(R.plurals.notif_week_plays, plays.size),
                        added.size.takeIf { it > 0 }?.let { context.plural(R.plurals.notif_week_new, it) },
                    ).joinToString(" · "),
                ),
                text = rows.firstOrNull()?.text ?: context.getString(R.string.notif_week_quiet),
                headline = context.plural(R.plurals.notif_week_headline, plays.size),
                caption = context.getString(R.string.notif_week_caption),
                rows = rows,
            )
            RichNotify.post(context, WEEK_ID, b.build(), dev.nerdytech.jellyglance.data.AlertLog.WEEKLY, "activity")
        }

        /** Builds and posts today's digest. [force] posts even on a quiet day (for testing). */
        suspend fun post(context: Context, force: Boolean) {
            val app = context.applicationContext as JellyGlanceApp
            if (!RichNotify.canNotify(context)) return
            val zone = ZoneId.systemDefault()
            val start = LocalDate.now(zone).atStartOfDay(zone).toInstant()

            val plays = playsSince(app, start, pages = 8)
            val viewers = plays.map { it.user }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
            val top = plays.groupingBy { it.series.ifBlank { it.title } }.eachCount().maxByOrNull { it.value }
            val watched = plays.sumOf { it.seconds }

            fun Map<*, *>.items() = (this["items"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
            val added = runCatching { app.api.get("/api/widgets/recent") as? Map<*, *> }.getOrNull()?.items()
                ?.filter { instant(it["added"]?.toString())?.isAfter(start) == true }?.map { it["title"].toString() }.orEmpty()
            val week = runCatching { app.api.get("/api/widgets/statistics") as? Map<*, *> }.getOrNull()

            if (plays.isEmpty() && added.isEmpty() && !force) return

            val rows = listOfNotNull(
                viewers.takeIf { it.isNotEmpty() }?.let { CardNotify.Row(R.drawable.ic_np_person, context.getString(R.string.notif_digest_watched_by, names(it))) },
                watched.takeIf { it > 0 }?.let { CardNotify.Row(R.drawable.ic_nt_timer, context.getString(R.string.notif_digest_watched, hours(context, it))) },
                top?.let {
                    CardNotify.Row(
                        R.drawable.ic_nt_sparkle,
                        if (it.value > 1) context.resources.getQuantityString(R.plurals.notif_digest_most_watched_plays, it.value, it.key, it.value)
                        else context.getString(R.string.notif_digest_most_watched, it.key),
                    )
                },
                added.takeIf { it.isNotEmpty() }?.let { CardNotify.Row(R.drawable.ic_w_movie, context.getString(R.string.notif_digest_new, names(it))) },
                week?.get("topTitle")?.toString()?.takeIf { it.isNotBlank() && it != "null" }?.let { t ->
                    val viewer = week["topUser"]?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                    CardNotify.Row(
                        R.drawable.ic_np_play,
                        if (viewer != null) context.getString(R.string.notif_digest_this_week_viewer, t, viewer) else context.getString(R.string.notif_digest_this_week, t),
                    )
                },
            )
            val summary = listOfNotNull(
                context.plural(R.plurals.notif_digest_plays, plays.size),
                added.size.takeIf { it > 0 }?.let { context.plural(R.plurals.notif_digest_new_titles, it) },
            ).joinToString(" · ")
            val date = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM").format(LocalDate.now(zone))
            val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_DIGEST)
                .setSmallIcon(R.drawable.ic_stat_jelly)
                .setContentIntent(StreamNotifier.openTab(context, NOTIFICATION_ID, "activity"))
                .setAutoCancel(true)
            CardNotify.apply(
                context, b, CardNotify.PURPLE, R.drawable.ic_np_play,
                title = context.getString(R.string.notif_digest_title, summary),
                text = rows.firstOrNull()?.text ?: context.getString(R.string.notif_digest_quiet),
                headline = context.plural(R.plurals.notif_digest_headline, plays.size),
                caption = context.getString(R.string.notif_digest_caption, date),
                rows = rows,
            )
            RichNotify.post(context, NOTIFICATION_ID, b.build(), dev.nerdytech.jellyglance.data.AlertLog.DIGEST, "activity")
        }
    }
}
