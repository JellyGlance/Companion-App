package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.HealthLog
import dev.nerdytech.jellyglance.ui.theme.Alert
import dev.nerdytech.jellyglance.ui.theme.Good
import dev.nerdytech.jellyglance.ui.theme.Warn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Share of [samples] that were healthy, or null with none. */
private fun uptime(samples: List<HealthLog.Sample>): Float? = if (samples.isEmpty()) null else samples.count { it.healthy } / samples.size.toFloat()

/** Green from 99%, amber from 90%, red below. */
private fun colorFor(share: Float) = when { share >= 0.99f -> Good; share >= 0.9f -> Warn; else -> Alert }

private fun percent(share: Float): String = if (share >= 0.999f || share <= 0.001f) "${Math.round(share * 100)}%" else "%.1f%%".format(share * 100)

@Composable
private fun duration(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(1)
    return when {
        m >= 24 * 60 -> stringResource(R.string.history_duration_days, (m / (24 * 60)).toInt(), ((m / 60) % 24).toInt())
        m >= 60 -> stringResource(R.string.history_duration_hours, (m / 60).toInt(), (m % 60).toInt())
        else -> stringResource(R.string.history_duration_minutes, m.toInt())
    }
}

/** A week of server health from the background checks: uptime per day, today by the hour, and each incident. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthHistoryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val samples by HealthLog.samples.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { HealthLog.load(context) } }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val recent = remember(samples) { samples.filter { it.at >= System.currentTimeMillis() - HealthLog.KEEP } }
    val byDay = remember(recent) { recent.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() } }
    val incidents = remember(recent) { HealthLog.incidents(recent) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.history_health_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.history_back)) } },
        )
    }) { pad ->
        // A handful of checks says little about a week.
        if (recent.size < 4) {
            EmptyHistory(Icons.Rounded.MonitorHeart, stringResource(R.string.history_health_empty_title), stringResource(R.string.history_health_empty_text), Modifier.padding(pad))
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        ) {
            val col = Modifier.widthIn(max = 640.dp).fillMaxWidth()
            item {
                val all = uptime(recent) ?: 1f
                Panel(col) {
                    Text(stringResource(R.string.history_health_uptime, percent(all)), style = MaterialTheme.typography.headlineSmall, color = colorFor(all))
                    Text(
                        stringResource(R.string.history_health_week) + " · " + pluralStringResource(R.plurals.history_health_samples, recent.size, recent.size),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    WeekChart((6 downTo 0).map { today.minusDays(it.toLong()) }.map { it to uptime(byDay[it].orEmpty()) })
                    Spacer(Modifier.height(8.dp))
                    Legend()
                }
            }
            item {
                Panel(col) {
                    Text(stringResource(R.string.history_health_today_strip), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(10.dp))
                    val hours = remember(byDay) {
                        val day = byDay[today].orEmpty().groupBy { Instant.ofEpochMilli(it.at).atZone(zone).hour }
                        List(24) { h -> uptime(day[h].orEmpty()) }
                    }
                    DayStrip(hours)
                }
            }
            item { Text(stringResource(R.string.history_health_incidents), style = MaterialTheme.typography.titleSmall, modifier = col.padding(top = 4.dp)) }
            if (incidents.isEmpty()) item {
                Text(stringResource(R.string.history_health_no_incidents), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = col)
            }
            items(incidents, key = { it.start }) { IncidentRow(it, col) }
        }
    }
}

@Composable
private fun Panel(modifier: Modifier, content: @Composable () -> Unit) {
    Card(modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

/** One bar per day, as tall as that day's uptime; a short grey stub for a day with no checks. */
@Composable
private fun WeekChart(days: List<Pair<LocalDate, Float?>>) {
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val summary = stringResource(
        R.string.history_day_chart,
        days.joinToString(", ") { (d, s) -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + " " + (s?.let(::percent) ?: "–") },
    )
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = summary }) {
        val slot = size.width / days.size
        val bar = slot * 0.56f
        days.forEachIndexed { i, (_, share) ->
            val left = i * slot + (slot - bar) / 2
            // The full height in a faint track, so short bars still read against their day.
            drawRoundRect(empty.copy(alpha = 0.5f), Offset(left, 0f), Size(bar, size.height), CornerRadius(10f, 10f))
            if (share != null) {
                // At least a sliver, so a fully down day still shows its colour.
                val h = (size.height * share).coerceAtLeast(8f)
                drawRoundRect(colorFor(share), Offset(left, size.height - h), Size(bar, h), CornerRadius(10f, 10f))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        days.forEach { (d, share) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (d == LocalDate.now()) stringResource(R.string.history_today) else d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, textAlign = TextAlign.Center,
                )
                Text(share?.let(::percent) ?: "–", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** Today's 24 hours as cells: coloured by that hour's checks, grey for hours with none (or still to come). */
@Composable
private fun DayStrip(hours: List<Float?>) {
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val now = java.time.LocalTime.now().hour
    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        val gap = 3f
        val w = (size.width - gap * 23) / 24
        hours.forEachIndexed { h, share ->
            val c = when { share != null -> colorFor(share); h > now -> empty.copy(alpha = 0.35f); else -> empty }
            drawRoundRect(c, Offset(h * (w + gap), 0f), Size(w, size.height), CornerRadius(6f, 6f))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { h ->
            Text(h, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(
            Good to R.string.history_legend_good, Warn to R.string.history_legend_warn,
            Alert to R.string.history_legend_bad, MaterialTheme.colorScheme.surfaceVariant to R.string.history_legend_none,
        ).forEach { (c, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun IncidentRow(i: HealthLog.Incident, modifier: Modifier) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val time = android.text.format.DateFormat.getTimeFormat(context)
    fun at(ms: Long, withDay: Boolean): String {
        val clock = time.format(java.util.Date(ms))
        val day = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        return if (withDay) DateTimeFormatter.ofPattern("EEE d MMM").format(day) + ", " + clock else clock
    }
    val sameDay = i.end != null && Instant.ofEpochMilli(i.start).atZone(zone).toLocalDate() == Instant.ofEpochMilli(i.end).atZone(zone).toLocalDate()
    val end = i.end?.let { at(it, !sameDay) } ?: stringResource(R.string.history_health_ongoing)
    val what = listOfNotNull(
        stringResource(R.string.history_health_offline).takeIf { i.offline },
        i.checks.takeIf { it.isNotEmpty() }?.joinToString(", "),
    ).ifEmpty { listOf(stringResource(R.string.history_health_failed)) }.joinToString(" · ")
    val color = if (i.end == null) Alert else Warn
    Card(modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_nt_warning), null, tint = color, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.history_health_range, at(i.start, true), end), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (i.end != null) stringResource(R.string.history_health_lasted, duration(i.end - i.start))
                    else stringResource(R.string.history_health_for, duration(System.currentTimeMillis() - i.start)),
                    style = MaterialTheme.typography.bodySmall, color = color,
                )
                Text(what, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
