package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.Day
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.data.GapReport
import dev.nerdytech.jellyglance.data.HistoryRow
import dev.nerdytech.jellyglance.data.WeekCompare
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.components.JellyLoading
import dev.nerdytech.jellyglance.ui.theme.Alert
import dev.nerdytech.jellyglance.ui.theme.Good
import dev.nerdytech.jellyglance.ui.theme.LocalBrand
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

private fun errorText(e: Throwable) = (e as? ApiException)?.let { it.detail.ifBlank { it.kind.message } } ?: e.message.orEmpty()

@Composable
private fun Box2(modifier: Modifier, content: @Composable () -> Unit) {
    Card(modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

// ---------------------------------------------------------------- Calendar

/**
 * A month at a time, each day shaded by how much was watched; tap a day for its numbers and the
 * plays that made them. Goes back as far as the server keeps daily stats (up to a year).
 */
@Composable
fun ActivityCalendarTab(vm: AppViewModel) {
    val ctx = LocalContext.current
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val ym = YearMonth.parse(month)
    var byTime by rememberSaveable { mutableStateOf(false) }
    var days by remember { mutableStateOf<Map<LocalDate, Day>?>(vm.cached("calendar-days")) }
    var error by remember { mutableStateOf<String?>(null) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val today = LocalDate.now()
    // One fetch covers back to the start of the shown month; an earlier month fetches further back.
    val need = ChronoUnit.DAYS.between(ym.atDay(1), today).toInt().coerceIn(35, 366) + 1
    // How many days back have been fetched (days with no plays don't come back, so the data can't say).
    var fetched by remember { mutableStateOf(0) }
    LaunchedEffect(need) {
        if (need <= fetched) return@LaunchedEffect
        runCatching { vm.stats.days(need) }
            .onSuccess { list -> fetched = need; days = (days.orEmpty() + list.associateBy { it.date }).also { vm.cache("calendar-days", it) }; error = null }
            .onFailure { error = errorText(it) }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize(),
    ) {
        val col = Modifier.widthIn(max = 560.dp).fillMaxWidth()
        item {
            Row(col, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = ym.minusMonths(1).toString(); picked = null }, enabled = ym.isAfter(YearMonth.now().minusMonths(11))) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.calendar_previous_month))
                }
                Text(
                    ym.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()).replaceFirstChar { it.titlecase() } + " " + ym.year,
                    style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { month = ym.plusMonths(1).toString(); picked = null }, enabled = ym.isBefore(YearMonth.now())) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.calendar_next_month))
                }
            }
        }
        item {
            Row(col, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !byTime, onClick = { byTime = false }, label = { Text(stringResource(R.string.home_plays)) })
                FilterChip(selected = byTime, onClick = { byTime = true }, label = { Text(stringResource(R.string.stats_time)) })
            }
        }
        error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, modifier = col) } }
        val d = days
        if (d == null) { if (error == null) item { JellyLoading(Modifier.padding(32.dp)) } } else {
            item {
                val inMonth = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
                val value = { day: LocalDate -> d[day]?.let { if (byTime) it.minutes else it.plays } ?: 0 }
                val max = inMonth.maxOf(value).coerceAtLeast(1)
                Box2(col) {
                    MonthGrid(ym, today, picked?.let(LocalDate::parse), { day -> value(day).toFloat() / max }) { picked = it.toString() }
                    Spacer(Modifier.height(12.dp))
                    val total = inMonth.sumOf(value)
                    val active = inMonth.count { value(it) > 0 }
                    Text(
                        listOf(
                            if (byTime) stringResource(R.string.stats_time_in_total, Fields.fmtDuration(total * 60.0))
                            else pluralStringResource(R.plurals.stats_plays_in_total, total, Fields.fmtNum(total.toDouble())),
                            pluralStringResource(R.plurals.calendar_active_days, active, active),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            picked?.let(LocalDate::parse)?.let { day -> item(key = "day-$day") { DayDetail(vm, day, d[day], col) } }
        }
    }
}

@Composable
private fun MonthGrid(ym: YearMonth, today: LocalDate, picked: LocalDate?, level: (LocalDate) -> Float, onPick: (LocalDate) -> Unit) {
    val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val weekdays = (0 until 7).map { first.plus(it.toLong()) }
    val lead = (ym.atDay(1).dayOfWeek.value - first.value + 7) % 7
    val cells = List(lead) { null } + (1..ym.lengthOfMonth()).map { ym.atDay(it) }
    val brand = LocalBrand.current.primary
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            weekdays.forEach { w: DayOfWeek ->
                Text(
                    w.getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault()), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0 until 7).forEach { i ->
                    val day = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (day != null) {
                            val future = day.isAfter(today)
                            val l = if (future) 0f else level(day)
                            val bg = if (l > 0f) brand.copy(alpha = 0.18f + 0.72f * l) else MaterialTheme.colorScheme.surfaceContainerHigh
                            Box(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(bg)
                                    .then(if (day == picked) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(8.dp)) else Modifier)
                                    .then(if (!future) Modifier.clickable { onPick(day) } else Modifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${day.dayOfMonth}", style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                                    color = when {
                                        future -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        l > 0.55f -> Color.White
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One day: its totals, then the plays themselves (recent days only; history is read a page at a time). */
@Composable
private fun DayDetail(vm: AppViewModel, day: LocalDate, totals: Day?, modifier: Modifier) {
    var plays by remember(day) { mutableStateOf<List<HistoryRow>?>(null) }
    var tooFar by remember(day) { mutableStateOf(false) }
    LaunchedEffect(day) {
        val zone = ZoneId.systemDefault()
        fun dateOf(r: HistoryRow) = r.at?.let { t -> runCatching { Instant.parse(t) }.recoverCatching { OffsetDateTime.parse(t).toInstant() }.getOrNull() }?.atZone(zone)?.toLocalDate()
        val found = mutableListOf<HistoryRow>()
        var reached = false
        for (page in 1..25) {
            val rows = runCatching { vm.library.allHistory(page).items }.getOrNull() ?: break
            if (rows.isEmpty()) { reached = true; break }
            val dated = rows.map { it to dateOf(it) }
            found += dated.filter { it.second == day }.map { it.first }
            if (dated.any { it.second?.isBefore(day) == true }) { reached = true; break }
        }
        tooFar = !reached && found.isEmpty()
        plays = found
    }
    Box2(modifier) {
        Text(day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), style = MaterialTheme.typography.titleMedium)
        Text(
            listOf(
                pluralStringResource(R.plurals.stats_plays_count, totals?.plays ?: 0, totals?.plays ?: 0),
                Fields.fmtDuration((totals?.minutes ?: 0) * 60.0),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        val p = plays
        when {
            p == null -> JellyLoading(Modifier.padding(12.dp).fillMaxWidth(), size = 40.dp)
            tooFar -> Text(stringResource(R.string.calendar_too_far), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            p.isEmpty() -> Text(stringResource(R.string.calendar_no_plays), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> p.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.display, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(r.user, r.device.ifBlank { r.client }).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Text(Fields.fmtDuration(r.seconds), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Compare

/** This week against last week: plays, watch time, transcodes, who watched and the top titles. */
@Composable
fun WeekCompareTab(vm: AppViewModel) {
    var data by remember { mutableStateOf<WeekCompare?>(vm.cached("week-compare")) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching { vm.stats.compare() }.onSuccess { data = it; vm.cache("week-compare", it); error = null }.onFailure { error = errorText(it) }
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize(),
    ) {
        val col = Modifier.widthIn(max = 720.dp).fillMaxWidth()
        item {
            Text(stringResource(R.string.compare_intro), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = col)
        }
        error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, modifier = col) } }
        val d = data
        if (d == null) { if (error == null) item { JellyLoading(Modifier.padding(32.dp)) } } else {
            item {
                Column(col, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CompareKpi(stringResource(R.string.stats_total_plays), d.plays, { Fields.fmtNum(it.toDouble()) }, Modifier.weight(1f))
                        CompareKpi(stringResource(R.string.stats_time), d.minutes, { Fields.fmtDuration(it * 60.0) }, Modifier.weight(1f))
                    }
                    // Fewer transcodes is the good direction.
                    CompareKpi(stringResource(R.string.stats_transcode), d.transcodes, { Fields.fmtNum(it.toDouble()) }, Modifier.fillMaxWidth(), lowerIsBetter = true)
                }
            }
            if (d.users.isNotEmpty()) item {
                Box2(col) {
                    Text(stringResource(R.string.compare_top_viewers), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    d.users.forEach { (name, now, before) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pluralStringResource(R.plurals.stats_plays_count, now, now), style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.width(10.dp))
                            Change(now to before, Modifier.width(64.dp))
                        }
                    }
                }
            }
            listOf(R.string.stats_most_viewed_movies to d.topMovies, R.string.stats_most_viewed_series to d.topSeries).filter { it.second.isNotEmpty() }.forEach { (title, list) ->
                item {
                    Box2(col) {
                        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.compare_this_week), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        list.forEachIndexed { i, r ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(22.dp))
                                Text(r.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(pluralStringResource(R.plurals.stats_plays_count, r.value, r.value), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareKpi(label: String, v: Pair<Int, Int>, fmt: (Int) -> String, modifier: Modifier, lowerIsBetter: Boolean = false) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(fmt(v.first), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            Change(v.first to v.second, lowerIsBetter = lowerIsBetter)
        }
        Text(stringResource(R.string.compare_last_week, fmt(v.second)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** "▲ 24%", "▼ 8%", "New" or "=", green when it moved the good way. */
@Composable
private fun Change(v: Pair<Int, Int?>, modifier: Modifier = Modifier, lowerIsBetter: Boolean = false) {
    val (now, before) = v
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
        when {
            before == null || (before == 0 && now > 0) -> Text(stringResource(R.string.compare_new), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            now == before -> Text("=", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                val up = now > before
                val good = up != lowerIsBetter
                val color = if (good) Good else Alert
                Icon(if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, null, Modifier.size(14.dp), tint = color)
                val pct = kotlin.math.abs(now - before) * 100 / before.coerceAtLeast(1)
                Text("$pct%", style = MaterialTheme.typography.labelMedium, color = color)
            }
        }
    }
}

// ---------------------------------------------------------------- Gaps

/** Series missing episodes, worst first, with a Sonarr search for each (admins). */
@Composable
fun LibraryGapsTab(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<GapReport?>(vm.cached("gaps")) }
    var error by remember { mutableStateOf<String?>(null) }
    val searched = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(Unit) {
        runCatching { vm.stats.gaps() }.onSuccess { report = it; vm.cache("gaps", it); error = null }.onFailure { error = errorText(it) }
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize(),
    ) {
        val col = Modifier.widthIn(max = 720.dp).fillMaxWidth()
        error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, modifier = col) } }
        val r = report
        if (r == null) { if (error == null) item { JellyLoading(Modifier.padding(32.dp), stringResource(R.string.gaps_scanning)) } } else {
            item {
                Column(col) {
                    Text(
                        if (r.items.isEmpty()) stringResource(R.string.gaps_none)
                        else pluralStringResource(R.plurals.gaps_summary, r.series, r.series, r.missing),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (r.sonarr) stringResource(R.string.gaps_sonarr_on, r.sonarrName.ifBlank { "Sonarr" }) else stringResource(R.string.gaps_sonarr_off),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(r.items, key = { it.title + it.year }) { s ->
                Box2(col) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.title + if (s.year > 0) " (${s.year})" else "", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pluralStringResource(R.plurals.gaps_missing, s.missing, s.missing), style = MaterialTheme.typography.labelMedium, color = Alert)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    s.seasons.forEach { se ->
                        val which = se.numbers.takeIf { it.isNotEmpty() }?.let { n -> n.take(12).joinToString(", ") { "E$it" } + if (n.size > 12) " …" else "" }
                        Text(
                            listOfNotNull(
                                se.name.ifBlank { stringResource(R.string.gaps_season, se.season) },
                                se.expected?.let { stringResource(R.string.gaps_have_of, se.have, it) },
                                which,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (r.sonarr && s.sonarrMatched && !settings.readOnly) {
                        Spacer(Modifier.height(10.dp))
                        val key = s.title + s.year
                        val state = searched[key]
                        if (state != null) Text(state, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        else FilledTonalButton(onClick = {
                            searched[key] = ctx.getString(R.string.gaps_searching)
                            scope.launch {
                                searched[key] = runCatching { vm.parity.searchAgain(s.title, "tv", null, s.tvdbId) }
                                    .fold({ ctx.getString(R.string.gaps_search_started) }, { e -> errorText(e) })
                            }
                        }) {
                            Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.gaps_search))
                        }
                    }
                }
            }
        }
    }
}
