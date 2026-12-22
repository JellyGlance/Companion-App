package dev.nerdytech.jellyglance.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.nerdytech.jellyglance.R
import androidx.compose.ui.unit.dp

/**
 * Plain http:// stays allowed (home servers on the LAN often have no certificate), but the user
 * should know that passwords, session tokens and API keys travel unencrypted.
 */
object PlainHttp {
    fun isPlain(url: String): Boolean = url.trim().startsWith("http://", ignoreCase = true)

    fun warning(what: String? = null, ctx: android.content.Context = dev.nerdytech.jellyglance.JellyGlanceApp.instance): String =
        ctx.getString(R.string.common_plain_http_warning, what ?: ctx.getString(R.string.common_plain_http_what))
}

/** Shown under an address field while the address is http://. */
@Composable
fun PlainHttpWarning(url: String, modifier: Modifier = Modifier, what: String = stringResource(R.string.common_plain_http_what)) {
    if (!PlainHttp.isPlain(url)) return
    Row(modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.common_plain_http_warning, what), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}
