package dev.nerdytech.jellyglance.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R

/**
 * JellyGlance sessions from a Jellyfin sign-in expire (7 days for the app, 12 hours on older servers). The app renews them in good time
 * while it's in use; if that can't happen (an older JellyGlance, or the phone was offline), it warns
 * shortly before, ends the session cleanly when it lapses, and says so instead of letting
 * notifications, widgets and Approve buttons fail silently.
 */
object SessionWatch {
    private const val PREFS = "session-watch"
    private const val NOTIFICATION_ID = 1004
    const val WARN_BEFORE_MS = 60 * 60 * 1000L
    /** Without an issue time, renew once less than this is left. */
    private const val RENEW_BEFORE_MS = 6 * 60 * 60 * 1000L

    /** Swaps a session that's past half its life for a fresh one. Failures are left to the warnings. */
    suspend fun renewIfDue(context: Context) {
        val app = context.applicationContext as JellyGlanceApp
        val s = app.settings.value
        val old = s.sessionToken
        val left = remaining(context) ?: return
        val renewWithin = if (s.sessionIssued > 0 && s.sessionExp > s.sessionIssued) (s.sessionExp - s.sessionIssued) * 500 else RENEW_BEFORE_MS
        if (left !in 1..renewWithin) return
        val fresh = runCatching { app.auth.renew() }.getOrNull() ?: return
        if (fresh.exp <= 0) return
        // Only if the same session is still signed in (not signed out or switched meanwhile).
        app.settings.update { if (it.sessionToken == old) it.copy(sessionToken = fresh.token, sessionExp = fresh.exp, sessionIssued = fresh.issued, sessionExpired = false) else it }
        if (app.settings.value.sessionToken == fresh.token) signedIn(context)
    }

    /** Ends a session whose expiry has passed. Returns true if it just ended. */
    fun expireIfNeeded(context: Context): Boolean {
        val app = context.applicationContext as JellyGlanceApp
        val s = app.settings.value
        if (s.sessionToken.isBlank() || s.sessionExp <= 0 || System.currentTimeMillis() < s.sessionExp * 1000) return false
        app.settings.update { it.copy(sessionToken = "", sessionExp = 0, sessionExpired = true) }
        return true
    }

    /** Milliseconds until the session ends, or null when it doesn't expire / isn't signed in. */
    fun remaining(context: Context): Long? {
        val s = (context.applicationContext as JellyGlanceApp).settings.value
        if (s.sessionToken.isBlank() || s.sessionExp <= 0) return null
        return s.sessionExp * 1000 - System.currentTimeMillis()
    }

    /** Background check: end a lapsed session and post one notification per stage. */
    fun check(context: Context) {
        val app = context.applicationContext as JellyGlanceApp
        expireIfNeeded(context)
        val s = app.settings.value
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        when {
            s.sessionExpired && s.baseUrl.isNotBlank() -> {
                if (prefs.getBoolean("expiredShown", false)) return
                if (post(context, "Sign in to JellyGlance again", "Your session ended, so notifications, widgets and Approve buttons are paused. Tap to sign in.")) {
                    prefs.edit().putBoolean("expiredShown", true).apply()
                }
            }
            else -> {
                prefs.edit().putBoolean("expiredShown", false).apply()
                val left = remaining(context) ?: return
                val stage = "warn-${s.sessionExp}"
                if (left in 1..WARN_BEFORE_MS && prefs.getString("warned", "") != stage) {
                    if (post(context, "Your JellyGlance sign-in ends soon", "In about ${left / 60_000} minutes. Sign in again now to keep notifications and widgets working.")) {
                        prefs.edit().putString("warned", stage).apply()
                    }
                }
            }
        }
    }

    /** Clears the notification once the user has signed in again. */
    fun signedIn(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("expiredShown", false).apply()
    }

    /** Returns whether the notification was handed to Android (false without notification permission). */
    private fun post(context: Context, title: String, text: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, "signin"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_jelly).setColor(0xFF8B5CF8.toInt())
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true)
            .build()
        return try { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n); true } catch (_: SecurityException) { false }
    }
}
