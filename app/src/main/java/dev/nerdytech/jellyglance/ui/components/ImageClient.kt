package dev.nerdytech.jellyglance.ui.components

import android.content.Context
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.util.concurrent.TimeUnit

/**
 * The HTTP client behind every poster and avatar. JellyGlance counts image requests against the
 * same per-minute limit as everything else, so a screen full of posters could run into it and the
 * ones that got "busy" stayed blank. This keeps a few downloads going at a time per server, waits
 * and tries again when the server says busy (or a hiccup), and caches what it got on disk.
 */
object ImageClient {
    private const val ATTEMPTS = 4
    private const val MAX_WAIT_MS = 4_000L
    /** Busy, and the errors Jellyfin gives when several resizes of one picture run at once. */
    private val RETRY = setOf(429, 500, 502, 503, 504)

    /** Waits as long as the server asks (Retry-After), within reason, then tries again. */
    private val retry = Interceptor { chain ->
        var response: Response = chain.proceed(chain.request())
        var attempt = 1
        while (attempt < ATTEMPTS && response.code in RETRY) {
            val wait = response.header("Retry-After")?.toLongOrNull()?.times(1000)?.coerceIn(500, MAX_WAIT_MS) ?: (600L * attempt)
            response.close()
            Thread.sleep(wait)
            response = chain.proceed(chain.request())
            attempt++
        }
        response
    }

    /** X-Client on pictures from the user's own JellyGlance server (not on TMDB or other hosts). */
    private val client = Interceptor { chain ->
        val req = chain.request()
        val base = (context?.applicationContext as? dev.nerdytech.jellyglance.JellyGlanceApp)?.settings?.value?.baseUrl.orEmpty()
        val host = runCatching { java.net.URI(base).host }.getOrNull()
        if (host != null && req.url.host.equals(host, true)) chain.proceed(req.newBuilder().header("X-Client", dev.nerdytech.jellyglance.data.JellyGlanceApi.CLIENT_HEADER).build())
        else chain.proceed(req)
    }
    private var context: Context? = null

    fun build(context: Context): OkHttpClient = OkHttpClient.Builder().also { this.context = context.applicationContext }
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 6 })
        .addInterceptor(client)
        .addInterceptor(retry)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
}
