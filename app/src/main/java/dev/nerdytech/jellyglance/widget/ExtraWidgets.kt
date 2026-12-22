package dev.nerdytech.jellyglance.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import dev.nerdytech.jellyglance.data.Fields
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Models
import dev.nerdytech.jellyglance.work.plural
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** What the Recently added, Upcoming and Downloads widgets show, and the bandwidth history; saved by SyncWorker. */
object WidgetExtras {
    data class Added(val id: String, val title: String, val type: String, val year: Int, val poster: String?, val added: Long)
    data class Upcoming(val title: String, val sub: String, val at: Long, val poster: String?, val hasFile: Boolean)
    data class Download(val name: String, val progress: Float, val state: String, val stalled: Boolean)

    private fun prefs(c: Context) = c.getSharedPreferences("widget-extras", Context.MODE_PRIVATE)
    private fun JSONObject.str(k: String) = optString(k).ifBlank { null }

    fun save(
        c: Context, baseUrl: String, recent: List<Models.RecentItem>?, releases: List<Models.Release>?, downloads: Models.Downloads?,
    ) {
        val e = prefs(c).edit()
        recent?.let { list ->
            e.putString("recent", JSONArray(list.take(12).map {
                JSONObject().put("id", it.id).put("title", it.title).put("type", it.type).put("year", it.year)
                    .put("poster", Models.posterUrl(baseUrl, it.id, 200) ?: "")
                    .put("added", it.added?.let { a -> runCatching { Instant.parse(a).toEpochMilli() }.getOrNull() } ?: 0L)
            }).toString())
        }
        releases?.let { all ->
            e.putStringSet("series", all.filter { it.service.equals("Sonarr", true) }.map { it.title }.filter { it.isNotBlank() }.toSet())
            val upcoming = Models.splitReleases(all).first.take(12)
            e.putString("upcoming", JSONArray(upcoming.map {
                JSONObject().put("title", it.title).put("sub", it.subtitle).put("at", it.instant?.toEpochMilli() ?: 0L)
                    .put("poster", dev.nerdytech.jellyglance.work.RichNotify.absolute(baseUrl, it.posterUrl) ?: "").put("hasFile", it.hasFile)
            }).toString())
        }
        downloads?.let { d ->
            e.putString("downloads", JSONArray(d.items.take(8).map {
                JSONObject().put("name", it.name).put("progress", it.progress.toDouble()).put("state", it.state).put("stalled", it.stalled)
            }).toString()).putInt("downloadsActive", d.active).putInt("downloadsStalled", d.stalled)
        }
        e.apply()
    }

    /** Disk space for the Storage widget (from the disk runway forecast). */
    data class Storage(
        val free: Double, val total: Double, val days: Int?, val beyondYear: Boolean, val perDay: Double,
        val libraries: List<Pair<String, Double>>, val at: Long,
    )

    fun saveStorage(c: Context, r: dev.nerdytech.jellyglance.data.Runway) {
        prefs(c).edit().putString(
            "storage",
            JSONObject().put("free", r.freeBytes).put("total", r.totalBytes).put("days", r.daysUntilFull ?: -1)
                .put("beyondYear", r.beyondYear).put("perDay", r.bytesPerDay).put("at", System.currentTimeMillis())
                .put("libraries", JSONArray(r.libraries.sortedByDescending { it.second }.take(6).map { JSONArray().put(it.first).put(it.second) }))
                .toString(),
        ).apply()
    }

    fun storage(c: Context): Storage? = runCatching {
        val o = JSONObject(prefs(c).getString("storage", null) ?: return null)
        val libs = o.optJSONArray("libraries") ?: JSONArray()
        Storage(
            o.optDouble("free"), o.optDouble("total"), o.optInt("days", -1).takeIf { it >= 0 }, o.optBoolean("beyondYear"), o.optDouble("perDay"),
            (0 until libs.length()).map { libs.getJSONArray(it).let { a -> a.getString(0) to a.getDouble(1) } }, o.optLong("at"),
        )
    }.getOrNull()

    /** Marks the server unreachable (keeping the first time it was) or answering again. */
    fun setOffline(c: Context, offline: Boolean) {
        val p = prefs(c)
        if (!offline) { if (p.contains("offlineSince")) p.edit().remove("offlineSince").apply() }
        else if (!p.contains("offlineSince")) p.edit().putLong("offlineSince", System.currentTimeMillis()).apply()
    }

    fun offlineSince(c: Context): Long = prefs(c).getLong("offlineSince", 0L)

    /** Series Sonarr knows about, for choosing which to follow. */
    fun series(c: Context): List<String> = prefs(c).getStringSet("series", emptySet()).orEmpty().sortedBy { it.lowercase() }

    fun recent(c: Context): List<Added> = runCatching {
        val a = JSONArray(prefs(c).getString("recent", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Added(o.optString("id"), o.optString("title"), o.optString("type"), o.optInt("year"), o.str("poster"), o.optLong("added")) } }
    }.getOrDefault(emptyList())

    fun upcoming(c: Context): List<Upcoming> = runCatching {
        val a = JSONArray(prefs(c).getString("upcoming", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Upcoming(o.optString("title"), o.optString("sub"), o.optLong("at"), o.str("poster"), o.optBoolean("hasFile")) } }
    }.getOrDefault(emptyList())

    fun downloads(c: Context): Triple<List<Download>, Int, Int> = runCatching {
        val p = prefs(c)
        val a = JSONArray(p.getString("downloads", "[]"))
        Triple(
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Download(o.optString("name"), o.optDouble("progress").toFloat(), o.optString("state"), o.optBoolean("stalled")) } },
            p.getInt("downloadsActive", 0), p.getInt("downloadsStalled", 0),
        )
    }.getOrDefault(Triple(emptyList(), 0, 0))

    /** Bandwidth samples for the last six hours, one per sync: (epoch ms, bits per second). */
    fun addBandwidth(c: Context, bps: Long) {
        val now = System.currentTimeMillis()
        val kept = bandwidth(c).filter { now - it.first < 6 * 3600_000L } + (now to bps)
        prefs(c).edit().putString("bandwidth", JSONArray(kept.takeLast(400).map { JSONArray().put(it.first).put(it.second) }).toString()).apply()
    }

    fun bandwidth(c: Context): List<Pair<Long, Long>> = runCatching {
        val a = JSONArray(prefs(c).getString("bandwidth", "[]"))
        (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getLong(0) to p.getLong(1) } }
    }.getOrDefault(emptyList())

    /** "Today 21:00", "Tomorrow", "Wed", "12 Jan". */
    fun whenLabel(context: Context, at: Long): String {
        if (at <= 0) return ""
        val zone = ZoneId.systemDefault()
        val t = Instant.ofEpochMilli(at).atZone(zone)
        val days = ChronoUnit.DAYS.between(LocalDate.now(zone), t.toLocalDate())
        val time = if (t.hour != 0 || t.minute != 0) DateTimeFormatter.ofPattern("HH:mm").format(t) else null
        return when {
            days == 0L -> if (time != null) context.getString(R.string.widget_today_at, time) else context.getString(R.string.widget_today)
            days == 1L -> context.getString(R.string.widget_tomorrow)
            days in 2..6 -> DateTimeFormatter.ofPattern("EEE").format(t)
            else -> DateTimeFormatter.ofPattern("d MMM").format(t)
        }
    }
}

/** The newest titles in the library as a strip of posters; tap one to open it. */
class RecentWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            var list by remember { mutableStateOf(WidgetExtras.recent(context)) }
            var art by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
            LaunchedEffect(v) { list = WidgetExtras.recent(context); art = images(context, list.map { it.poster }, 160, 240) }
            val size = LocalSize.current
            val perRow = (((size.width - 28.dp + 8.dp) / 72.dp).toInt()).coerceIn(2, 8)
            val rows = if (size.height >= 300.dp) 2 else 1
            val todayStart = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val newToday = list.count { it.added >= todayStart }
            Frame(GlanceModifier.clickable(actionStartActivity(openTab(context, "dashboard")))) {
                Header(context.getString(R.string.widget_recent_title), if (newToday > 0) context.plural(R.plurals.widget_recent_today, newToday) else "")
                Spacer(GlanceModifier.height(10.dp))
                if (list.isEmpty()) Empty(R.drawable.ic_w_movie, context.getString(R.string.widget_recent_empty), context.getString(R.string.widget_recent_empty_sub))
                list.chunked(perRow).take(rows).forEachIndexed { r, chunk ->
                    if (r > 0) Spacer(GlanceModifier.height(8.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        chunk.forEachIndexed { i, item ->
                            if (i > 0) Spacer(GlanceModifier.width(8.dp))
                            Column(
                                GlanceModifier.width(64.dp).clickable(actionStartActivity(openItem(context, item.id, item.title))),
                            ) {
                                Poster(item.poster?.let { art[it] }, 64.dp)
                                Spacer(GlanceModifier.height(4.dp))
                                Text(item.title, style = TextStyle(color = W.Fg, fontSize = 10.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                                Text(listOf(item.type, item.year.takeIf { it > 0 }?.toString()).filterNotNull().joinToString(" · "), style = TextStyle(color = W.Dim, fontSize = 9.sp), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** What's due from Sonarr and Radarr next: when, what, and whether it's already downloaded. */
class UpcomingWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            var list by remember { mutableStateOf(WidgetExtras.upcoming(context)) }
            var art by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
            LaunchedEffect(v) { list = WidgetExtras.upcoming(context); art = images(context, list.map { it.poster }, 80, 120) }
            val fit = (((LocalSize.current.height - 58.dp) / 52.dp).toInt()).coerceIn(1, 8)
            val week = System.currentTimeMillis() + 7 * 86_400_000L
            Frame(GlanceModifier.clickable(actionStartActivity(openTab(context, "dashboard")))) {
                Header(context.getString(R.string.widget_upcoming_title), list.count { it.at in 1..week }.takeIf { it > 0 }?.let { context.plural(R.plurals.widget_upcoming_week, it) } ?: "")
                Spacer(GlanceModifier.height(8.dp))
                if (list.isEmpty()) Empty(R.drawable.ic_nt_timer, context.getString(R.string.widget_upcoming_empty), context.getString(R.string.widget_upcoming_empty_sub))
                list.take(fit).forEachIndexed { i, u ->
                    if (i > 0) Spacer(GlanceModifier.height(6.dp))
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // When, as a fixed-width chip so the titles line up.
                        Box(GlanceModifier.width(62.dp).cornerRadius(8.dp).background(W.Surface).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text(WidgetExtras.whenLabel(context, u.at), style = TextStyle(color = W.Brand, fontSize = 10.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        }
                        Spacer(GlanceModifier.width(8.dp))
                        Poster(u.poster?.let { art[it] }, 24.dp)
                        Spacer(GlanceModifier.width(8.dp))
                        Column(GlanceModifier.defaultWeight()) {
                            Text(u.title, style = TextStyle(color = W.Fg, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                            if (u.sub.isNotBlank()) Text(u.sub, style = TextStyle(color = W.Dim, fontSize = 10.sp), maxLines = 1)
                        }
                        if (u.hasFile) {
                            Spacer(GlanceModifier.width(6.dp))
                            Icon(R.drawable.ic_nt_check, ColorProvider(W.GoodC), 16.dp, context.getString(R.string.widget_upcoming_downloaded))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tonight: what airs today (with a tick once it's downloaded) and what has landed in the library
 * since midnight, so one glance answers "is there anything new to watch?".
 */
class TonightWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
            fun load() = WidgetExtras.upcoming(context).filter { it.at > 0 && Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == today } to
                WidgetExtras.recent(context).filter { it.added >= todayStart }
            var data by remember { mutableStateOf(load()) }
            var art by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
            LaunchedEffect(v) { data = load(); art = images(context, data.first.map { it.poster } + data.second.map { it.poster }, 120, 180) }
            val (airing, added) = data
            val size = LocalSize.current
            val ready = airing.count { it.hasFile }
            Frame(GlanceModifier.clickable(actionStartActivity(openTab(context, "dashboard")))) {
                Header(
                    context.getString(R.string.widget_tonight_title),
                    listOfNotNull(
                        ready.takeIf { it > 0 }?.let { context.plural(R.plurals.widget_tonight_ready, it) },
                        added.size.takeIf { it > 0 && ready == 0 }?.let { context.plural(R.plurals.widget_recent_today, it) },
                    ).firstOrNull() ?: "",
                    W.GoodC,
                )
                Spacer(GlanceModifier.height(8.dp))
                if (airing.isEmpty() && added.isEmpty()) {
                    Empty(R.drawable.ic_nt_timer, context.getString(R.string.widget_tonight_empty), context.getString(R.string.widget_tonight_empty_sub))
                    return@Frame
                }
                // Posters for today's additions take one strip at the bottom when there's room.
                val strip = added.isNotEmpty() && size.height >= (if (airing.isEmpty()) 120.dp else 230.dp)
                val room = size.height - 58.dp - (if (strip) 112.dp else 0.dp)
                val fit = ((room / 46.dp).toInt()).coerceIn(if (airing.isEmpty()) 0 else 1, 6)
                if (airing.isNotEmpty()) {
                    Text(context.getString(R.string.widget_tonight_airing), style = TextStyle(color = W.Dim, fontSize = 10.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    airing.take(fit).forEach { u ->
                        Spacer(GlanceModifier.height(5.dp))
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Poster(u.poster?.let { art[it] }, 24.dp)
                            Spacer(GlanceModifier.width(8.dp))
                            Column(GlanceModifier.defaultWeight()) {
                                Text(u.title, style = TextStyle(color = W.Fg, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                                Text(
                                    // Everything here is today, so just the time (when the release has one).
                                    listOf(timeOf(context, u.at), u.sub).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = TextStyle(color = W.Dim, fontSize = 10.sp), maxLines = 1,
                                )
                            }
                            Spacer(GlanceModifier.width(6.dp))
                            if (u.hasFile) Icon(R.drawable.ic_nt_check, ColorProvider(W.GoodC), 16.dp, context.getString(R.string.widget_upcoming_downloaded))
                            else Icon(R.drawable.ic_nt_timer, W.Faint, 14.dp, context.getString(R.string.widget_tonight_waiting))
                        }
                    }
                }
                if (strip) {
                    Spacer(GlanceModifier.height(10.dp))
                    Text(context.getString(R.string.widget_tonight_added), style = TextStyle(color = W.Dim, fontSize = 10.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    Spacer(GlanceModifier.height(5.dp))
                    val perRow = (((size.width - 28.dp + 8.dp) / 56.dp).toInt()).coerceIn(2, 8)
                    Row(GlanceModifier.fillMaxWidth()) {
                        added.take(perRow).forEachIndexed { i, item ->
                            if (i > 0) Spacer(GlanceModifier.width(8.dp))
                            Column(GlanceModifier.width(48.dp).clickable(actionStartActivity(openItem(context, item.id, item.title)))) {
                                Poster(item.poster?.let { art[it] }, 48.dp)
                                Spacer(GlanceModifier.height(3.dp))
                                Text(item.title, style = TextStyle(color = W.Fg, fontSize = 9.sp), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Disk space: free space large, a bar for how full it is, how long until full at the current rate,
 * and the biggest libraries when there's room. Amber under 25% free, red under 10%.
 */
class StorageWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            val st = remember(v) { WidgetExtras.storage(context) }
            val size = LocalSize.current
            Frame(GlanceModifier.clickable(actionStartActivity(openTab(context, "dashboard"))), alert = st != null && st.total > 0 && st.free / st.total < 0.1) {
                if (st == null || st.total <= 0) {
                    Header(context.getString(R.string.widget_storage_title))
                    Spacer(GlanceModifier.height(8.dp))
                    Empty(R.drawable.ic_w_health, context.getString(R.string.widget_storage_empty), context.getString(R.string.widget_storage_empty_sub))
                    return@Frame
                }
                val freeShare = (st.free / st.total).toFloat()
                val color = when { freeShare < 0.10f -> W.BadC; freeShare < 0.25f -> W.WarnC; else -> W.GoodC }
                Header(context.getString(R.string.widget_storage_title), context.getString(R.string.widget_storage_free_pct, (freeShare * 100).toInt()), color)
                Spacer(GlanceModifier.height(10.dp))
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(Fields.fmtBytes(st.free), style = TextStyle(color = W.Fg, fontSize = 26.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.width(6.dp))
                    Text(context.getString(R.string.widget_storage_free_of, Fields.fmtBytes(st.total)), style = TextStyle(color = W.Dim, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.padding(bottom = 4.dp))
                }
                Spacer(GlanceModifier.height(6.dp))
                LinearProgressIndicator(
                    progress = 1f - freeShare, modifier = GlanceModifier.fillMaxWidth().height(8.dp),
                    color = ColorProvider(color), backgroundColor = W.Track,
                )
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    when {
                        st.beyondYear -> context.getString(R.string.home_runway_over_year)
                        st.days != null -> context.resources.getQuantityString(R.plurals.home_runway_days_left, st.days, st.days)
                        else -> context.getString(R.string.home_runway_no_history)
                    } + if (st.perDay > 0) " · " + context.getString(R.string.home_runway_per_day, Fields.fmtBytes(st.perDay)) else "",
                    style = TextStyle(color = W.Dim, fontSize = 11.sp), maxLines = 1,
                )
                // The biggest libraries, a thin bar each, when the widget is tall enough.
                val rows = (((size.height - 150.dp) / 22.dp).toInt()).coerceIn(0, st.libraries.size)
                if (rows > 0) {
                    val max = st.libraries.maxOf { it.second }.coerceAtLeast(1.0)
                    Spacer(GlanceModifier.height(8.dp))
                    st.libraries.take(rows).forEach { (name, bytes) ->
                        Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = TextStyle(color = W.Fg, fontSize = 11.sp), maxLines = 1, modifier = GlanceModifier.width(84.dp))
                            LinearProgressIndicator(
                                progress = (bytes / max).toFloat(), modifier = GlanceModifier.defaultWeight().height(5.dp),
                                color = W.Brand, backgroundColor = W.Track,
                            )
                            Spacer(GlanceModifier.width(6.dp))
                            Text(Fields.fmtBytes(bytes), style = TextStyle(color = W.Dim, fontSize = 10.sp), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** "21:00" (or "9:00 PM", following the phone), or "" for a release with only a date. */
private fun timeOf(context: Context, at: Long): String {
    val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    return if (t.hour == 0 && t.minute == 0) "" else android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(at))
}

/** Active downloads with progress; stalled ones in red. */
class DownloadsWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            val (list, active, stalled) = remember(v) { WidgetExtras.downloads(context) }
            val fit = (((LocalSize.current.height - 58.dp) / 44.dp).toInt()).coerceIn(1, 8)
            Frame(GlanceModifier.clickable(actionStartActivity(openTab(context, "dashboard"))), alert = stalled > 0) {
                Header(
                    context.getString(R.string.widget_downloads),
                    when {
                        stalled > 0 -> context.plural(R.plurals.widget_downloads_stalled, stalled)
                        active > 0 -> context.plural(R.plurals.widget_downloads_active, active)
                        else -> ""
                    },
                    if (stalled > 0) W.BadC else androidx.compose.ui.graphics.Color(0xFF8B5CF8),
                )
                Spacer(GlanceModifier.height(10.dp))
                if (list.isEmpty()) Empty(R.drawable.ic_nt_update, context.getString(R.string.widget_downloads_empty), context.getString(R.string.widget_downloads_empty_sub))
                list.take(fit).forEachIndexed { i, d ->
                    if (i > 0) Spacer(GlanceModifier.height(8.dp))
                    Column(GlanceModifier.fillMaxWidth()) {
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (d.stalled) R.drawable.ic_nt_warning else R.drawable.ic_nt_update, if (d.stalled) ColorProvider(W.BadC) else W.Brand, 13.dp)
                            Spacer(GlanceModifier.width(6.dp))
                            Text(d.name, style = TextStyle(color = W.Fg, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                            Spacer(GlanceModifier.width(6.dp))
                            Text(
                                if (d.stalled) context.getString(R.string.widget_downloads_stalled_label) else "${(d.progress * 100).toInt()}%",
                                style = TextStyle(color = if (d.stalled) ColorProvider(W.BadC) else W.Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            )
                        }
                        Spacer(GlanceModifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = d.progress, modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                            color = if (d.stalled) ColorProvider(W.BadC) else W.Brand, backgroundColor = W.Track,
                        )
                    }
                }
            }
        }
    }
}

class RecentWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = RecentWidget() }
class UpcomingWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = UpcomingWidget() }
class DownloadsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DownloadsWidget() }
class TonightWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TonightWidget() }
class StorageWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StorageWidget() }
