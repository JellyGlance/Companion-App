package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.automirrored.rounded.Message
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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Slider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Models
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.Catalogue
import dev.nerdytech.jellyglance.data.Stream
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.PollEffect
import dev.nerdytech.jellyglance.ui.components.ErrorBanner
import dev.nerdytech.jellyglance.ui.components.StreamTile
import dev.nerdytech.jellyglance.ui.theme.Alert
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val STREAM_ROUTES = listOf(Catalogue.NOW_PLAYING, Catalogue.LIVE_SESSIONS)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamsScreen(vm: AppViewModel, openItem: (String, String) -> Unit, openUser: (String) -> Unit = {}) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val routes by vm.routes.collectAsStateWithLifecycle()
    val now = vm.nowPlaying(routes)
    val streams = now?.streams ?: emptyList()
    val error = routes[Catalogue.NOW_PLAYING]?.error
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var refreshing by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Stream?>(null) }
    var messaging by remember { mutableStateOf<Stream?>(null) }
    var messagingAll by remember { mutableStateOf(false) }
    var stoppingAll by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    // Read-only mode: no pause, seek, message or stop.
    val canManage = settings.signedIn && !settings.readOnly
    // Optimistic pause state and position per session, until the refresh after the command lands.
    val pausedNow = remember { mutableStateMapOf<String, Boolean>() }
    val seekNow = remember { mutableStateMapOf<String, Long>() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    PollEffect(STREAM_ROUTES, minOf(settings.refreshSeconds, 10)) { vm.refresh(it) }

    fun command(s: Stream, run: suspend () -> Unit) = scope.launch {
        runCatching { run() }.onFailure { e -> snackbar.showSnackbar(e.message ?: ctx.getString(R.string.streamctl_command_failed)) }
        delay(800)
        vm.refresh(STREAM_ROUTES)
        pausedNow.remove(s.sessionId); seekNow.remove(s.sessionId)
    }
    fun remote(s: Stream): Remote? {
        if (!canManage || s.sessionId.isBlank() || s.mediaControl == false) return null
        // Pause goes through JellyGlance; seeking needs the Jellyfin link (JellyGlance has no seek route).
        fun seek(ticks: Long) {
            val to = ticks.coerceIn(0L, s.runtimeTicks)
            seekNow[s.sessionId] = to
            command(s) { vm.jellyfin.seek(s.sessionId, to) }
        }
        return Remote(
            paused = pausedNow[s.sessionId] ?: s.paused,
            position = seekNow[s.sessionId] ?: s.positionTicks,
            pause = { paused -> pausedNow[s.sessionId] = paused; command(s) { JellyGlanceApp.instance.api.pauseSession(s.sessionId, paused) } },
            seek = if (settings.jellyfinLinked && s.runtimeTicks > 0) ::seek else null,
        )
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { BrandTitle(if (streams.isEmpty()) androidx.compose.ui.res.stringResource(dev.nerdytech.jellyglance.R.string.tab_streams) else pluralStringResource(R.plurals.streams_streaming_count, streams.size, streams.size)) },
                scrollBehavior = scroll,
                actions = {
                    if (canManage && streams.size >= 2) {
                        IconButton(onClick = { messagingAll = true }) { Icon(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.streamctl_message_all)) }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.streamctl_more)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.streamctl_stop_all), color = Alert) },
                                    leadingIcon = { Icon(Icons.Rounded.Stop, null, tint = Alert) },
                                    onClick = { menu = false; stoppingAll = true },
                                )
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; vm.refresh(STREAM_ROUTES); refreshing = false } },
            modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        ) {
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                // One column on phones; two or more on tablets and in landscape.
                columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(340.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                val col = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                routes[Catalogue.NOW_PLAYING]?.takeIf { it.error != null }?.let { st -> full { dev.nerdytech.jellyglance.ui.components.RouteProblem(st, col) } }
                if (now != null && streams.isEmpty()) full { EmptyStreams() }
                items(streams, key = { it.sessionId.ifBlank { it.title + it.viewer } }) { s ->
                    StreamCard(
                        s, settings.baseUrl, col, onStop = if (canManage) ({ confirm = s }) else null, onOpen = s.itemId?.let { id -> { openItem(id, s.title) } },
                        onMessage = if (canManage && s.sessionId.isNotBlank()) ({ messaging = s }) else null,
                        remote = remote(s),
                        onProfile = if (settings.signedIn && s.viewer.isNotBlank()) ({ openUser(s.viewer) }) else null,
                    )
                }
                if (now != null && !now.live && streams.isNotEmpty()) {
                    full {
                        Row(col.padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Outlined.Info, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.streams_full_key_hint),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (messagingAll) MessageAllSheet(vm, streams, onDismiss = { messagingAll = false }) { msg -> messagingAll = false; scope.launch { snackbar.showSnackbar(msg) } }
    if (stoppingAll) StopAllSheet(vm, streams, onDismiss = { stoppingAll = false }) { msg -> stoppingAll = false; scope.launch { snackbar.showSnackbar(msg) } }
    messaging?.let { s ->
        MessageSheet(vm, s, onDismiss = { messaging = null }) { msg -> messaging = null; scope.launch { snackbar.showSnackbar(msg) } }
    }
    if (canManage) confirm?.let { s ->
        StopSheet(vm, s, onDismiss = { confirm = null }) { msg -> confirm = null; scope.launch { snackbar.showSnackbar(msg) } }
    } else confirm?.let { s ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            icon = { Icon(Icons.Rounded.Stop, null, tint = Alert) },
            title = { Text(stringResource(R.string.streams_stop_title)) },
            text = { Text(stringResource(R.string.streams_stop_message, s.title, s.viewer, s.device.ifBlank { s.client })) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch {
                        if (s.sessionId.isBlank()) {
                            snackbar.showSnackbar(ctx.getString(R.string.streams_no_session_id))
                            return@launch
                        }
                        vm.stopStream(s.sessionId)
                            .onSuccess { snackbar.showSnackbar(ctx.getString(R.string.streams_stopped, s.title)) }
                            .onFailure { e -> snackbar.showSnackbar((e as? ApiException)?.kind?.message ?: ctx.getString(R.string.streams_stop_failed)) }
                    }
                }) { Text(stringResource(R.string.stop), color = Alert) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun EmptyStreams() {
    dev.nerdytech.jellyglance.ui.components.BrandEmpty(
        stringResource(R.string.streams_empty_title),
        stringResource(R.string.streams_empty_body),
        Modifier.padding(top = 24.dp),
    )
}

@Composable
private fun StreamCard(s: Stream, baseUrl: String, modifier: Modifier, onStop: (() -> Unit)?, onOpen: (() -> Unit)?, onMessage: (() -> Unit)? = null, remote: Remote? = null, onProfile: (() -> Unit)? = null) {
    var expanded by remember { mutableStateOf(false) }
    val details = listOf(
        stringResource(R.string.streams_detail_client) to s.client, stringResource(R.string.streams_detail_device) to s.device, stringResource(R.string.streams_detail_playback) to s.methodLabel,
        stringResource(R.string.streams_detail_quality) to s.resolution, stringResource(R.string.streams_detail_transcode_reason) to s.transcodeReason,
    ).filter { it.second.isNotBlank() }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier.clickable { expanded = !expanded },
    ) {
        Column(Modifier.padding(14.dp)) {
            StreamTile(s, baseUrl, 64.dp)
            remote?.let { RemoteControls(s, it) }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(top = 12.dp)) {
                    details.forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(v, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Expands client, device, quality and transcode reason in place (tapping the card does too).
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { expanded = !expanded }.padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.streams_details), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(
                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp),
                    )
                }
                if (onProfile != null) IconButton(onClick = onProfile) { Icon(Icons.Rounded.Person, stringResource(R.string.profile_open, s.viewer)) }
                if (onOpen != null) {
                    IconButton(onClick = onOpen) { Icon(Icons.Outlined.Info, stringResource(R.string.streams_open_title)) }
                }
                if (onMessage != null) {
                    FilledTonalButton(onClick = onMessage, contentPadding = PaddingValues(horizontal = 14.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.Message, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.streams_message))
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (onStop != null) FilledTonalButton(onClick = onStop, contentPadding = PaddingValues(horizontal = 14.dp)) {
                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.stop))
                }
            }
        }
    }
}

/** Remote control for one stream: [seek] is null without a Jellyfin link (seeking goes straight to Jellyfin). */
private class Remote(val paused: Boolean, val position: Long, val pause: (Boolean) -> Unit, val seek: ((Long) -> Unit)?)

/** Back 30s, pause/resume and forward 30s, with a seek bar that jumps when the thumb is let go. */
@Composable
private fun RemoteControls(s: Stream, r: Remote) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val seek = r.seek
    val label = stringResource(R.string.streamctl_seek)
    Column(Modifier.padding(top = 8.dp)) {
        if (seek != null) {
            val shown = drag ?: (r.position.toFloat() / s.runtimeTicks).coerceIn(0f, 1f)
            Slider(
                value = shown, onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { seek((it * s.runtimeTicks).toLong()) }; drag = null },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(Models.ticksToClock((shown * s.runtimeTicks).toLong()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(Models.ticksToClock(s.runtimeTicks), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (seek != null) IconButton(onClick = { seek(r.position - SKIP_TICKS) }) { Icon(Icons.Rounded.Replay30, stringResource(R.string.streamctl_back_30)) }
            FilledTonalIconButton(onClick = { r.pause(!r.paused) }, modifier = Modifier.padding(horizontal = 12.dp)) {
                if (r.paused) Icon(Icons.Rounded.PlayArrow, stringResource(R.string.streamctl_resume))
                else Icon(Icons.Rounded.Pause, stringResource(R.string.streamctl_pause))
            }
            if (seek != null) IconButton(onClick = { seek(r.position + SKIP_TICKS) }) { Icon(Icons.Rounded.Forward30, stringResource(R.string.streamctl_forward_30)) }
        }
    }
}

/** 30 seconds in Jellyfin ticks (100ns). */
private const val SKIP_TICKS = 300_000_000L

/** A grid item spanning every column (headers, filters, banners) in the two-column tablet layout. */
private fun androidx.compose.foundation.lazy.grid.LazyGridScope.full(content: @androidx.compose.runtime.Composable androidx.compose.foundation.lazy.grid.LazyGridItemScope.() -> Unit) =
    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, content = content)
