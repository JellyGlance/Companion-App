package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nerdytech.jellyglance.data.ManagedRequest
import dev.nerdytech.jellyglance.ui.AppViewModel
import kotlinx.coroutines.launch
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.nerdytech.jellyglance.R

/**
 * From the "Approve all" launcher shortcut: lists every pending request and approves them only
 * once confirmed, then says how it went.
 */
@Composable
fun ApproveAllDialog(vm: AppViewModel, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<ManagedRequest>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching { vm.requestAdmin.queue().requests.filter { it.pending } }
            .onSuccess { pending = it }.onFailure { error = it.message ?: ctx.getString(R.string.requests_load_failed) }
    }
    val list = pending
    AlertDialog(
        onDismissRequest = { if (!working) onDone() },
        title = {
            Text(
                when {
                    result != null -> stringResource(R.string.requests_done)
                    list.isNullOrEmpty() -> stringResource(R.string.widget_requests_name)
                    else -> pluralStringResource(R.plurals.requests_approve_all_title, list.size, list.size)
                },
            )
        },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                when {
                    result != null -> Text(result!!)
                    error != null -> Text(error!!)
                    list == null || working -> CircularProgressIndicator(Modifier.padding(8.dp))
                    list.isEmpty() -> Text(stringResource(R.string.requests_nothing_waiting))
                    else -> list.forEach { r ->
                        Text(
                            stringResource(R.string.requests_item_by, r.title, r.requestedBy.ifBlank { stringResource(R.string.requests_someone) }),
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (result != null || error != null || list.isNullOrEmpty()) TextButton(onClick = onDone) { Text(stringResource(R.string.requests_close)) }
            else Button(enabled = !working, onClick = {
                working = true
                scope.launch {
                    result = runCatching { vm.requestAdmin.bulk("approve", list) }.fold(
                        { b -> if (b.failed == 0) ctx.resources.getQuantityString(R.plurals.requests_approved_count, b.succeeded, b.succeeded) else ctx.getString(R.string.requests_approved_partial, b.succeeded, b.failed) },
                        { ctx.getString(R.string.requests_approve_failed, it.message ?: ctx.getString(R.string.requests_error)) },
                    )
                    working = false
                    dev.nerdytech.jellyglance.work.SyncWorker.runNow(ctx)
                }
            }) { Text(stringResource(R.string.requests_approve_all)) }
        },
        dismissButton = { if (result == null && error == null && !list.isNullOrEmpty()) TextButton(onClick = onDone, enabled = !working) { Text(stringResource(R.string.requests_cancel)) } },
    )
}
