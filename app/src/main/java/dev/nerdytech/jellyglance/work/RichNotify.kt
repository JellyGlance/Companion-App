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

/** A counted phrase from a plurals resource ("3 streams playing"), with the count as its argument. */
fun Context.plural(id: Int, n: Int): String = resources.getQuantityString(id, n, n)

/** "Sam on Living Room TV", or whichever of the two is known. */
fun Context.viewerOn(viewer: String, device: String): String = when {
    viewer.isBlank() -> device
    device.isBlank() -> viewer
    else -> getString(dev.nerdytech.jellyglance.R.string.notif_stream_viewer_on, viewer, device)
}

/**
 * Shared pieces for notifications with artwork: posters, backdrops and profile pictures are
 * fetched through Coil (same cache as the app), and a missing image never blocks the alert.
 */
object RichNotify {
    const val BRAND = 0xFF8B5CF8.toInt()

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Inside the quiet hours set in Settings (which may wrap past midnight, e.g. 22 to 7)? */
    fun quietNow(context: Context): Boolean {
        val s = (context.applicationContext as dev.nerdytech.jellyglance.JellyGlanceApp).settings.value
        if (!s.quietHours || s.quietStart == s.quietEnd) return false
        val h = java.time.LocalTime.now().hour
        return if (s.quietStart < s.quietEnd) h in s.quietStart until s.quietEnd else h >= s.quietStart || h < s.quietEnd
    }

    /** Arrives without sound or vibration during quiet hours. */
    fun hush(context: Context, b: androidx.core.app.NotificationCompat.Builder) = b.apply { if (quietNow(context)) setSilent(true) }

    /**
     * Posts [n] (with [tag], if any) and adds it to the alert history, with where its tap goes:
     * [tab], or the item [item] when set. Returns whether Android took it.
     */
    fun post(
        context: Context, id: Int, n: android.app.Notification, kind: String, tab: String,
        tag: String? = null, item: String? = null, itemTitle: String = "",
    ): Boolean {
        val nm = androidx.core.app.NotificationManagerCompat.from(context)
        // Android folds four or more ungrouped notifications from one app into a single collapsed
        // bundle, which hid a server problem behind a weekly recap. A group per kind (streams and
        // requests already have their own) keeps unrelated alerts apart.
        val shown = if (n.group == null) android.app.Notification.Builder.recoverBuilder(context, n).setGroup("jg-$kind").build() else n
        try { nm.notify(tag, id, shown) } catch (_: SecurityException) { return false }
        if (nm.areNotificationsEnabled()) {
            val extras = n.extras
            dev.nerdytech.jellyglance.data.AlertLog.add(
                context, kind,
                extras.getCharSequence(androidx.core.app.NotificationCompat.EXTRA_TITLE)?.toString().orEmpty(),
                extras.getCharSequence(androidx.core.app.NotificationCompat.EXTRA_TEXT)?.toString().orEmpty(),
                tab, item, itemTitle,
            )
        }
        return true
    }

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
        val size = (out.width * 0.4f).toInt()
        val left = out.width - size - out.width * 0.06f
        val top = out.height - size - out.width * 0.06f
        val canvas = Canvas(out)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND }
        canvas.drawCircle(left + size / 2f, top + size / 2f, size / 2f + size * 0.08f, ring)
        canvas.drawBitmap(circle(Bitmap.createScaledBitmap(face, size, size, true)), left, top, null)
        return out
    }

    /**
     * Keeps one collapsed summary over a group once it has two or more notifications, listing
     * their titles; with fewer the summary goes. Android removes it by itself when the last
     * notification in the group is dismissed.
     */
    fun summarize(
        context: Context, channel: String, group: String, summaryId: Int, tab: String,
        /** An action for the summary, given the ids of the notifications it covers. */
        action: ((List<Int>) -> androidx.core.app.NotificationCompat.Action?)? = null,
        title: (Int) -> String,
    ) {
        val nm = androidx.core.app.NotificationManagerCompat.from(context)
        val shown = try {
            context.getSystemService(android.app.NotificationManager::class.java).activeNotifications.filter {
                // Tagged ones are short-lived notes (a result, "stopped watching"), not items to count.
                it.notification.group == group && it.id != summaryId && it.tag == null &&
                    it.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY == 0
            }
        } catch (_: Exception) { return }
        if (shown.size < 2) { nm.cancel(summaryId); return }
        val inbox = androidx.core.app.NotificationCompat.InboxStyle()
        shown.sortedByDescending { it.postTime }.take(6).forEach {
            inbox.addLine(it.notification.extras.getCharSequence(androidx.core.app.NotificationCompat.EXTRA_TITLE) ?: "")
        }
        if (shown.size > 6) inbox.setSummaryText(context.plural(dev.nerdytech.jellyglance.R.plurals.notif_summary_more, shown.size - 6))
        val open = android.app.PendingIntent.getActivity(
            context, summaryId,
            android.content.Intent(context, dev.nerdytech.jellyglance.MainActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(dev.nerdytech.jellyglance.MainActivity.EXTRA_TAB, tab),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = androidx.core.app.NotificationCompat.Builder(context, channel)
            .setSmallIcon(dev.nerdytech.jellyglance.R.drawable.ic_stat_jelly).setColor(BRAND)
            .setContentTitle(title(shown.size))
            .setStyle(inbox).setGroup(group).setGroupSummary(true)
            .setGroupAlertBehavior(androidx.core.app.NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(open).setAutoCancel(true)
            .apply { action?.invoke(shown.map { it.id })?.let { addAction(it) } }
            .apply { hush(context, this) }
            .build()
        try { nm.notify(summaryId, n) } catch (_: SecurityException) {}
    }

    /** The picture with rounded corners ([radius] as a share of its width). */
    fun rounded(src: Bitmap, radius: Float): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = src.width * radius
        canvas.drawRoundRect(RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), r, r, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    fun circle(src: Bitmap): Bitmap {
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

/**
 * Request and "ready" notifications: the title is the name (so it isn't cut off), the text says
 * what happened. Collapsed shows the poster (with the requester's picture when it's someone
 * else); expanded shows the backdrop or the overview.
 */
object RequestArt {
    suspend fun builder(
        context: Context, baseUrl: String, r: dev.nerdytech.jellyglance.data.ManagedRequest, channel: String, faceOf: String?, status: String,
    ): androidx.core.app.NotificationCompat.Builder {
        val poster = RichNotify.image(context, RichNotify.absolute(baseUrl, r.posterUrl), 160, 240)
        val face = faceOf?.takeIf { it.isNotBlank() }?.let { RichNotify.image(context, dev.nerdytech.jellyglance.data.Models.userImageUrl(baseUrl, it, 160), 96, 96) }
        val backdrop = RichNotify.image(context, RichNotify.absolute(baseUrl, r.backdropUrl), 720, 405)
        val what = listOfNotNull(
            context.getString(if (r.isTv) dev.nerdytech.jellyglance.R.string.notif_request_series else dev.nerdytech.jellyglance.R.string.notif_request_movie),
            r.year.ifBlank { null },
            r.genres.take(2).joinToString(", ").ifBlank { null },
            r.rating?.takeIf { it > 0 }?.let { "★ %.1f".format(it) },
            "4K".takeIf { r.is4k },
        ).joinToString(" · ")
        val b = androidx.core.app.NotificationCompat.Builder(context, channel)
            .setSmallIcon(dev.nerdytech.jellyglance.R.drawable.ic_stat_jelly).setColor(RichNotify.BRAND)
            .setContentTitle(r.title)
            .setContentText("$status · $what")
            .setLargeIcon(RichNotify.posterWithFace(poster, face))
        RichNotify.hush(context, b)
        if (backdrop != null) {
            // The poster and the backdrop together are too much: expanded shows only the backdrop.
            b.setStyle(
                androidx.core.app.NotificationCompat.BigPictureStyle().bigPicture(backdrop)
                    .bigLargeIcon(null as android.graphics.Bitmap?).setSummaryText("$status · $what"),
            )
        } else {
            b.setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(listOf("$status · $what", r.overview.take(300)).filter { it.isNotBlank() }.joinToString("\n\n")))
        }
        return b
    }
}
