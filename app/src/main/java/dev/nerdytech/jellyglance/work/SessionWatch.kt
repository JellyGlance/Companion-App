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
                if (post(context, expiresAt = null)) {
                    prefs.edit().putBoolean("expiredShown", true).apply()
                }
            }
            else -> {
                prefs.edit().putBoolean("expiredShown", false).apply()
                val left = remaining(context) ?: return
                val stage = "warn-${s.sessionExp}"
                if (left in 1..WARN_BEFORE_MS && prefs.getString("warned", "") != stage) {
                    if (post(context, expiresAt = s.sessionExp * 1000)) {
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

    /**
     * "Sign-in ends soon" (amber, with a live countdown to [expiresAt]) or, with no time,
     * "You've been signed out" (red). Both have a Sign in button.
     * Returns whether the notification was handed to Android (false without notification permission).
     */
    internal fun post(context: Context, expiresAt: Long?): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, "signin"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_jelly)
            .setContentIntent(open).setAutoCancel(true)
            .addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_session_sign_in), open).build())
        val s = (context.applicationContext as JellyGlanceApp).settings.value
        val who = s.sessionUser.ifBlank { null }
        if (expiresAt != null) {
            val at = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(expiresAt))
            // How much of the sign-in is left, when its start is known.
            val issued = s.sessionIssued * 1000
            val left = if (issued in 1 until expiresAt) (expiresAt - System.currentTimeMillis()).toFloat() / (expiresAt - issued) else null
            CardNotify.apply(
                context, b, CardNotify.AMBER, R.drawable.ic_nt_timer,
                title = context.getString(R.string.notif_session_soon_title),
                text = context.getString(R.string.notif_session_soon_text),
                headline = context.getString(R.string.notif_session_soon_headline),
                caption = listOfNotNull(who, context.getString(R.string.notif_session_ends_at, at)).joinToString(" · "),
                rows = listOf(
                    CardNotify.Row(R.drawable.ic_nt_warning, context.getString(R.string.notif_session_soon_row_stop)),
                    CardNotify.Row(R.drawable.ic_nt_check, context.getString(R.string.notif_session_soon_row_renew)),
                ),
                countdownTo = expiresAt,
                progress = left,
            )
            // The header counts down too, and the notification goes once it's over.
            b.setWhen(expiresAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .setTimeoutAfter((expiresAt - System.currentTimeMillis()).coerceAtLeast(1))
        } else {
            CardNotify.apply(
                context, b, CardNotify.RED, R.drawable.ic_nt_lock,
                title = context.getString(R.string.notif_session_out_title),
                text = context.getString(R.string.notif_session_out_text),
                headline = context.getString(R.string.notif_session_out_headline),
                caption = listOfNotNull(who, context.getString(R.string.notif_session_ended)).joinToString(" · "),
                rows = listOf(
                    CardNotify.Row(R.drawable.ic_nt_warning, context.getString(R.string.notif_session_out_row_paused)),
                    CardNotify.Row(R.drawable.ic_nt_check, context.getString(R.string.notif_session_out_row_tap)),
                ),
            )
        }
        return RichNotify.post(context, NOTIFICATION_ID, b.build(), dev.nerdytech.jellyglance.data.AlertLog.SIGN_IN, "signin")
    }
}
