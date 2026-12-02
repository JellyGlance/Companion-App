package dev.nerdytech.jellyglance.data

import dev.nerdytech.jellyglance.testing.TinyHttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Which server answers sign the user out. Bodies follow apps/api/server.js in the JellyGlance server. */
class ApiAuthFailureTest {

    private fun kind(code: Int, body: String) = JellyGlanceApi.failureFor(code, body)?.kind

    @Test fun okIsNotAFailure() {
        assertNull(JellyGlanceApi.failureFor(200, "{}"))
    }

    @Test fun ownTokenAndKeyRejectionsAreAuth() {
        assertEquals(ApiException.Kind.AUTH, kind(401, """{"message":"Invalid token"}"""))
        assertEquals(ApiException.Kind.AUTH, kind(401, """{"message":"Authentication failed. No token or API key provided."}"""))
        assertEquals(ApiException.Kind.AUTH, kind(401, """{"message":"Invalid API key","code":"invalid_api_key"}"""))
        assertEquals(ApiException.Kind.AUTH, kind(401, """{"message":"No API keys are configured in JellyGlance.","code":"no_api_keys"}"""))
        assertEquals(ApiException.Kind.AUTH, kind(401, ""))
    }

    @Test fun disabledAccountAndOldInvalidKeyAreAuth() {
        assertEquals(ApiException.Kind.AUTH, kind(403, """{"message":"This account is disabled in JellyGlance"}"""))
        assertEquals(ApiException.Kind.AUTH, kind(403, """{"message":"Invalid API key"}"""))
    }

    @Test fun permissionDenialsAreForbiddenNotAuth() {
        for (body in listOf(
            """{"error":"This widget is only available to admins"}""",
            """{"message":"Admin role required"}""",
            """{"message":"Permission required: settings"}""",
            """{"message":"This API key is widgets-only"}""",
            "",
        )) {
            assertEquals(body, ApiException.Kind.FORBIDDEN, kind(403, body))
        }
    }

    @Test fun upstreamUnauthorizedIsAnOrdinaryError() {
        assertEquals(ApiException.Kind.HTTP, kind(401, """{"error":"Seerr rejected the API key"}"""))
    }

    // End to end: a signed-in session against a local HTTP server.

    private lateinit var server: TinyHttpServer
    private var rejected = 0
    private lateinit var api: JellyGlanceApi

    @Before fun start() {
        server = TinyHttpServer().apply {
            route("/api/widgets/users", 403, """{"error":"This widget is only available to admins"}""")
            route("/api/widgets/viewers", 200, """{"viewersToday":2}""")
            route("/api/expired", 401, """{"message":"Invalid token"}""")
            route("/api/disabled", 403, """{"message":"This account is disabled in JellyGlance"}""")
        }.start()
        val settings = AppSettings(baseUrl = server.baseUrl, sessionToken = "header.payload.sig")
        rejected = 0
        api = JellyGlanceApi({ settings }, onSessionRejected = { rejected++ })
    }

    @After fun stop() = server.stop()

    private fun failure(route: String): ApiException? = runBlocking { runCatching { api.get(route) }.exceptionOrNull() as? ApiException }

    @Test fun anAdminOnlyWidgetDoesNotSignAViewerOut() {
        val e = failure("/api/widgets/users")
        assertEquals(ApiException.Kind.FORBIDDEN, e?.kind)
        assertEquals(0, rejected)
        // and the session still works for the next call
        assertNull(failure("/api/widgets/viewers"))
    }

    @Test fun anExpiredTokenSignsOut() {
        val e = failure("/api/expired")
        assertEquals(1, rejected)
        assertEquals(ApiException.Kind.AUTH, e?.kind)
        assertTrue(e!!.message!!.contains("Sign in again"))
    }

    @Test fun aDisabledAccountSignsOut() {
        failure("/api/disabled")
        assertEquals(1, rejected)
    }

    @Test fun forbiddenMessageIsTheServers() {
        val e = failure("/api/widgets/users")
        assertFalse(e!!.message.isNullOrBlank())
        assertEquals("This widget is only available to admins", e.message)
    }
}
