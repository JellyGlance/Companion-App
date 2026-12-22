package dev.nerdytech.jellyglance.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Catalogue
import dev.nerdytech.jellyglance.data.Models
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.data.Level
import dev.nerdytech.jellyglance.data.RouteState
import dev.nerdytech.jellyglance.widget.GlanceWidget
import dev.nerdytech.jellyglance.widget.WidgetSnapshot
import java.util.concurrent.TimeUnit

/**
 * Background refresh: feeds the home-screen widget and raises notifications for new problems
 * (failed health flags, stalled downloads, open issues) and, optionally, for new streams.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as JellyGlanceApp
        SessionWatch.renewIfDue(applicationContext)
        SessionWatch.check(applicationContext)
        // Follow role changes made on the server (promoted, demoted, permissions edited).
        if (app.settings.value.signedIn) {
            dev.nerdytech.jellyglance.data.Access.load(app.api)?.let { a ->
                app.settings.update { if (it.signedIn && (it.sessionRole != a.role || it.sessionPermissions != a.permissions)) it.copy(sessionRole = a.role, sessionPermissions = a.permissions) else it }
            }
        }
        val settings = app.settings.value
        if (!settings.configured) {
            // Nothing that was playing is known to still be playing.
            StreamNotifier.clearAll(applicationContext)
            TranscodeNotifier.clear(applicationContext)
            LiveFollow.stop(applicationContext)
            // Signed out: say so on the widgets rather than showing stale numbers.
            if (settings.sessionExpired) {
                WidgetSnapshot.save(applicationContext, WidgetSnapshot.load(applicationContext).copy(error = "Signed out", updatedAt = System.currentTimeMillis()))
                dev.nerdytech.jellyglance.widget.WidgetLists.updateAll(applicationContext)
            }
            return Result.success()
        }

        val ids = listOf("nowplaying", "downloads", "requests", "health", "stalled", "issues")
        val defs = ids.mapNotNull { Catalogue.get(it) }
        val recentRoute = Catalogue.get("recent")!!.route
        val calendarRoute = Catalogue.get("calendar")!!.route
        app.repository.refresh(defs.map { it.route } + Catalogue.LIVE_SESSIONS + recentRoute + calendarRoute + Catalogue.FULL_CALENDAR)
        val states = app.repository.routes.value

        fun headline(id: String) = Catalogue.get(id)?.let { d ->
            states[d.route]?.flat?.let { Fields.headline(it, d, settings.pinned[d.id]) }
        }

        val health = Catalogue.get("health")!!
        val healthState = states[health.route]
        val healthLevel = healthState?.flat?.let { Fields.overallLevel(it, health, Fields.headline(it, health, null)) }
        val streams = app.repository.nowPlaying(states)?.streams ?: emptyList()
        val anyError = states.values.firstOrNull { it.error != null }?.error

        // Widgets say when the server stopped answering instead of passing old numbers off as current.
        val unreachable = states.isNotEmpty() && states.values.all {
            it.error?.kind in setOf(dev.nerdytech.jellyglance.data.ApiException.Kind.OFFLINE, dev.nerdytech.jellyglance.data.ApiException.Kind.TIMEOUT)
        }
        dev.nerdytech.jellyglance.widget.WidgetExtras.setOffline(applicationContext, unreachable)

        // Health history: unreachable, or which checks failed. Nothing is recorded without an answer either way.
        val offline = healthState?.error?.kind == dev.nerdytech.jellyglance.data.ApiException.Kind.OFFLINE
        if (offline || healthState?.flat != null) {
            val failing = if (offline) emptyList() else healthState?.flat?.leaves.orEmpty()
                .filter { Fields.levelOf(it, health) == Level.ALERT }.map { Fields.humanize(it.key) }
            dev.nerdytech.jellyglance.data.HealthLog.record(
                applicationContext, healthy = !offline && healthLevel != Level.ALERT && failing.isEmpty(), offline = offline, failing = failing,
            )
        }

        WidgetSnapshot.save(
            applicationContext,
            WidgetSnapshot(
                streams = headline("nowplaying")?.value ?: "—",
                topStream = streams.firstOrNull()?.let { "${it.title} · ${it.viewer}" } ?: "",
                downloads = headline("downloads")?.value ?: "—",
                requests = headline("requests")?.value ?: "—",
                health = when (healthLevel) { Level.ALERT -> "Problem"; null -> "—"; else -> "Healthy" },
                healthOk = healthLevel != Level.ALERT,
                error = if (healthState?.flat == null) anyError?.kind?.short ?: "" else "",
                updatedAt = System.currentTimeMillis(),
            ),
        )
        val admin = settings.signedIn && settings.access.isAdmin
        // One request list for "new request" alerts (admins), the widget and "it's ready" alerts.
        val queue = if (settings.signedIn && (admin || settings.readyAlerts)) runCatching { app.requestAdmin.queue().requests }.getOrNull() else null
        val pending = if (admin) queue?.filter { it.pending } else null
        queue?.let { ReadyNotifier.check(applicationContext, it) }
        dev.nerdytech.jellyglance.widget.WidgetLists.saveStreams(applicationContext, settings.baseUrl, streams)
        if (!admin || pending != null) dev.nerdytech.jellyglance.widget.WidgetLists.savePending(applicationContext, pending, settings.baseUrl)
        // Recently added, upcoming releases (the full list when this key may read it), downloads, bandwidth.
        val releases = states[Catalogue.FULL_CALENDAR]?.data?.let { Models.fullCalendar(it) }?.takeIf { it.isNotEmpty() }
            ?: states[calendarRoute]?.data?.let { Models.calendar(it).items }
        dev.nerdytech.jellyglance.widget.WidgetExtras.save(
            applicationContext, settings.baseUrl,
            states[recentRoute]?.data?.let { Models.recent(it) }, releases,
            Catalogue.get("downloads")?.route?.let { states[it]?.data }?.let { Models.downloads(it) },
        )
        dev.nerdytech.jellyglance.widget.WidgetExtras.addBandwidth(applicationContext, streams.sumOf { it.bitrate })
        FollowedShows.check(applicationContext, releases.orEmpty())
        StorageWatch.check(applicationContext)
        dev.nerdytech.jellyglance.widget.WidgetLists.updateAll(applicationContext)
        dev.nerdytech.jellyglance.tile.StatusTile.refresh(applicationContext, streams.size, pending?.size)
        AppShortcuts.update(applicationContext, pending?.size)

        if (settings.alerts) notifyProblems(states, settings.pinned)
        if (settings.streamAlerts) StreamNotifier.check(applicationContext, streams) else StreamNotifier.clearAll(applicationContext)
        TranscodeNotifier.check(applicationContext, streams)
        LiveFollow.update(applicationContext, streams)
        if (pending != null) RequestNotifier.check(applicationContext, pending)
        return Result.success()
    }

    private fun notifyProblems(states: Map<String, RouteState>, pinned: Map<String, String>) {
        val problems = mutableListOf<Pair<String, String>>()
        val health = Catalogue.get("health")!!
        states[health.route]?.flat?.let { flat ->
            flat.leaves.filter { Fields.levelOf(it, health) == Level.ALERT }.forEach {
                problems += "health:${it.path}" to applicationContext.getString(R.string.notif_problems_health, Fields.humanize(it.key))
            }
        }
        if (states[health.route]?.error?.kind == dev.nerdytech.jellyglance.data.ApiException.Kind.OFFLINE) {
            problems += "offline" to applicationContext.getString(R.string.notif_problems_offline)
        }
        for (id in listOf("stalled", "issues")) {
            val d = Catalogue.get(id)!!
            val h = states[d.route]?.flat?.let { Fields.headline(it, d, pinned[id]) } ?: continue
            if ((h.num ?: 0.0) > 0) problems += id to "${d.displayName(applicationContext)}: ${h.value} ${h.caption.lowercase()}"
        }

        val prefs = applicationContext.getSharedPreferences("alerts", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("seen", emptySet()) ?: emptySet()
        val current = problems.map { it.first }.toSet()
        val fresh = problems.filter { it.first !in seen }
        prefs.edit().putStringSet("seen", current).apply()
        if (fresh.isEmpty()) return
        postProblems(applicationContext, fresh)
    }

    companion object {
        /**
         * Server problems, in red. One problem is the title itself; several are listed a line
         * each, with a short run of them in the collapsed text.
         */
        internal fun postProblems(context: Context, problems: List<Pair<String, String>>) {
            if (problems.isEmpty()) return
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                android.os.Build.VERSION.SDK_INT >= 33
            ) return
            val open = PendingIntent.getActivity(
                context, ALERT_ID,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, "dashboard"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            // An icon per kind of problem: health checks, the server being unreachable, stalled downloads, open issues.
            fun icon(key: String) = when {
                key == "offline" -> R.drawable.ic_nt_offline
                key == "stalled" -> R.drawable.ic_nt_update
                key == "issues" -> R.drawable.ic_nt_report
                else -> R.drawable.ic_nt_warning
            }
            val texts = problems.map { it.second }
            val b = NotificationCompat.Builder(context, JellyGlanceApp.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_stat_jelly)
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(NotificationCompat.Action.Builder(0, context.getString(R.string.notif_problems_open), open).build())
            CardNotify.apply(
                context, b, CardNotify.RED, if (problems.size == 1) icon(problems[0].first) else R.drawable.ic_nt_warning,
                title = if (problems.size == 1) texts[0] else context.plural(R.plurals.notif_problems_count, problems.size),
                text = if (problems.size == 1) context.getString(R.string.notif_problems_tap) else texts.joinToString(" · "),
                headline = if (problems.size == 1) context.getString(R.string.notif_problems_headline) else context.plural(R.plurals.notif_problems_count, problems.size),
                caption = context.getString(R.string.notif_problems_caption),
                rows = problems.take(6).map { CardNotify.Row(icon(it.first), it.second) },
            )
            RichNotify.post(context, ALERT_ID, b.build(), dev.nerdytech.jellyglance.data.AlertLog.SERVER, "dashboard")
        }

        private const val PERIODIC = "jellyglance-sync"
        private const val ONCE = "jellyglance-sync-now"
        private const val SOON = "jellyglance-sync-soon"
        private const val ALERT_ID = 1001

        private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            val app = context.applicationContext as JellyGlanceApp
            val minutes = app.settings.value.alertMinutes.coerceAtLeast(15).toLong()
            val req = PeriodicWorkRequestBuilder<SyncWorker>(minutes, TimeUnit.MINUTES).setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        /** Queues a check after any that's running, so a change seen mid-check isn't lost. */
        fun runSoon(context: Context) {
            val req = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork(SOON, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
        }

        fun runNow(context: Context) {
            val req = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, req)
        }
    }
}
