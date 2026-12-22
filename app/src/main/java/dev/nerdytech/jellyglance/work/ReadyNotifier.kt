package dev.nerdytech.jellyglance.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ManagedRequest

/**
 * "It's ready": when something you requested becomes available in Jellyfin, say so once,
 * with a tap that opens the title. Uses the request list the background sync already loads.
 */
object ReadyNotifier {
    private const val PREFS = "ready-alerts"
    private const val GROUP = "dev.nerdytech.jellyglance.READY"
    private const val SUMMARY_ID = 1007

    private fun mine(r: ManagedRequest, userName: String, userId: String) =
        (userId.isNotBlank() && r.requesterJellyfinId == userId) || (userName.isNotBlank() && r.requestedBy.equals(userName, true))

    suspend fun check(context: Context, requests: List<ManagedRequest>) {
        val app = context.applicationContext as JellyGlanceApp
        val s = app.settings.value
        if (!s.readyAlerts || !s.signedIn) return
        val ready = requests.filter { mine(it, s.sessionUser, s.sessionUserId) && (it.available || it.availability.equals("Available", true)) }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("seen", emptySet()) ?: emptySet()
        // First run: everything already available counts as seen, so nobody gets a backlog.
        if (!prefs.getBoolean("primed", false)) {
            prefs.edit().putBoolean("primed", true).putStringSet("seen", ready.map { it.key }.toSet()).apply()
            return
        }
        if (!canNotify(context)) return  // keep everything eligible until notifications are allowed
        // A few at a time; the rest stay unseen and go out on the next checks.
        // Several requests for one title (seasons, 4K, re-requests) become one alert; all of them count as seen.
        val fresh = ready.filter { it.key !in seen }.groupBy { it.jellyfinItemId ?: it.title.lowercase() }.values
        val sent = fresh.take(5).filter { notify(context, s.baseUrl, it.first()) }.flatMap { group -> group.map { it.key } }
        // Remember only what's still available (so nothing is dropped from the middle of the set) plus what just went out.
        val readyKeys = ready.map { it.key }.toSet()
        prefs.edit().putStringSet("seen", (seen intersect readyKeys) + sent).apply()
        // Every check, so it follows swipes and never outlives the alerts it covers.
        RichNotify.summarize(context, JellyGlanceApp.CHANNEL_REQUESTS, GROUP, SUMMARY_ID, "requests") { context.plural(R.plurals.notif_ready_summary, it) }
    }

    private fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Returns whether the notification was handed to Android. */
    internal suspend fun notify(context: Context, baseUrl: String, r: ManagedRequest): Boolean {
        val id = 30_000 + (r.key.hashCode() and 0x7FFF)
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_TAB, "requests")
            .apply { r.jellyfinItemId?.let { putExtra(MainActivity.EXTRA_ITEM, it); putExtra(MainActivity.EXTRA_ITEM_TITLE, r.title) } }
        val open = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // Your own request: no need for your own picture on the poster.
        val n = RequestArt.builder(context, baseUrl, r, JellyGlanceApp.CHANNEL_REQUESTS, faceOf = null, status = context.getString(R.string.notif_ready_status))
            .setContentIntent(open).setAutoCancel(true)
            .setGroup(GROUP)
            .build()
        return RichNotify.post(context, id, n, dev.nerdytech.jellyglance.data.AlertLog.READY, "requests", item = r.jellyfinItemId, itemTitle = r.title)
    }
}
