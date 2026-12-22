package dev.nerdytech.jellyglance.data

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.nerdytech.jellyglance.R

/** [label] is the English name; show [labelRes]. */
enum class Category(val label: String, val color: Long, @StringRes val labelRes: Int) {
    PLAYBACK("Playback", 0xFF7C5CE8, R.string.card_category_playback),
    LIBRARY("Library", 0xFF1597C6, R.string.card_category_library),
    DOWNLOADS("Downloads", 0xFF3B7EE0, R.string.card_category_downloads),
    REQUESTS("Requests", 0xFFC2549F, R.string.card_category_requests),
    CALENDAR("Calendar", 0xFFD9822F, R.string.card_category_calendar),
    HEALTH("Health", 0xFF23A85E, R.string.card_category_health),
    OPS("Ops", 0xFF5B7C9C, R.string.card_category_ops),
}

/**
 * One JellyGlance widget route. JellyGlance documents routes but not response bodies, so
 * [main] only ranks which discovered field is shown first (regexes, case-insensitive).
 */
data class WidgetDef(
    val id: String,
    val name: String,
    val route: String,
    val icon: String,
    val category: Category,
    val tip: String,
    val main: List<String> = emptyList(),
    val noun: String = "items",
    val warnPositive: Boolean = false,
) {
    /** Translated name, or 0 for brand names and custom routes (show [name] as is). */
    @get:StringRes val nameRes: Int get() = Catalogue.nameRes(id)
    @get:StringRes val tipRes: Int get() = Catalogue.tipRes(id)

    fun displayName(ctx: Context): String = if (nameRes != 0) ctx.getString(nameRes) else name
    fun displayTip(ctx: Context): String = if (tipRes != 0) ctx.getString(tipRes) else tip
}

@Composable fun WidgetDef.displayName(): String = if (nameRes != 0) stringResource(nameRes) else name
@Composable fun WidgetDef.displayTip(): String = if (tipRes != 0) stringResource(tipRes) else tip

object Catalogue {
    val all: List<WidgetDef> = listOf(
        WidgetDef("nowplaying", "Now Playing", "/api/widgets/nowplaying", "play", Category.PLAYBACK, "Live Jellyfin sessions playing right now.", listOf("^playing\$"), "streams"),
        WidgetDef("sessions", "Playback", "/api/widgets/sessions", "chart", Category.PLAYBACK, "Recent, today and 24 hour playback counts.", listOf("^today\$")),
        WidgetDef("viewers", "Viewers", "/api/widgets/viewers", "users", Category.PLAYBACK, "Distinct viewers today and synced user count.", listOf("^viewersToday\$")),
        WidgetDef("watch", "Watch Time", "/api/widgets/watch", "clock", Category.PLAYBACK, "Watch-time totals for today, this week and all time.", listOf("^secondsToday\$")),
        WidgetDef("activity", "Activity", "/api/widgets/activity", "list", Category.PLAYBACK, "Latest playback rows.", listOf("^count\$"), "plays"),
        WidgetDef("statistics", "Top Stats", "/api/widgets/statistics", "chart", Category.PLAYBACK, "Top titles and users this week.", listOf("^topTitle\$")),
        WidgetDef("users", "Users", "/api/widgets/users", "users", Category.PLAYBACK, "User roster with last activity.", listOf("^users\$"), "users"),
        WidgetDef("devices", "Devices", "/api/widgets/devices", "monitor", Category.PLAYBACK, "Known Jellyfin client devices.", listOf("^devices\$"), "devices"),

        WidgetDef("catalog", "Catalog", "/api/widgets/catalog", "film", Category.LIBRARY, "Movies, shows, episodes and items added this week.", listOf("^movies\$")),
        WidgetDef("recent", "Recently Added", "/api/widgets/recent", "film", Category.LIBRARY, "Recently added library titles.", listOf("^count\$"), "titles"),
        WidgetDef("libraries", "Libraries", "/api/widgets/libraries", "storage", Category.LIBRARY, "Per-library sizes and catalog totals.", listOf("^totalLabel\$"), "libraries"),
        WidgetDef("storage", "Storage", "/api/widgets/storage", "storage", Category.LIBRARY, "Library storage total and upcoming Arr estimate.", listOf("^totalLabel\$")),

        WidgetDef("downloads", "Downloads", "/api/widgets/downloads", "download", Category.DOWNLOADS, "Download queue counts and the items in it.", listOf("^active\$")),
        WidgetDef("stalled", "Stalled", "/api/widgets/stalled", "download", Category.DOWNLOADS, "Stalled or failed download items.", listOf("^stalled\$"), "stalled", warnPositive = true),
        WidgetDef("stitched", "Queue", "/api/widgets/stitched", "download", Category.DOWNLOADS, "Cached download queue matched to requests.", listOf("^total\$")),

        WidgetDef("requests", "Requests", "/api/widgets/requests", "plus", Category.REQUESTS, "Seerr request counts by status.", listOf("^pending\$")),
        WidgetDef("issues", "Issues", "/api/widgets/issues", "err", Category.REQUESTS, "Seerr issue counts by status.", listOf("^open\$"), warnPositive = true),

        WidgetDef("calendar", "Calendar", "/api/widgets/calendar", "calendar", Category.CALENDAR, "Arr releases today and upcoming.", listOf("^upcoming\$"), "releases"),
        WidgetDef("today", "Releases Today", "/api/widgets/today", "calendar", Category.CALENDAR, "Arr releases due today.", listOf("^today\$"), "releases"),

        WidgetDef("health", "Health", "/api/widgets/health", "health", Category.HEALTH, "Digest, live Jellyfin ping and backup hint.", listOf("^jellyfinOk\$")),
        WidgetDef("jellyfinstatus", "Jellyfin", "/api/jellyfin/status", "health", Category.HEALTH, "Live Jellyfin reachability and version.", listOf("^ok\$")),

        WidgetDef("transcodes", "Tdarr", "/api/widgets/transcodes", "gear", Category.OPS, "Tdarr active, queued and error counts.", listOf("^active\$")),
        WidgetDef("maintainerr", "Maintainerr", "/api/widgets/maintainerr", "trash", Category.OPS, "Maintainerr cleanup counts and reclaimable size.", listOf("^reclaimable\$")),
        WidgetDef("digest", "Ops Digest", "/api/widgets/digest", "list", Category.OPS, "Ops digest items that need attention.", listOf("^digest\$"), warnPositive = true),
        WidgetDef("repair", "Repair", "/api/widgets/repair", "gear", Category.OPS, "Missing posters, runtime and unmatched imports.", listOf("^issues\$"), warnPositive = true),
        WidgetDef("invites", "Invites", "/api/widgets/invites", "plus", Category.OPS, "Cached Wizarr invite links.", listOf("^active\$"), "invites"),
        WidgetDef("autobrr", "autobrr", "/api/widgets/autobrr", "list", Category.OPS, "Cached autobrr release hits.", listOf("^autobrr\$"), "hits"),
        WidgetDef("automation", "Integrations", "/api/widgets/automation", "gear", Category.OPS, "Latest integration health results.", listOf("^failing\$"), warnPositive = true),
        WidgetDef("webhooks", "Webhooks", "/api/widgets/webhooks", "list", Category.OPS, "Recent webhook deliveries.", listOf("^failed\$"), "deliveries", warnPositive = true),
        WidgetDef("jobs", "Glance Jobs", "/api/widgets/jobs", "clock", Category.OPS, "Latest JellyGlance task runs.", listOf("^failed\$"), "jobs", warnPositive = true),
        WidgetDef("jellyfinjobs", "Jellyfin Tasks", "/api/widgets/jellyfin-jobs", "clock", Category.OPS, "Live Jellyfin scheduled tasks.", listOf("^running\$"), "tasks"),
        WidgetDef("newsletter", "Newsletter", "/api/widgets/newsletter", "list", Category.OPS, "Last newsletter send and next digest.", listOf("^nextAt\$")),
        WidgetDef("backup", "Backup", "/api/widgets/backup", "storage", Category.OPS, "Last backup hint and destination kind.", listOf("^backupAt\$")),

        WidgetDef("cleanuparr", "Cleanuparr", "/api/widgets/cleanuparr", "trash", Category.DOWNLOADS, "Cleanuparr strikes, removals and items needing attention.", listOf("^needsAttention\$"), warnPositive = true),

        WidgetDef("homepage", "Snapshot", "/api/widgets/homepage", "eye", Category.PLAYBACK, "The all-in-one dashboard snapshot.", listOf("^sessionsToday\$")),
    )

    private val byId = all.associateBy { it.id }

    @StringRes fun nameRes(id: String): Int = when (id) {
        "nowplaying" -> R.string.card_nowplaying_name
        "sessions" -> R.string.card_sessions_name
        "viewers" -> R.string.card_viewers_name
        "watch" -> R.string.card_watch_name
        "activity" -> R.string.card_activity_name
        "statistics" -> R.string.card_statistics_name
        "users" -> R.string.card_users_name
        "devices" -> R.string.card_devices_name
        "catalog" -> R.string.card_catalog_name
        "recent" -> R.string.card_recent_name
        "libraries" -> R.string.card_libraries_name
        "storage" -> R.string.card_storage_name
        "downloads" -> R.string.card_downloads_name
        "stalled" -> R.string.card_stalled_name
        "stitched" -> R.string.card_stitched_name
        "requests" -> R.string.card_requests_name
        "issues" -> R.string.card_issues_name
        "calendar" -> R.string.card_calendar_name
        "today" -> R.string.card_today_name
        "health" -> R.string.card_health_name
        "digest" -> R.string.card_digest_name
        "repair" -> R.string.card_repair_name
        "invites" -> R.string.card_invites_name
        "automation" -> R.string.card_automation_name
        "webhooks" -> R.string.card_webhooks_name
        "jobs" -> R.string.card_jobs_name
        "jellyfinjobs" -> R.string.card_jellyfinjobs_name
        "newsletter" -> R.string.card_newsletter_name
        "backup" -> R.string.card_backup_name
        "homepage" -> R.string.card_homepage_name
        else -> 0
    }

    @StringRes fun tipRes(id: String): Int = when (id) {
        "nowplaying" -> R.string.card_nowplaying_tip
        "sessions" -> R.string.card_sessions_tip
        "viewers" -> R.string.card_viewers_tip
        "watch" -> R.string.card_watch_tip
        "activity" -> R.string.card_activity_tip
        "statistics" -> R.string.card_statistics_tip
        "users" -> R.string.card_users_tip
        "devices" -> R.string.card_devices_tip
        "catalog" -> R.string.card_catalog_tip
        "recent" -> R.string.card_recent_tip
        "libraries" -> R.string.card_libraries_tip
        "storage" -> R.string.card_storage_tip
        "downloads" -> R.string.card_downloads_tip
        "stalled" -> R.string.card_stalled_tip
        "stitched" -> R.string.card_stitched_tip
        "requests" -> R.string.card_requests_tip
        "issues" -> R.string.card_issues_tip
        "calendar" -> R.string.card_calendar_tip
        "today" -> R.string.card_today_tip
        "health" -> R.string.card_health_tip
        "jellyfinstatus" -> R.string.card_jellyfinstatus_tip
        "transcodes" -> R.string.card_transcodes_tip
        "maintainerr" -> R.string.card_maintainerr_tip
        "digest" -> R.string.card_digest_tip
        "repair" -> R.string.card_repair_tip
        "invites" -> R.string.card_invites_tip
        "autobrr" -> R.string.card_autobrr_tip
        "automation" -> R.string.card_automation_tip
        "webhooks" -> R.string.card_webhooks_tip
        "jobs" -> R.string.card_jobs_tip
        "jellyfinjobs" -> R.string.card_jellyfinjobs_tip
        "newsletter" -> R.string.card_newsletter_tip
        "backup" -> R.string.card_backup_tip
        "cleanuparr" -> R.string.card_cleanuparr_tip
        "homepage" -> R.string.card_homepage_tip
        "custom" -> R.string.card_custom_tip
        else -> 0
    }
    fun get(id: String): WidgetDef? = byId[id]

    /** A widget definition for an arbitrary route the user typed in. */
    fun custom(route: String): WidgetDef =
        all.firstOrNull { it.route == route }
            ?: WidgetDef("custom", route.substringAfterLast('/').ifBlank { "Custom" }.replaceFirstChar { it.uppercase() }, route, "eye", Category.OPS, "Custom route")

    /** Extra cards under the fixed dashboard sections. */
    val DEFAULT_DASHBOARD = listOf("viewers", "transcodes")

    const val NOW_PLAYING = "/api/widgets/nowplaying"
    const val STOP_STREAM = "/api/widgets/sessions/stop"
    const val PAUSE_DOWNLOAD = "/api/widgets/downloads/pause"
    const val REQUEST_ACTION = "/api/widgets/requests/actions"
    /** Raw Jellyfin sessions with progress and item ids. Only full-scope keys may read it. */
    const val LIVE_SESSIONS = "/proxy/getSessions"
    /** Seerr requests with titles and posters (full-scope keys only). */
    const val FULL_REQUESTS = "/api/requests"
    /** The whole synced Arr calendar, past 35 days onward (full-scope keys only). */
    const val FULL_CALENDAR = "/api/integrations/calendar"
    /** Recent outbound webhook deliveries with status and error (full-scope keys only). */
    const val WEBHOOK_HISTORY = "/webhooks/delivery-history"
}
