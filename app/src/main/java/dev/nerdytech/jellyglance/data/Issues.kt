package dev.nerdytech.jellyglance.data

import android.content.Context
import androidx.annotation.StringRes
import dev.nerdytech.jellyglance.R
import java.time.Instant

/** One thing that needs attention, merged from the ops digest and, when readable, the webhook delivery log. */
data class Issue(
    val key: String,
    val kind: Kind,
    val title: String,
    val count: Int,
    /** Newest occurrence in epoch ms, or 0 when the source has no time. */
    val latestMs: Long,
    val summary: String = "",
    val details: List<Pair<String, String>> = emptyList(),
    val occurrences: List<Occurrence> = emptyList(),
    val webhookId: String? = null,
    val downloadId: String? = null,
    val downloadPaused: Boolean = false,
) {
    /** [label] is English; show [labelRes]. */
    enum class Kind(val label: String, @StringRes val labelRes: Int) {
        WEBHOOK("Webhook", R.string.issue_kind_webhook), DOWNLOAD("Download", R.string.issue_kind_download),
        AUDIT("Failed action", R.string.issue_kind_audit), OTHER("Other", R.string.issue_kind_other),
    }
    data class Occurrence(val at: String?, val text: String)
}

data class Delivery(
    val webhookId: String, val name: String, val type: String, val event: String, val ok: Boolean,
    val status: Int, val error: String, val destination: String, val timestamp: String?,
) {
    val ms: Long get() = timestamp?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L
}

object Issues {
    /** Stored for unnamed webhooks (it can end up in a dismissal key); translated only when shown. */
    private const val FALLBACK_NAME = "Webhook"

    @Suppress("UNCHECKED_CAST")
    fun deliveries(data: Any?): List<Delivery>? = (data as? List<*>)?.filterIsInstance<Map<String, Any?>>()?.map { m ->
        fun s(k: String) = when (val v = m[k]) { is String -> v; is Double -> v.toLong().toString(); else -> "" }
        Delivery(
            s("webhookId"), s("name").ifBlank { FALLBACK_NAME }, s("webhookType"), s("eventType"), m["ok"] == true,
            (m["status"] as? Double)?.toInt() ?: 0, s("error"), s("destination"), s("timestamp").ifBlank { null },
        )
    }

    /** [ctx] supplies the translated text the app builds itself; text from the server is shown as is. */
    fun build(ctx: Context, health: Models.Health?, deliveries: List<Delivery>?, downloads: Models.Downloads?): List<Issue> =
        build(Text { id, args -> ctx.getString(id, *args) }, health, deliveries, downloads)

    /** Looks up app text by resource id (a Context in the app, a plain lookup in tests). */
    fun interface Text { fun getString(@StringRes id: Int, vararg args: Any): String }

    fun build(ctx: Text, health: Models.Health?, deliveries: List<Delivery>?, downloads: Models.Downloads?): List<Issue> {
        val out = mutableListOf<Issue>()
        if (deliveries != null) {
            deliveries.groupBy { it.webhookId.ifBlank { it.name } }.forEach { (id, rows) ->
                val fails = rows.filter { !it.ok }.sortedByDescending { it.ms }
                val lastFail = fails.firstOrNull() ?: return@forEach
                val lastOk = rows.filter { it.ok }.maxByOrNull { it.ms }
                // A webhook that has delivered since its last failure has recovered.
                if (lastOk != null && lastOk.ms > lastFail.ms) return@forEach
                val reason = when {
                    lastFail.error.isNotBlank() && lastFail.status > 0 -> ctx.getString(R.string.issue_http_error, lastFail.status, lastFail.error)
                    lastFail.error.isNotBlank() -> lastFail.error
                    lastFail.status > 0 -> ctx.getString(R.string.issue_http, lastFail.status)
                    else -> ctx.getString(R.string.issue_no_error)
                }
                out += Issue(
                    key = "webhook:$id", kind = Issue.Kind.WEBHOOK,
                    title = ctx.getString(R.string.issue_delivery_failed, if (lastFail.name == FALLBACK_NAME) ctx.getString(R.string.issue_webhook_fallback) else lastFail.name), count = fails.size, latestMs = lastFail.ms,
                    summary = reason,
                    details = listOfNotNull(
                        lastFail.type.takeIf { it.isNotBlank() }?.let { ctx.getString(R.string.issue_detail_type) to it.replaceFirstChar { c -> c.uppercase() } },
                        fails.map { it.event }.filter { it.isNotBlank() }.distinct().takeIf { it.isNotEmpty() }?.let { ctx.getString(R.string.issue_detail_events) to it.joinToString(", ") { e -> Fields.humanize(e) } },
                        lastFail.destination.takeIf { it.isNotBlank() }?.let { ctx.getString(R.string.issue_detail_destination) to it },
                        ctx.getString(R.string.issue_detail_last_success) to (lastOk?.timestamp?.let { Fields.formatString(it) } ?: ctx.getString(R.string.issue_never_in_log)),
                    ),
                    occurrences = fails.take(20).map { f ->
                        Issue.Occurrence(f.timestamp, listOfNotNull(
                            f.event.takeIf { it.isNotBlank() }?.let { Fields.humanize(it) },
                            f.status.takeIf { it > 0 }?.let { ctx.getString(R.string.issue_http, it) },
                            f.error.takeIf { it.isNotBlank() },
                        ).joinToString(" · "))
                    },
                    webhookId = lastFail.webhookId.ifBlank { null },
                )
            }
        }
        val digest = health?.items ?: emptyList()
        digest.filter { it.type != "webhook" || deliveries == null }.groupBy { it.type to it.label }.forEach { (k, rows) ->
            val (type, label) = k
            val kind = when (type) { "webhook" -> Issue.Kind.WEBHOOK; "download" -> Issue.Kind.DOWNLOAD; "audit" -> Issue.Kind.AUDIT; else -> Issue.Kind.OTHER }
            val dl = if (kind == Issue.Kind.DOWNLOAD) downloads?.items?.firstOrNull { label.startsWith(it.name) } else null
            out += Issue(
                key = "${type}:$label", kind = kind, title = label, count = rows.size, latestMs = 0L,
                summary = when (kind) {
                    Issue.Kind.WEBHOOK -> ctx.getString(R.string.issue_webhook_summary)
                    Issue.Kind.DOWNLOAD -> dl?.let { ctx.getString(R.string.issue_download_progress, (it.progress * 100).toInt(), it.state) } ?: ctx.getString(R.string.issue_download_stalled)
                    Issue.Kind.AUDIT -> ctx.getString(R.string.issue_audit_summary)
                    Issue.Kind.OTHER -> ""
                },
                downloadId = dl?.id?.ifBlank { null }, downloadPaused = dl?.paused == true,
            )
        }
        return out.sortedByDescending { it.latestMs }
    }

    fun visible(all: List<Issue>, dismissed: Map<String, Long>) = all.filter { i -> dismissed[i.key]?.let { it < i.latestMs } ?: true }
}
