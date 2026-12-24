package dev.nerdytech.jellyglance.ui.screens

import android.content.Intent
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.outlined.PushPin as PushPinOutline
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Webhook
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Language
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import android.content.Context
import dev.nerdytech.jellyglance.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.components.MiniProgress
import dev.nerdytech.jellyglance.ui.components.Pill
import dev.nerdytech.jellyglance.ui.theme.Alert
import dev.nerdytech.jellyglance.ui.theme.Good
import dev.nerdytech.jellyglance.ui.theme.Warn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private data class Section(val key: String, @StringRes val title: Int, @StringRes val about: Int, val icon: ImageVector)

/** How the hub groups [SECTIONS], so the list reads as a few short blocks instead of one long one. */
private val GROUPS = listOf(
    R.string.admin_group_server to listOf("tasks", "jobs", "logs", "backups", "monitor"),
    R.string.admin_group_media to listOf("downloads", "libraries", "repair", "issues"),
    R.string.admin_group_people to listOf("invites", "devices"),
    R.string.admin_group_connections to listOf("integrations", "webhooks", "plugins", "keys", "web"),
)

private val SECTIONS = listOf(
    Section("tasks", R.string.admin_section_tasks, R.string.admin_section_tasks_about, Icons.Rounded.Schedule),
    Section("downloads", R.string.downloads, R.string.admin_section_downloads_about, Icons.Rounded.Download),
    Section("webhooks", R.string.webhooks, R.string.admin_section_webhooks_about, Icons.Rounded.Webhook),
    Section("integrations", R.string.integrations, R.string.admin_section_integrations_about, Icons.Rounded.Hub),
    Section("backups", R.string.backups, R.string.admin_section_backups_about, Icons.Rounded.Backup),
    Section("invites", R.string.admin_section_invites, R.string.admin_section_invites_about, Icons.Rounded.PersonAdd),
    Section("devices", R.string.admin_section_devices, R.string.admin_section_devices_about, Icons.Rounded.Devices),
    Section("plugins", R.string.admin_section_plugins, R.string.admin_section_plugins_about, Icons.Rounded.Extension),
    Section("repair", R.string.admin_section_repair, R.string.admin_section_repair_about, Icons.Rounded.Build),
    Section("issues", R.string.admin_section_issues, R.string.admin_section_issues_about, Icons.Rounded.ReportProblem),
    Section("jobs", R.string.admin_section_jobs, R.string.admin_section_jobs_about, Icons.Rounded.Alarm),
    Section("logs", R.string.admin_section_logs, R.string.admin_section_logs_about, Icons.AutoMirrored.Rounded.Article),
    Section("keys", R.string.admin_section_keys, R.string.admin_section_keys_about, Icons.Rounded.Key),
    Section("libraries", R.string.admin_section_libraries, R.string.admin_section_libraries_about, Icons.Rounded.VideoLibrary),
    Section("monitor", R.string.admin_section_monitor, R.string.admin_section_monitor_about, Icons.Rounded.Speed),
    Section("web", R.string.admin_section_web, R.string.admin_section_web_about, Icons.Rounded.Language),
)

/** Entry point for server administration. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(vm: AppViewModel, open: (String) -> Unit, onBack: (() -> Unit)?, openRoute: (String) -> Unit = {}) {
    Scaffold(topBar = {
        TopAppBar(
            title = { if (onBack == null) BrandTitle(stringResource(R.string.tab_admin)) else Text(stringResource(R.string.admin_server_admin)) },
            navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.admin_back)) } },
        )
    }) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        ) {
            // The slim strip from Home; the full project card (links, docs) is on About.
            item { BrandStrip(vm, Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
            item {
                // Shortcuts to the other admin areas that live outside this hub.
                Row(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        Triple(R.string.admin_request_rules, "request-rules", Icons.Rounded.Rule),
                        Triple(R.string.users, "users", Icons.Rounded.People),
                        Triple(R.string.libraries, "libraries", Icons.Rounded.VideoLibrary),
                        Triple(R.string.statistics, "statistics", Icons.Rounded.Insights),
                        Triple(R.string.admin_transcodes, "transcodes", Icons.Rounded.Memory),
                        Triple(R.string.history_alerts_title, "alert-history", Icons.Rounded.NotificationsActive),
                        Triple(R.string.history_health_title, "health-history", Icons.Rounded.MonitorHeart),
                    ).forEach { (label, route, icon) ->
                        androidx.compose.material3.AssistChip(
                            onClick = { openRoute(route) }, label = { Text(stringResource(label)) },
                            leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
                        )
                    }
                }
            }
            GROUPS.forEach { (title, keys) ->
                val list = keys.mapNotNull { k -> SECTIONS.firstOrNull { it.key == k } }
                item(key = "g-$title") {
                    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                        Text(
                            stringResource(title).uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
                        )
                        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            list.forEachIndexed { i, s ->
                                if (i > 0) androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 54.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                Row(Modifier.fillMaxWidth().clickable { open(s.key) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(s.icon, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(s.title), style = MaterialTheme.typography.titleSmall)
                                        Text(stringResource(s.about), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            item { CommunityFooter(Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
        }
    }
}

/** Confirmation for anything that deletes or removes. */
private data class Confirm(val title: String, val text: String, val action: String, val run: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSectionScreen(vm: AppViewModel, key: String, onBack: () -> Unit) {
    val section = SECTIONS.firstOrNull { it.key == key } ?: return
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var reload by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val context = LocalContext.current

    /** Runs a server action, reports it, then reloads the section. */
    fun act(done: String, block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }
                .onSuccess { snackbar.showSnackbar(done); reload++ }
                .onFailure { e -> snackbar.showSnackbar((e as? ApiException)?.let { it.detail.ifBlank { it.kind.message } } ?: e.message ?: context.getString(R.string.admin_failed)) }
        }
    }
    val ctx = Ctx(vm, scope, context, ::act) { confirm = it }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(section.title)) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.admin_back)) } }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        PullToRefreshBox(
            isRefreshing = refreshing, onRefresh = { refreshing = true; reload++; refreshing = false },
            modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        ) {
            when (key) {
                "tasks" -> Tasks(ctx, reload)
                "downloads" -> Downloads(ctx, reload)
                "webhooks" -> Webhooks(ctx, reload)
                "integrations" -> Integrations(ctx, reload)
                "backups" -> Backups(ctx, reload)
                "invites" -> Invites(ctx, reload)
                "devices" -> Devices(ctx, reload)
                "plugins" -> Plugins(ctx, reload)
                "repair" -> Repair(ctx, reload)
                "issues" -> Issues(ctx, reload)
                "jobs" -> Jobs(ctx, reload)
                "logs" -> Logs(ctx, reload)
                "keys" -> Keys(ctx, reload)
                "libraries" -> Libraries(ctx, reload)
                "monitor" -> Monitor(ctx, reload)
                "web" -> WebOnly(ctx)
            }
        }
    }
    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(c.title) }, text = { Text(c.text) },
            confirmButton = { TextButton(onClick = { confirm = null; c.run() }) { Text(c.action, color = Alert) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.admin_cancel)) } },
        )
    }
}

private class Ctx(
    val vm: AppViewModel, val scope: CoroutineScope, val context: Context,
    val act: (String, suspend () -> Unit) -> Unit, val confirm: (Confirm) -> Unit,
) {
    /** Resolves a string outside composition (snackbar text, confirm dialogs). */
    fun s(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)
}

/** Loads [load] whenever [reload] changes and lays the result out in a centred list. */
@Composable
private fun <T> Loaded(reload: Int, load: suspend () -> T, content: LazyListScope.(T) -> Unit) {
    var data by remember { mutableStateOf<T?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reload) {
        runCatching { load() }.onSuccess { data = it; error = null }
            .onFailure { error = (it as? ApiException)?.let { e -> e.detail.ifBlank { e.kind.message } } ?: it.message }
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize(),
    ) {
        error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) } }
        val d = data
        if (d == null) { if (error == null) item { dev.nerdytech.jellyglance.ui.components.JellyLoading(Modifier.padding(32.dp)) } } else content(d)
    }
}

@Composable
private fun Row2(title: String, subtitle: String = "", trailing: @Composable () -> Unit = {}, leading: (@Composable () -> Unit)? = null, body: @Composable () -> Unit = {}) {
    Card(
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                trailing()
            }
            body()
        }
    }
}

private fun LazyListScope.empty(@StringRes text: Int) = item {
    Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
}

// ------------------------------------------------------------------ sections

@Composable
private fun Tasks(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.admin.taskRuns() }) { runs ->
        items(c.vm.admin.tasks, key = { it.key }) { t ->
            val last = runs.firstOrNull { it.name.equals(t.name, true) || it.name.contains(t.name.substringBefore(' '), true) }
            Row2(
                t.name,
                listOfNotNull(t.about, last?.let { stringResource(R.string.admin_last, "${it.result.ifBlank { stringResource(R.string.admin_ran) }} ${it.ranAt?.let { a -> Fields.formatString(a) } ?: ""}".trim()) }).joinToString("\n"),
                trailing = {
                    FilledTonalButton(onClick = { c.act(c.s(R.string.admin_started, t.name)) { c.vm.admin.startTask(t.key) } }) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.admin_run))
                    }
                },
            )
        }
    }
}

@Composable
private fun Downloads(c: Ctx, reload: Int) {
    var adding by remember { mutableStateOf(false) }
    Loaded(reload, { c.vm.admin.downloads() }) { (clients, items) ->
        item {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    clients.map { stringResource(R.string.admin_name_value, it.name, if (it.connected) stringResource(R.string.admin_online) else it.message) }
                        .joinToString(" · ").ifBlank { stringResource(R.string.admin_no_download_clients) },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
                if (clients.any { it.connected }) FilledTonalButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text(stringResource(R.string.admin_add)) }
            }
            if (adding) AddDownload(c, clients.filter { it.connected }) { adding = false }
        }
        if (items.isEmpty()) empty(R.string.admin_queue_empty)
        items(items, key = { it.id }) { d ->
            Row2(
                d.name,
                listOf(d.client, d.state, d.size).filter { it.isNotBlank() }.joinToString(" · "),
                trailing = {
                    if (!d.done) IconButton(onClick = { c.act(c.s(if (d.paused) R.string.admin_resumed else R.string.admin_paused)) { c.vm.admin.pause(d.id, !d.paused) } }) {
                        Icon(if (d.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, stringResource(if (d.paused) R.string.admin_resume else R.string.admin_pause))
                    }
                    IconButton(onClick = {
                        c.confirm(Confirm(c.s(R.string.admin_remove_download_title), c.s(R.string.admin_remove_download_text, d.name, d.client), c.s(R.string.admin_remove)) {
                            c.act(c.s(R.string.admin_removed)) { c.vm.admin.remove(d.id, false) }
                        })
                    }) { Icon(Icons.Rounded.Delete, stringResource(R.string.admin_remove)) }
                },
            ) {
                Spacer(Modifier.height(8.dp))
                MiniProgress(d.progress / 100f, if (d.error.isNotBlank()) Alert else MaterialTheme.colorScheme.primary)
                Text(
                    listOfNotNull(
                        "${d.progress}%",
                        d.down.takeIf { it.isNotBlank() && !it.startsWith("0") }?.let { "↓ $it" },
                        d.eta?.let { stringResource(R.string.admin_time_left, Fields.fmtDuration(it.toDouble())) },
                        if (d.seeds + d.peers > 0) stringResource(R.string.admin_seeds_peers, d.seeds, d.peers) else null,
                        d.error.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = if (d.error.isNotBlank()) Alert else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AddDownload(c: Ctx, clients: List<dev.nerdytech.jellyglance.data.DownloadClient>, onDone: () -> Unit) {
    var value by remember { mutableStateOf("") }
    var client by remember { mutableStateOf(clients.firstOrNull()) }
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 8.dp)) {
        OutlinedTextField(value, { value = it }, label = { Text(stringResource(R.string.admin_magnet_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (clients.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            clients.forEach { cl -> FilterChip(selected = client == cl, onClick = { client = cl }, label = { Text(cl.name) }) }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val cl = client ?: return@Button
                c.act(c.s(R.string.admin_sent_to, cl.name)) { c.vm.admin.add(cl, value) }
                onDone()
            }, enabled = value.startsWith("magnet:") || value.startsWith("http")) { Text(stringResource(R.string.admin_add_download)) }
            TextButton(onClick = onDone) { Text(stringResource(R.string.admin_cancel)) }
        }
    }
}

@Composable
private fun Webhooks(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.admin.webhooks() }) { hooks ->
        if (hooks.isEmpty()) empty(R.string.admin_no_webhooks)
        items(hooks, key = { it.id }) { w ->
            Row2(
                w.name.ifBlank { stringResource(R.string.admin_webhook_fallback, w.id) },
                listOf(w.type.replaceFirstChar { it.uppercase() }, w.trigger.replace('_', ' '), w.event.replace('_', ' ')).filter { it.isNotBlank() }.joinToString(" · "),
                trailing = { Switch(checked = w.enabled, onCheckedChange = { on -> c.act(c.s(if (on) R.string.admin_enabled else R.string.admin_disabled)) { c.vm.admin.setWebhookEnabled(w, on) } }) },
            ) {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { c.act(c.s(R.string.admin_test_sent_to, w.name)) { c.vm.admin.testWebhook(w.id) } }) { Text(stringResource(R.string.admin_send_test)) }
                    TextButton(onClick = {
                        c.confirm(Confirm(c.s(R.string.admin_delete_webhook_title), c.s(R.string.admin_delete_webhook_text, w.name), c.s(R.string.delete)) {
                            c.act(c.s(R.string.admin_deleted)) { c.vm.admin.deleteWebhook(w.id) }
                        })
                    }) { Text(stringResource(R.string.delete), color = Alert) }
                }
            }
        }
    }
}

@Composable
private fun Integrations(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.admin.health() }) { services ->
        item {
            FilledTonalButton(onClick = { c.act(c.s(R.string.admin_testing_integrations)) { c.vm.admin.testAllIntegrations() } }, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.admin_test_all_integrations))
            }
        }
        if (services.isEmpty()) empty(R.string.admin_no_integrations)
        items(services) { s ->
            Row2(
                s.name, if (s.issues.isEmpty()) stringResource(R.string.admin_no_issues) else s.issues.take(4).joinToString("\n"),
                trailing = { Icon(if (s.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null, tint = if (s.ok) Good else Alert) },
            )
        }
    }
}

@Composable
private fun Backups(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.admin.backups() }) { files ->
        item {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                Button(onClick = { c.act(c.s(R.string.admin_backup_started)) { c.vm.admin.backupNow() } }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.admin_back_up_now)) }
                Text(
                    stringResource(R.string.admin_restore_hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        if (files.isEmpty()) empty(R.string.admin_no_backups)
        items(files, key = { it.name }) { f ->
            Row2(
                f.name, listOfNotNull(f.created?.let { Fields.formatString(it) }, Fields.fmtBytes(f.size)).joinToString(" · "),
                trailing = {
                    IconButton(onClick = {
                        c.confirm(Confirm(c.s(R.string.admin_delete_backup_title), c.s(R.string.admin_delete_backup_text, f.name), c.s(R.string.delete)) {
                            c.act(c.s(R.string.admin_deleted)) { c.vm.admin.deleteBackup(f.name) }
                        })
                    }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                },
            )
        }
    }
}

@Composable
private fun Invites(c: Ctx, reload: Int) {
    val ctx = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    Loaded(reload, { c.vm.admin.wizarr() }) { (invites, servers) ->
        item {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                if (!creating) Button(onClick = { creating = true }, enabled = servers.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.admin_new_invite))
                } else NewInvite(c, servers) { creating = false }
            }
        }
        if (invites.isEmpty()) empty(R.string.admin_no_invites)
        items(invites, key = { it.id.ifBlank { it.code } }) { i ->
            val used = i.status.equals("used", true)
            val shareTitle = stringResource(R.string.admin_share_invite)
            Row2(
                i.code.ifBlank { stringResource(R.string.admin_invite_fallback) },
                listOfNotNull(
                    i.servers.joinToString(", ").takeIf { it.isNotBlank() },
                    if (used) stringResource(R.string.admin_used_by, i.usedBy.ifBlank { stringResource(R.string.admin_someone) })
                    else i.expires?.let { stringResource(R.string.admin_expires, Fields.formatString(it)) } ?: stringResource(R.string.admin_never_expires),
                ).joinToString(" · "),
                trailing = {
                    Pill(i.status.replaceFirstChar { it.uppercase() }, if (used) MaterialTheme.colorScheme.onSurfaceVariant else Good)
                    if (!used && i.url.isNotBlank()) IconButton(onClick = {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, i.url), shareTitle))
                    }) { Icon(Icons.Rounded.Share, stringResource(R.string.admin_share)) }
                    IconButton(onClick = {
                        c.confirm(Confirm(c.s(R.string.admin_delete_invite_title), c.s(R.string.admin_delete_invite_text, i.code), c.s(R.string.delete)) { c.act(c.s(R.string.admin_deleted)) { c.vm.admin.deleteInvite(i.id) } })
                    }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                },
            )
        }
    }
}

@Composable
private fun NewInvite(c: Ctx, servers: List<dev.nerdytech.jellyglance.data.WizarrServer>, onDone: () -> Unit) {
    var chosen by remember { mutableStateOf(servers.map { it.id }.toSet()) }
    var days by remember { mutableStateOf<Int?>(7) }
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp)) {
            Text(stringResource(R.string.admin_new_wizarr_invite), style = MaterialTheme.typography.titleSmall)
            servers.forEach { s ->
                Row(Modifier.fillMaxWidth().clickable { chosen = if (s.id in chosen) chosen - s.id else chosen + s.id }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = s.id in chosen, onCheckedChange = null); Text(s.name)
                }
            }
            Text(stringResource(R.string.admin_link_expires), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 7, 30, null).forEach { d -> FilterChip(selected = days == d, onClick = { days = d }, label = { Text(d?.let { pluralStringResource(R.plurals.admin_days, it, it) } ?: stringResource(R.string.admin_never)) }) }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { c.act(c.s(R.string.admin_invite_created)) { c.vm.admin.createInvite(chosen.toList(), days) }; onDone() }, enabled = chosen.isNotEmpty()) { Text(stringResource(R.string.admin_create)) }
                TextButton(onClick = onDone) { Text(stringResource(R.string.admin_cancel)) }
            }
        }
    }
}

@Composable
private fun Devices(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.admin.devices() }) { list ->
        if (list.isEmpty()) empty(R.string.admin_no_devices)
        items(list.size) { i ->
            val d = list[i]
            Row2(
                d.name, listOf(d.app, d.user, d.lastActive?.let { Fields.formatString(it) } ?: "").filter { it.isNotBlank() }.joinToString(" · "),
                leading = {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        dev.nerdytech.jellyglance.ui.components.DeviceIcon(d.app, d.name, 26.dp)
                    }
                },
            )
        }
    }
}

@Composable
private fun Plugins(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.admin.plugins() }) { list ->
        if (list.isEmpty()) empty(R.string.admin_no_plugins)
        items(list.size) { i ->
            val p = list[i]
            Row2(p.name, listOf(p.version, p.status).filter { it.isNotBlank() }.joinToString(" · "),
                trailing = { if (p.status.isNotBlank()) Pill(p.status, if (p.status.equals("Active", true)) Good else Warn) })
        }
    }
}


private val REPAIR_LABELS = listOf(
    "missingPosters" to R.string.admin_repair_missing_posters, "missingLogos" to R.string.admin_repair_missing_logos,
    "missingRuntime" to R.string.admin_repair_missing_runtime, "emptySeries" to R.string.admin_repair_empty_series,
    "taskFailures" to R.string.admin_repair_task_failures, "transcodeClients" to R.string.admin_repair_transcode_clients,
    "failedStarts" to R.string.admin_repair_failed_starts, "unmatchedImports" to R.string.admin_repair_unmatched_imports,
    "orphanedActivity" to R.string.admin_repair_orphaned_activity,
)

@Composable
private fun Repair(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.parity.repair() }) { r ->
        item {
            val total = r.counts.values.sum()
            Row2(
                pluralStringResource(R.plurals.admin_repair_attention, total, Fields.fmtNum(total.toDouble())),
                stringResource(R.string.admin_checked, r.checkedAt?.let { Fields.formatString(it) } ?: stringResource(R.string.admin_just_now)),
                trailing = {
                    FilledTonalButton(onClick = { c.act(c.s(R.string.admin_scan_started)) { c.vm.parity.scanLibraries() } }) { Text(stringResource(R.string.admin_scan_libraries)) }
                },
            )
        }
        REPAIR_LABELS.forEach { (k, label) ->
            val n = r.counts[k] ?: return@forEach
            val samples = r.samples[k].orEmpty()
            item(key = k) {
                var open by remember { mutableStateOf(false) }
                Row2(
                    stringResource(label), if (samples.isEmpty()) "" else if (open) stringResource(R.string.admin_hide_examples) else stringResource(R.string.admin_show_examples),
                    trailing = { Pill(Fields.fmtNum(n.toDouble()), if (n == 0) Good else Warn) },
                ) {
                    if (samples.isNotEmpty()) Column(Modifier.fillMaxWidth().clickable { open = !open }) {
                        if (open) samples.forEach { m ->
                            val name = (m["Name"] ?: m["DeviceName"] ?: m["Client"])?.toString().orEmpty()
                            val extra = listOfNotNull(
                                (m["Type"] as? String), (m["ProductionYear"] as? Double)?.toInt()?.toString(),
                                (m["Client"] as? String)?.takeIf { m["DeviceName"] != null },
                                (m["Transcodes"] as? Double)?.let { t -> stringResource(R.string.admin_plays_transcoded, t.toInt(), ((m["Plays"] as? Double)?.toInt() ?: "?").toString()) },
                                (m["Result"] as? String), (m["TimeRun"] as? String)?.let { Fields.formatString(it) },
                            ).joinToString(" · ")
                            Text("• $name" + if (extra.isNotBlank()) "  ($extra)" else "", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Issues(c: Ctx, reload: Int) {
    var replying by remember { mutableStateOf<dev.nerdytech.jellyglance.data.SeerrIssue?>(null) }
    var showResolved by remember { mutableStateOf(false) }
    Loaded(reload, { c.vm.parity.issues() }) { list ->
        item {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.admin_issues_counts, list.count { it.open }, list.count { !it.open }), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { showResolved = !showResolved }) { Text(stringResource(if (showResolved) R.string.admin_hide_resolved else R.string.admin_show_resolved)) }
            }
        }
        val shown = list.filter { showResolved || it.open }
        if (shown.isEmpty()) empty(if (list.isEmpty()) R.string.admin_no_issues_reported else R.string.admin_no_open_issues)
        items(shown.size) { i ->
            val it = shown[i]
            val where = listOfNotNull(it.type.ifBlank { null }, if (it.season > 0) "S${it.season}" + (if (it.episode > 0) "E${it.episode}" else "") else null).joinToString(" · ")
            Row2(
                it.title, listOfNotNull(where.ifBlank { null }, stringResource(R.string.admin_issue_by, it.createdBy.ifBlank { stringResource(R.string.admin_someone) }), it.createdAt?.let { d -> Fields.formatString(d) }).joinToString(" · ") +
                    (if (it.message.isNotBlank()) "\n“${it.message}”" else ""),
                trailing = { Pill(it.status, if (it.open) Warn else Good) },
            ) {
                if (it.comments.size > 1) Column(Modifier.padding(top = 6.dp)) {
                    it.comments.drop(1).takeLast(3).forEach { (who, msg) ->
                        Text(stringResource(R.string.admin_name_value, who.ifBlank { stringResource(R.string.admin_reply_fallback) }, msg), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (it.open) FilledTonalButton(onClick = { c.act(c.s(R.string.admin_resolved_title, it.title)) { c.vm.parity.issueAction(it, "resolve") } }) { Text(stringResource(R.string.admin_resolve)) }
                    else OutlinedButton(onClick = { c.act(c.s(R.string.admin_reopened_title, it.title)) { c.vm.parity.issueAction(it, "reopen") } }) { Text(stringResource(R.string.admin_reopen)) }
                    OutlinedButton(onClick = { replying = it }) { Text(stringResource(R.string.admin_reply)) }
                    TextButton(onClick = {
                        c.confirm(Confirm(c.s(R.string.admin_delete_issue_title), c.s(R.string.admin_delete_issue_text, it.source), c.s(R.string.delete)) {
                            c.act(c.s(R.string.admin_deleted)) { c.vm.parity.issueAction(it, "delete") }
                        })
                    }) { Text(stringResource(R.string.delete), color = Alert) }
                }
            }
        }
    }
    replying?.let { i ->
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { replying = null },
            title = { Text(stringResource(R.string.admin_reply_on, i.title)) },
            text = { androidx.compose.material3.OutlinedTextField(text, { text = it }, minLines = 3, placeholder = { Text(stringResource(R.string.admin_reply_placeholder, i.createdBy.ifBlank { stringResource(R.string.admin_the_reporter) }, i.source)) }) },
            confirmButton = { TextButton(onClick = { replying = null; c.act(c.s(R.string.admin_reply_sent)) { c.vm.parity.issueAction(i, "comment", text.trim()) } }, enabled = text.isNotBlank()) { Text(stringResource(R.string.admin_send)) } },
            dismissButton = { TextButton(onClick = { replying = null }) { Text(stringResource(R.string.admin_cancel)) } },
        )
    }
}

@Composable
private fun Jobs(c: Ctx, reload: Int) {
    val settingsNow by c.vm.settings.collectAsStateWithLifecycle()
    Loaded(reload, { c.vm.parity.jellyfinJobs() }) { jobs ->
        jobs.groupBy { it.category }.forEach { (cat, list) ->
            item(key = "h-$cat") { Text(cat.ifBlank { stringResource(R.string.admin_other) }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 8.dp)) }
            items(list.size, key = { list[it].id }) { i ->
                val j = list[i]
                val running = j.state.equals("Running", true)
                Row2(
                    j.name,
                    listOfNotNull(
                        j.about.ifBlank { null },
                        listOfNotNull(
                            j.lastStatus.ifBlank { null }?.let { s -> stringResource(R.string.admin_last, s) }, j.lastEnd?.let { Fields.formatString(it) },
                            j.everyHours?.let { h -> if (h >= 24) stringResource(R.string.admin_every_days, (h / 24).toInt()) else stringResource(R.string.admin_every_hours, h.toInt()) },
                        ).joinToString(" · ").ifBlank { null },
                    ).joinToString("\n"),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Pin it to the home screen's Quick actions.
                            val key = jobKey(j.id, j.name)
                            val pinned = settingsNow.quickActions.any { it.startsWith("job:${j.id}|") }
                            IconButton(onClick = {
                                c.vm.updateSettings { s -> s.copy(quickActions = if (pinned) s.quickActions.filterNot { it.startsWith("job:${j.id}|") } else s.quickActions + key) }
                            }) {
                                Icon(
                                    if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPinOutline,
                                    stringResource(if (pinned) R.string.quick_unpin_job else R.string.quick_pin_job, j.name),
                                    tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (running) Pill(stringResource(R.string.admin_running), Good)
                            else FilledTonalButton(onClick = { c.act(c.s(R.string.admin_started, j.name)) { c.vm.parity.runJellyfinJob(j.id) } }) {
                                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.admin_run))
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun Logs(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.parity.logs() }) { logs ->
        if (logs.isEmpty()) empty(R.string.admin_no_task_logs)
        items(logs.size, key = { logs[it].id }) { i ->
            val l = logs[i]
            var open by remember { mutableStateOf(false) }
            val failed = l.result.contains("fail", true) || l.lines.any { it.first.equals("red", true) }
            Row2(
                l.name, listOfNotNull(l.trigger.ifBlank { null }, l.ranAt?.let { Fields.formatString(it) }, "${l.seconds}s").joinToString(" · "),
                trailing = { Pill(if (failed) stringResource(R.string.admin_failed) else l.result.ifBlank { stringResource(R.string.admin_done) }, if (failed) Alert else Good) },
            ) {
                Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(top = 4.dp)) {
                    if (!open) Text(pluralStringResource(R.plurals.admin_log_lines, l.lines.size, l.lines.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else l.lines.forEach { (color, msg) ->
                        Text(
                            msg, style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                            color = when (color.lowercase()) { "red", "crimson" -> Alert; "yellow", "orange" -> Warn; "lawngreen", "green" -> Good; else -> MaterialTheme.colorScheme.onSurface },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Keys(c: Ctx, reload: Int) {
    var creating by remember { mutableStateOf(false) }
    var created by remember { mutableStateOf<String?>(null) }
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    Loaded(reload, { c.vm.parity.apiKeys() }) { keys ->
        item {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.admin_keys_hint), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = { creating = true }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text(stringResource(R.string.admin_new_key)) }
            }
        }
        items(keys.size, key = { keys[it].key }) { i ->
            val k = keys[i]
            Row2(
                k.name.ifBlank { stringResource(R.string.admin_unnamed_key) },
                listOfNotNull("••••" + k.key.takeLast(4), k.scope.ifBlank { null }, stringResource(R.string.admin_last_used, k.lastUsed?.let { Fields.formatString(it) } ?: stringResource(R.string.admin_never_lower))).joinToString(" · "),
                trailing = {
                    TextButton(onClick = {
                        c.confirm(Confirm(c.s(R.string.admin_revoke_title, k.name.ifBlank { c.s(R.string.admin_this_key) }), c.s(R.string.admin_revoke_text), c.s(R.string.admin_revoke)) {
                            c.act(c.s(R.string.admin_key_revoked)) { c.vm.parity.deleteApiKey(k.key) }
                        })
                    }) { Text(stringResource(R.string.admin_revoke), color = Alert) }
                },
            )
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        var scope by remember { mutableStateOf("widgets") }
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text(stringResource(R.string.admin_new_api_key)) },
            text = {
                Column {
                    androidx.compose.material3.OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.admin_name)) }, singleLine = true)
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.admin_access), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("widgets" to R.string.admin_widgets_only, "full" to R.string.admin_full_access).forEach { (v, l) ->
                            androidx.compose.material3.FilterChip(selected = scope == v, onClick = { scope = v }, label = { Text(stringResource(l)) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    creating = false
                    c.scope.launch {
                        runCatching {
                            val before = c.vm.parity.apiKeys().map { it.key }.toSet()
                            c.vm.parity.createApiKey(name.trim(), scope).firstOrNull { it.key !in before }
                        }.onSuccess { k -> created = k?.key; c.act(c.s(R.string.admin_key_created)) {} }
                            .onFailure { c.act("") { throw it } }
                    }
                }, enabled = name.isNotBlank()) { Text(stringResource(R.string.admin_create)) }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text(stringResource(R.string.admin_cancel)) } },
        )
    }
    created?.let { key ->
        AlertDialog(
            onDismissRequest = { created = null },
            title = { Text(stringResource(R.string.admin_your_new_key)) },
            text = { Text(stringResource(R.string.admin_new_key_text)) },
            confirmButton = { TextButton(onClick = { clip.setText(androidx.compose.ui.text.AnnotatedString(key)); created = null }) { Text(stringResource(R.string.admin_copy_key)) } },
            dismissButton = { TextButton(onClick = { created = null }) { Text(stringResource(R.string.admin_close)) } },
        )
    }
}

@Composable
private fun Libraries(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.parity.libraries() }) { libs ->
        item { Text(stringResource(R.string.admin_libraries_hint), style = MaterialTheme.typography.bodySmall, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) }
        items(libs.size, key = { libs[it].id }) { i ->
            val l = libs[i]
            Row2(l.name, when (l.type.lowercase()) {
                "tvshows" -> stringResource(R.string.admin_lib_tv_shows); "movies" -> stringResource(R.string.movies)
                "music" -> stringResource(R.string.admin_lib_music); "books" -> stringResource(R.string.admin_lib_books)
                "homevideos" -> stringResource(R.string.admin_lib_home_videos); "boxsets" -> stringResource(R.string.admin_lib_collections)
                "musicvideos" -> stringResource(R.string.admin_lib_music_videos); "playlists" -> stringResource(R.string.admin_lib_playlists)
                else -> l.type.replaceFirstChar { it.uppercase() }
            }, trailing = {
                Switch(l.tracked, { c.act(c.s(if (l.tracked) R.string.admin_lib_untracked else R.string.admin_lib_tracking, l.name)) { c.vm.parity.toggleLibrary(l.id) } })
            })
        }
    }
}

@Composable
private fun Monitor(c: Ctx, reload: Int) {
    Loaded(reload, { c.vm.parity.monitor() }) { (active, idle) ->
        item {
            var a by remember(active) { mutableStateOf(active.toString()) }
            var b by remember(idle) { mutableStateOf(idle.toString()) }
            Row2(stringResource(R.string.admin_polling_intervals), stringResource(R.string.admin_polling_hint)) {
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.OutlinedTextField(a, { a = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.admin_while_playing)) }, singleLine = true, modifier = Modifier.weight(1f))
                    androidx.compose.material3.OutlinedTextField(b, { b = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.admin_when_idle)) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                FilledTonalButton(
                    onClick = { c.act(c.s(R.string.admin_saved)) { c.vm.parity.setMonitor(a.toInt(), b.toInt()) } },
                    enabled = (a.toIntOrNull() ?: 0) >= 1000 && (b.toIntOrNull() ?: 0) >= 1000, modifier = Modifier.padding(top = 10.dp),
                ) { Text(stringResource(R.string.save)) }
            }
        }
    }
}

@Composable
private fun WebOnly(c: Ctx) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val base = c.vm.settings.collectAsStateWithLifecycle().value.baseUrl
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
        item {
            Text(
                stringResource(R.string.admin_web_hint),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            )
        }
        listOf(
            "security" to R.string.admin_web_security, "kiosk" to R.string.admin_web_kiosk, "status-page" to R.string.admin_web_status_page,
            "newsletter" to R.string.admin_web_newsletter, "notifications" to R.string.admin_web_notifications,
            "imports" to R.string.admin_web_imports, "general" to R.string.admin_web_general,
        ).forEach { (path, label) ->
            item(key = path) {
                Row2(stringResource(label), stringResource(R.string.admin_web_opens, "$base/settings/$path".removePrefix("https://")), trailing = {
                    TextButton(onClick = { dev.nerdytech.jellyglance.ui.Links.browser(ctx, "$base/settings/$path") }) { Text(stringResource(R.string.admin_open)) }
                })
            }
        }
    }
}
