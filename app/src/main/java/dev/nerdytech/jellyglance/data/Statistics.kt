package dev.nerdytech.jellyglance.data

import kotlinx.coroutines.async
import org.json.JSONObject

/** The web dashboard's Statistics page (the /stats routes): rankings and time series for a window of days. */
data class Ranked(val id: String, val name: String, val value: Int, val seconds: Double = 0.0)
data class Series(val label: String, val count: Int, val minutes: Int)
data class Stats(
    val days: Int, val methods: Map<String, Int>, val libraries: List<Ranked>, val users: List<Ranked>, val clients: List<Ranked>,
    val viewedMovies: List<Ranked>, val viewedSeries: List<Ranked>, val popularMovies: List<Ranked>, val popularSeries: List<Ranked>,
    val daily: List<Series>, val weekdays: List<Series>, val hours: List<Series>, val byType: Map<String, Int>,
) {
    val totalPlays: Int get() = methods.values.sum()
}

/** One day's plays and watch time (minutes), for the activity calendar. */
data class Day(val date: java.time.LocalDate, val plays: Int, val minutes: Int)

/** This week against the week before. */
data class WeekCompare(
    val plays: Pair<Int, Int>, val minutes: Pair<Int, Int>, val transcodes: Pair<Int, Int>,
    /** Top viewers this week: name, plays this week, plays last week (null when they weren't in last week's top). */
    val users: List<Triple<String, Int, Int?>>, val topMovies: List<Ranked>, val topSeries: List<Ranked>,
)

/** A series with gaps in its seasons (the web's Incomplete seasons report). */
data class GapSeries(
    val title: String, val year: Int, val missing: Int, val tvdbId: String?, val sonarrMatched: Boolean,
    val seasons: List<GapSeason>,
)
data class GapSeason(val season: Int, val name: String, val have: Int, val expected: Int?, val missing: Int, val numbers: List<Int>)
data class GapReport(val sonarr: Boolean, val sonarrName: String, val series: Int, val missing: Int, val items: List<GapSeries>)

class Statistics(private val api: JellyGlanceApi) {
    private fun Map<*, *>.s(k: String) = when (val v = this[k]) { is String -> v; is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString(); else -> "" }
    private fun Map<*, *>.n(k: String) = (this[k] as? Double) ?: (this[k] as? String)?.toDoubleOrNull() ?: 0.0
    private fun maps(v: Any?) = (v as? List<*>)?.filterIsInstance<Map<*, *>>() ?: emptyList()

    private suspend fun post(route: String, body: JSONObject) = maps(api.post(route, body))

    /** Each row is {Key, <library>: {count, duration}}; add the libraries up. */
    private suspend fun series(route: String): List<Series> {
        val m = api.get(route) as? Map<*, *> ?: return emptyList()
        return maps(m["stats"]).map { row ->
            var c = 0; var d = 0
            row.forEach { (k, v) -> if (k != "Key" && v is Map<*, *>) { c += v.n("count").toInt(); d += v.n("duration").toInt() } }
            Series(row.s("Key"), c, d)
        }
    }

    /** Plays and watch time per day for the last [days] days (days with nothing played may be missing). */
    suspend fun days(days: Int): List<Day> {
        // Newer servers send DateIso ("2026-12-22") on each row; older ones only an en-US label ("Dec 22, 2026").
        val fmt = java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy", java.util.Locale.US)
        val m = api.get("/stats/getViewsOverTime?days=$days") as? Map<*, *> ?: return emptyList()
        return maps(m["stats"]).mapNotNull { row ->
            var c = 0; var d = 0
            row.forEach { (k, v) -> if (v is Map<*, *>) { c += v.n("count").toInt(); d += v.n("duration").toInt() } }
            val date = row.s("DateIso").takeIf { it.length >= 10 }?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
                ?: runCatching { java.time.LocalDate.parse(row.s("Key"), fmt) }.getOrNull()
            date?.let { Day(it, c, d) }
        }
    }

    /** This week (the last seven days, today included) against the seven before. */
    suspend fun compare(): WeekCompare = kotlinx.coroutines.coroutineScope {
        val today = java.time.LocalDate.now()
        val split = today.minusDays(6)
        val daily = async { days(14) }
        fun d(n: Int) = JSONObject().put("days", n)
        val methods7 = async { post("/stats/getPlaybackMethodStats", d(7)).associate { it.s("Name") to it.n("Count").toInt() } }
        val methods14 = async { post("/stats/getPlaybackMethodStats", d(14)).associate { it.s("Name") to it.n("Count").toInt() } }
        val users7 = async { post("/stats/getMostActiveUsers", d(7)).map { it.s("Name") to it.n("Plays").toInt() } }
        val users14 = async { post("/stats/getMostActiveUsers", d(14)).map { it.s("Name") to it.n("Plays").toInt() } }
        val movies = async { post("/stats/getMostViewedByType", d(7).put("type", "Movie")).map { Ranked(it.s("Id"), it.s("Name"), it.n("Plays").toInt()) } }
        val shows = async { post("/stats/getMostViewedByType", d(7).put("type", "Series")).map { Ranked(it.s("Id"), it.s("Name"), it.n("Plays").toInt()) } }
        val (now, before) = daily.await().partition { !it.date.isBefore(split) }
        val t7 = methods7.await()["Transcode"] ?: 0
        val t14 = methods14.await()["Transcode"] ?: 0
        val u14 = users14.await().toMap()
        val u7 = users7.await()
        WeekCompare(
            plays = now.sumOf { it.plays } to before.sumOf { it.plays },
            minutes = now.sumOf { it.minutes } to before.sumOf { it.minutes },
            transcodes = t7 to (t14 - t7).coerceAtLeast(0),
            users = u7.map { (name, plays) -> Triple(name, plays, u14[name]?.let { (it - plays).coerceAtLeast(0) }) },
            topMovies = movies.await().take(3), topSeries = shows.await().take(3),
        )
    }

    /** Series with missing episodes, worst first (admins; needs the settings permission). */
    suspend fun gaps(): GapReport {
        val m = api.get("/incomplete-seasons/report") as? Map<*, *> ?: return GapReport(false, "", 0, 0, emptyList())
        val sonarr = m["sonarr"] as? Map<*, *>
        val summary = m["summary"] as? Map<*, *> ?: emptyMap<Any, Any>()
        return GapReport(
            sonarr = sonarr?.get("configured") == true, sonarrName = sonarr?.s("name").orEmpty(),
            series = summary.n("series").toInt(), missing = summary.n("missingEpisodes").toInt(),
            items = maps(m["items"]).map { i ->
                GapSeries(
                    i.s("title"), i.n("year").toInt(), i.n("missing").toInt(), i.s("tvdbId").ifBlank { null }, i["sonarrMatched"] == true,
                    maps(i["seasons"]).map { se ->
                        GapSeason(
                            se.n("season").toInt(), se.s("name"), se.n("have").toInt(), se.n("expected").toInt().takeIf { it > 0 }, se.n("missing").toInt(),
                            (se["missingNumbers"] as? List<*>).orEmpty().mapNotNull { (it as? Double)?.toInt() },
                        )
                    },
                )
            },
        )
    }

    suspend fun load(days: Int): Stats = kotlinx.coroutines.coroutineScope {
        val d = JSONObject().put("days", days)
        fun typed(t: String) = JSONObject().put("days", days).put("type", t)
        val methods = async { post("/stats/getPlaybackMethodStats", d).associate { it.s("Name") to it.n("Count").toInt() } }
        val libs = async { post("/stats/getMostViewedLibraries", d).map { Ranked(it.s("Id"), it.s("Name"), it.n("Plays").toInt()) } }
        val users = async { post("/stats/getMostActiveUsers", d).map { Ranked(it.s("UserId"), it.s("Name"), it.n("Plays").toInt()) } }
        val clients = async { post("/stats/getMostUsedClient", d).map { Ranked(it.s("Client"), it.s("Client"), it.n("Plays").toInt()) } }
        val vm = async { post("/stats/getMostViewedByType", typed("Movie")).map { Ranked(it.s("Id"), it.s("Name"), it.n("Plays").toInt(), it.n("total_playback_duration")) } }
        val vs = async { post("/stats/getMostViewedByType", typed("Series")).map { Ranked(it.s("Id"), it.s("Name"), it.n("Plays").toInt(), it.n("total_playback_duration")) } }
        val pm = async { post("/stats/getMostPopularByType", typed("Movie")).map { Ranked(it.s("Id"), it.s("Name"), it.n("unique_viewers").toInt()) } }
        val ps = async { post("/stats/getMostPopularByType", typed("Series")).map { Ranked(it.s("Id"), it.s("Name"), it.n("unique_viewers").toInt()) } }
        val daily = async { series("/stats/getViewsOverTime?days=$days") }
        val week = async { series("/stats/getViewsByDays?days=$days") }
        val hours = async { series("/stats/getViewsByHour?days=$days") }
        val types = async {
            (api.get("/stats/getViewsByLibraryType?days=$days") as? Map<*, *>)?.mapNotNull { (k, v) -> (v as? Double)?.toInt()?.takeIf { it > 0 }?.let { k.toString() to it } }?.toMap() ?: emptyMap()
        }
        Stats(
            days, methods.await(), libs.await(), users.await(), clients.await(), vm.await(), vs.await(), pm.await(), ps.await(),
            daily.await(), week.await(), hours.await(), types.await(),
        )
    }
}
