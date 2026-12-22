package dev.nerdytech.jellyglance.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.work.SyncWorker
import java.time.Instant

/** What the home-screen widget shows; written by [SyncWorker] and the app. */
data class WidgetSnapshot(
    val streams: String = "—",
    val topStream: String = "",
    val downloads: String = "—",
    val requests: String = "—",
    val health: String = "—",
    val healthOk: Boolean = true,
    val error: String = "",
    val updatedAt: Long = 0L,
) {
    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE)
        fun save(c: Context, s: WidgetSnapshot) = prefs(c).edit()
            .putString("streams", s.streams).putString("topStream", s.topStream)
            .putString("downloads", s.downloads).putString("requests", s.requests)
            .putString("health", s.health).putBoolean("healthOk", s.healthOk)
            .putString("error", s.error).putLong("updatedAt", s.updatedAt).apply()

        fun load(c: Context) = prefs(c).let { p ->
            WidgetSnapshot(
                p.getString("streams", "—")!!, p.getString("topStream", "")!!,
                p.getString("downloads", "—")!!, p.getString("requests", "—")!!,
                p.getString("health", "—")!!, p.getBoolean("healthOk", true),
                p.getString("error", "")!!, p.getLong("updatedAt", 0L),
            )
        }
    }
}

class GlanceWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            Content(androidx.compose.runtime.remember(v) { WidgetSnapshot.load(context) })
        }
    }

    override val sizeMode = androidx.glance.appwidget.SizeMode.Exact

    /**
     * Server status in the header, a tile each for streams, downloads and requests (each opens
     * its tab), and what's playing (or when it last refreshed) along the bottom.
     */
    @Composable
    private fun Content(s: WidgetSnapshot) {
        val context = androidx.glance.LocalContext.current
        val offline = s.error.isNotBlank()
        val (status, color) = when {
            offline -> context.getString(R.string.widget_offline) to W.GreyC
            s.health == "—" -> "…" to W.GreyC
            s.healthOk -> context.getString(R.string.widget_healthy) to W.GoodC
            else -> context.getString(R.string.widget_problem) to W.BadC
        }
        val tall = androidx.glance.LocalSize.current.height >= 150.dp
        Frame(GlanceModifier.clickable(actionStartActivity<MainActivity>()), alert = !offline && !s.healthOk, offlineBanner = false) {
            Header(context.getString(R.string.app_name), status, color)
            Spacer(GlanceModifier.height(10.dp))
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                Stat(R.drawable.ic_np_play, context.getString(R.string.widget_streams), s.streams, GlanceModifier.defaultWeight(), openTab(context, "streams"))
                Spacer(GlanceModifier.width(8.dp))
                Stat(R.drawable.ic_nt_update, context.getString(R.string.widget_downloads), s.downloads, GlanceModifier.defaultWeight(), openTab(context, "dashboard"))
                Spacer(GlanceModifier.width(8.dp))
                Stat(R.drawable.ic_w_inbox, context.getString(R.string.widget_requests), s.requests, GlanceModifier.defaultWeight(), openTab(context, "requests"))
            }
            Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                when {
                    offline -> {
                        Icon(R.drawable.ic_nt_offline, ColorProvider(W.BadC), 14.dp)
                        Spacer(GlanceModifier.width(6.dp))
                        Text(if (W.offlineSince > 0) unreachableSince(context, W.offlineSince) else context.getString(R.string.widget_cant_refresh, s.error), style = TextStyle(color = W.Dim, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    }
                    s.topStream.isNotBlank() -> {
                        Icon(R.drawable.ic_np_play, W.Brand, 14.dp)
                        Spacer(GlanceModifier.width(6.dp))
                        Text(s.topStream, style = TextStyle(color = W.Fg, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    }
                    else -> Text(context.getString(R.string.widget_nothing_playing), style = TextStyle(color = W.Dim, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                }
                if (s.updatedAt > 0 && tall) {
                    Spacer(GlanceModifier.width(8.dp))
                    Text(Fields.relative(Instant.ofEpochMilli(s.updatedAt)), style = TextStyle(color = W.Faint, fontSize = 10.sp), maxLines = 1)
                }
            }
        }
    }

    @Composable
    private fun Stat(icon: Int, label: String, value: String, modifier: GlanceModifier, open: android.content.Intent) {
        Column(
            modifier = modifier.fillMaxHeight().cornerRadius(16.dp).background(W.Surface).padding(10.dp)
                .clickable(androidx.glance.appwidget.action.actionStartActivity(open)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(GlanceModifier.size(26.dp).cornerRadius(13.dp).background(ColorProvider(Color(0x338B5CF8))), contentAlignment = Alignment.Center) {
                Icon(icon, W.Brand, 15.dp)
            }
            Spacer(GlanceModifier.height(6.dp))
            Text(value, style = TextStyle(color = W.Fg, fontSize = 22.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(label, style = TextStyle(color = W.Dim, fontSize = 11.sp), maxLines = 2)
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        SyncWorker.runNow(context)
    }
}

class GlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlanceWidget()
}
