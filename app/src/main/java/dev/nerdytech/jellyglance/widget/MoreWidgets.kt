package dev.nerdytech.jellyglance.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.nerdytech.jellyglance.JellyGlanceApp
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ManagedRequest
import dev.nerdytech.jellyglance.data.Models
import dev.nerdytech.jellyglance.data.Stream
import dev.nerdytech.jellyglance.work.plural
import org.json.JSONArray
import org.json.JSONObject

/** Lists the extra widgets show, saved by SyncWorker next to [WidgetSnapshot]. */
object WidgetLists {
    data class Play(
        val title: String, val sub: String, val viewer: String, val poster: String?, val progress: Int, val paused: Boolean,
        val client: String = "", val device: String = "", val avatar: String? = null, val method: String = "",
        val position: Long = 0, val runtime: Long = 0, val bitrate: Long = 0, val videoTranscode: Boolean = false,
    )
    /** Totals across every stream, for the server load widget. */
    data class Load(val streams: Int, val videoTranscodes: Int, val direct: Int, val bitrate: Long, val hardware: Int)
    data class Pending(
        val key: String, val requestId: String, val sourceId: String, val title: String, val who: String, val poster: String?,
        val meta: String = "", val avatar: String? = null,
    )

    private fun prefs(c: Context) = c.getSharedPreferences("widget-lists", Context.MODE_PRIVATE)

    fun saveStreams(c: Context, baseUrl: String, list: List<Stream>) {
        val a = JSONArray()
        list.take(4).forEach { s ->
            a.put(
                JSONObject().put("title", s.title).put("sub", s.subtitle).put("viewer", s.viewer)
                    .put("poster", Models.posterUrl(baseUrl, s.posterId, 160) ?: "")
                    .put("avatar", Models.userImageUrl(baseUrl, s.userId, 80) ?: "")
                    .put("client", s.client).put("device", s.device).put("method", s.methodLabel)
                    .put("position", s.positionTicks).put("runtime", s.runtimeTicks)
                    .put("progress", ((s.progress ?: 0f) * 100).toInt()).put("paused", s.paused)
                    .put("bitrate", s.bitrate).put("videoTranscode", s.videoTranscode),
            )
        }
        val load = JSONObject().put("streams", list.size).put("videoTranscodes", list.count { it.videoTranscode })
            .put("direct", list.count { !it.transcoding }).put("bitrate", list.sumOf { it.bitrate })
            .put("hardware", list.count { it.videoTranscode && it.hardware.isNotBlank() })
        prefs(c).edit().putString("streams", a.toString()).putString("load", load.toString()).apply()
    }

    private fun Pending.json() = JSONObject().put("key", key).put("requestId", requestId).put("sourceId", sourceId).put("title", title)
        .put("who", who).put("poster", poster ?: "").put("meta", meta).put("avatar", avatar ?: "")

    fun savePending(c: Context, list: List<ManagedRequest>?, baseUrl: String = "") {
        if (list == null) { prefs(c).edit().remove("pending").apply(); return }
        val a = JSONArray()
        list.take(4).forEach { r ->
            val meta = listOfNotNull(c.getString(if (r.isTv) R.string.widget_series else R.string.widget_movie), r.year.ifBlank { null }, "4K".takeIf { r.is4k }).joinToString(" · ")
            a.put(
                Pending(
                    r.key, r.requestId, r.sourceId, r.title, r.requestedBy,
                    dev.nerdytech.jellyglance.work.RichNotify.absolute(baseUrl, r.posterUrl), meta,
                    r.requesterJellyfinId.ifBlank { null }?.let { Models.userImageUrl(baseUrl, it, 80) },
                ).json(),
            )
        }
        prefs(c).edit().putString("pending", a.toString()).putInt("pendingTotal", list.size).apply()
    }

    private fun JSONObject.str(k: String) = optString(k).ifBlank { null }

    fun streams(c: Context): List<Play> = runCatching {
        val a = JSONArray(prefs(c).getString("streams", "[]"))
        (0 until a.length()).map { i ->
            a.getJSONObject(i).let {
                Play(
                    it.optString("title"), it.optString("sub"), it.optString("viewer"), it.str("poster"), it.optInt("progress"), it.optBoolean("paused"),
                    it.optString("client"), it.optString("device"), it.str("avatar"), it.optString("method"), it.optLong("position"), it.optLong("runtime"),
                    it.optLong("bitrate"), it.optBoolean("videoTranscode"),
                )
            }
        }
    }.getOrDefault(emptyList())

    fun load(c: Context): Load = runCatching {
        val j = JSONObject(prefs(c).getString("load", "{}")!!)
        Load(j.optInt("streams"), j.optInt("videoTranscodes"), j.optInt("direct"), j.optLong("bitrate"), j.optInt("hardware"))
    }.getOrDefault(Load(0, 0, 0, 0, 0))

    /** null when this account can't manage requests. */
    fun pending(c: Context): Pair<List<Pending>, Int>? {
        val raw = prefs(c).getString("pending", null) ?: return null
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                a.getJSONObject(i).let {
                    Pending(it.optString("key"), it.optString("requestId"), it.optString("sourceId"), it.optString("title"), it.optString("who"), it.str("poster"), it.optString("meta"), it.str("avatar"))
                }
            } to prefs(c).getInt("pendingTotal", a.length())
        }.getOrNull()
    }

    /** Drops a request from the saved list straight away (after Approve or Decline); a sync confirms it. */
    internal fun dropPending(c: Context, requestId: String) {
        val (list, total) = pending(c) ?: return
        val left = list.filter { it.requestId != requestId }
        prefs(c).edit().putString("pending", JSONArray(left.map { it.json() }).toString())
            .putInt("pendingTotal", (total - (list.size - left.size)).coerceAtLeast(left.size)).apply()
    }

    /** Glance keeps widget sessions alive, so bump a version in each widget's state to make it reload. */
    val VERSION = androidx.datastore.preferences.core.longPreferencesKey("v")

    suspend fun updateAll(c: Context) {
        val now = System.currentTimeMillis()
        listOf(GlanceWidget(), NowPlayingWidget(), PendingRequestsWidget(), HealthWidget(), LoadWidget(), RecentWidget(), UpcomingWidget(), DownloadsWidget(), TonightWidget(), StorageWidget()).forEach { w ->
            androidx.glance.appwidget.GlanceAppWidgetManager(c).getGlanceIds(w.javaClass).forEach { id ->
                androidx.glance.appwidget.state.updateAppWidgetState(c, id) { it[VERSION] = now }
                w.update(c, id)
            }
        }
    }
}

/** 21:57 / 24:33 from Jellyfin ticks. */
private fun clock(ticks: Long): String {
    val t = ticks / 10_000_000
    val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * What's playing: per stream the poster, title and episode, who (with their picture) on which
 * device (with its logo), and a progress bar with the time. Shows as many as fit.
 */
class NowPlayingWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            var list by remember { mutableStateOf(WidgetLists.streams(context)) }
            var art by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
            var faces by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
            LaunchedEffect(v) {
                list = WidgetLists.streams(context)
                art = images(context, list.map { it.poster }, 120, 180)
                faces = images(context, list.map { it.avatar }, 64, 64, round = true)
            }
            val height = LocalSize.current.height
            // Several streams get compact rows (title and episode on one line); one gets the full row,
            // or the whole card when there's room. Rows are about 70dp compact, 86dp full, 8dp apart,
            // under 65dp of header and padding.
            fun fits(row: androidx.compose.ui.unit.Dp) = (((height - 65.dp + 8.dp) / (row + 8.dp)).toInt()).coerceIn(1, 4)
            // Full rows while they all fit; compact ones once there are more streams than room.
            val compact = list.size > fits(86.dp)
            val fit = fits(if (compact) 70.dp else 86.dp)
            val big = list.size == 1 && height >= 190.dp
            val hidden = (list.size - fit).coerceAtLeast(0)
            Frame(GlanceModifier.clickable(actionStartActivity(openTab(context, "streams")))) {
                Header(context.getString(R.string.widget_now_playing), if (list.isEmpty()) "" else context.plural(R.plurals.widget_live_count, list.size) + if (hidden > 0) " · +$hidden" else "")
                Spacer(GlanceModifier.height(10.dp))
                if (list.isEmpty()) Empty(R.drawable.ic_np_play, context.getString(R.string.widget_nothing_is_playing), context.getString(R.string.widget_nothing_is_playing_sub))
                list.take(fit).forEachIndexed { i, p ->
                    if (i > 0) Spacer(GlanceModifier.height(8.dp))
                    StreamRow(p, p.poster?.let { art[it] }, p.avatar?.let { faces[it] }, big, compact)
                }
            }
        }
    }

    @Composable
    private fun StreamRow(p: WidgetLists.Play, poster: Bitmap?, face: Bitmap?, big: Boolean, compact: Boolean) {
        Row(
            GlanceModifier.fillMaxWidth().let { if (big) it.fillMaxHeight() else it }.cornerRadius(16.dp).background(W.Surface).padding(if (big) 12.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Poster(poster, if (big) 76.dp else if (compact) 32.dp else 38.dp)
            Spacer(GlanceModifier.width(if (big) 14.dp else 10.dp))
            Column(GlanceModifier.defaultWeight()) {
                if (compact) {
                    Text(listOf(p.title, p.sub).filter { it.isNotBlank() }.joinToString(" · "), style = TextStyle(color = W.Fg, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                } else {
                    Text(p.title, style = TextStyle(color = W.Fg, fontSize = if (big) 18.sp else 14.sp, fontWeight = FontWeight.Bold), maxLines = if (big) 2 else 1)
                    if (p.sub.isNotBlank()) Text(p.sub, style = TextStyle(color = W.Dim, fontSize = if (big) 13.sp else 11.sp), maxLines = 1)
                }
                Spacer(GlanceModifier.height(if (big) 8.dp else 3.dp))
                // Who, on what.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (face != null) Image(ImageProvider(face), null, GlanceModifier.size(16.dp))
                    else Icon(R.drawable.ic_np_person, W.Brand, 16.dp)
                    Spacer(GlanceModifier.width(5.dp))
                    Text(p.viewer, style = TextStyle(color = W.Fg, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    if (p.device.isNotBlank() || p.client.isNotBlank()) {
                        Spacer(GlanceModifier.width(8.dp))
                        DeviceLogo(p.client, p.device, 14.dp)
                        Spacer(GlanceModifier.width(4.dp))
                        Text(p.device.ifBlank { p.client }, style = TextStyle(color = W.Dim, fontSize = 11.sp), maxLines = 1)
                    }
                }
                if (big && p.method.isNotBlank()) {
                    Spacer(GlanceModifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            when (p.method) { "Transcode" -> R.drawable.ic_np_transcode; "Direct stream" -> R.drawable.ic_np_stream; else -> R.drawable.ic_np_play },
                            W.Brand, 14.dp,
                        )
                        Spacer(GlanceModifier.width(5.dp))
                        // How it plays; playing or paused is on the progress line below.
                        Text(p.method, style = TextStyle(color = W.Dim, fontSize = 11.sp), maxLines = 1)
                    }
                }
                Spacer(GlanceModifier.height(if (big) 8.dp else 4.dp))
                // How far in.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (p.paused) R.drawable.ic_np_pause else R.drawable.ic_np_play, W.Brand, 12.dp)
                    Spacer(GlanceModifier.width(4.dp))
                    LinearProgressIndicator(
                        progress = p.progress / 100f, modifier = GlanceModifier.defaultWeight().height(4.dp),
                        color = W.Brand, backgroundColor = W.Track,
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        if (p.runtime > 0) "${clock(p.position)} / ${clock(p.runtime)}" else "${p.progress}%",
                        style = TextStyle(color = W.Dim, fontSize = 10.sp), maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Pending requests with Approve and Decline on each (admins). */
class PendingRequestsWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            var loaded by remember { mutableStateOf(WidgetLists.pending(context)) }
            var art by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
            var faces by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
            LaunchedEffect(v) {
                loaded = WidgetLists.pending(context)
                art = images(context, loaded?.first.orEmpty().map { it.poster }, 120, 180)
                faces = images(context, loaded?.first.orEmpty().map { it.avatar }, 64, 64, round = true)
            }
            val data = loaded
            val fit = (((LocalSize.current.height - 58.dp) / 66.dp).toInt()).coerceIn(1, 4)
            Frame(GlanceModifier.clickable(actionStartActivity(openTab(context, "requests")))) {
                Header(context.getString(R.string.widget_requests), data?.second?.takeIf { it > 0 }?.let { context.plural(R.plurals.widget_pending_count, it) } ?: "", W.WarnC)
                Spacer(GlanceModifier.height(10.dp))
                when {
                    data == null -> Empty(R.drawable.ic_w_inbox, context.getString(R.string.widget_admins_only), context.getString(R.string.widget_admins_only_sub))
                    data.first.isEmpty() -> Empty(R.drawable.ic_nt_check, context.getString(R.string.widget_caught_up), context.getString(R.string.widget_caught_up_sub))
                }
                // One tap for the lot when there are several (not in read-only mode).
                val all = data?.first.orEmpty()
                val showAll = all.size >= 2 && !W.readOnly && LocalSize.current.height >= 180.dp
                if (showAll) {
                    Row(
                        GlanceModifier.fillMaxWidth().cornerRadius(14.dp).background(W.BrandSolid).padding(vertical = 7.dp)
                            .clickable(actionRunCallback<ApproveAllAction>()),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(R.drawable.ic_nt_check, W.OnBrand, 14.dp)
                        Spacer(GlanceModifier.width(6.dp))
                        Text(context.plural(R.plurals.notif_request_approve_all, all.size), style = TextStyle(color = W.OnBrand, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    }
                    Spacer(GlanceModifier.height(8.dp))
                }
                data?.first?.take(if (showAll) (fit - 1).coerceAtLeast(1) else fit)?.forEachIndexed { i, p ->
                    if (i > 0) Spacer(GlanceModifier.height(8.dp))
                    RequestRow(p, p.poster?.let { art[it] }, p.avatar?.let { faces[it] })
                }
            }
        }
    }

    @Composable
    private fun RequestRow(p: WidgetLists.Pending, poster: Bitmap?, face: Bitmap?) {
        val context = androidx.glance.LocalContext.current
        val params = actionParametersOf(ApproveAction.Id to p.requestId, ApproveAction.Source to p.sourceId, ApproveAction.Key to p.key)
        Row(
            GlanceModifier.fillMaxWidth().cornerRadius(16.dp).background(W.Surface).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Poster(poster, 32.dp)
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(p.title, style = TextStyle(color = W.Fg, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (face != null) Image(ImageProvider(face), null, GlanceModifier.size(14.dp))
                    else Icon(R.drawable.ic_np_person, W.Brand, 14.dp)
                    Spacer(GlanceModifier.width(4.dp))
                    Text(p.who.ifBlank { context.getString(R.string.widget_someone) }, style = TextStyle(color = W.Fg, fontSize = 11.sp), maxLines = 1)
                }
                if (p.meta.isNotBlank()) Text(p.meta, style = TextStyle(color = W.Dim, fontSize = 10.sp), maxLines = 1)
            }
            if (!W.readOnly) {
            Spacer(GlanceModifier.width(6.dp))
            Box(
                GlanceModifier.size(30.dp).cornerRadius(15.dp).background(W.Surface).clickable(actionRunCallback<DeclineAction>(params)),
                contentAlignment = Alignment.Center,
            ) { Icon(R.drawable.ic_w_close, W.Dim, 16.dp, context.getString(R.string.widget_decline)) }
            Spacer(GlanceModifier.width(6.dp))
            Row(
                GlanceModifier.cornerRadius(15.dp).background(W.BrandSolid).padding(horizontal = 10.dp, vertical = 7.dp)
                    .clickable(actionRunCallback<ApproveAction>(params)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(R.drawable.ic_nt_check, W.OnBrand, 14.dp)
                Spacer(GlanceModifier.width(4.dp))
                Text(context.getString(R.string.widget_approve), style = TextStyle(color = W.OnBrand, fontSize = 11.sp, fontWeight = FontWeight.Bold))
            }
            }
        }
    }
}

private suspend fun act(context: Context, parameters: ActionParameters, action: String) {
    val app = context.applicationContext as JellyGlanceApp
    val id = parameters[ApproveAction.Id] ?: return
    val title = WidgetLists.pending(context)?.first?.firstOrNull { it.requestId == id }?.title
    val r = runCatching { app.requestAdmin.actById(id, parameters[ApproveAction.Source].orEmpty(), action) }
    if (r.isSuccess) {
        if (title != null) dev.nerdytech.jellyglance.data.AlertLog.add(
            context, dev.nerdytech.jellyglance.data.AlertLog.ACTION,
            context.getString(if (action == "approve") R.string.notif_request_approved else R.string.notif_request_declined, title), "", "requests",
        )
        // Drop it from the list straight away, then let a sync confirm.
        WidgetLists.dropPending(context, id)
        WidgetLists.updateAll(context)
    } else {
        // Keep the row and say why, rather than hiding it until the next sync brings it back.
        val title = WidgetLists.pending(context)?.first?.firstOrNull { it.requestId == id }?.title ?: context.getString(R.string.widget_the_request)
        dev.nerdytech.jellyglance.work.RequestNotifier.showResult(
            context, parameters[ApproveAction.Key] ?: id, dev.nerdytech.jellyglance.work.RequestNotifier.failed(context, action, title, r.exceptionOrNull()?.message),
        )
    }
    dev.nerdytech.jellyglance.work.SyncWorker.runNow(context)
}

class ApproveAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = act(context, parameters, "approve")

    companion object {
        val Id = ActionParameters.Key<String>("requestId")
        val Source = ActionParameters.Key<String>("sourceId")
        val Key = ActionParameters.Key<String>("key")
    }
}

/** Approves every request the widget is showing; any that fail stay listed with a note saying why. */
class ApproveAllAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as JellyGlanceApp
        val list = WidgetLists.pending(context)?.first.orEmpty()
        list.forEach { p ->
            val r = runCatching { app.requestAdmin.actById(p.requestId, p.sourceId, "approve") }
            if (r.isSuccess) {
                WidgetLists.dropPending(context, p.requestId)
                dev.nerdytech.jellyglance.data.AlertLog.add(context, dev.nerdytech.jellyglance.data.AlertLog.ACTION, context.getString(R.string.notif_request_approved, p.title), "", "requests")
            }
            else dev.nerdytech.jellyglance.work.RequestNotifier.showResult(
                context, p.key, dev.nerdytech.jellyglance.work.RequestNotifier.failed(context, "approve", p.title, r.exceptionOrNull()?.message),
            )
        }
        WidgetLists.updateAll(context)
        dev.nerdytech.jellyglance.work.SyncWorker.runNow(context)
    }
}

class DeclineAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = act(context, parameters, "decline")
}

/** A small tile: server health as a coloured badge, and how many are streaming. */
class HealthWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            val s = remember(v) { WidgetSnapshot.load(context) }
            val offline = s.error.isNotBlank()
            val color = when { offline -> W.GreyC; s.healthOk -> W.GoodC; else -> W.BadC }
            Frame(GlanceModifier.clickable(androidx.glance.action.actionStartActivity<dev.nerdytech.jellyglance.MainActivity>()), alert = !offline && !s.healthOk, padding = 8.dp, offlineBanner = false) {
                Column(GlanceModifier.defaultWeight().fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                    Box(GlanceModifier.size(36.dp).cornerRadius(18.dp).background(ColorProvider(color.copy(alpha = 0.25f))), contentAlignment = Alignment.Center) {
                        Icon(R.drawable.ic_w_health, ColorProvider(color), 20.dp)
                    }
                    Spacer(GlanceModifier.height(4.dp))
                    Text(
                        when {
                            offline -> context.getString(R.string.widget_offline)
                            s.health == "—" -> s.health
                            s.healthOk -> context.getString(R.string.widget_healthy)
                            else -> context.getString(R.string.widget_problem)
                        }, style = TextStyle(color = W.Fg, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(R.drawable.ic_np_play, W.Brand, 10.dp)
                        Spacer(GlanceModifier.width(2.dp))
                        Text(s.streams, style = TextStyle(color = W.Dim, fontSize = 11.sp), maxLines = 1)
                    }
                }
            }
        }
    }
}

class NowPlayingWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = NowPlayingWidget() }
class PendingRequestsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = PendingRequestsWidget() }
class HealthWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = HealthWidget() }
