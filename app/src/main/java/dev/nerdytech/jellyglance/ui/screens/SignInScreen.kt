package dev.nerdytech.jellyglance.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.Auth
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.theme.LocalBrand
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sign in with a JellyGlance account the way the web dashboard does: Quick Connect, Jellyfin password or a local account. */
@Composable
fun SignInScreen(
    vm: AppViewModel, baseUrl: String, onDone: () -> Unit, onBack: () -> Unit,
    allowApiKey: Boolean = true, notice: String? = null,
) {
    val base = baseUrl.trim().trimEnd('/')
    val brand = LocalBrand.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf<Auth.Config?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var qc by remember { mutableStateOf<Auth.QuickConnect?>(null) }
    var busy by remember { mutableStateOf(false) }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }

    fun message(e: Throwable) = (e as? ApiException)?.let { if (it.detail.isNotBlank()) it.detail else it.kind.message } ?: e.message.orEmpty()

    LaunchedEffect(base) {
        runCatching { vm.auth.config(base) }.onSuccess { config = it }.onFailure { error = message(it) }
    }

    // Poll Jellyfin until the code is approved, then trade the secret for a JellyGlance session.
    LaunchedEffect(qc) {
        val code = qc ?: return@LaunchedEffect
        repeat(100) {
            delay(3000)
            val approved = runCatching { vm.auth.quickConnectApproved(base, code.secret) }.getOrDefault(false)
            if (approved) {
                runCatching { vm.auth.quickConnectFinish(base, code.secret) }
                    .onSuccess { vm.saveSession(base, it); onDone() }
                    .onFailure { error = message(it); qc = null }
                return@LaunchedEffect
            }
        }
        qc = null
        error = ctx.getString(R.string.signin_code_expired)
    }

    fun passwordSignIn() {
        busy = true
        error = null
        scope.launch {
            runCatching { if (config?.jellyfin == true) vm.auth.jellyfin(base, user.trim(), pass) else vm.auth.local(base, user.trim(), pass) }
                .onSuccess { pass = ""; vm.saveSession(base, it); onDone() }
                .onFailure { error = if ((it as? ApiException)?.kind == ApiException.Kind.AUTH) ctx.getString(R.string.signin_wrong_password) else message(it) }
            busy = false
        }
    }

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(brand.primary.copy(alpha = 0.25f), MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background))),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp).widthIn(max = 520.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth()) { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back)) } }
            Image(painterResource(R.drawable.jelly_logo), null, Modifier.size(88.dp))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.signin_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                listOfNotNull(Uri.parse(base).host, config?.version?.takeIf { it.isNotBlank() }?.let { "v$it" }).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            notice?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(24.dp))

            val cfg = config
            when {
                cfg == null && error == null -> CircularProgressIndicator()
                cfg?.oidc == true -> Text(
                    stringResource(R.string.signin_sso_unsupported, cfg.label.ifBlank { "OIDC" }),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                )
                cfg != null -> {
                    if (cfg.jellyfin) {
                        Card(
                            Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Quick Connect", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.signin_qc_desc),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(16.dp))
                                val code = qc
                                if (code == null) {
                                    Button(onClick = {
                                        error = null
                                        busy = true
                                        scope.launch {
                                            runCatching { vm.auth.quickConnectStart(base) }.onSuccess { qc = it }.onFailure { error = message(it) }
                                            busy = false
                                        }
                                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text(stringResource(R.string.signin_get_code)) }
                                } else {
                                    Text(
                                        code.code.chunked(3).joinToString(" "),
                                        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 40.sp, letterSpacing = 4.sp,
                                        color = brand.primary,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        stringResource(R.string.signin_qc_instructions),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    if (code.url.isNotBlank()) {
                                        FilledTonalButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(code.url))) } }) {
                                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(stringResource(R.string.signin_approve_in_jellyfin))
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.signin_waiting), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        Row(Modifier.padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                            HorizontalDivider(Modifier.weight(1f))
                            Text("  ${stringResource(R.string.signin_or_password)}  ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            HorizontalDivider(Modifier.weight(1f))
                        }
                    }
                    OutlinedTextField(
                        value = user, onValueChange = { user = it }, singleLine = true,
                        label = { Text(stringResource(if (cfg.jellyfin) R.string.signin_jellyfin_username else R.string.signin_username)) }, leadingIcon = { Icon(Icons.Rounded.Person, null) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pass, onValueChange = { pass = it }, singleLine = true, label = { Text(stringResource(R.string.signin_password)) },
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { IconButton(onClick = { showPass = !showPass }) { Icon(if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, stringResource(R.string.signin_show_password)) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = ::passwordSignIn, enabled = !busy && user.isNotBlank(), modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.signin_sign_in))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(if (cfg.jellyfin) R.string.signin_password_note_jellyfin else R.string.signin_password_note_local),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                }
            }
            error?.let {
                Spacer(Modifier.height(16.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onBack) { Text(stringResource(if (allowApiKey) R.string.settings_back else R.string.signin_change_server)) }
            Spacer(Modifier.height(12.dp))
        }
    }
}
