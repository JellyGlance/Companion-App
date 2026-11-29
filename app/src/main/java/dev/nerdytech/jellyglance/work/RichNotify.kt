package dev.nerdytech.jellyglance.work

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult

/**
 * Shared pieces for notifications with artwork: posters, backdrops and profile pictures are
 * fetched through Coil (same cache as the app), and a missing image never blocks the alert.
 */
object RichNotify {
    const val BRAND = 0xFF8B5CF8.toInt()

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Turns a server-relative image path into a full URL. */
    fun absolute(baseUrl: String, url: String?): String? = when {
        url.isNullOrBlank() -> null
        url.startsWith("http://") || url.startsWith("https://") -> url
        baseUrl.isBlank() -> null
        else -> baseUrl.trimEnd('/') + "/" + url.trimStart('/')
    }

    suspend fun image(context: Context, url: String?, width: Int, height: Int): Bitmap? {
        if (url.isNullOrBlank()) return null
        return try {
            val r = context.imageLoader.execute(ImageRequest.Builder(context).data(url).size(width, height).allowHardware(false).build())
            (r as? SuccessResult)?.drawable?.toBitmap(width, height)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e  // the worker was stopped: don't go on to post or record anything
        } catch (_: Exception) {
            null
        }
    }

    /**
     * The poster with the person's profile picture in a ring at the bottom-right, so one large
     * icon shows both what and who. Either may be missing.
     */
    fun posterWithFace(poster: Bitmap?, face: Bitmap?): Bitmap? {
        if (poster == null) return face?.let { circle(it) }
        if (face == null) return poster
        val out = poster.copy(Bitmap.Config.ARGB_8888, true)
        val size = (out.width * 0.52f).toInt()
        val left = out.width - size - out.width * 0.04f
        val top = out.height - size - out.width * 0.04f
        val canvas = Canvas(out)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND }
        canvas.drawCircle(left + size / 2f, top + size / 2f, size / 2f + size * 0.07f, ring)
        canvas.drawBitmap(circle(Bitmap.createScaledBitmap(face, size, size, true)), left, top, null)
        return out
    }

    private fun circle(src: Bitmap): Bitmap {
        val size = minOf(src.width, src.height)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawOval(RectF(0f, 0f, size.toFloat(), size.toFloat()), paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, ((size - src.width) / 2f), ((size - src.height) / 2f), paint)
        return out
    }
}

/** Request and "ready" notifications: poster (with the requester's picture), backdrop and overview. */
object RequestArt {
    suspend fun builder(
        context: Context, baseUrl: String, r: dev.nerdytech.jellyglance.data.ManagedRequest, channel: String, faceOf: String?,
    ): androidx.core.app.NotificationCompat.Builder {
        val poster = RichNotify.image(context, RichNotify.absolute(baseUrl, r.posterUrl), 160, 240)
        val face = faceOf?.takeIf { it.isNotBlank() }?.let { RichNotify.image(context, dev.nerdytech.jellyglance.data.Models.userImageUrl(baseUrl, it, 160), 96, 96) }
        val backdrop = RichNotify.image(context, RichNotify.absolute(baseUrl, r.backdropUrl), 720, 405)
        val what = listOfNotNull(
            if (r.isTv) "Series" else "Movie",
            r.year.ifBlank { null },
            r.genres.take(2).joinToString(", ").ifBlank { null },
            r.rating?.takeIf { it > 0 }?.let { "★ %.1f".format(it) },
            "4K".takeIf { r.is4k },
        ).joinToString(" · ")
        val b = androidx.core.app.NotificationCompat.Builder(context, channel)
            .setSmallIcon(dev.nerdytech.jellyglance.R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
            .setContentText(what)
            .setLargeIcon(RichNotify.posterWithFace(poster, face))
        val body = listOf(what, r.overview.take(300)).filter { it.isNotBlank() }.joinToString("\n\n")
        if (backdrop != null) b.setStyle(androidx.core.app.NotificationCompat.BigPictureStyle().bigPicture(backdrop).setSummaryText(what))
        else b.setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(body))
        return b
    }
}
