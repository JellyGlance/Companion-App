package dev.nerdytech.jellyglance.data

import androidx.annotation.StringRes
import dev.nerdytech.jellyglance.R

/** Home sections the user can reorder and hide (Settings > Home layout). Stored as ids; "-id" = hidden. */
object HomeLayout {
    /** [title] and [about] are English; show [titleRes] and [aboutRes]. */
    data class Section(val id: String, val title: String, val about: String, @StringRes val titleRes: Int, @StringRes val aboutRes: Int)

    val ALL = listOf(
        Section("nowplaying", "Now playing", "Live streams, or the last one", R.string.section_nowplaying_title, R.string.section_nowplaying_about),
        Section("today", "Today", "Plays, viewers and watch time", R.string.section_today_title, R.string.section_today_about),
        Section("actions", "Quick actions", "Sync, test integrations, backup (admins)", R.string.section_actions_title, R.string.section_actions_about_custom),
        Section("peak", "Peak hours", "When people watch", R.string.section_peak_title, R.string.section_peak_about),
        Section("runway", "Disk runway", "How long until storage fills", R.string.section_runway_title, R.string.section_runway_about),
        Section("insights", "Watch tonight & highlights", "Suggestions, this week, hall of fame, milestones", R.string.section_insights_title, R.string.section_insights_about),
        Section("apphealth", "App health", "Connected services (admins)", R.string.section_apphealth_title, R.string.section_apphealth_about),
        Section("library", "Library", "Counts and recently added", R.string.section_library_title, R.string.section_library_about),
        Section("downloads", "Downloads", "What's downloading", R.string.section_downloads_title, R.string.section_downloads_about),
        Section("requests", "Requests", "Pending and recent requests", R.string.section_requests_title, R.string.section_requests_about),
        Section("upcoming", "Upcoming", "Next releases from Sonarr / Radarr", R.string.section_upcoming_title, R.string.section_upcoming_about),
        Section("widgets", "Pinned widgets", "Your pinned JellyGlance widgets", R.string.section_widgets_title, R.string.section_widgets_about),
    )

    /** Saved order with any new sections appended, as (id, shown). */
    fun entries(saved: List<String>): List<Pair<String, Boolean>> {
        val known = ALL.map { it.id }.toSet()
        val listed = saved.map { it.removePrefix("-") to !it.startsWith("-") }.filter { it.first in known }.distinctBy { it.first }
        return listed + ALL.map { it.id }.filter { id -> listed.none { it.first == id } }.map { it to true }
    }

    fun visible(saved: List<String>): List<String> = entries(saved).filter { it.second }.map { it.first }

    fun encode(entries: List<Pair<String, Boolean>>): List<String> = entries.map { (id, on) -> if (on) id else "-$id" }

    fun title(id: String) = ALL.firstOrNull { it.id == id }
}
