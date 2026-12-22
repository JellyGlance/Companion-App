package dev.nerdytech.jellyglance.work

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.nerdytech.jellyglance.BuildConfig
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Updater
import java.util.concurrent.TimeUnit

/** Once a day: is there a newer Companion release on GitHub? Posts one notification per new version. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as JellyGlanceApp
        val s = app.settings.value
        if (!s.updateChecks) return Result.success()
        val r = (Updater(applicationContext).check() as? Updater.Check.Available)?.release ?: return Result.success()
        if (r.version == s.skippedUpdate) return Result.success()
        val prefs = applicationContext.getSharedPreferences("updates", Context.MODE_PRIVATE)
        if (prefs.getString("notified", "") == r.version) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()
        if (notify(applicationContext, r)) prefs.edit().putString("notified", r.version).apply()
        return Result.success()
    }

    /** "Skip this version" on the notification. */
    class Skip : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val version = intent.getStringExtra("version") ?: return
            (context.applicationContext as JellyGlanceApp).settings.update { it.copy(skippedUpdate = version) }
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    companion object {
        private const val NAME = "jellyglance-update-check"
        private const val NOTIFICATION_ID = 1003

        /** The first few lines of the release notes, without Markdown. */
        private fun highlights(notes: String): List<String> = notes.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("!") && !it.startsWith("<") && !it.startsWith("#") && !it.startsWith("---") }
            .map { line ->
                val text = line.removePrefix("- ").removePrefix("* ").replace("**", "").replace("`", "")
                    .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
                text
            }
            .take(4).toList()

        /** "Update available" with the version, what's new, and Update / Skip this version. */
        internal fun notify(context: Context, r: Updater.Release): Boolean {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return false
            val open = PendingIntent.getActivity(
                context, NOTIFICATION_ID,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, "dashboard"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val skip = PendingIntent.getBroadcast(
                context, NOTIFICATION_ID,
                Intent(context, Skip::class.java).putExtra("version", r.version),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val current = BuildConfig.VERSION_NAME.removeSuffix("-debug")
            val n = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_UPDATES)
                .setSmallIcon(R.drawable.ic_stat_jelly)
                .setContentIntent(open).setAutoCancel(true)
                .addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_update_action), open).build())
                .addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_update_skip), skip).build())
                .let {
                    CardNotify.apply(
                        context, it, CardNotify.PURPLE, R.drawable.ic_nt_update,
                        title = context.getString(R.string.notif_update_title),
                        text = context.getString(R.string.notif_update_text, r.version, current),
                        headline = "$current  →  ${r.version}",
                        caption = context.getString(R.string.notif_update_caption),
                        rows = highlights(r.notes).map { CardNotify.Row(R.drawable.ic_nt_sparkle, it) },
                    )
                }
                .build()
            return RichNotify.post(context, NOTIFICATION_ID, n, dev.nerdytech.jellyglance.data.AlertLog.UPDATE, "dashboard")
        }

        fun schedule(context: Context) {
            if (!Updater.canSelfUpdate) return
            val req = PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
