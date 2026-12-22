package dev.nerdytech.jellyglance.data

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import dev.nerdytech.jellyglance.JellyGlanceApp
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * A plain-text report to attach to a bug: the app and phone, how it's set up (never keys or tokens),
 * a fresh connection test with timings, each dashboard route's last answer and the recent errors.
 * Server addresses are replaced with "<server>", the same as crash reports.
 */
object Diagnostics {
    private const val DIR = "diagnostics"

    private suspend fun timed(call: suspend () -> Unit): String {
        val start = System.nanoTime()
        return try {
            call()
            "ok in ${(System.nanoTime() - start) / 1_000_000} ms"
        } catch (e: ApiException) {
            "${e.kind.short}: ${e.message} (after ${(System.nanoTime() - start) / 1_000_000} ms)"
        } catch (e: Exception) {
            "${e.javaClass.simpleName}: ${e.message}"
        }
    }

    suspend fun build(context: Context): String {
        val app = context.applicationContext as JellyGlanceApp
        val s = app.settings.value
        val now = System.currentTimeMillis()
        fun age(at: Long) = if (at <= 0) "never" else "${(now - at) / 1000}s ago"
        val text = buildString {
            appendLine("JellyGlance Companion diagnostics")
            appendLine("Created: ${DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()))}")
            appendLine(CrashReporter.deviceSummary())
            appendLine("Language: ${java.util.Locale.getDefault().toLanguageTag()} · Time zone: ${ZoneId.systemDefault()}")
            appendLine()
            appendLine("Setup")
            appendLine("  Server configured: ${s.baseUrl.isNotBlank()} · https: ${s.baseUrl.startsWith("https", true)} · self-signed allowed: ${s.insecure}")
            appendLine("  Signed in: ${s.signedIn} · role: ${s.sessionRole.ifBlank { "-" }} · API key set: ${s.apiKey.isNotBlank()} · session expired: ${s.sessionExpired}")
            appendLine("  Jellyfin linked: ${s.jellyfinLinked} · read-only mode: ${s.readOnly} · app lock: ${s.appLock}")
            appendLine("  Refresh: ${s.refreshSeconds}s · background checks: every ${s.alertMinutes} min · instant alerts: ${s.instantAlerts}")
            appendLine("  Alerts: server ${s.alerts}, streams ${s.streamAlerts}, requests ${s.requestAlerts}, ready ${s.readyAlerts}, transcodes ${s.transcodeAlerts}, digest ${s.digest}, weekly ${s.weeklyRecap}, followed shows ${s.followedShows.size}")
            appendLine("  Notifications allowed: ${NotificationManagerCompat.from(context).areNotificationsEnabled()}")
            val power = context.getSystemService(android.os.PowerManager::class.java)
            appendLine("  Battery unrestricted: ${power?.isIgnoringBatteryOptimizations(context.packageName)}")
            if (Build.VERSION.SDK_INT >= 28) {
                val bucket = context.getSystemService(android.app.usage.UsageStatsManager::class.java)?.appStandbyBucket
                appendLine("  Standby bucket: $bucket")
            }
            appendLine("  Widget style: ${s.widgetTheme} · saved servers: ${ServerProfiles(context).all().size}")
            appendLine()
            if (s.configured) {
                appendLine("Connection test")
                appendLine("  Jellyfin status: " + timed { app.api.get("/api/jellyfin/status") })
                appendLine("  Now playing: " + timed { app.api.get(Catalogue.NOW_PLAYING) })
                if (s.signedIn) appendLine("  Account: " + timed { Access.load(app.api) ?: throw IllegalStateException("no answer") })
                appendLine()
            }
            val routes = app.repository.routes.value
            if (routes.isNotEmpty()) {
                appendLine("Routes (last answer)")
                routes.toSortedMap().forEach { (route, st) ->
                    val state = st.error?.let { "${it.kind.short}: ${it.message}" } ?: if (st.data != null) "ok" else "no data"
                    appendLine("  $route · $state · ${age(st.updatedAt)}")
                }
                appendLine()
            }
            HealthLog.load(context)
            val incidents = HealthLog.incidents(HealthLog.samples.value).takeLast(5).reversed()
            if (incidents.isNotEmpty()) {
                appendLine("Recent server incidents")
                incidents.forEach { appendLine("  ${Instant.ofEpochMilli(it.start)} · ${if (it.offline) "unreachable" else it.checks.joinToString(", ")} · ${if (it.end == null) "ongoing" else "${(it.end - it.start) / 60_000} min"}") }
                appendLine()
            }
            appendLine("Recent errors")
            CrashReporter.recentErrors().ifEmpty { listOf("none") }.forEach { appendLine("  $it") }
        }
        return CrashReporter.scrubbed(text)
    }

    /** Writes [text] to a file and opens the share sheet for it. */
    fun share(context: Context, text: String) {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").format(java.time.LocalDateTime.now())
        val file = File(dir, "jellyglance-diagnostics-$stamp.txt").apply { writeText(text) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", file)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "JellyGlance Companion diagnostics")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
