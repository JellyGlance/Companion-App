package dev.nerdytech.jellyglance.data

import java.security.MessageDigest

/**
 * Who cached data belongs to: the server plus the signed-in account, or the API key when nobody is
 * signed in. Cached screens and the offline copy are kept per account, so data one account was
 * allowed to see is never shown after switching to another (or after a session is rejected and
 * the app falls back to the API key).
 */
fun AppSettings.cacheAccount(): String {
    val server = baseUrl.trim().trimEnd('/')
    val who = when {
        signedIn -> "user:" + sessionUser + "/" + sessionUserId
        apiKey.isNotBlank() -> "key:" + sha256(apiKey.trim()).take(16)
        else -> "none"
    }
    return "$server|$who"
}

internal fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
