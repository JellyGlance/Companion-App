package dev.nerdytech.jellyglance.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.nerdytech.jellyglance.data.CrashReporter

/** After a crash: offer to report it on GitHub or share it. Nothing is sent without a tap. */
@Composable
fun CrashPrompt() {
    val ctx = LocalContext.current
    var report by remember { mutableStateOf<CrashReporter.Report?>(null) }
    var details by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { report = CrashReporter.pending(ctx) }
    val r = report ?: return
    fun done() { CrashReporter.clear(ctx); report = null }
    AlertDialog(
        onDismissRequest = { done() },
        title = { Text("JellyGlance closed unexpectedly") },
        text = {
            Column {
                Text("A crash report was saved on this phone. Sending it helps fix the problem. Server addresses and tokens are removed; you can read it first.")
                if (details) Text(
                    r.text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.padding(top = 10.dp).heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                ) else TextButton(onClick = { details = true }) { Text("Show report") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // Only clear the report once the browser actually opened; otherwise it stays for another try.
                val opened = runCatching {
                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(CrashReporter.issueUrl(r))))
                }.isSuccess
                if (opened) done() else android.widget.Toast.makeText(ctx, "No app can open the link. Try Share instead.", android.widget.Toast.LENGTH_LONG).show()
            }) { Text("Report on GitHub") }
        },
        dismissButton = {
            Column {
                TextButton(onClick = {
                    val share = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, r.title).putExtra(Intent.EXTRA_TEXT, r.text)
                    if (runCatching { ctx.startActivity(Intent.createChooser(share, "Share crash report")) }.isSuccess) done()
                }) { Text("Share") }
                TextButton(onClick = { done() }) { Text("Not now") }
            }
        },
    )
}
