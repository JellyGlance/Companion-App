package dev.nerdytech.jellyglance.data

import dev.nerdytech.jellyglance.testing.TinyHttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 429 handling: Retry-After / RateLimit-Reset (express-rate-limit in apps/api/utils/security.js). */
class RateLimitTest {
    private val now = 1_764_640_000_000L

    @Test fun retryAfterSeconds() = assertEquals(12_000L, RateLimit.parseRetryAfter("12", null, now))

    @Test fun retryAfterHttpDate() {
        val date = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(java.time.Instant.ofEpochMilli(now + 90_000).atZone(java.time.ZoneOffset.UTC))
        assertEquals(90_000L, RateLimit.parseRetryAfter(date, null, now))
    }

    @Test fun rateLimitResetWhenNoRetryAfter() = assertEquals(45_000L, RateLimit.parseRetryAfter(null, "45", now))

    @Test fun defaultAndBounds() {
        assertEquals(RateLimit.DEFAULT_WAIT_MS, RateLimit.parseRetryAfter(null, null, now))
        assertEquals(RateLimit.DEFAULT_WAIT_MS, RateLimit.parseRetryAfter("soon", "", now))
        assertEquals(1_000L, RateLimit.parseRetryAfter("0", null, now))
        assertEquals(600_000L, RateLimit.parseRetryAfter("86400", null, now))
    }

    @Test fun backOffWindow() {
        RateLimit.backOff("http://a", 10_000, now)
        assertEquals(4_000L, RateLimit.remainingMs("http://a", now + 6_000))
        assertEquals(0L, RateLimit.remainingMs("http://a", now + 10_000))
        assertEquals(0L, RateLimit.remainingMs("http://b", now))
    }

    @Test fun friendlyMessage() {
        assertEquals("JellyGlance is getting too many requests. Try again in 30 seconds.", RateLimit.message(30_000))
        assertEquals("JellyGlance is getting too many requests. Try again in 5 minutes.", RateLimit.message(300_000))
    }

    // End to end against a local server.

    private lateinit var server: TinyHttpServer
    private lateinit var api: JellyGlanceApi

    @Before fun start() {
        RateLimit.clear()
        server = TinyHttpServer()
        var calls = 0
        server.route("/api/widgets/health") {
            calls++
            if (calls == 1) TinyHttpServer.Reply(429, """{"message":"Too many requests. Try again shortly."}""", mapOf("Retry-After" to "1"))
            else TinyHttpServer.Reply(200, """{"jellyfinOk":true}""")
        }
        server.route("/api/widgets/downloads", 429, """{"message":"Too many requests. Try again shortly."}""", mapOf("Retry-After" to "60", "RateLimit-Reset" to "60"))
        server.route("/api/widgets/sessions/stop", 200, """{"ok":true}""")
        server.start()
        val settings = AppSettings(baseUrl = server.baseUrl, apiKey = "test-key")
        api = JellyGlanceApi({ settings })
    }

    @After fun stop() { server.stop(); RateLimit.clear() }

    @Test fun aShortWaitIsRetriedOnce() = runBlocking {
        val started = System.currentTimeMillis()
        val result = api.get("/api/widgets/health") as Map<*, *>
        assertEquals(true, result["jellyfinOk"])
        assertEquals(2, server.requests.count { it.path == "/api/widgets/health" })
        assertTrue(System.currentTimeMillis() - started >= 900)
    }

    @Test fun aLongWaitStopsAllCallsUntilItPasses() = runBlocking {
        val first = runCatching { api.get("/api/widgets/downloads") }.exceptionOrNull() as ApiException
        assertEquals(ApiException.Kind.RATE_LIMITED, first.kind)
        assertEquals(60_000L, first.retryAfterMs)
        assertEquals("JellyGlance is getting too many requests. Try again in 60 seconds.", first.message)

        // Nothing else reaches the server during the wait, writes included.
        val second = runCatching { api.post("/api/widgets/sessions/stop", org.json.JSONObject().put("sessionId", "s1")) }.exceptionOrNull() as ApiException
        assertEquals(ApiException.Kind.RATE_LIMITED, second.kind)
        assertEquals(1, server.requests.size)
    }
}
