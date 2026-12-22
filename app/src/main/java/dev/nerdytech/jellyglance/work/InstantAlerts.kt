package dev.nerdytech.jellyglance.work

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Instant alerts: Android runs background checks at most every 15 minutes, so with this on the app
 * keeps the live connection open in a foreground service instead. New and ended streams trigger a
 * check straight away (JellyGlance pushes them), and everything else (requests, server alerts) is
 * checked every minute. Costs some battery and shows a silent, permanent notification.
 */
class InstantAlerts : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as JellyGlanceApp
        if (!app.settings.value.instantAlerts || !app.settings.value.configured) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification(),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        if (!running) {
            running = true
            app.live.onStreamsChanged = { SyncWorker.runSoon(this) }
            scope.launch {
                while (isActive) {
                    val s = app.settings.value
                    if (!s.instantAlerts || !s.configured) { stopSelf(); break }
                    app.live.start() // Reconnects after a renewed session, a dropped network or a server change.
                    SyncWorker.runSoon(this@InstantAlerts)
                    delay(CHECK_EVERY_MS)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        (application as JellyGlanceApp).live.onStreamsChanged = null
        super.onDestroy()
    }

    private fun notification() = NotificationCompat.Builder(this, JellyGlanceApp.CHANNEL_INSTANT)
        .setSmallIcon(R.drawable.ic_stat_jelly).setColor(0xFF8B5CF8.toInt())
        .setContentTitle(getString(R.string.notif_instant_title))
        .setContentText(getString(R.string.notif_instant_text))
        .setOngoing(true).setShowWhen(false)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .setContentIntent(
            PendingIntent.getActivity(
                this, NOTIFICATION_ID,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, "dashboard"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        .build()

    /** Starts the service again after the phone restarts or the app is updated. */
    class Restart : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) sync(context)
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 1006
        private const val CHECK_EVERY_MS = 60_000L
        @Volatile private var running = false

        /** Starts or stops the service to match the setting. Only call while the app may start one (on screen, boot). */
        fun sync(context: Context) {
            val s = (context.applicationContext as JellyGlanceApp).settings.value
            val intent = Intent(context, InstantAlerts::class.java)
            if (s.instantAlerts && s.configured) {
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else if (running) {
                context.stopService(intent)
            }
        }

        /** While the service runs, the live connection stays open after the app leaves the screen. */
        val keepsLiveOpen: Boolean get() = running
    }
}
