package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.DEFAULT_QUICK_ACTIONS
import dev.nerdytech.jellyglance.ui.AppViewModel

/** A built-in Quick action: its key in settings, label, icon, and whether it changes the server. */
private data class Builtin(val key: String, val label: Int, val icon: ImageVector, val writes: Boolean)

private val BUILTINS = listOf(
    Builtin("sync", R.string.home_sync_jellyfin, Icons.Rounded.Sync, true),
    Builtin("test", R.string.home_test_integrations, Icons.Rounded.Hub, true),
    Builtin("backup", R.string.home_run_backup, Icons.Rounded.Backup, true),
    Builtin("scan", R.string.quick_scan_libraries, Icons.Rounded.VideoLibrary, true),
    Builtin("requests", R.string.home_open_requests, Icons.Rounded.Inbox, false),
    Builtin("streams", R.string.quick_open_streams, Icons.Rounded.PlayCircle, false),
)

/** A pinned Jellyfin task is stored as "job:<id>|<name>". */
internal fun jobKey(id: String, name: String) = "job:$id|$name"

/**
 * The admin's own shortcut buttons: the built-ins they picked plus any Jellyfin scheduled task
 * pinned from Admin > Jobs. Edit picks which show. Read-only mode leaves only the ones that open screens.
 */
@Composable
fun QuickActionsCard(
    vm: AppViewModel, modifier: Modifier, run: (String, suspend () -> Result<Unit>) -> Unit,
    onRequests: () -> Unit, onStreams: () -> Unit,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf(false) }

    data class Shown(val label: String, val icon: ImageVector, val onClick: () -> Unit)
    val shown = settings.quickActions.mapNotNull { key ->
        if (key.startsWith("job:")) {
            if (settings.readOnly) return@mapNotNull null
            val id = key.removePrefix("job:").substringBefore('|')
            val name = key.substringAfter('|', id)
            Shown(name, Icons.Rounded.Schedule) { run(ctx.getString(R.string.admin_started, name)) { runCatching { vm.parity.runJellyfinJob(id) } } }
        } else {
            val b = BUILTINS.firstOrNull { it.key == key } ?: return@mapNotNull null
            if (b.writes && settings.readOnly) return@mapNotNull null
            Shown(ctx.getString(b.label), b.icon) {
                when (key) {
                    "sync" -> run(ctx.getString(R.string.home_snack_sync_started)) { runCatching { vm.insights.syncJellyfin() } }
                    "test" -> run(ctx.getString(R.string.home_snack_testing_integrations)) { runCatching { vm.admin.testAllIntegrations() } }
                    "backup" -> run(ctx.getString(R.string.home_snack_backup_started)) { runCatching { vm.admin.backupNow() } }
                    "scan" -> run(ctx.getString(R.string.quick_scan_started)) { runCatching { vm.parity.scanLibraries() } }
                    "requests" -> onRequests()
                    "streams" -> onStreams()
                }
            }
        }
    }

    Card(modifier, shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_quick_actions), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { editing = true }) { Icon(Icons.Rounded.Edit, stringResource(R.string.quick_edit)) }
            }
            Column(Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shown.isEmpty()) Text(stringResource(R.string.quick_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                shown.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { a ->
                            FilledTonalButton(onClick = a.onClick, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)) {
                                Icon(a.icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (editing) {
        var picked by remember { mutableStateOf(settings.quickActions) }
        val jobs = picked.filter { it.startsWith("job:") }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.quick_edit_title)) },
            text = {
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                    fun toggle(key: String) { picked = if (key in picked) picked - key else picked + key }
                    BUILTINS.forEach { b ->
                        Row(Modifier.fillMaxWidth().clickable { toggle(b.key) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(b.key in picked, { toggle(b.key) })
                            Icon(b.icon, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(b.label))
                        }
                    }
                    if (jobs.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.quick_pinned_jobs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        jobs.forEach { k ->
                            Row(Modifier.fillMaxWidth().clickable { toggle(k) }, verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(true, { toggle(k) })
                                Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(k.substringAfter('|'))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.quick_pin_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    // Built-ins keep the order they're listed in; pinned tasks follow in the order they were pinned.
                    val order = BUILTINS.map { it.key }
                    val keep = picked.filter { it in order }.sortedBy { order.indexOf(it) } + picked.filter { it.startsWith("job:") }
                    vm.updateSettings { it.copy(quickActions = keep) }
                    editing = false
                }) { Text(stringResource(R.string.quick_save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { picked = DEFAULT_QUICK_ACTIONS }) { Text(stringResource(R.string.settings_reset_default)) }
                    TextButton(onClick = { editing = false }) { Text(stringResource(R.string.servers_cancel)) }
                }
            },
        )
    }
}
