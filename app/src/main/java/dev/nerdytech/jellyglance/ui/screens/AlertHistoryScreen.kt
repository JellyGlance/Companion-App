package dev.nerdytech.jellyglance.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.AlertLog
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.ui.theme.Alert
import dev.nerdytech.jellyglance.ui.theme.Good
import dev.nerdytech.jellyglance.ui.theme.Warn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class Kind(@DrawableRes val icon: Int, @StringRes val label: Int, val tint: Color?)

/** The icon, name and colour (null: the theme's primary) for each kind of alert. */
private fun kindOf(kind: String) = when (kind) {
    AlertLog.STREAM -> Kind(R.drawable.ic_np_play, R.string.history_kind_stream, null)
    AlertLog.STREAM_ENDED -> Kind(R.drawable.ic_np_play, R.string.history_kind_stream_ended, Color.Gray)
    AlertLog.TRANSCODE -> Kind(R.drawable.ic_np_transcode, R.string.history_kind_transcode, Warn)
    AlertLog.REQUEST -> Kind(R.drawable.ic_w_inbox, R.string.history_kind_request, null)
    AlertLog.READY -> Kind(R.drawable.ic_nt_check, R.string.history_kind_ready, Good)
    AlertLog.EPISODE -> Kind(R.drawable.ic_w_movie, R.string.history_kind_episode, null)
    AlertLog.SERVER -> Kind(R.drawable.ic_nt_warning, R.string.history_kind_server, Alert)
    AlertLog.SIGN_IN -> Kind(R.drawable.ic_nt_timer, R.string.history_kind_signin, Warn)
    AlertLog.UPDATE -> Kind(R.drawable.ic_nt_update, R.string.history_kind_update, null)
    AlertLog.DIGEST -> Kind(R.drawable.ic_nt_sparkle, R.string.history_kind_digest, null)
    AlertLog.WEEKLY -> Kind(R.drawable.ic_nt_sparkle, R.string.history_kind_weekly, null)
    AlertLog.ACTION -> Kind(R.drawable.ic_nt_check, R.string.history_kind_action, null)
    AlertLog.STORAGE -> Kind(R.drawable.ic_w_health, R.string.history_kind_storage, Warn)
    else -> Kind(R.drawable.ic_nt_warning, R.string.history_kind_other, null)
}

/** "Today", "Yesterday" or the date, for a day heading. */
@Composable
internal fun dayLabel(day: LocalDate): String {
    val today = LocalDate.now()
    return when (day) {
        today -> stringResource(R.string.history_today)
        today.minusDays(1) -> stringResource(R.string.history_yesterday)
        else -> DateTimeFormatter.ofPattern(if (day.year == today.year) "EEEE d MMMM" else "EEEE d MMMM yyyy").format(day)
    }
}

/** Every notification the app has posted, newest first by day; a tap goes where the notification did. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertHistoryScreen(onBack: () -> Unit, open: (AlertLog.Entry) -> Unit) {
    val context = LocalContext.current
    val entries by AlertLog.entries.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { AlertLog.load(context) } }
    val zone = ZoneId.systemDefault()
    val days = remember(entries) { entries.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.toList() }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.history_alerts_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.history_back)) } },
            actions = {
                if (entries.isNotEmpty()) IconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.DeleteSweep, stringResource(R.string.history_clear)) }
            },
        )
    }) { pad ->
        if (entries.isEmpty()) {
            EmptyHistory(Icons.Rounded.NotificationsNone, stringResource(R.string.history_alerts_empty_title), stringResource(R.string.history_alerts_empty_text), Modifier.padding(pad))
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        ) {
            val col = Modifier.widthIn(max = 640.dp).fillMaxWidth()
            item {
                Text(
                    pluralStringResource(R.plurals.history_alerts_count, entries.size, entries.size),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = col,
                )
            }
            days.forEach { (day, list) ->
                item(key = "day-$day") {
                    Text(dayLabel(day), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = col.padding(top = 10.dp))
                }
                items(list) { e -> AlertRow(e, col) { open(e) } }
            }
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.history_clear_title)) },
        text = { Text(stringResource(R.string.history_clear_text)) },
        confirmButton = { TextButton(onClick = { confirm = false; AlertLog.clear(context) }) { Text(stringResource(R.string.history_clear)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.history_cancel)) } },
    )
}

@Composable
private fun AlertRow(e: AlertLog.Entry, modifier: Modifier, onClick: () -> Unit) {
    val k = kindOf(e.kind)
    val tint = k.tint ?: MaterialTheme.colorScheme.primary
    Card(
        onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(painterResource(k.icon), stringResource(k.label), tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(k.label), style = MaterialTheme.typography.labelSmall, color = tint, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(Fields.relative(Instant.ofEpochMilli(e.at)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                if (e.title.isNotBlank()) Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (e.text.isNotBlank()) {
                    Text(e.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A centred icon, heading and line of text for a history screen with nothing in it yet. */
@Composable
internal fun EmptyHistory(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.widthIn(max = 420.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
