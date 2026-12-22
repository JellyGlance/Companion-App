package dev.nerdytech.jellyglance.work

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import dev.nerdytech.jellyglance.R

/**
 * The look for app notifications that aren't about a title (updates, server problems, sign-in):
 * collapsed, a coloured badge with the title; expanded, a coloured banner with a big headline,
 * then a row per point with its own icon. The plain title and text stay set for the lock screen,
 * grouped rows, watches and screen readers.
 */
object CardNotify {
    const val PURPLE = 0xFF8B5CF8.toInt()
    const val RED = 0xFFE5484D.toInt()
    const val AMBER = 0xFFE5A50A.toInt()

    data class Row(val icon: Int, val text: String)

    fun apply(
        context: Context,
        b: NotificationCompat.Builder,
        color: Int,
        glyph: Int,
        title: String,
        text: String,
        headline: String,
        caption: String,
        rows: List<Row>,
        /** Shows a live countdown to this time on the banner. */
        countdownTo: Long? = null,
        /** 0..1, shown as a bar under the rows. */
        progress: Float? = null,
    ): NotificationCompat.Builder {
        val small = RemoteViews(context.packageName, R.layout.notification_card).apply {
            setImageViewBitmap(R.id.card_badge, badge(context, color, glyph))
            setTextViewText(R.id.card_title, title)
            setTextViewText(R.id.card_text, text)
        }
        val big = RemoteViews(context.packageName, R.layout.notification_card_big).apply {
            setImageViewBitmap(R.id.card_hero, hero(context, color, glyph, headline, caption, roomForCountdown = countdownTo != null))
            if (countdownTo != null) {
                setViewVisibility(R.id.card_countdown, View.VISIBLE)
                setChronometer(R.id.card_countdown, SystemClock.elapsedRealtime() + (countdownTo - System.currentTimeMillis()), null, true)
                setChronometerCountDown(R.id.card_countdown, true)
            }
            rows.forEach { r ->
                addView(R.id.card_rows, RemoteViews(context.packageName, R.layout.notification_card_row).apply {
                    setImageViewResource(R.id.row_icon, r.icon)
                    setInt(R.id.row_icon, "setColorFilter", color)
                    setTextViewText(R.id.row_text, r.text)
                })
            }
            if (rows.isEmpty()) setViewVisibility(R.id.card_rows, View.GONE)
            if (progress != null) {
                setViewVisibility(R.id.card_progress, View.VISIBLE)
                setProgressBar(R.id.card_progress, 1000, (progress.coerceIn(0f, 1f) * 1000).toInt(), false)
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    setColorStateList(R.id.card_progress, "setProgressTintList", android.content.res.ColorStateList.valueOf(color))
                }
            }
        }
        return b.setColor(color)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(small)
            .setCustomBigContentView(big)
    }

    private fun glyph(context: Context, res: Int, size: Int, tint: Int): Bitmap? =
        ContextCompat.getDrawable(context, res)?.mutate()?.apply { setTint(tint) }?.toBitmap(size, size)

    /** A filled circle in [color] with the glyph in white. */
    private fun badge(context: Context, color: Int, res: Int): Bitmap {
        val size = 108
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), lighter(color), darker(color), Shader.TileMode.CLAMP)
        }
        c.drawCircle(size / 2f, size / 2f, size / 2f, p)
        glyph(context, res, 60, Color.WHITE)?.let { c.drawBitmap(it, (size - 60) / 2f, (size - 60) / 2f, null) }
        return out
    }

    /**
     * The banner: a rounded diagonal gradient in [color], a large faint glyph bleeding off the
     * right edge, and the headline with a caption under it in white.
     */
    private fun hero(context: Context, color: Int, res: Int, headline: String, caption: String, roomForCountdown: Boolean): Bitmap {
        val w = 1000; val h = 280
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), lighter(color), darker(color), Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(rect, 36f, 36f, bg)
        c.save()
        c.clipRect(rect)
        glyph(context, res, 300, Color.argb(48, 255, 255, 255))?.let { c.drawBitmap(it, w - 250f, (h - 300) / 2f + 20f, null) }
        c.restore()
        // A small solid glyph by the headline.
        glyph(context, res, 64, Color.WHITE)?.let { c.drawBitmap(it, 44f, 52f, null) }

        val maxText = (if (roomForCountdown) w * 0.58f else w - 120f) - 44f
        val head = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textSize = 66f
        }
        while (head.measureText(headline) > maxText && head.textSize > 40f) head.textSize -= 2f
        c.drawText(ellipsize(headline, head, maxText), 44f, 190f, head)
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(220, 255, 255, 255); textSize = 36f }
        c.drawText(ellipsize(caption, sub, maxText), 44f, 242f, sub)
        return out
    }

    private fun ellipsize(text: String, p: Paint, max: Float): String {
        if (p.measureText(text) <= max) return text
        var t = text
        while (t.isNotEmpty() && p.measureText("$t…") > max) t = t.dropLast(1)
        return "$t…"
    }

    private fun lighter(c: Int) = ColorUtils.blendARGB(c, Color.WHITE, 0.12f)
    private fun darker(c: Int) = ColorUtils.blendARGB(c, Color.BLACK, 0.38f)
}
