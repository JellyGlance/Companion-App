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
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ManagedRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * New pending requests become notifications with Approve / Decline buttons (admins only).
 * Each request is notified once; its notification id is derived from the request so the button
 * can replace it with the outcome.
 */
/** Read-only mode: no Approve or Decline buttons. */
private fun readOnly(context: Context) = (context.applicationContext as JellyGlanceApp).settings.value.readOnly

object RequestNotifier {
    private const val PREFS = "request-alerts"
    private const val ACTION = "dev.nerdytech.jellyglance.REQUEST_ACTION"
    private const val GROUP = "dev.nerdytech.jellyglance.REQUESTS"
    private const val SUMMARY_ID = 1008

    internal fun idFor(r: String) = 20_000 + (r.hashCode() and 0x7FFF)

    suspend fun check(context: Context, pending: List<ManagedRequest>) {
        val app = context.applicationContext as JellyGlanceApp
        val s = app.settings.value
        if (!s.requestAlerts || !s.signedIn || !s.access.isAdmin) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("seen", emptySet()) ?: emptySet()
        // First run: remember what's already waiting instead of flooding the shade.
        if (!prefs.getBoolean("primed", false)) {
            prefs.edit().putBoolean("primed", true).putStringSet("seen", pending.map { it.key }.toSet()).apply()
            return
        }
        // Approved or declined somewhere else (the web, another phone): take its notification away.
        val pendingKeys = pending.map { it.key }.toSet()
        (seen - pendingKeys).forEach { NotificationManagerCompat.from(context).cancel(idFor(it)) }
        // A few at a time; the rest go out on the next checks. Only still-pending requests are remembered.
        val sent = pending.filter { it.key !in seen }.take(5).filter { notify(context, s.baseUrl, it) }.map { it.key }
        prefs.edit().putStringSet("seen", (seen intersect pending.map { it.key }.toSet()) + sent).apply()
        // Every check, so the summary and its "Approve all" follow swipes and requests handled elsewhere.
        run {
            // "Approve all" covers exactly the requests whose notifications are showing.
            RichNotify.summarize(context, JellyGlanceApp.CHANNEL_REQUESTS, GROUP, SUMMARY_ID, "requests", action = { ids ->
                val keys = pending.filter { idFor(it.key) in ids }.map { it.key }
                if (keys.size < 2 || readOnly(context)) null
                else NotificationCompat.Action.Builder(0, context.plural(R.plurals.notif_request_approve_all, keys.size), approveAll(context, keys)).setAuthenticationRequired(true).build()
            }) { context.plural(R.plurals.notif_request_summary, it) }
        }
    }

    private fun actionIntent(context: Context, r: ManagedRequest, action: String) = PendingIntent.getBroadcast(
        context, (r.key + action).hashCode(),
        Intent(context, RequestActionReceiver::class.java).setAction(ACTION)
            .putExtra("key", r.key).putExtra("requestId", r.requestId).putExtra("sourceId", r.sourceId)
            .putExtra("title", r.title).putExtra("action", action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal suspend fun notify(context: Context, baseUrl: String, r: ManagedRequest): Boolean {
        val open = PendingIntent.getActivity(
            context, idFor(r.key),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, "requests"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = RequestArt.builder(
            context, baseUrl, r, JellyGlanceApp.CHANNEL_REQUESTS, faceOf = r.requesterJellyfinId,
            status = context.getString(R.string.notif_request_by, r.requestedBy.ifBlank { context.getString(R.string.notif_request_someone) }),
        )
            .setContentIntent(open)
            .setGroup(GROUP)
            .setAutoCancel(true)
            .apply {
                // Unlock first, so a locked phone can't approve or decline. None at all in read-only mode.
                if (!readOnly(context)) {
                    addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_request_approve), actionIntent(context, r, "approve")).setAuthenticationRequired(true).build())
                    addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_request_decline), actionIntent(context, r, "decline")).setAuthenticationRequired(true).build())
                }
            }
            .build()
        return RichNotify.post(context, idFor(r.key), n, dev.nerdytech.jellyglance.data.AlertLog.REQUEST, "requests")
    }

    private fun approveAll(context: Context, keys: List<String>) = PendingIntent.getBroadcast(
        context, SUMMARY_ID,
        Intent(context, RequestActionReceiver::class.java).setAction(ACTION)
            .putStringArrayListExtra("keys", ArrayList(keys)).putExtra("action", "approve_all"),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** After "Approve all": the request notifications go, and one line says how it went. */
    fun showBulkResult(context: Context, keys: List<String>, text: String) {
        val nm = NotificationManagerCompat.from(context)
        keys.forEach { nm.cancel(idFor(it)) }
        nm.cancel(SUMMARY_ID)
        val n = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
            .setContentTitle(text).setTimeoutAfter(8000).setAutoCancel(true).setOnlyAlertOnce(true)
            .build()
        try { nm.notify(SUMMARY_ID, n) } catch (_: SecurityException) {}
        dev.nerdytech.jellyglance.data.AlertLog.add(context, dev.nerdytech.jellyglance.data.AlertLog.ACTION, text, "", "requests")
    }

    /** "Couldn't approve Dune: timeout" (or decline), for the notification and the widget's buttons. */
    internal fun failed(context: Context, action: String, title: String, message: String?): String = context.getString(
        if (action == "approve") R.string.notif_request_approve_title_failed else R.string.notif_request_decline_title_failed,
        title, message ?: context.getString(R.string.notif_error_fallback),
    )

    fun showResult(context: Context, key: String, text: String) {
        val n = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_jelly).setColor(0xFF8B5CF8.toInt())
            .setContentTitle(text).setGroup(GROUP).setTimeoutAfter(8000).setAutoCancel(true).setOnlyAlertOnce(true)
            .build()
        // The request's own notification goes; the outcome is a tagged note so summaries don't count it.
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(idFor(key))
        try { nm.notify("result", idFor(key), n) } catch (_: SecurityException) {}
        dev.nerdytech.jellyglance.data.AlertLog.add(context, dev.nerdytech.jellyglance.data.AlertLog.ACTION, text, "", "requests")
    }
}

/** Handles the Approve / Decline buttons on a request notification. */
class RequestActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as JellyGlanceApp
        if (intent.getStringExtra("action") == "approve_all") {
            val keys = intent.getStringArrayListExtra("keys").orEmpty()
            val done = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val r = runCatching {
                        // Only requests whose notification is still showing: one swiped away since wasn't looked at.
                        val showing = runCatching {
                            context.getSystemService(android.app.NotificationManager::class.java).activeNotifications.map { it.id }.toSet()
                        }.getOrDefault(emptySet())
                        val items = app.requestAdmin.queue().requests.filter { it.pending && it.key in keys && RequestNotifier.idFor(it.key) in showing }
                        items.size to app.requestAdmin.bulk("approve", items)
                    }
                    RequestNotifier.showBulkResult(
                        context, keys,
                        r.fold(
                            { (n, b) ->
                                if (b.failed == 0) context.plural(R.plurals.notif_request_approved_count, n)
                                else context.getString(R.string.notif_request_approved_partial, b.succeeded, b.failed)
                            },
                            { context.getString(R.string.notif_request_approve_failed, it.message ?: context.getString(R.string.notif_error_fallback)) },
                        ),
                    )
                    SyncWorker.runNow(context)
                } finally {
                    done.finish()
                }
            }
            return
        }
        val key = intent.getStringExtra("key") ?: return
        val requestId = intent.getStringExtra("requestId") ?: return
        val sourceId = intent.getStringExtra("sourceId").orEmpty()
        val title = intent.getStringExtra("title").orEmpty()
        val action = intent.getStringExtra("action") ?: return
        val done = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val r = runCatching { app.requestAdmin.actById(requestId, sourceId, action) }
                RequestNotifier.showResult(
                    context, key,
                    if (r.isSuccess) context.getString(if (action == "approve") R.string.notif_request_approved else R.string.notif_request_declined, title)
                    else RequestNotifier.failed(context, action, title, r.exceptionOrNull()?.message),
                )
            } finally {
                done.finish()
            }
        }
    }
}
