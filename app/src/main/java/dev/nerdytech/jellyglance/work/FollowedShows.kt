package dev.nerdytech.jellyglance.work

import android.content.Context
import androidx.core.app.NotificationCompat
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Models

/**
 * New episodes of followed shows: once Sonarr has an episode on disk, say so once. The first run
 * only remembers what's already there, so following a show doesn't flood the shade with its back catalogue.
 */
object FollowedShows {
    private const val PREFS = "followed-shows"
    private const val GROUP = "dev.nerdytech.jellyglance.EPISODES"
    private const val SUMMARY_ID = 1010

    private fun key(r: Models.Release) = r.title.lowercase() + "|" + r.subtitle
    private fun idFor(k: String) = 50_000 + (k.hashCode() and 0x7FFF)

    suspend fun check(context: Context, releases: List<Models.Release>) {
        val app = context.applicationContext as JellyGlanceApp
        val s = app.settings.value
        val followed = s.followedShows.map { it.lowercase() }.toSet()
        if (followed.isEmpty() || releases.isEmpty()) return
        val have = releases.filter { it.hasFile && it.subtitle.isNotBlank() && it.title.lowercase() in followed }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("seen", emptySet()).orEmpty()
        val primed = prefs.getStringSet("primed", emptySet()).orEmpty()
        // A show followed since the last check: what it already has counts as seen.
        val newlyFollowed = followed - primed
        val fresh = have.filter { key(it) !in seen && it.title.lowercase() !in newlyFollowed }
        val sent = if (RichNotify.canNotify(context)) fresh.take(5).filter { notify(context, s.baseUrl, it) }.map(::key) else emptyList()
        prefs.edit()
            .putStringSet("seen", seen + have.filter { it.title.lowercase() in newlyFollowed }.map(::key) + sent)
            .putStringSet("primed", followed)
            .apply()
        RichNotify.summarize(context, JellyGlanceApp.CHANNEL_EPISODES, GROUP, SUMMARY_ID, "dashboard") { context.plural(R.plurals.notif_episode_summary, it) }
    }

    private suspend fun notify(context: Context, baseUrl: String, r: Models.Release): Boolean {
        val k = key(r)
        val poster = RichNotify.image(context, RichNotify.absolute(baseUrl, r.posterUrl), 160, 240)
        val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_EPISODES)
            .setSmallIcon(R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
            .setContentTitle(r.title)
            .setContentText(context.getString(R.string.notif_episode_new, r.subtitle))
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(context.getString(R.string.notif_episode_new, r.subtitle), r.overview.take(300)).filter { it.isNotBlank() }.joinToString("\n\n")))
            .setLargeIcon(poster)
            .setGroup(GROUP).setAutoCancel(true)
            .setContentIntent(StreamNotifier.openTab(context, idFor(k), "dashboard"))
        RichNotify.hush(context, b)
        return RichNotify.post(context, idFor(k), b.build(), dev.nerdytech.jellyglance.data.AlertLog.EPISODE, "dashboard")
    }
}
