package dev.nerdytech.jellyglance.data

import dev.nerdytech.jellyglance.testing.TinyHttpServer
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RepositoryAccountTest {
    private val route = "/api/getconfig"
    private lateinit var server: TinyHttpServer
    private lateinit var dir: File
    @Volatile private var settings = AppSettings()
    private val api by lazy { JellyGlanceApi({ settings }) }

    private fun repo() = Repository(api, dir) { settings.cacheAccount() }
    private fun signedIn(user: String) = settings.copy(sessionToken = "t-$user", sessionUser = user, sessionExp = 0)

    @Before fun setUp() {
        server = TinyHttpServer().start()
        dir = Files.createTempDirectory("route-cache").toFile()
        settings = AppSettings(baseUrl = server.baseUrl, apiKey = "widgets-key")
    }

    @After fun tearDown() {
        server.stop()
        dir.deleteRecursively()
    }

    @Test fun accountsAreToldApart() {
        val base = AppSettings(baseUrl = "https://jg.example/")
        val mia = base.copy(sessionToken = "a", sessionUser = "mia", sessionUserId = "1").cacheAccount()
        val noah = base.copy(sessionToken = "b", sessionUser = "noah", sessionUserId = "2").cacheAccount()
        val key = base.copy(apiKey = "secret-key-value").cacheAccount()
        assertNotEquals(mia, noah)
        assertNotEquals(mia, key)
        assertFalse(key.contains("secret-key-value"))
        assertEquals(mia, base.copy(baseUrl = "https://jg.example", sessionToken = "new token", sessionUser = "mia", sessionUserId = "1").cacheAccount())
        // An expired session no longer counts as signed in; requests use the API key.
        assertEquals(key, base.copy(apiKey = "secret-key-value", sessionToken = "old", sessionUser = "mia", sessionExp = 1).cacheAccount())
    }

    @Test fun offlineCopyIsOnlyShownToTheAccountThatLoadedIt() = runBlocking {
        server.route(route, 200, """{"secret":"mia's data"}""")
        settings = signedIn("mia")
        repo().refresh(route)

        settings = signedIn("noah")
        assertNull(repo().routes.value[route])

        settings = signedIn("mia")
        val restored = repo().routes.value[route]!!
        assertTrue(restored.cached)
        assertEquals(mapOf("secret" to "mia's data"), restored.data)
    }

    @Test fun switchingAccountSwapsWhatIsShown() = runBlocking {
        settings = signedIn("mia")
        val repo = repo()
        server.route(route, 200, """{"who":"mia"}""")
        repo.refresh(route)

        settings = signedIn("noah")
        repo.useAccount()
        assertNull(repo.routes.value[route])

        settings = signedIn("mia")
        repo.useAccount()
        assertEquals(mapOf("who" to "mia"), repo.routes.value[route]?.data)
    }

    @Test fun anAnswerForThePreviousAccountIsDropped() = runBlocking {
        val asked = CountDownLatch(1)
        val answer = CountDownLatch(1)
        server.route(route) { asked.countDown(); answer.await(5, TimeUnit.SECONDS); TinyHttpServer.Reply(200, """{"who":"mia"}""") }
        settings = signedIn("mia")
        val repo = repo()
        val pending = async(Dispatchers.IO) { repo.refresh(route) }
        assertTrue(asked.await(5, TimeUnit.SECONDS))
        settings = signedIn("noah")
        repo.clear()
        answer.countDown()
        pending.await()

        assertNull(repo.routes.value[route])
        assertEquals(emptyList<String>(), dir.listFiles()!!.map { it.name })
    }

    @Test fun copiesFromBeforeThisChangeAreDropped() {
        File(dir, "1a2b3c.json").writeText("""{"route":"$route","data":{"who":"someone"}}""")
        settings = signedIn("mia")
        assertNull(repo().routes.value[route])
        assertFalse(File(dir, "1a2b3c.json").exists())
    }

    @Test fun clearForgetsEveryAccount() = runBlocking {
        server.route(route, 200, """{"who":"x"}""")
        settings = signedIn("mia")
        repo().refresh(route)
        settings = signedIn("noah")
        val repo = repo()
        repo.refresh(route)
        repo.clear()
        assertEquals(0, dir.listFiles()!!.size)
    }
}
