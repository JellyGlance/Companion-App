package dev.nerdytech.jellyglance.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import dev.nerdytech.jellyglance.ui.theme.ThemePresets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Notifications
import dev.nerdytech.jellyglance.data.Fields
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nerdytech.jellyglance.BuildConfig
import dev.nerdytech.jellyglance.R
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.ThemeMode
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.components.SectionHeader
import dev.nerdytech.jellyglance.ui.theme.Good
import dev.nerdytech.jellyglance.work.SyncWorker
import kotlinx.coroutines.launch
import dev.nerdytech.jellyglance.ui.components.PlainHttp
import dev.nerdytech.jellyglance.ui.components.PlainHttpWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    vm: AppViewModel, onBrowse: () -> Unit, onSignIn: () -> Unit, onAdmin: () -> Unit = {},
    page: String? = null, openPage: (String) -> Unit = {}, onBack: (() -> Unit)? = null,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var url by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
    var key by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var interval by remember(settings.refreshSeconds) { mutableFloatStateOf(settings.refreshSeconds.toFloat()) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var pendingToggle by remember { mutableStateOf<String?>(null) }
    var pickingShows by remember { mutableStateOf(false) }
    var showServers by remember { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) when (pendingToggle) {
            "alerts" -> vm.updateSettings { it.copy(alerts = true) }
            "streams" -> vm.updateSettings { it.copy(streamAlerts = true) }
            "requests" -> vm.updateSettings { it.copy(requestAlerts = true) }
            "ready" -> vm.updateSettings { it.copy(readyAlerts = true) }
            "instant" -> vm.updateSettings { it.copy(instantAlerts = true) }
            "transcodes" -> vm.updateSettings { it.copy(transcodeAlerts = true) }
            "digest" -> { vm.updateSettings { it.copy(digest = true) }; dev.nerdytech.jellyglance.work.DigestWorker.schedule(ctx, replace = true) }
        }
        if (granted) SyncWorker.runNow(ctx)
        pendingToggle = null
    }

    fun enableNotifications(which: String, on: Boolean) {
        val needs = on && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needs) {
            pendingToggle = which
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        vm.updateSettings {
            when (which) {
                "alerts" -> it.copy(alerts = on); "requests" -> it.copy(requestAlerts = on); "ready" -> it.copy(readyAlerts = on)
                "instant" -> it.copy(instantAlerts = on); "transcodes" -> it.copy(transcodeAlerts = on); "digest" -> it.copy(digest = on)
                "storage" -> it.copy(lowSpaceAlert = on)
                "episodes" -> it  // the followed shows are already saved; this only makes sure notifications are allowed
                else -> it.copy(streamAlerts = on)
            }
        }
        if (which == "digest") dev.nerdytech.jellyglance.work.DigestWorker.schedule(ctx, replace = true)
        if (on) SyncWorker.runNow(ctx)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(PAGES.firstOrNull { it.key == page }?.let { stringResource(it.title) } ?: stringResource(R.string.tab_settings)) }, scrollBehavior = scroll,
                navigationIcon = { onBack?.let { IconButton(onClick = it) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back)) } } },
            )
        },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 32.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (page == null) {
                item { ProfileCard(vm, settings, onSignIn) { openPage("account") } }
                val admin = settings.signedIn && settings.access.adminTools
                item { SectionHeader(stringResource(R.string.settings_section_app), Modifier.padding(top = 16.dp)) }
                item {
                    Group {
                        val res = ctx.resources
                        PAGES.filter { it.key != "account" }.forEach { p -> PageRow(p.icon, stringResource(p.title), p.summary(res, settings)) { openPage(p.key) } }
                    }
                }
                if (admin) {
                    item { SectionHeader(stringResource(R.string.settings_section_server), Modifier.padding(top = 12.dp)) }
                    item {
                        Group {
                            PageRow(Icons.Rounded.AdminPanelSettings, stringResource(R.string.settings_server_admin), stringResource(R.string.settings_server_admin_summary)) { onAdmin() }
                            PageRow(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.settings_open_web_dashboard), dev.nerdytech.jellyglance.data.Fields.displayHost(settings.baseUrl)) {
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(settings.baseUrl + "/"))) }
                            }
                        }
                    }
                }
                item { SectionHeader("JellyGlance", Modifier.padding(top = 12.dp)) }
                item { ProjectCard(vm, Modifier.fillMaxWidth().padding(vertical = 6.dp), compact = true) }
                item { CommunityFooter(Modifier.fillMaxWidth()) }
            }

            if (page == "account") item {
                SectionHeader(stringResource(R.string.settings_page_account))
                Group {
                    when {
                        settings.signedIn -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                dev.nerdytech.jellyglance.ui.components.Avatar(settings.sessionUser, 40.dp, dev.nerdytech.jellyglance.data.Models.userImageUrl(settings.baseUrl, settings.sessionUserId))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(settings.sessionUser.ifBlank { stringResource(R.string.settings_signed_in) }, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        listOfNotNull(
                                            settings.sessionRole.takeIf { it.isNotBlank() },
                                            settings.sessionExp.takeIf { it > 0 }?.let { stringResource(R.string.settings_session_ends_lower, dev.nerdytech.jellyglance.data.Fields.relative(java.time.Instant.ofEpochSecond(it))) },
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { vm.signOutAccount() }) { Text(stringResource(R.string.settings_sign_out)) }
                            }
                        }
                        else -> {
                            Text(
                                if (settings.sessionExpired) stringResource(R.string.settings_session_expired) else stringResource(R.string.settings_sign_in_prompt),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (settings.sessionExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                stringResource(R.string.settings_sign_in_explainer),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = onSignIn) { Text(stringResource(if (settings.sessionExpired) R.string.settings_sign_in_again else R.string.signin_sign_in)) }
                        }
                    }
                }
            }

            if (page == "connection") item {
                // Saved servers: switch between them, each with its own sign-in.
                val saved = remember(settings.baseUrl, settings.sessionUserId) { vm.servers.all().size }
                Group {
                    PageRow(
                        Icons.Rounded.Dns, stringResource(R.string.servers_row),
                        if (saved <= 1) stringResource(R.string.servers_row_summary_one)
                        else androidx.compose.ui.res.pluralStringResource(R.plurals.servers_row_summary, saved, saved),
                    ) { showServers = true }
                }
                SectionHeader(stringResource(R.string.settings_section_server), Modifier.padding(top = 12.dp))
                Group {
                    OutlinedTextField(
                        value = url, onValueChange = { url = it }, label = { Text(stringResource(R.string.settings_url_label)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
                    )
                    PlainHttpWarning(url, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = key, onValueChange = { key = it }, label = { Text(stringResource(R.string.settings_api_key_label)) }, singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) { Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, stringResource(R.string.settings_toggle_key)) }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            enabled = !busy && (url != settings.baseUrl || key != settings.apiKey || result?.first != true),
                            onClick = {
                                busy = true; result = null
                                scope.launch {
                                    vm.testConnection(url, key, settings.insecure)
                                        .onSuccess { msg ->
                                            vm.updateSettings { it.copy(baseUrl = url, apiKey = key) }
                                            result = true to msg
                                        }
                                        .onFailure { e -> result = false to ((e as? ApiException)?.kind?.message ?: e.message.orEmpty()) }
                                    busy = false
                                }
                            },
                        ) { Text(stringResource(if (url != settings.baseUrl || key != settings.apiKey) R.string.settings_test_save else R.string.settings_test_connection)) }
                        Spacer(Modifier.width(12.dp))
                        if (busy) CircularProgressIndicator(Modifier.height(20.dp).width(20.dp), strokeWidth = 2.dp)
                    }
                    result?.let { (ok, msg) ->
                        Spacer(Modifier.height(8.dp))
                        Text(msg, color = if (ok) Good else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Group {
                    Toggle(stringResource(R.string.settings_self_signed), stringResource(R.string.settings_self_signed_desc), settings.insecure) { on -> vm.updateSettings { it.copy(insecure = on) } }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.settings_refresh_every, interval.toInt()), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.settings_refresh_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = interval, onValueChange = { interval = (Math.round(it / 5f) * 5).toFloat() },
                        onValueChangeFinished = { vm.updateSettings { it.copy(refreshSeconds = interval.toInt()) } },
                        valueRange = 5f..300f,
                    )
                }
                Group { SetupShareRow(settings) }
            }

            if (page == "notifications") item {
                SectionHeader(stringResource(R.string.notifications), Modifier.padding(top = 12.dp))
                Group {
                    Toggle(stringResource(R.string.settings_alerts_server), stringResource(R.string.settings_alerts_server_desc), settings.alerts) { enableNotifications("alerts", it) }
                    Toggle(stringResource(R.string.settings_alerts_streams), stringResource(R.string.settings_alerts_streams_desc), settings.streamAlerts) { enableNotifications("streams", it) }
                    if (settings.signedIn && settings.access.isAdmin) {
                        Toggle(stringResource(R.string.settings_alerts_requests), stringResource(R.string.settings_alerts_requests_desc), settings.requestAlerts) { enableNotifications("requests", it) }
                    }
                    if (settings.signedIn) Toggle(stringResource(R.string.settings_alerts_ready), stringResource(R.string.settings_alerts_ready_desc), settings.readyAlerts) { enableNotifications("ready", it) }
                    if (settings.signedIn && settings.access.isAdmin) {
                        Toggle(stringResource(R.string.settings_alerts_transcodes), stringResource(R.string.settings_alerts_transcodes_desc), settings.transcodeAlerts) { enableNotifications("transcodes", it) }
                    }
                    if (settings.signedIn) {
                        Toggle(stringResource(R.string.settings_low_space), stringResource(R.string.settings_low_space_desc, settings.lowSpacePercent), settings.lowSpaceAlert) { enableNotifications("storage", it) }
                        if (settings.lowSpaceAlert) {
                            val shares = listOf(5, 10, 15, 20)
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                shares.forEachIndexed { i, pct ->
                                    SegmentedButton(selected = settings.lowSpacePercent == pct, onClick = { vm.updateSettings { it.copy(lowSpacePercent = pct) } }, shape = SegmentedButtonDefaults.itemShape(i, shares.size)) {
                                        Text("$pct%")
                                    }
                                }
                            }
                        }
                    }
                    Toggle(stringResource(R.string.settings_digest), stringResource(R.string.settings_digest_desc), settings.digest) { enableNotifications("digest", it) }
                    if (settings.digest) {
                        val hours = listOf(18, 20, 21, 22)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            hours.forEachIndexed { i, h ->
                                SegmentedButton(
                                    selected = settings.digestHour == h,
                                    onClick = {
                                        vm.updateSettings { it.copy(digestHour = h) }
                                        dev.nerdytech.jellyglance.work.DigestWorker.schedule(ctx, replace = true)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(i, hours.size),
                                ) { Text("$h:00") }
                            }
                        }
                    }
                    Toggle(stringResource(R.string.settings_weekly_recap), stringResource(R.string.settings_weekly_recap_desc), settings.weeklyRecap) { on ->
                        vm.updateSettings { it.copy(weeklyRecap = on) }
                        dev.nerdytech.jellyglance.work.DigestWorker.schedule(ctx, replace = true)
                    }
                    PageRow(
                        Icons.Rounded.Tv, stringResource(R.string.settings_new_episodes),
                        if (settings.followedShows.isEmpty()) stringResource(R.string.settings_new_episodes_desc) else settings.followedShows.sorted().joinToString(", "),
                    ) { pickingShows = true }
                    Toggle(stringResource(R.string.settings_quiet_hours), stringResource(R.string.settings_quiet_hours_desc), settings.quietHours) { on ->
                        vm.updateSettings { it.copy(quietHours = on) }
                    }
                    if (settings.quietHours) {
                        Text(stringResource(R.string.settings_quiet_range, settings.quietStart, settings.quietEnd), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val starts = listOf(21, 22, 23, 0)
                            val ends = listOf(6, 7, 8, 9)
                            SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                                starts.forEachIndexed { i, h ->
                                    SegmentedButton(settings.quietStart == h, { vm.updateSettings { it.copy(quietStart = h) } }, SegmentedButtonDefaults.itemShape(i, starts.size)) { Text("$h") }
                                }
                            }
                            SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                                ends.forEachIndexed { i, h ->
                                    SegmentedButton(settings.quietEnd == h, { vm.updateSettings { it.copy(quietEnd = h) } }, SegmentedButtonDefaults.itemShape(i, ends.size)) { Text("$h") }
                                }
                            }
                        }
                    }
                    Toggle(
                        stringResource(R.string.settings_instant_alerts),
                        stringResource(R.string.settings_instant_alerts_desc),
                        settings.instantAlerts,
                    ) { enableNotifications("instant", it) }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.settings_check_every), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.settings_check_every_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    val opts = listOf(15, 30, 60, 180)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        opts.forEachIndexed { i, m ->
                            SegmentedButton(
                                selected = settings.alertMinutes == m, onClick = { vm.updateSettings { it.copy(alertMinutes = m) } },
                                shape = SegmentedButtonDefaults.itemShape(i, opts.size),
                            ) { Text(if (m < 60) stringResource(R.string.settings_minutes_short, m) else stringResource(R.string.settings_hours_short, m / 60)) }
                        }
                    }
                }
                // What the server itself sends (Discord, email, webhooks) is set up on its web page.
                if (settings.signedIn && settings.access.adminTools) Group {
                    PageRow(
                        Icons.Rounded.OpenInNew, stringResource(R.string.settings_server_notifications),
                        stringResource(R.string.settings_server_notifications_desc, Fields.displayHost(settings.baseUrl)),
                    ) { dev.nerdytech.jellyglance.ui.Links.browser(ctx, settings.baseUrl.trim().trimEnd('/') + "/settings/notifications") }
                }
            }

            if (page == "appearance") item {
                // Languages the app has translations for (shared with the web dashboard).
                val languages = listOf("" to stringResource(R.string.settings_language_follow_phone)) + listOf(
                    "ar", "az", "bg", "bn", "ca", "cs", "da", "de", "el", "en", "es", "et", "fa", "fi", "fil", "fr", "gu", "he", "hi", "hr", "hu",
                    "id", "it", "ja", "kn", "ko", "lt", "lv", "ml", "mr", "ms", "nb", "ne", "nl", "pa", "pl", "pt-BR", "pt-PT", "ro", "ru", "sk",
                    "sl", "sr", "sv", "sw", "ta", "te", "th", "tr", "uk", "ur", "vi", "zh-CN", "zh-TW",
                ).map { tag -> tag to java.util.Locale.forLanguageTag(tag).let { it.getDisplayName(it).replaceFirstChar { c -> c.uppercase() } } }
                var picking by remember { mutableStateOf(false) }
                SectionHeader(stringResource(R.string.language), Modifier.padding(top = 12.dp))
                Group {
                    PageRow(Icons.Rounded.Translate, stringResource(R.string.language), languages.firstOrNull { it.first == settings.language }?.second ?: settings.language) { picking = true }
                    Text(
                        stringResource(R.string.settings_language_note),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (picking) AlertDialog(
                    onDismissRequest = { picking = false },
                    title = { Text(stringResource(R.string.language)) },
                    text = {
                        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                            languages.forEach { (tag, name) ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        picking = false
                                        vm.updateSettings { it.copy(language = tag) }
                                        (ctx as? android.app.Activity)?.recreate()
                                    }.padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    androidx.compose.material3.RadioButton(selected = settings.language == tag, onClick = null)
                                    Spacer(Modifier.width(10.dp))
                                    Text(name)
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.settings_close)) } },
                )
            }

            if (page == "home") item {
                val entries = dev.nerdytech.jellyglance.data.HomeLayout.entries(settings.homeLayout)
                fun save(list: List<Pair<String, Boolean>>) = vm.updateSettings { it.copy(homeLayout = dev.nerdytech.jellyglance.data.HomeLayout.encode(list)) }
                SectionHeader(stringResource(R.string.settings_sections), Modifier.padding(top = 12.dp))
                Text(
                    stringResource(R.string.settings_sections_desc),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
                Group {
                    entries.forEachIndexed { i, (id, on) ->
                        val info = dev.nerdytech.jellyglance.data.HomeLayout.title(id) ?: return@forEachIndexed
                        val sectionTitle = stringResource(info.titleRes)
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(sectionTitle, style = MaterialTheme.typography.bodyLarge, color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(stringResource(info.aboutRes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            androidx.compose.material3.IconButton(onClick = { save(entries.toMutableList().apply { add(i - 1, removeAt(i)) }) }, enabled = i > 0) {
                                Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.settings_move_up, sectionTitle))
                            }
                            androidx.compose.material3.IconButton(onClick = { save(entries.toMutableList().apply { add(i + 1, removeAt(i)) }) }, enabled = i < entries.lastIndex) {
                                Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.settings_move_down, sectionTitle))
                            }
                            Switch(checked = on, onCheckedChange = { v -> save(entries.toMutableList().apply { this[i] = id to v }) })
                        }
                    }
                }
                TextButton(onClick = { vm.updateSettings { it.copy(homeLayout = emptyList()) } }, enabled = settings.homeLayout.isNotEmpty()) { Text(stringResource(R.string.settings_reset_default)) }
            }

            if (page == "security") item {
                SectionHeader(stringResource(R.string.settings_app_lock), Modifier.padding(top = 12.dp))
                val bm = androidx.biometric.BiometricManager.from(ctx)
                val allowed = if (Build.VERSION.SDK_INT >= 30) androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                else androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                val canLock = bm.canAuthenticate(allowed) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
                Group {
                    Toggle(
                        stringResource(R.string.settings_lock_app),
                        if (canLock) stringResource(R.string.settings_lock_desc)
                        else stringResource(R.string.settings_lock_unavailable),
                        settings.appLock && canLock,
                    ) { on -> if (canLock || !on) vm.updateSettings { it.copy(appLock = on) } }
                }
                Text(
                    stringResource(R.string.settings_lock_note),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
                SectionHeader(stringResource(R.string.readonly_section), Modifier.padding(top = 12.dp))
                Group {
                    Toggle(stringResource(R.string.readonly_title), stringResource(R.string.readonly_desc), settings.readOnly) { on ->
                        // Anyone holding the phone can turn it on; turning it off needs the phone's unlock.
                        if (on) vm.updateSettings { it.copy(readOnly = true) }
                        else requireUnlock(ctx, ctx.getString(R.string.readonly_unlock_title), ctx.getString(R.string.readonly_unlock_sub)) {
                            vm.updateSettings { it.copy(readOnly = false) }
                        }
                    }
                }
                SectionHeader(stringResource(R.string.settings_crash_reports), Modifier.padding(top = 12.dp))
                Group {
                    Toggle(
                        stringResource(R.string.settings_crash_offer),
                        stringResource(R.string.settings_crash_offer_desc),
                        settings.crashReports,
                    ) { on -> vm.updateSettings { it.copy(crashReports = on) } }
                    val diagScope = androidx.compose.runtime.rememberCoroutineScope()
                    var building by remember { mutableStateOf(false) }
                    Action(Icons.Rounded.Share, stringResource(if (building) R.string.diagnostics_building else R.string.diagnostics_share)) {
                        if (!building) diagScope.launch {
                            building = true
                            val text = dev.nerdytech.jellyglance.data.Diagnostics.build(ctx)
                            building = false
                            runCatching { dev.nerdytech.jellyglance.data.Diagnostics.share(ctx, text) }
                        }
                    }
                    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                    Action(Icons.Rounded.ContentCopy, stringResource(R.string.settings_copy_diagnostics)) {
                        val text = (listOf(dev.nerdytech.jellyglance.data.CrashReporter.deviceSummary(), "", "Recent errors:") +
                            dev.nerdytech.jellyglance.data.CrashReporter.recentErrors().ifEmpty { listOf("none") }).joinToString("\n")
                        clip.setText(androidx.compose.ui.text.AnnotatedString(text))
                        android.widget.Toast.makeText(ctx, ctx.getString(R.string.settings_diagnostics_copied), android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }

            if (page == "appearance") item {
                SectionHeader(stringResource(R.string.settings_mode), Modifier.padding(top = 4.dp))
                Group {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { i, m ->
                            SegmentedButton(
                                selected = settings.theme == m, onClick = { vm.updateSettings { it.copy(theme = m) } },
                                shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                            ) { Text(stringResource(themeModeLabel(m))) }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= 31) {
                        Spacer(Modifier.height(8.dp))
                        Toggle(stringResource(R.string.settings_material_you_colours), stringResource(R.string.settings_material_you_colours_desc), settings.dynamicColor) { on ->
                            vm.updateSettings { it.copy(dynamicColor = on) }
                        }
                    }
                }
            }

            if (page == "appearance" && !settings.dynamicColor) item {
                SectionHeader(stringResource(R.string.settings_theme_header, if (settings.themeName == "Server") stringResource(R.string.settings_theme_from_web) else settings.themeName), Modifier.padding(top = 12.dp))
                if (settings.signedIn) Group {
                    PageRow(Icons.Rounded.Sync, stringResource(R.string.settings_match_web), stringResource(R.string.settings_match_web_desc)) { vm.syncTheme() }
                }
                Group { ThemePicker(settings.themeName) { name -> vm.updateSettings { it.copy(themeName = name) } } }
            }

            if (page == "dashboard") item {
                SectionHeader(stringResource(R.string.settings_dashboard), Modifier.padding(top = 12.dp))
                Group {
                    Action(Icons.Rounded.GridView, stringResource(R.string.settings_all_widgets)) { onBrowse() }
                    Action(Icons.Rounded.Widgets, stringResource(R.string.settings_refresh_widget)) { SyncWorker.runNow(ctx) }
                }
                SectionHeader(stringResource(R.string.settings_widget_style), Modifier.padding(top = 12.dp))
                Group {
                    val styles = listOf("dark" to stringResource(R.string.settings_mode_dark), "light" to stringResource(R.string.settings_mode_light)) + (if (Build.VERSION.SDK_INT >= 31) listOf("you" to "Material You") else emptyList())
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        styles.forEachIndexed { i, (key, label) ->
                            SegmentedButton(
                                selected = settings.widgetTheme == key,
                                onClick = {
                                    vm.updateSettings { it.copy(widgetTheme = key) }
                                    scope.launch { dev.nerdytech.jellyglance.widget.WidgetLists.updateAll(ctx) }
                                },
                                shape = SegmentedButtonDefaults.itemShape(i, styles.size),
                            ) { Text(label) }
                        }
                    }
                    Text(
                        stringResource(if (Build.VERSION.SDK_INT >= 31) R.string.settings_widget_style_you_note else R.string.settings_widget_style_note),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Text(
                    stringResource(R.string.settings_widget_add_note_all),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp),
                )
            }

            if (page == "about") item {
                AppCard(vm, Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp))
                SectionHeader(stringResource(R.string.settings_app_updates), Modifier.padding(top = 12.dp))
                Group { UpdateSettings(vm) }
                SectionHeader(stringResource(R.string.backup_header), Modifier.padding(top = 12.dp))
                Group { BackupRows(vm) }
                SectionHeader(stringResource(R.string.settings_your_server), Modifier.padding(top = 12.dp))
                Group {
                    Action(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.settings_open_dashboard)) {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(settings.baseUrl + "/"))) }
                    }
                    Action(Icons.AutoMirrored.Rounded.Logout, stringResource(R.string.settings_disconnect_server)) { confirmSignOut = true }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.settings_about_text, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                TextButton(onClick = { dev.nerdytech.jellyglance.ui.Links.browser(ctx, Project.JELLYSTAT) }) { Text(stringResource(R.string.settings_jellystat_github)) }
            }
        }
    }

    if (showServers) ServerSwitcherDialog(vm) { showServers = false }

    if (pickingShows) {
        // Series Sonarr knows about, plus any already followed that have since left the list.
        val shows = remember { (dev.nerdytech.jellyglance.widget.WidgetExtras.series(ctx) + settings.followedShows).distinct().sortedBy { it.lowercase() } }
        var chosen by remember { mutableStateOf(settings.followedShows) }
        AlertDialog(
            onDismissRequest = { pickingShows = false },
            title = { Text(stringResource(R.string.settings_new_episodes)) },
            text = {
                if (shows.isEmpty()) Text(stringResource(R.string.settings_no_shows))
                else androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(shows.size) { i ->
                        val name = shows[i]
                        Row(
                            Modifier.fillMaxWidth().clickable { chosen = if (name in chosen) chosen - name else chosen + name }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Checkbox(checked = name in chosen, onCheckedChange = { chosen = if (it) chosen + name else chosen - name })
                            Text(name, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pickingShows = false
                    val before = settings.followedShows
                    vm.updateSettings { it.copy(followedShows = chosen) }
                    if (chosen.isNotEmpty() && before.isEmpty()) enableNotifications("episodes", true)
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { pickingShows = false }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.settings_disconnect_title)) },
            text = { Text(stringResource(R.string.settings_disconnect_text)) },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; vm.signOut() }) { Text(stringResource(R.string.settings_disconnect)) } },
            dismissButton = { OutlinedButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    ) { Column(Modifier.padding(16.dp)) { content() } }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Action(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePicker(selected: String, onPick: (String) -> Unit) {
    var group by remember { mutableStateOf(ThemePresets.byName(selected).group) }
    Text(
        stringResource(R.string.settings_theme_picker_note),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(10.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemePresets.groups.forEach { g -> FilterChip(selected = group == g, onClick = { group = g }, label = { Text(stringResource(ThemePresets.groupRes(g))) }) }
    }
    Spacer(Modifier.height(12.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemePresets.all.filter { it.group == group }.forEach { p ->
            val isSel = p.name == selected
            Column(
                Modifier.width(68.dp).clip(RoundedCornerShape(12.dp)).clickable { onPick(p.name) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape)
                        .border(if (isSel) 3.dp else 1.dp, if (isSel) Color(p.primary) else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .padding(if (isSel) 5.dp else 3.dp).clip(CircleShape).background(Color(p.background)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(p.primary), Color(p.secondary)))),
                    )
                    if (isSel) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text(p.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private data class SettingsPage(val key: String, @StringRes val title: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector, val summary: (Resources, dev.nerdytech.jellyglance.data.AppSettings) -> String)

private fun themeModeLabel(m: ThemeMode): Int = when (m) {
    ThemeMode.SYSTEM -> R.string.settings_mode_system
    ThemeMode.DARK -> R.string.settings_mode_dark
    ThemeMode.LIGHT -> R.string.settings_mode_light
}

private val PAGES = listOf(
    SettingsPage("account", R.string.settings_page_account, Icons.Rounded.Person) { r, s -> if (s.signedIn) r.getString(R.string.settings_summary_signed_in_as, s.sessionUser) else r.getString(R.string.settings_not_signed_in) },
    SettingsPage("connection", R.string.settings_page_connection, Icons.Rounded.Link) { r, s ->
        listOfNotNull(
            dev.nerdytech.jellyglance.data.Fields.displayHost(s.baseUrl),
            if (PlainHttp.isPlain(s.baseUrl)) r.getString(R.string.settings_summary_not_encrypted) else null,
            r.getString(R.string.settings_summary_refresh, s.refreshSeconds),
            r.getString(if (s.apiKey.isNotBlank()) R.string.settings_summary_api_key_set else R.string.settings_summary_no_api_key),
        ).joinToString(" · ")
    },
    SettingsPage("appearance", R.string.settings_page_appearance, Icons.Rounded.Palette) { r, s ->
        listOf(r.getString(themeModeLabel(s.theme)), if (s.dynamicColor) "Material You" else if (s.themeName == "Server") r.getString(R.string.settings_summary_web_theme) else s.themeName).joinToString(" · ")
    },
    SettingsPage("notifications", R.string.notifications, Icons.Rounded.Notifications) { r, s ->
        // Every kind that's on, by its toggle's name: the first two, then "+N" for the rest.
        val on = listOfNotNull(
            R.string.settings_alerts_server.takeIf { s.alerts },
            R.string.settings_alerts_streams.takeIf { s.streamAlerts },
            R.string.settings_alerts_requests.takeIf { s.requestAlerts },
            R.string.settings_alerts_ready.takeIf { s.readyAlerts },
            R.string.settings_alerts_transcodes.takeIf { s.transcodeAlerts },
            R.string.settings_low_space.takeIf { s.lowSpaceAlert },
            R.string.settings_digest.takeIf { s.digest },
            R.string.settings_weekly_recap.takeIf { s.weeklyRecap },
            R.string.settings_new_episodes.takeIf { s.followedShows.isNotEmpty() },
        ).map { r.getString(it) }
        val which = when {
            on.isEmpty() -> r.getString(R.string.settings_summary_off)
            on.size <= 2 -> on.joinToString(", ")
            else -> on.take(2).joinToString(", ") + " +${on.size - 2}"
        }
        if (s.instantAlerts) r.getString(R.string.settings_summary_instant, which) else r.getString(R.string.settings_summary_every, which, s.alertMinutes)
    },
    SettingsPage("home", R.string.settings_page_home, Icons.Rounded.ViewAgenda) { r, s ->
        val hidden = dev.nerdytech.jellyglance.data.HomeLayout.entries(s.homeLayout).count { !it.second }
        if (s.homeLayout.isEmpty()) r.getString(R.string.settings_summary_default_order)
        else if (hidden > 0) r.getQuantityString(R.plurals.settings_summary_custom_hidden, hidden, hidden)
        else r.getString(R.string.settings_summary_custom_order)
    },
    SettingsPage("security", R.string.settings_page_security, Icons.Rounded.Lock) { r, s -> listOfNotNull(r.getString(if (s.appLock) R.string.settings_summary_lock_on else R.string.settings_summary_lock_off), r.getString(R.string.readonly_on).takeIf { s.readOnly }).joinToString(" · ") },
    SettingsPage("dashboard", R.string.settings_page_dashboard, Icons.Rounded.Dashboard) { r, s -> r.getQuantityString(R.plurals.settings_summary_pinned, s.dashboard.size, s.dashboard.size) },
    SettingsPage("about", R.string.settings_page_about, Icons.Rounded.Info) { r, _ -> r.getString(R.string.settings_summary_version, BuildConfig.VERSION_NAME) },
)

@Composable
private fun PageRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, summary: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfileCard(vm: AppViewModel, s: dev.nerdytech.jellyglance.data.AppSettings, onSignIn: () -> Unit, onOpen: () -> Unit) {
    val brand = dev.nerdytech.jellyglance.ui.theme.LocalBrand.current
    Card(
        onClick = if (s.signedIn) onOpen else onSignIn, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Box(Modifier.background(Brush.linearGradient(listOf(brand.primary.copy(alpha = 0.35f), brand.secondary.copy(alpha = 0.18f))))) {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s.signedIn && s.sessionUserId.isNotBlank()) UserAvatar(vm, s.sessionUserId, s.sessionUser, 56.dp)
                else dev.nerdytech.jellyglance.ui.components.Avatar(s.sessionUser.ifBlank { "?" }, 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (s.signedIn) s.sessionUser else stringResource(R.string.settings_not_signed_in), style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (s.signedIn) listOfNotNull(s.sessionRole.ifBlank { null }, dev.nerdytech.jellyglance.data.Fields.displayHost(s.baseUrl)).joinToString(" · ")
                        else stringResource(if (s.sessionExpired) R.string.settings_profile_session_ended else R.string.settings_profile_tap_sign_in),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (s.signedIn && s.sessionExp > 0) Text(
                        stringResource(R.string.settings_session_ends, dev.nerdytech.jellyglance.data.Fields.relative(java.time.Instant.ofEpochSecond(s.sessionExp))),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
            }
        }
    }
}
