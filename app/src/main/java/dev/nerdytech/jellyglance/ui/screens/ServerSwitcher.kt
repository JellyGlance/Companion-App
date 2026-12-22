package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ServerProfiles
import dev.nerdytech.jellyglance.ui.AppViewModel

/**
 * The saved servers: the current one ticked, tap another to switch (its own sign-in comes with it),
 * remove ones you no longer use, or add another (keeps this one saved and opens setup).
 */
@Composable
fun ServerSwitcherDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var list by remember { mutableStateOf(vm.servers.all()) }
    val current = vm.servers.of(settings).key
    var switching by remember { mutableStateOf<ServerProfiles.Profile?>(null) }
    var removing by remember { mutableStateOf<ServerProfiles.Profile?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Dns, null) },
        title = { Text(stringResource(R.string.servers_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                list.sortedBy { it.host.lowercase() }.forEach { p ->
                    val isCurrent = p.key == current
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = !isCurrent) { switching = p }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (isCurrent) Icons.Rounded.CheckCircle else Icons.Rounded.Dns, null,
                            tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.host, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(
                                when {
                                    isCurrent -> stringResource(R.string.servers_current)
                                    p.sessionUser.isNotBlank() -> stringResource(R.string.servers_signed_in_as, p.sessionUser)
                                    else -> stringResource(R.string.servers_api_key)
                                },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            )
                        }
                        if (!isCurrent) IconButton(onClick = { removing = p }) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.servers_remove_named, p.host))
                        }
                    }
                }
                TextButton(onClick = { onDismiss(); vm.addServer() }, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.servers_add))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.servers_close)) } },
    )

    switching?.let { p ->
        AlertDialog(
            onDismissRequest = { switching = null },
            title = { Text(stringResource(R.string.servers_switch_title, p.host)) },
            text = { Text(stringResource(R.string.servers_switch_text)) },
            confirmButton = { TextButton(onClick = { switching = null; onDismiss(); vm.switchServer(p) }) { Text(stringResource(R.string.servers_switch)) } },
            dismissButton = { TextButton(onClick = { switching = null }) { Text(stringResource(R.string.servers_cancel)) } },
        )
    }
    removing?.let { p ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.servers_remove_title, p.host)) },
            text = { Text(stringResource(R.string.servers_remove_text)) },
            confirmButton = {
                TextButton(onClick = { vm.removeServer(p.key); list = vm.servers.all(); removing = null }) { Text(stringResource(R.string.servers_remove)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.servers_cancel)) } },
        )
    }
}
