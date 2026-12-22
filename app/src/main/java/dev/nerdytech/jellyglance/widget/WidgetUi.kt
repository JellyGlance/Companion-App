package dev.nerdytech.jellyglance.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import dev.nerdytech.jellyglance.MainActivity
import dev.nerdytech.jellyglance.R

/**
 * The widgets' shared look: a card with the logo in a header, and small building blocks. Colours
 * follow the widget style picked in Settings: dark purple, light, or Material You (wallpaper
 * colours, light or dark with the phone). Call [load] at the start of each widget's content.
 */
internal object W {
    @Volatile var theme = "dark"
        private set

    /** The widget is on a light background: the light style, or Material You while the phone is in light mode. */
    @Volatile var lightNow = false
        private set

    /** Read-only mode: widgets show no Approve or Decline buttons. */
    @Volatile var readOnly = false
        private set

    /** When the server stopped answering (epoch ms), or 0 while it answers. */
    @Volatile var offlineSince = 0L
        private set

    /** Resolves the Material You colours (wallpaper-based, light or dark with the phone) for this render. */
    @Volatile private var colors: Context? = null

    fun load(context: Context) {
        colors = context
        val settings = (context.applicationContext as dev.nerdytech.jellyglance.JellyGlanceApp).settings.value
        readOnly = settings.readOnly
        offlineSince = WidgetExtras.offlineSince(context)
        val t = settings.widgetTheme
        theme = if (t == "you" && android.os.Build.VERSION.SDK_INT < 31) "dark" else t
        val night = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        lightNow = theme == "light" || (theme == "you" && !night)
    }

    private fun pick(dark: Long, light: Long, you: Int) = when (theme) {
        "light" -> ColorProvider(Color(light))
        "you" -> ColorProvider(colors?.let { Color(it.getColor(you)) } ?: Color(dark))
        else -> ColorProvider(Color(dark))
    }

    val Fg get() = pick(0xFFF4F1FC, 0xFF1C1830, R.color.widget_you_fg)
    val Dim get() = pick(0xFFA9A3C2, 0xFF5D5775, R.color.widget_you_dim)
    val Faint get() = pick(0xFF6E6889, 0xFF8C86A3, R.color.widget_you_faint)
    val Brand get() = pick(0xFFB596FF, 0xFF6D3FE0, R.color.widget_you_brand)
    val BrandSolid get() = pick(0xFF8B5CF8, 0xFF7C4DFF, R.color.widget_you_brand_solid)
    /** Text and icons on [BrandSolid]. */
    val OnBrand get() = pick(0xFFFFFFFF, 0xFFFFFFFF, R.color.widget_you_on_brand)
    val Surface get() = pick(0x1AFFFFFF, 0x0F1C1830, R.color.widget_you_surface)
    val Track get() = pick(0x26FFFFFF, 0x1F1C1830, R.color.widget_you_track)
    fun background(alert: Boolean) = when (theme) {
        "light" -> if (alert) R.drawable.widget_bg_light_bad else R.drawable.widget_bg_light
        "you" -> R.drawable.widget_bg_you
        else -> if (alert) R.drawable.widget_bg_bad else R.drawable.widget_bg
    }
    val GoodC = Color(0xFF2FBF71)
    val BadC = Color(0xFFE5484D)
    val WarnC = Color(0xFFE5A50A)
    val GreyC = Color(0xFF8A8799)
}

// Each target gets its own URI: Android treats intents that differ only in extras as the same
// PendingIntent, which would make every tile open whichever tab was set up last.
internal fun openTab(c: Context, tab: String) = Intent(c, MainActivity::class.java)
    .setData(android.net.Uri.parse("jellyglance-widget://tab/$tab"))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_TAB, tab)

/** Opens one title's page. */
internal fun openItem(c: Context, id: String, title: String) = Intent(c, MainActivity::class.java)
    .setData(android.net.Uri.parse("jellyglance-widget://item/" + android.net.Uri.encode(id)))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    .putExtra(MainActivity.EXTRA_ITEM, id).putExtra(MainActivity.EXTRA_ITEM_TITLE, title)

/** Images for the widget, fetched through Coil (Glance needs bitmaps); [round] crops them to a circle. */
internal suspend fun images(c: Context, urls: List<String?>, w: Int, h: Int, round: Boolean = false): Map<String, Bitmap> =
    urls.filterNotNull().filter { it.isNotBlank() }.distinct().mapNotNull { u ->
        runCatching {
            val r = c.imageLoader.execute(ImageRequest.Builder(c).data(u).size(w, h).allowHardware(false).build())
            // Rounded in the bitmap itself: Glance's cornerRadius does nothing before Android 12.
            (r as? SuccessResult)?.drawable?.toBitmap(w, h)?.let {
                u to if (round) dev.nerdytech.jellyglance.work.RichNotify.circle(it) else dev.nerdytech.jellyglance.work.RichNotify.rounded(it, 0.1f)
            }
        }.getOrNull()
    }.toMap()

/** The card every widget sits in; [alert] warms it towards red. */
@Composable
internal fun Frame(
    modifier: GlanceModifier, alert: Boolean = false, padding: Dp = 14.dp,
    /** A "can't reach the server since" strip when the last checks failed; off for widgets that say so themselves. */
    offlineBanner: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Keyed on the style: parts whose inputs didn't change would otherwise keep the old style's colours.
    androidx.compose.runtime.key(W.theme) { FrameBody(modifier, alert, padding, offlineBanner, content) }
}

@Composable
private fun FrameBody(modifier: GlanceModifier, alert: Boolean, padding: Dp, offlineBanner: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize()
            .background(ImageProvider(W.background(alert)))
            .cornerRadius(28.dp).padding(padding),
    ) {
        if (offlineBanner && W.offlineSince > 0) {
            // What's below is from before the server went quiet; say so rather than let it pass as current.
            Row(
                GlanceModifier.fillMaxWidth().cornerRadius(10.dp).background(ColorProvider(W.BadC.copy(alpha = 0.18f))).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(R.drawable.ic_nt_offline, ColorProvider(W.BadC), 12.dp)
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    unreachableSince(androidx.glance.LocalContext.current, W.offlineSince),
                    style = TextStyle(color = W.Fg, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(8.dp))
        }
        content()
    }
}

/** "Can't reach server since 19:42" (or "since Mon 19:42" from an earlier day). */
internal fun unreachableSince(context: Context, since: Long): String {
    val t = Instant.ofEpochMilli(since).atZone(ZoneId.systemDefault())
    val time = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(since))
    val text = if (t.toLocalDate() == LocalDate.now()) time else DateTimeFormatter.ofPattern("EEE").format(t) + " " + time
    return context.getString(R.string.widget_unreachable_since, text)
}

/** Logo, title, an optional count pill, and refresh. */
@Composable
internal fun Header(title: String, count: String = "", countColor: Color = Color(0xFF8B5CF8)) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(R.drawable.jelly_logo), null, GlanceModifier.size(22.dp))
        Spacer(GlanceModifier.width(8.dp))
        Text(title, style = TextStyle(color = W.Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        if (count.isNotBlank()) {
            Spacer(GlanceModifier.width(8.dp))
            Pill(count, countColor)
        }
        Spacer(GlanceModifier.defaultWeight())
        Box(
            GlanceModifier.size(28.dp).cornerRadius(14.dp).background(W.Surface).clickable(actionRunCallback<RefreshAction>()),
            contentAlignment = Alignment.Center,
        ) { Icon(R.drawable.ic_w_refresh, W.Dim, 16.dp, androidx.glance.LocalContext.current.getString(R.string.widget_refresh)) }
    }
}

@Composable
internal fun Pill(text: String, color: Color) {
    Box(
        GlanceModifier.cornerRadius(10.dp).background(ColorProvider(color.copy(alpha = 0.22f))).padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        // Brighter on dark backgrounds, deeper on light ones, so it reads on both.
        val ink = if (W.lightNow) deepen(color) else lift(color)
        Text(text, style = TextStyle(color = ColorProvider(ink), fontSize = 11.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** A darker shade for text on a tinted pill over a light background. */
private fun deepen(c: Color) = Color(red = c.red * 0.62f, green = c.green * 0.62f, blue = c.blue * 0.62f, alpha = 1f)

/** A brighter shade for text on a tinted pill. */
private fun lift(c: Color) = Color(
    red = c.red + (1 - c.red) * 0.35f, green = c.green + (1 - c.green) * 0.35f, blue = c.blue + (1 - c.blue) * 0.35f, alpha = 1f,
)

@Composable
internal fun Icon(res: Int, tint: ColorProvider?, size: Dp, description: String? = null) {
    Image(
        ImageProvider(res), description, GlanceModifier.size(size),
        colorFilter = tint?.let { ColorFilter.tint(it) },
    )
}

@Composable
internal fun Dot(color: Color, size: Dp = 8.dp) {
    Box(GlanceModifier.size(size).cornerRadius(size / 2).background(ColorProvider(color))) {}
}

/** A 2:3 poster, or a film icon on a tile while there's none. */
@Composable
internal fun Poster(bmp: Bitmap?, width: Dp) {
    val h = width * 1.5f
    if (bmp != null) {
        Image(ImageProvider(bmp), null, GlanceModifier.size(width, h).cornerRadius(8.dp), contentScale = ContentScale.Crop)
    } else {
        Box(GlanceModifier.size(width, h).cornerRadius(8.dp).background(W.Surface), contentAlignment = Alignment.Center) {
            Icon(R.drawable.ic_w_movie, W.Faint, width * 0.45f)
        }
    }
}

/** Centered icon and a line or two, for "nothing here". */
@Composable
internal fun Empty(icon: Int, title: String, sub: String = "") {
    Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(44.dp).cornerRadius(22.dp).background(W.Surface), contentAlignment = Alignment.Center) {
            Icon(icon, W.Brand, 22.dp)
        }
        Spacer(GlanceModifier.height(8.dp))
        Text(title, style = TextStyle(color = W.Fg, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        if (sub.isNotBlank()) Text(sub, style = TextStyle(color = W.Dim, fontSize = 11.sp), maxLines = 2)
    }
}

/** The logo for a Jellyfin client, as the app shows it, or a device-type icon in its colour. */
@Composable
internal fun DeviceLogo(client: String, device: String, size: Dp) {
    val mark = dev.nerdytech.jellyglance.ui.components.deviceMark(client, device)
    if (mark.drawable != null) {
        Image(ImageProvider(mark.drawable), client.ifBlank { device }, GlanceModifier.size(size))
    } else {
        val tint = if (mark.tint == Color.Unspecified) W.Brand else ColorProvider(mark.tint)
        val type = dev.nerdytech.jellyglance.work.StreamNotifier.deviceIcon(
            dev.nerdytech.jellyglance.data.Stream(sessionId = "", viewer = "", title = "", client = client, device = device, method = ""),
        )
        Icon(type, tint, size, client.ifBlank { device })
    }
}
