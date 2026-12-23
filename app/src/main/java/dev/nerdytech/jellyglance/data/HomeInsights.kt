package dev.nerdytech.jellyglance.data

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import dev.nerdytech.jellyglance.R

/*
 * The extra sections of the web dashboard's Home page (apps/web/src/pages/home.jsx): peak hours,
 * disk runway, hall of fame, the week's pulse, milestones, watch tonight and app health.
 * These routes need a signed-in session.
 */

data class PeakHours(val grid: List<List<Int>>, val max: Int, val total: Int, val days: Int, val busiest: Triple<Int, Int, Int>?, val quietest: Triple<Int, Int, Int>?)
data class Runway(
    val freeBytes: Double, val totalBytes: Double, val daysUntilFull: Int?, val range: List<Int>, val beyondYear: Boolean,
    val confidence: String, val bytesPerDay: Double, val status: String, val libraries: List<Pair<String, Double>>,
)
data class Famer(val userId: String, val name: String, val plays: Int, val watchSeconds: Double)
data class Tonight(val itemId: String, val name: String, val type: String, val imageId: String, val users: List<String>, val reasons: List<String>, val progress: Int)
data class Pulse(val topItem: String, val topPlays: Int, val topSeconds: Double, val mostActive: String, val mostActivePlays: Int, val quietUsers: List<String>)
data class Trend(val plays: Int, val users: Int, val seconds: Double)
data class Milestone(val title: String, val value: String, val detail: String, val progress: Float, val unlocked: Boolean)
data class AppHealth(val name: String, val ok: Boolean, val version: String, val message: String)
data class LastPlay(val user: String, val title: String, val series: String, val device: String, val client: String, val endedAt: String?)
data class Dashboard(
    val totalPlays: Int, val viewers: Int, val watchSeconds: Double, val catalogItems: Int, val catalogBytes: Double,
    val activeLibraries: Int, val hallOfFame: List<Famer>, val pulse: Pulse?, val today: Trend?, val lastWeek: Trend?,
    val libraryIssues: Int, val missingPosters: Int, val watchTonight: List<Tonight>, val balanceLabel: String, val concentration: Double,
)

class HomeInsights(private val api: JellyGlanceApi) {
    private fun Map<*, *>.s(k: String) = when (val v = this[k]) { is String -> v; is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString(); else -> "" }
    private fun Map<*, *>.n(k: String) = (this[k] as? Double) ?: 0.0
    private fun Map<*, *>.m(k: String) = this[k] as? Map<*, *> ?: emptyMap<String, Any?>()
    private fun maps(v: Any?) = (v as? List<*>)?.filterIsInstance<Map<*, *>>() ?: emptyList()

    suspend fun dashboard(): Dashboard? {
        val m = api.get("/stats/getHomeDashboard") as? Map<*, *> ?: return null
        val totals = m.m("totals"); val cat = m.m("catalog"); val pulse = m.m("weekPulse"); val trends = m.m("trends"); val issues = m.m("libraryIssues")
        fun trend(t: Map<*, *>) = Trend(t.n("plays").toInt(), t.n("activeUsers").toInt(), t.n("watchSeconds"))
        return Dashboard(
            totals.n("totalPlaybacks").toInt(), totals.n("uniqueViewers").toInt(), totals.n("totalWatchSeconds"),
            (cat.n("movies") + cat.n("shows") + cat.n("artists")).toInt(), cat.n("size"), cat.n("activeLibraries").toInt(),
            maps(m["hallOfFame"]).map { Famer(it.s("userId"), it.s("userName"), it.n("plays").toInt(), it.n("watchSeconds")) },
            pulse.takeIf { it.isNotEmpty() }?.let { p ->
                Pulse(p.m("topItem").s("name"), p.m("topItem").n("plays").toInt(), p.m("topItem").n("watchSeconds"),
                    p.m("mostActiveViewer").s("userName"), p.m("mostActiveViewer").n("plays").toInt(), maps(p["quietUsers"]).map { it.s("userName") })
            },
            trends.m("today").takeIf { it.isNotEmpty() }?.let(::trend), trends.m("lastWeek").takeIf { it.isNotEmpty() }?.let(::trend),
            issues.values.sumOf { (it as? Double)?.toInt() ?: 0 }, issues.n("missingPosters").toInt(),
            maps(m["watchTonight"]).map {
                Tonight(it.s("itemId"), it.s("name"), it.s("type"), it.s("imageId").ifBlank { it.s("itemId") },
                    (it["users"] as? List<*>)?.map { u -> u.toString() } ?: emptyList(), (it["reasons"] as? List<*>)?.map { r -> r.toString() } ?: emptyList(),
                    it.n("progress").toInt())
            },
            m.m("libraryBalance").s("label"), m.m("libraryBalance").n("concentration"),
        )
    }

    suspend fun peakHours(): PeakHours? {
        val m = api.get("/stats/home/peakHours") as? Map<*, *> ?: return null
        val grid = (m["grid"] as? List<*>)?.map { row -> (row as? List<*>)?.map { (it as? Double)?.toInt() ?: 0 } ?: List(24) { 0 } } ?: return null
        fun cell(k: String) = m.m(k).takeIf { it.isNotEmpty() }?.let { Triple(it.n("day").toInt(), it.n("hour").toInt(), it.n("plays").toInt()) }
        return PeakHours(grid, m.n("max").toInt().coerceAtLeast(1), m.n("total").toInt(), m.n("days").toInt(), cell("busiest"), cell("quietest"))
    }

    suspend fun runway(): Runway? {
        val m = api.get("/stats/home/diskRunway") as? Map<*, *> ?: return null
        val f = m.m("forecast"); val fc = f.m("forecast")
        return Runway(
            f.n("freeBytes"), f.n("totalBytes"), (fc["daysUntilFull"] as? Double)?.toInt(),
            (fc["rangeDays"] as? List<*>)?.mapNotNull { (it as? Double)?.toInt() } ?: emptyList(), fc["beyondYear"] == true,
            fc.s("confidence"), fc.n("bytesPerDay"), fc.s("status"),
            maps(m["libraries"]).map { it.s("name") to it.n("bytes") },
        )
    }

    suspend fun lastPlayback(): LastPlay? {
        val m = api.get("/stats/home/lastPlayback") as? Map<*, *> ?: return null
        if (m.s("title").isBlank()) return null
        return LastPlay(m.s("userName"), m.s("title"), m.s("seriesName"), m.s("deviceName"), m.s("client"), m.s("endedAt").ifBlank { null })
    }

    suspend fun appHealth(): List<AppHealth> = maps((api.get("/api/home/appHealth") as? Map<*, *>)?.get("apps")).map {
        AppHealth(it.s("name"), it["ok"] == true, it.s("version"), it.s("message"))
    }

    suspend fun syncJellyfin() {
        if (ServerCaps.has("actionPosts")) api.post("/sync/beginSync", org.json.JSONObject()) else api.get("/sync/beginSync", lenient = true)
    }

    companion object {
        private fun next(value: Double, steps: List<Int>) = steps.firstOrNull { value < it } ?: steps.last()

        /** Same milestones and thresholds as the web dashboard's buildHomeMilestones(), in [ctx]'s language. */
        fun milestones(ctx: Context, d: Dashboard, requestWins: Int, healthOk: Boolean): List<Milestone> {
            val hours = d.watchSeconds / 3600
            val pt = next(d.totalPlays.toDouble(), listOf(10, 50, 100, 250, 500, 1000, 2500, 5000, 10000, 25000, 50000))
            val ht = next(hours, listOf(10, 25, 50, 100, 250, 500, 1000, 2500, 5000, 10000))
            val ct = next(d.catalogItems.toDouble(), listOf(50, 100, 250, 500, 1000, 2500, 5000, 10000, 25000))
            val top = d.pulse?.topPlays ?: 0
            fun p(v: Double, t: Int) = (v / t).toFloat().coerceIn(0f, 1f)
            fun s(@StringRes id: Int, vararg args: Any) = ctx.getString(id, *args)
            fun q(@PluralsRes id: Int, n: Int, vararg args: Any) = ctx.resources.getQuantityString(id, n, *args)
            fun f(v: Number) = Fields.fmtNum(v.toDouble())
            val playsLeft = (pt - d.totalPlays).coerceAtLeast(0)
            val hoursLeft = (ht - hours).coerceAtLeast(0.0).let(Math::ceil)
            val itemsLeft = (ct - d.catalogItems).coerceAtLeast(0)
            val fullHouse = s(R.string.insight_full_house)
            return listOf(
                Milestone(if (d.totalPlays >= 10000) s(R.string.insight_play_club) else s(R.string.insight_playback_climber), f(d.totalPlays),
                    q(R.plurals.insight_plays_to, playsLeft, f(playsLeft), f(pt)), p(d.totalPlays.toDouble(), pt), d.totalPlays >= 10),
                Milestone(if (hours >= 1000) s(R.string.insight_thousand_hour) else s(R.string.insight_time_collector), s(R.string.insight_hours_value, f(Math.floor(hours))),
                    q(R.plurals.insight_hours_to, hoursLeft.toInt(), f(hoursLeft), f(ht)), p(hours, ht), hours >= 10),
                Milestone(if (d.viewers >= 5) fullHouse else s(R.string.insight_household_spark), f(d.viewers),
                    if (d.viewers >= 5) s(R.string.insight_full_house_done) else q(R.plurals.insight_viewers_to, 5 - d.viewers, 5 - d.viewers, fullHouse), p(d.viewers.toDouble(), 5), d.viewers >= 5),
                Milestone(if (top >= 10) s(R.string.insight_binge_beacon) else s(R.string.insight_weekly_favourite), f(top),
                    s(R.string.insight_leads_week, d.pulse?.topItem?.ifBlank { null } ?: s(R.string.insight_nothing)), p(top.toDouble(), 10), top >= 10),
                Milestone(if (d.catalogItems >= 1000) s(R.string.insight_vault_builder) else s(R.string.insight_catalog_builder), f(d.catalogItems),
                    q(R.plurals.insight_items_to, itemsLeft, f(itemsLeft), f(ct)), p(d.catalogItems.toDouble(), ct), d.catalogItems >= 50),
                Milestone(if (healthOk && d.libraryIssues == 0) s(R.string.insight_clean_bill) else s(R.string.insight_care_package), if (healthOk) s(R.string.insight_healthy) else s(R.string.insight_watch),
                    if (d.libraryIssues == 0) s(R.string.insight_no_library_issues) else q(R.plurals.insight_library_issues, d.libraryIssues, f(d.libraryIssues)),
                    if (healthOk && d.libraryIssues == 0) 1f else if (healthOk) 0.65f else 0.28f, healthOk && d.libraryIssues == 0),
                Milestone(if (requestWins >= 25) s(R.string.insight_request_hero) else s(R.string.insight_request_ripple), f(requestWins),
                    q(R.plurals.insight_requests_won, requestWins, requestWins), p(requestWins.toDouble(), 25), requestWins >= 25),
            )
        }
    }
}
