package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.Image
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.annotation.StringRes
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import android.content.Context
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.Stream
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.theme.Alert
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** The same on-screen message presets as the JellyGlance web dashboard. */
private data class Preset(
    val id: String, @StringRes val label: Int, val emoji: String, @StringRes val group: Int, @StringRes val text: Int,
    val needsTime: Boolean = false, val minutes: Long = 15, val tonight: Boolean = false,
)

private val PRESETS = listOf(
    Preset("custom", R.string.message_preset_custom, "✏️", R.string.message_group_custom, 0),
    Preset("pause", R.string.message_preset_pause, "⏸️", R.string.message_group_playback, R.string.message_preset_pause_text),
    Preset("enjoy", R.string.message_preset_enjoy, "🎬", R.string.message_group_playback, R.string.message_preset_enjoy_text),
    Preset("credits", R.string.message_preset_credits, "⏭️", R.string.message_group_playback, R.string.message_preset_credits_text),
    Preset("volume", R.string.message_preset_volume, "🔉", R.string.message_group_playback, R.string.message_preset_volume_text),
    Preset("buffer", R.string.message_preset_buffer, "🔄", R.string.message_group_playback, R.string.message_preset_buffer_text),
    Preset("stopping", R.string.message_preset_stopping, "⏹️", R.string.message_group_playback, R.string.message_preset_stopping_text, needsTime = true, minutes = 10),
    Preset("dinner", R.string.message_preset_dinner, "🍽️", R.string.message_group_household, R.string.message_preset_dinner_text),
    Preset("bedtime", R.string.message_preset_bedtime, "🌙", R.string.message_group_household, R.string.message_preset_bedtime_text, needsTime = true, minutes = 20),
    Preset("downstairs", R.string.message_preset_downstairs, "🏠", R.string.message_group_household, R.string.message_preset_downstairs_text),
    Preset("phone", R.string.message_preset_phone, "📞", R.string.message_group_household, R.string.message_preset_phone_text),
    Preset("leaving", R.string.message_preset_leaving, "🚗", R.string.message_group_household, R.string.message_preset_leaving_text, needsTime = true, minutes = 30),
    Preset("checkin", R.string.message_preset_checkin, "👋", R.string.message_group_household, R.string.message_preset_checkin_text),
    Preset("quality", R.string.message_preset_quality, "📉", R.string.message_group_server, R.string.message_preset_quality_text),
    Preset("busy", R.string.message_preset_busy, "🔥", R.string.message_group_server, R.string.message_preset_busy_text),
    Preset("direct", R.string.message_preset_direct, "📡", R.string.message_group_server, R.string.message_preset_direct_text),
    Preset("wifi", R.string.message_preset_wifi, "📶", R.string.message_group_server, R.string.message_preset_wifi_text),
    Preset("maintenance", R.string.message_preset_maintenance, "🛠️", R.string.message_group_maintenance, R.string.message_preset_maintenance_text, needsTime = true, minutes = 20),
    Preset("restart", R.string.message_preset_restart, "🔁", R.string.message_group_maintenance, R.string.message_preset_restart_text, needsTime = true, minutes = 10),
    Preset("tonight", R.string.message_preset_tonight, "🌙", R.string.message_group_maintenance, R.string.message_preset_tonight_text, needsTime = true, tonight = true),
    Preset("update", R.string.message_preset_update, "⬆️", R.string.message_group_maintenance, R.string.message_preset_update_text),
    Preset("library-scan", R.string.message_preset_scan, "📚", R.string.message_group_maintenance, R.string.message_preset_scan_text),
)

/** Reasons for "stop with a message" (shown, then playback stops after 5 seconds). 0 = no preset text. */
private val STOP_REASONS = listOf(
    R.string.message_stop_maintenance to R.string.message_stop_maintenance_text,
    R.string.message_stop_too_many to R.string.message_stop_too_many_text,
    R.string.message_stop_direct to R.string.message_stop_direct_text,
    R.string.message_stop_sharing to R.string.message_stop_sharing_text,
    R.string.message_stop_custom to 0,
)

private fun fill(text: String, s: Stream, time: LocalDateTime, ctx: Context): String = text
    .replace("{user}", s.viewer.ifBlank { ctx.getString(R.string.message_fill_user) })
    .replace("{device}", s.device.ifBlank { s.client }.ifBlank { ctx.getString(R.string.message_fill_device) })
    .replace("{title}", s.title.ifBlank { ctx.getString(R.string.message_fill_title) })
    .replace("{time}", time.format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")))

private fun defaultTime(p: Preset): LocalDateTime {
    val now = LocalDateTime.now()
    if (p.tonight) return now.withHour(23).withMinute(0).withSecond(0).let { if (it.isBefore(now)) it.plusDays(1) else it }
    return now.plusMinutes(p.minutes).withSecond(0)
}

@Composable
private fun SheetHeader(title: String, s: Stream) =
    SheetHeader(title, listOf(s.viewer, s.device.ifBlank { s.client }, s.title).filter { it.isNotBlank() }.joinToString(" · "))

@Composable
private fun SheetHeader(title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(40.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun ClientLimit(text: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).background(androidx.compose.ui.graphics.Color(0x33F5A623)).padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Rounded.Info, null, tint = androidx.compose.ui.graphics.Color(0xFFF5A623), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun clientName(s: Stream) = s.client.ifBlank { stringResource(R.string.message_this_app) }

/** Send an on-screen message to a viewer, like the web's "Send message". */
@Composable
fun MessageSheet(vm: AppViewModel, s: Stream, onDismiss: () -> Unit, onDone: (String) -> Unit) =
    MessageSheet(vm, listOf(s), all = false, onDismiss, onDone)

/** The same sheet for every active stream; {user}, {title} and {device} are filled in per stream on send. */
@Composable
fun MessageAllSheet(vm: AppViewModel, streams: List<Stream>, onDismiss: () -> Unit, onDone: (String) -> Unit) =
    MessageSheet(vm, streams, all = true, onDismiss, onDone)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageSheet(vm: AppViewModel, streams: List<Stream>, all: Boolean, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val s = streams.first()
    val targets = streams.filter { it.sessionId.isNotBlank() && it.canMessage != false }
    var preset by remember { mutableStateOf(PRESETS[0]) }
    var time by remember { mutableStateOf(LocalDateTime.now().plusMinutes(15)) }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    // Sending to everyone keeps the tokens in the text box and fills them per stream on send.
    fun preview(t: String) = if (all) t else fill(t, s, time, ctx)
    fun pick(p: Preset) {
        preset = p
        if (p.id != "custom") { time = defaultTime(p); text = preview(ctx.getString(p.text)) }
    }
    fun shift(minutes: Long) {
        time = time.plusMinutes(minutes)
        if (preset.id != "custom") text = preview(ctx.getString(preset.text))
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            val blocked = targets.isEmpty()
            if (all) {
                SheetHeader(stringResource(R.string.streamctl_message_all), pluralStringResource(R.plurals.streamctl_message_all_count, targets.size, targets.size))
                val skipped = streams.size - targets.size
                if (skipped > 0) ClientLimit(pluralStringResource(R.plurals.streamctl_message_skipped, skipped, skipped))
            } else {
                SheetHeader(stringResource(R.string.message_send), s)
                if (s.canMessage == false) ClientLimit(stringResource(R.string.message_no_messages, clientName(s)))
            }
            Spacer(Modifier.height(16.dp))
            PRESETS.groupBy { it.group }.forEach { (group, list) ->
                Text(stringResource(group), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    list.forEach { p -> FilterChip(selected = preset.id == p.id, onClick = { pick(p) }, label = { Text("${p.emoji}  ${stringResource(p.label)}") }) }
                }
            }
            if (preset.needsTime) {
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.message_when, time.format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm"))), style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-15L, -5L, 5L, 15L, 30L, 60L).forEach { m ->
                        OutlinedButton(onClick = { shift(m) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
                            Text(if (m > 0) stringResource(R.string.message_shift_plus, m) else stringResource(R.string.message_shift_minus, m))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                text, { text = it; if (preset.id != "custom") preset = PRESETS[0] },
                modifier = Modifier.fillMaxWidth(), minLines = 3, shape = RoundedCornerShape(14.dp),
                placeholder = { Text(stringResource(R.string.message_placeholder)) },
                label = { Text(stringResource(R.string.message_label)) },
            )
            if (all) Text(
                stringResource(R.string.streamctl_tokens_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
            )
            error?.let { Text(it, color = Alert, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.settings_cancel)) }
                Button(
                    onClick = {
                        scope.launch {
                            sending = true; error = null
                            if (all) {
                                val results = targets.map { t -> vm.messageStream(t.sessionId, fill(text.trim(), t, time, ctx)) }
                                val sent = results.count { it.isSuccess }
                                val failed = results.size - sent
                                when {
                                    failed == 0 -> onDone(ctx.resources.getQuantityString(R.plurals.streamctl_sent_all, sent, sent))
                                    sent > 0 -> onDone(ctx.resources.getQuantityString(R.plurals.streamctl_sent_partial, failed, sent, failed))
                                    else -> error = ctx.getString(R.string.streamctl_send_all_failed, results.firstNotNullOf { it.exceptionOrNull() }.message ?: ctx.getString(R.string.message_send_failed))
                                }
                            } else {
                                vm.messageStream(s.sessionId, text.trim())
                                    .onSuccess { onDone(ctx.getString(R.string.notif_stream_message_sent, s.viewer.ifBlank { ctx.getString(R.string.message_the_viewer) })) }
                                    .onFailure { e -> error = (e as? ApiException)?.let { it.detail.ifBlank { it.kind.message } } ?: e.message ?: ctx.getString(R.string.message_send_failed) }
                            }
                            sending = false
                        }
                    },
                    enabled = !sending && !blocked && text.isNotBlank(), modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (sending) stringResource(R.string.message_sending) else stringResource(R.string.message_send))
                }
            }
        }
    }
}

/** Stop a stream now, or show a reason first and stop it 5 seconds later (the web's "stop with a message"). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StopSheet(vm: AppViewModel, s: Stream, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val ctx = LocalContext.current
    var withMessage by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf(STOP_REASONS[0].first) }
    var text by remember { mutableStateOf(ctx.getString(STOP_REASONS[0].second)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            SheetHeader(stringResource(R.string.message_stream_controls), s)
            val linked = vm.settings.collectAsStateWithLifecycle().value.jellyfinLinked
            if (s.mediaControl == false) ClientLimit(stringResource(R.string.message_no_remote, clientName(s)))
            if (linked && s.mediaControl != false) {
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.message_group_playback), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                // Skip back/forward 30s and previous/next episode, like a remote. Seeks start from the
                // latest known position (live updates / polling), not the one when this sheet opened.
                fun position(): Long = vm.nowPlaying(vm.routes.value)?.streams?.firstOrNull { it.sessionId == s.sessionId }?.positionTicks ?: s.positionTicks
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    val remote: List<Triple<String, androidx.compose.ui.graphics.vector.ImageVector, suspend () -> Unit>> = listOf(
                        Triple(stringResource(R.string.message_previous), Icons.Rounded.SkipPrevious) { vm.jellyfin.playstate(s.sessionId, "PreviousTrack") },
                        Triple(stringResource(R.string.message_back_30), Icons.Rounded.Replay30) { vm.jellyfin.seek(s.sessionId, position() - 300_000_000L) },
                        Triple(stringResource(R.string.message_forward_30), Icons.Rounded.Forward30) { vm.jellyfin.seek(s.sessionId, position() + 300_000_000L) },
                        Triple(stringResource(R.string.message_next), Icons.Rounded.SkipNext) { vm.jellyfin.playstate(s.sessionId, "NextTrack") },
                    )
                    remote.forEach { (label, icon, run) ->
                        androidx.compose.material3.FilledTonalIconButton(
                            onClick = {
                                scope.launch {
                                    busy = true; error = null
                                    runCatching { run() }.onSuccess { onDone("$label · ${s.title}") }.onFailure { e -> error = e.message ?: ctx.getString(R.string.message_not_accepted) }
                                    busy = false
                                }
                            },
                            enabled = !busy && s.sessionId.isNotBlank(), modifier = Modifier.weight(1f),
                        ) { Icon(icon, label) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Pause" to Icons.Rounded.Pause, "Unpause" to Icons.Rounded.PlayArrow).forEach { (cmd, icon) ->
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    busy = true; error = null
                                    runCatching { vm.jellyfin.playstate(s.sessionId, cmd) }
                                        .onSuccess { onDone(ctx.getString(if (cmd == "Pause") R.string.message_paused else R.string.message_resumed, s.title)) }
                                        .onFailure { e -> error = e.message ?: ctx.getString(R.string.message_not_accepted) }
                                    busy = false
                                }
                            },
                            enabled = !busy && s.sessionId.isNotBlank(), modifier = Modifier.weight(1f),
                        ) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(if (cmd == "Pause") R.string.message_pause else R.string.message_resume)) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.stop), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !withMessage, onClick = { withMessage = false }, label = { Text(stringResource(R.string.message_stop_now)) })
                FilterChip(selected = withMessage, onClick = { withMessage = true }, label = { Text(stringResource(R.string.message_stop_with_message)) })
            }
            Spacer(Modifier.height(10.dp))
            if (withMessage) {
                Text(
                    stringResource(R.string.message_stop_explainer),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    STOP_REASONS.forEach { (label, t) ->
                        FilterChip(selected = reason == label, onClick = { reason = label; if (t != 0) text = ctx.getString(t) }, label = { Text(stringResource(label)) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    text, { text = it; reason = R.string.message_stop_custom }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                    shape = RoundedCornerShape(14.dp), label = { Text(stringResource(R.string.message_on_screen)) },
                )
            } else {
                Text(
                    stringResource(R.string.message_ends_playback, s.title, s.viewer.ifBlank { stringResource(R.string.message_this_viewer) }),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            error?.let { Text(it, color = Alert, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.settings_cancel)) }
                Button(
                    onClick = {
                        scope.launch {
                            busy = true; error = null
                            val r = if (withMessage) vm.stopStreamWithMessage(s.sessionId, text.trim()) else vm.stopStream(s.sessionId)
                            r.onSuccess { onDone(ctx.getString(R.string.message_stopped, s.title)) }
                                .onFailure { e -> error = (e as? ApiException)?.let { it.detail.ifBlank { it.kind.message } } ?: e.message ?: ctx.getString(R.string.message_stop_failed) }
                            busy = false
                        }
                    },
                    enabled = !busy && s.sessionId.isNotBlank() && (!withMessage || text.isNotBlank()),
                    colors = ButtonDefaults.buttonColors(containerColor = Alert),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (busy) stringResource(R.string.message_stopping) else if (withMessage) stringResource(R.string.message_confirm_stop) else stringResource(R.string.stop))
                }
            }
        }
    }
}

/** Stops every active stream: shows the chosen notice (where the player can show messages), then stops each one. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StopAllSheet(vm: AppViewModel, streams: List<Stream>, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val ctx = LocalContext.current
    val targets = streams.filter { it.sessionId.isNotBlank() }
    var reason by remember { mutableStateOf(STOP_REASONS[0].first) }
    var text by remember { mutableStateOf(ctx.getString(STOP_REASONS[0].second)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            SheetHeader(stringResource(R.string.streamctl_stop_all), pluralStringResource(R.plurals.streamctl_message_all_count, targets.size, targets.size))
            Spacer(Modifier.height(14.dp))
            Text(pluralStringResource(R.plurals.streamctl_stop_all_body, targets.size, targets.size), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.message_stop_explainer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                STOP_REASONS.forEach { (label, t) ->
                    FilterChip(selected = reason == label, onClick = { reason = label; if (t != 0) text = ctx.getString(t) }, label = { Text(stringResource(label)) })
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                text, { text = it; reason = R.string.message_stop_custom }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                shape = RoundedCornerShape(14.dp), label = { Text(stringResource(R.string.message_on_screen)) },
            )
            error?.let { Text(it, color = Alert, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.settings_cancel)) }
                Button(
                    onClick = {
                        requireUnlock(ctx, ctx.getString(R.string.streamctl_unlock_title), ctx.getString(R.string.streamctl_unlock_subtitle)) {
                            scope.launch {
                                busy = true; error = null
                                val results = vm.stopStreamsWithMessage(targets, text.trim(), ctx)
                                val stopped = results.count { it.isSuccess }
                                val failed = results.size - stopped
                                when {
                                    failed == 0 -> onDone(ctx.resources.getQuantityString(R.plurals.streamctl_stopped_all, stopped, stopped))
                                    stopped > 0 -> onDone(ctx.resources.getQuantityString(R.plurals.streamctl_stopped_partial, failed, stopped, failed))
                                    else -> error = ctx.getString(R.string.streamctl_stop_all_failed, results.firstNotNullOf { it.exceptionOrNull() }.message ?: ctx.getString(R.string.message_stop_failed))
                                }
                                busy = false
                            }
                        }
                    },
                    enabled = !busy && targets.isNotEmpty() && text.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Alert),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (busy) stringResource(R.string.message_stopping) else pluralStringResource(R.plurals.streamctl_stop_all_confirm, targets.size, targets.size))
                }
            }
        }
    }
}

/**
 * Shows the notice on each stream that can take messages (others are stopped straight away), then
 * refreshes once after the 5 second notice has run, instead of waiting per stream.
 */
private suspend fun AppViewModel.stopStreamsWithMessage(targets: List<Stream>, text: String, ctx: Context): List<Result<Unit>> {
    val api = dev.nerdytech.jellyglance.JellyGlanceApp.instance.api
    val results = targets.map { t ->
        runCatching { if (t.canMessage == false) api.stopSession(t.sessionId) else api.stopWithMessage(t.sessionId, fill(text, t, LocalDateTime.now(), ctx)) }
    }
    if (results.any { it.isSuccess }) {
        kotlinx.coroutines.delay(6000)
        refresh(listOf(dev.nerdytech.jellyglance.data.Catalogue.NOW_PLAYING, dev.nerdytech.jellyglance.data.Catalogue.LIVE_SESSIONS))
    }
    return results
}

/**
 * Asks for the phone's unlock (fingerprint, face or screen lock) before [onUnlocked]. A phone with no
 * screen lock set has nothing to ask for, so it goes straight through.
 */
internal fun requireUnlock(ctx: Context, title: String, subtitle: String, onUnlocked: () -> Unit) {
    val activity = generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }
        .filterIsInstance<androidx.fragment.app.FragmentActivity>().firstOrNull() ?: return
    val allowed = if (android.os.Build.VERSION.SDK_INT >= 30) BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    else BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    if (BiometricManager.from(activity).canAuthenticate(allowed) == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) return onUnlocked()
    val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle(subtitle).setAllowedAuthenticators(allowed).build()
    // Android 11+: the unlock must also unlock a hardware-backed key and use it (see UnlockKey), the same as the app lock.
    val cipher = if (android.os.Build.VERSION.SDK_INT >= 30) runCatching { dev.nerdytech.jellyglance.data.UnlockKey.cipher("jellyglance-confirm") }.getOrNull() else null
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            if (cipher == null || dev.nerdytech.jellyglance.data.UnlockKey.proven(result.cryptoObject?.cipher)) onUnlocked()
        }
    })
    if (cipher != null) prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher)) else prompt.authenticate(info)
}
