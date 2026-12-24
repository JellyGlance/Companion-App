package dev.nerdytech.jellyglance.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.AppSettings
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.data.SettingsBackup
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.theme.JellyGlanceTheme
import dev.nerdytech.jellyglance.ui.theme.ThemePresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** QR code for [text], one pixel per module (draw it with FilterQuality.None so it stays sharp). */
fun qrCode(text: String): ImageBitmap {
    val hints = mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8")
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/**
 * Applies preferences from another phone or a backup and does what the Settings toggles would:
 * asks for notification permission, reschedules the digest, redraws widgets.
 */
@Composable
internal fun rememberApplyPrefs(vm: AppViewModel): (org.json.JSONObject) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) dev.nerdytech.jellyglance.work.SyncWorker.runNow(ctx)
    }
    return { prefs ->
        val before = vm.settings.value
        vm.updateSettings { SettingsBackup.apply(it, prefs) }
        val after = vm.settings.value
        val alerting = after.alerts || after.streamAlerts || after.requestAlerts || after.readyAlerts || after.transcodeAlerts || after.digest
        if (alerting && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (before.digest != after.digest || before.digestHour != after.digestHour || before.weeklyRecap != after.weeklyRecap) {
            dev.nerdytech.jellyglance.work.DigestWorker.schedule(ctx, replace = true)
        }
        if (before.widgetTheme != after.widgetTheme) scope.launch { dev.nerdytech.jellyglance.widget.WidgetLists.updateAll(ctx) }
        if (after.configured) dev.nerdytech.jellyglance.work.SyncWorker.runNow(ctx)
    }
}

@Composable
private fun EntryRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ChangeList(items: List<Int>) {
    Column {
        items.forEach { Text("• " + stringResource(it), style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Settings > Connection: "Set up another phone" and its QR code. */
@Composable
fun SetupShareRow(settings: AppSettings) {
    var open by remember { mutableStateOf(false) }
    EntryRow(Icons.Rounded.QrCode2, stringResource(R.string.setupshare_row), stringResource(R.string.setupshare_row_desc)) { open = true }
    if (!open) return
    val link = SettingsBackup.link(settings)
    val qr = remember(link) { runCatching { qrCode(link) }.getOrNull() }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.setupshare_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                // Always dark on white, whatever the theme: phone cameras read that most reliably.
                qr?.let {
                    Image(
                        it, stringResource(R.string.setupshare_qr_desc),
                        filterQuality = FilterQuality.None, contentScale = ContentScale.Fit,
                        modifier = Modifier.size(240.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.setupshare_scan), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.setupshare_no_secrets),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.settings_close)) } },
    )
}

/**
 * Asks before applying a set-up link opened on a phone that is already set up. Only the
 * preferences change; the server and sign-in stay. On a new phone SetupScreen uses the link instead.
 */
@Composable
fun SetupLinkPrompt(vm: AppViewModel, locked: Boolean) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val link by SettingsBackup.pending.collectAsStateWithLifecycle()
    val apply = rememberApplyPrefs(vm)
    val incoming = link ?: return
    if (locked || !settings.configured) return
    val other = incoming.server?.takeIf { it.trimEnd('/').lowercase() != settings.baseUrl.trim().trimEnd('/').lowercase() }
    if (other != null) {
        val saved = vm.savedServer(other)
        JellyGlanceTheme(settings.theme, settings.dynamicColor, ThemePresets.resolve(settings.themeName, settings.serverTheme)) {
            AlertDialog(
                onDismissRequest = { SettingsBackup.pending.value = null },
                title = { Text(stringResource(if (saved != null) R.string.setuplink_switch_title else R.string.setuplink_add_title)) },
                text = { Text(stringResource(if (saved != null) R.string.setuplink_switch_text else R.string.setuplink_add_text, Fields.displayHost(other), Fields.displayHost(settings.baseUrl))) },
                confirmButton = {
                    TextButton(onClick = {
                        if (saved != null) { SettingsBackup.pending.value = null; vm.switchServer(saved) }
                        // Setup opens for the new server and takes the link from there (prefilled, then sign in).
                        else vm.addServer()
                    }) { Text(stringResource(if (saved != null) R.string.setuplink_switch else R.string.setuplink_add)) }
                },
                dismissButton = { OutlinedButton(onClick = { SettingsBackup.pending.value = null }) { Text(stringResource(R.string.settings_cancel)) } },
            )
        }
        return
    }
    val changes = SettingsBackup.changes(settings, SettingsBackup.apply(settings, incoming.prefs))
    JellyGlanceTheme(settings.theme, settings.dynamicColor, ThemePresets.resolve(settings.themeName, settings.serverTheme)) {
        AlertDialog(
            onDismissRequest = { SettingsBackup.pending.value = null },
            title = { Text(stringResource(R.string.setupshare_apply_title)) },
            text = {
                Column {
                    if (changes.isEmpty()) Text(stringResource(R.string.setupshare_nothing))
                    else {
                        Text(stringResource(R.string.setupshare_apply_text))
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.backup_will_change), style = MaterialTheme.typography.titleSmall)
                        ChangeList(changes)
                    }
                }
            },
            confirmButton = {
                if (changes.isEmpty()) TextButton(onClick = { SettingsBackup.pending.value = null }) { Text(stringResource(R.string.backup_ok)) }
                else TextButton(onClick = { SettingsBackup.pending.value = null; apply(incoming.prefs) }) { Text(stringResource(R.string.setupshare_apply)) }
            },
            dismissButton = {
                if (changes.isNotEmpty()) OutlinedButton(onClick = { SettingsBackup.pending.value = null }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
}

/** Settings > About: "Back up settings" and "Restore settings" (no keys, tokens or sign-in in the file). */
@Composable
fun BackupRows(vm: AppViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val apply = rememberApplyPrefs(vm)
    var restoring by remember { mutableStateOf<SettingsBackup.Incoming?>(null) }
    var switchTo by remember { mutableStateOf<SettingsBackup.Incoming?>(null) }
    var badFile by remember { mutableStateOf(false) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = SettingsBackup.backup(vm.settings.value)
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
            }
            Toast.makeText(ctx, if (ok) R.string.backup_saved else R.string.backup_save_failed, Toast.LENGTH_SHORT).show()
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    // Read one byte past the limit so an oversized file is refused rather than cut short.
                    val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(SettingsBackup.MAX_FILE_BYTES + 1) }
                    if (bytes.size > SettingsBackup.MAX_FILE_BYTES) null else SettingsBackup.parseBackup(String(bytes))
                }.getOrNull()
            }
            if (parsed == null) badFile = true else restoring = parsed
        }
    }

    EntryRow(Icons.Rounded.Save, stringResource(R.string.backup_save), stringResource(R.string.backup_save_desc)) {
        save.launch("jellyglance-settings-${java.time.LocalDate.now()}.json")
    }
    EntryRow(Icons.Rounded.Restore, stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_desc)) {
        open.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    }

    fun differs(server: String?) = server != null && server.trimEnd('/') != vm.settings.value.baseUrl.trim().trimEnd('/')

    restoring?.let { file ->
        val current = vm.settings.value
        val changes = SettingsBackup.changes(current, SettingsBackup.apply(current, file.prefs))
        AlertDialog(
            onDismissRequest = { restoring = null },
            title = { Text(stringResource(R.string.backup_restore_title)) },
            text = {
                Column {
                    if (changes.isEmpty()) Text(stringResource(R.string.setupshare_nothing))
                    else {
                        Text(stringResource(R.string.backup_will_change), style = MaterialTheme.typography.titleSmall)
                        ChangeList(changes)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    restoring = null
                    if (changes.isNotEmpty()) apply(file.prefs)
                    if (differs(file.server)) switchTo = file
                    else if (changes.isNotEmpty()) Toast.makeText(ctx, R.string.backup_restored, Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.backup_restore_action)) }
            },
            dismissButton = { OutlinedButton(onClick = { restoring = null }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }

    switchTo?.let { file ->
        val server = file.server ?: return@let
        AlertDialog(
            onDismissRequest = { switchTo = null },
            title = { Text(stringResource(R.string.backup_switch_title)) },
            text = { Text(stringResource(R.string.backup_switch_text, server, vm.settings.value.baseUrl)) },
            confirmButton = {
                TextButton(onClick = {
                    switchTo = null
                    // A different server never gets this one's key, session, Jellyfin link or certificate:
                    // everything tied to the old server is cleared, so the app goes back to sign-in.
                    vm.updateSettings {
                        it.copy(
                            baseUrl = server, insecure = file.insecure, apiKey = "", certPin = "",
                            sessionToken = "", sessionUser = "", sessionRole = "", sessionUserId = "", sessionExp = 0, sessionIssued = 0,
                            sessionExpired = false, sessionPermissions = null,
                            jellyfinUrl = "", jellyfinToken = "", jellyfinUserId = "",
                            pinned = emptyMap(), dismissed = emptyMap(), serverTheme = emptyList(),
                        )
                    }
                }) { Text(stringResource(R.string.backup_switch_yes)) }
            },
            dismissButton = { OutlinedButton(onClick = { switchTo = null }) { Text(stringResource(R.string.backup_switch_no)) } },
        )
    }

    if (badFile) {
        AlertDialog(
            onDismissRequest = { badFile = false },
            title = { Text(stringResource(R.string.backup_restore)) },
            text = { Text(stringResource(R.string.backup_bad_file)) },
            confirmButton = { TextButton(onClick = { badFile = false }) { Text(stringResource(R.string.backup_ok)) } },
        )
    }
}

/** InputStream.readNBytes is Android 13+; this reads at most [max] bytes on any version. */
private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < max) {
        val n = read(buf, 0, minOf(buf.size, max - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
