package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nerdytech.jellyglance.data.Catalogue
import dev.nerdytech.jellyglance.data.Category
import dev.nerdytech.jellyglance.data.Models
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.PollEffect
import dev.nerdytech.jellyglance.ui.components.ErrorBanner
import dev.nerdytech.jellyglance.ui.components.Poster
import dev.nerdytech.jellyglance.R
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The Arr calendar: everything coming up grouped by day, and past releases still missing a file. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingScreen(vm: AppViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val routes by vm.routes.collectAsStateWithLifecycle()
    val widgetRoute = Catalogue.get("calendar")!!.route
    val watched = listOf(widgetRoute, Catalogue.FULL_CALENDAR)
    val full = routes[Catalogue.FULL_CALENDAR]?.data?.let(Models::fullCalendar)
    val all = full ?: routes[widgetRoute]?.data?.let(Models::calendar)?.items ?: emptyList()
    val (upcoming, missed) = Models.splitReleases(all)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val base = settings.baseUrl
    val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM")

    PollEffect(watched, maxOf(settings.refreshSeconds, 120)) { vm.refresh(it) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.upcoming_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.item_back)) } },
                actions = {
                    // Everything coming up as one calendar file: any calendar app can import the lot at once.
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    if (upcoming.isNotEmpty()) IconButton(onClick = { exportCalendar(ctx, upcoming) }) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.CalendarMonth, stringResource(R.string.upcoming_export_all))
                    }
                },
            )
        },
    ) { pad ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; vm.refresh(watched); refreshing = false } },
            modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        ) {
            val rows = if (tab == 0) upcoming else missed
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize(),
            ) {
                val col = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                routes[widgetRoute]?.takeIf { it.error != null }?.let { st -> item { dev.nerdytech.jellyglance.ui.components.RouteProblem(st, col) } }
                item {
                    SingleChoiceSegmentedButtonRow(col.padding(vertical = 8.dp)) {
                        listOf(stringResource(R.string.upcoming_tab_coming_up, upcoming.size), stringResource(R.string.upcoming_tab_missing, missed.size)).forEachIndexed { i, label ->
                            SegmentedButton(selected = tab == i, onClick = { tab = i }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
                        }
                    }
                }
                if (full == null) item {
                    Text(
                        stringResource(R.string.upcoming_partial_note),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = col.padding(bottom = 8.dp),
                    )
                }
                if (rows.isEmpty()) item {
                    Text(if (tab == 0) stringResource(R.string.upcoming_nothing_scheduled) else stringResource(R.string.upcoming_nothing_missing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = col.padding(top = 24.dp))
                }
                rows.groupBy { it.instant!!.atZone(ZoneId.systemDefault()).toLocalDate() }.forEach { (date, dayRows) ->
                    item(key = "d-$tab-$date") {
                        val rel = dayLabel(dayRows.first().date)
                        val label = date.format(dateFmt)
                        Row(col.padding(top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), date) in -1L..1L) "$rel · $label" else label,
                                style = MaterialTheme.typography.labelLarge, color = Color(Category.CALENDAR.color), modifier = Modifier.weight(1f),
                            )
                            Text("${dayRows.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(dayRows) { r ->
                        Row(col.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Poster(Models.absolute(base, r.posterUrl), 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(r.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (r.subtitle.isNotBlank()) Text(r.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(r.service, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (tab == 0 && r.instant != null) {
                                val ctx = androidx.compose.ui.platform.LocalContext.current
                                androidx.compose.material3.IconButton(onClick = { addToCalendar(ctx, r) }) {
                                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.EventAvailable, stringResource(R.string.upcoming_add_to_calendar), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Opens the phone's calendar app with the release pre-filled (no calendar permission needed). */
private fun addToCalendar(ctx: android.content.Context, r: Models.Release) {
    val start = r.instant?.toEpochMilli() ?: return
    // Release dates from the *arrs are usually whole days.
    val allDay = r.date?.length == 10 || r.date?.endsWith("T00:00:00Z") == true
    val intent = android.content.Intent(android.content.Intent.ACTION_INSERT)
        .setData(android.provider.CalendarContract.Events.CONTENT_URI)
        .putExtra(android.provider.CalendarContract.Events.TITLE, listOf(r.title, r.subtitle).filter { it.isNotBlank() }.joinToString(" · "))
        .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, listOf(r.overview, ctx.getString(R.string.upcoming_event_source, r.service)).filter { it.isNotBlank() }.joinToString("\n\n"))
        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, start + if (allDay) 86_400_000L else 3_600_000L)
        .putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
    runCatching { ctx.startActivity(intent) }.onFailure {
        android.widget.Toast.makeText(ctx, ctx.getString(R.string.upcoming_no_calendar_app), android.widget.Toast.LENGTH_SHORT).show()
    }
}

/**
 * Writes every upcoming release to an .ics file and opens the share sheet, so a calendar app (or
 * Drive, or email) can take them all at once. Whole-day releases become all-day events.
 */
private fun exportCalendar(ctx: android.content.Context, releases: List<Models.Release>) {
    val stamp = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(java.time.ZoneOffset.UTC)
    val day = java.time.format.DateTimeFormatter.BASIC_ISO_DATE
    // RFC 5545 text: escape backslashes, commas, semicolons and newlines.
    fun esc(t: String) = t.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")
    val now = stamp.format(java.time.Instant.now())
    val ics = buildString {
        append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//JellyGlance//Companion//EN\r\nCALSCALE:GREGORIAN\r\n")
        releases.forEach { r ->
            val start = r.instant ?: return@forEach
            val allDay = r.date?.length == 10 || r.date?.endsWith("T00:00:00Z") == true
            val title = listOf(r.title, r.subtitle).filter { it.isNotBlank() }.joinToString(" · ")
            append("BEGIN:VEVENT\r\n")
            append("UID:").append(Integer.toHexString((title + start).hashCode())).append("-").append(start.toEpochMilli()).append("@jellyglance\r\n")
            append("DTSTAMP:").append(now).append("\r\n")
            if (allDay) {
                val d = start.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                append("DTSTART;VALUE=DATE:").append(day.format(d)).append("\r\n")
                append("DTEND;VALUE=DATE:").append(day.format(d.plusDays(1))).append("\r\n")
            } else {
                append("DTSTART:").append(stamp.format(start)).append("\r\n")
                append("DTEND:").append(stamp.format(start.plusSeconds(3600))).append("\r\n")
            }
            append("SUMMARY:").append(esc(title)).append("\r\n")
            val about = listOf(r.overview, ctx.getString(R.string.upcoming_event_source, r.service)).filter { it.isNotBlank() }.joinToString("\n\n")
            append("DESCRIPTION:").append(esc(about)).append("\r\n")
            append("END:VEVENT\r\n")
        }
        append("END:VCALENDAR\r\n")
    }
    val dir = java.io.File(ctx.cacheDir, "calendar").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
    val file = java.io.File(dir, "jellyglance-upcoming.ics").apply { writeText(ics) }
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", file)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/calendar")
        .putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(android.content.Intent.createChooser(send, ctx.getString(R.string.upcoming_export_all))) }
}
