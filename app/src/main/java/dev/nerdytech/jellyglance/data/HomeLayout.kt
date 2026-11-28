package dev.nerdytech.jellyglance.data

/** Home sections the user can reorder and hide (Settings > Home layout). Stored as ids; "-id" = hidden. */
object HomeLayout {
    data class Section(val id: String, val title: String, val about: String)

    val ALL = listOf(
        Section("nowplaying", "Now playing", "Live streams, or the last one"),
        Section("today", "Today", "Plays, viewers and watch time"),
        Section("actions", "Quick actions", "Sync, test integrations, backup (admins)"),
        Section("peak", "Peak hours", "When people watch"),
        Section("runway", "Disk runway", "How long until storage fills"),
        Section("insights", "Watch tonight & highlights", "Suggestions, this week, hall of fame, milestones"),
        Section("apphealth", "App health", "Connected services (admins)"),
        Section("library", "Library", "Counts and recently added"),
        Section("downloads", "Downloads", "What's downloading"),
        Section("requests", "Requests", "Pending and recent requests"),
        Section("upcoming", "Upcoming", "Next releases from Sonarr / Radarr"),
        Section("widgets", "Pinned widgets", "Your pinned JellyGlance widgets"),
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
