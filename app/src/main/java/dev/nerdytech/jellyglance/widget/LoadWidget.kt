package dev.nerdytech.jellyglance.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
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
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.work.plural

/**
 * The last few hours of bandwidth as a small line-and-fill chart, drawn into a bitmap since widgets
 * can't draw. Peaks scale to the tallest sample; a flat line when nothing has played.
 */
private fun sparkline(samples: List<Pair<Long, Long>>, color: Int, w: Int = 360, h: Int = 96): android.graphics.Bitmap? {
    if (samples.size < 2) return null
    val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    val t0 = samples.first().first; val t1 = samples.last().first.coerceAtLeast(t0 + 1)
    val max = samples.maxOf { it.second }.coerceAtLeast(1)
    val pad = 6f
    fun x(t: Long) = pad + (t - t0).toFloat() / (t1 - t0) * (w - 2 * pad)
    fun y(v: Long) = h - pad - v.toFloat() / max * (h - 2 * pad)
    val line = android.graphics.Path().apply { samples.forEachIndexed { i, (t, v) -> if (i == 0) moveTo(x(t), y(v)) else lineTo(x(t), y(v)) } }
    val fill = android.graphics.Path(line).apply { lineTo(x(t1), h.toFloat()); lineTo(x(t0), h.toFloat()); close() }
    c.drawPath(fill, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), (color and 0x00FFFFFF) or 0x66000000, color and 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP)
    })
    c.drawPath(line, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; style = android.graphics.Paint.Style.STROKE; strokeWidth = 4f; strokeJoin = android.graphics.Paint.Join.ROUND
    })
    return out
}

/** "24.6" from bits per second, in megabits. */
private fun mbps(bps: Long) = if (bps <= 0) "0" else "%.1f".format(bps / 1_000_000.0)

/**
 * Server load at a glance: total bandwidth going out, how many streams are converting video
 * (the expensive kind) versus playing directly, and a bar per stream by bitrate. Amber marks
 * transcodes. Rows for each stream appear when the widget is tall enough.
 */
class LoadWidget : GlanceAppWidget() {
    override val stateDefinition = androidx.glance.state.PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val v = androidx.glance.currentState(WidgetLists.VERSION) ?: 0L
            W.load(context)
            val load = remember(v) { WidgetLists.load(context) }
            val chart = remember(v, W.theme) {
                sparkline(WidgetExtras.bandwidth(context), if (W.lightNow) 0xFF6D3FE0.toInt() else 0xFFB596FF.toInt())
            }
            val list = remember(v) { WidgetLists.streams(context) }
            val size = LocalSize.current
            val (status, color) = when {
                load.streams == 0 -> context.getString(R.string.widget_load_idle) to W.GreyC
                load.videoTranscodes > 0 -> context.plural(R.plurals.widget_load_transcoding, load.videoTranscodes) to W.WarnC
                else -> context.getString(R.string.widget_load_all_direct) to W.GoodC
            }
            Frame(GlanceModifier.clickable(actionStartActivity(openTab(context, "streams")))) {
                Header(context.getString(R.string.widget_load_title), status, color)
                Spacer(GlanceModifier.height(10.dp))
                // Total bandwidth, big.
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(mbps(load.bitrate), style = TextStyle(color = W.Fg, fontSize = 30.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.width(6.dp))
                    Text(context.getString(R.string.widget_load_mbps_out), style = TextStyle(color = W.Dim, fontSize = 12.sp), maxLines = 1, modifier = GlanceModifier.padding(bottom = 5.dp))
                    // The last six hours beside it.
                    if (chart != null && size.width >= 220.dp) {
                        Spacer(GlanceModifier.defaultWeight())
                        androidx.glance.Image(
                            androidx.glance.ImageProvider(chart), context.getString(R.string.widget_load_chart),
                            GlanceModifier.size(120.dp, 32.dp).padding(bottom = 4.dp),
                        )
                    }
                }
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    Tile(R.drawable.ic_np_play, "${load.streams}", context.getString(R.string.widget_streams), W.Brand, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(8.dp))
                    Tile(
                        R.drawable.ic_np_transcode, "${load.videoTranscodes}", if (load.hardware > 0) context.getString(R.string.widget_load_transcode_hw, load.hardware) else context.getString(R.string.widget_load_transcode),
                        if (load.videoTranscodes > 0) ColorProvider(W.WarnC) else W.Brand, GlanceModifier.defaultWeight(),
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    Tile(R.drawable.ic_np_stream, "${load.direct}", context.getString(R.string.widget_load_direct), ColorProvider(W.GoodC), GlanceModifier.defaultWeight())
                }
                // A bar per stream when there's room: 168dp of header and tiles above, about 30dp a row.
                val rows = (((size.height - 168.dp) / 30.dp).toInt()).coerceIn(0, 4)
                val max = list.maxOfOrNull { it.bitrate }?.takeIf { it > 0 } ?: 1L
                list.sortedByDescending { it.bitrate }.take(rows).forEach { p ->
                    Spacer(GlanceModifier.height(8.dp))
                    Column(GlanceModifier.fillMaxWidth()) {
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${p.viewer} · ${p.title}", style = TextStyle(color = W.Fg, fontSize = 11.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                            Text(
                                if (p.bitrate > 0) context.getString(R.string.widget_load_mbps, mbps(p.bitrate)) else "—",
                                style = TextStyle(color = if (p.videoTranscode) ColorProvider(W.WarnC) else W.Dim, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                            )
                        }
                        Spacer(GlanceModifier.height(3.dp))
                        LinearProgressIndicator(
                            progress = p.bitrate.toFloat() / max, modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                            color = if (p.videoTranscode) ColorProvider(W.WarnC) else W.Brand, backgroundColor = W.Track,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Tile(icon: Int, value: String, label: String, tint: ColorProvider, modifier: GlanceModifier) {
        Column(modifier.cornerRadius(14.dp).background(W.Surface).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, tint, 14.dp)
                Spacer(GlanceModifier.width(5.dp))
                Text(value, style = TextStyle(color = W.Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            }
            Text(label, style = TextStyle(color = W.Dim, fontSize = 10.sp), maxLines = 2)
        }
    }
}

class LoadWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LoadWidget() }
