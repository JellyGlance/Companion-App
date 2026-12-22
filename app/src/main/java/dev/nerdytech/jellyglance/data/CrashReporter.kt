package dev.nerdytech.jellyglance.data

import android.content.Context
import android.net.Uri
import android.os.Build
import dev.nerdytech.jellyglance.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Opt-in crash reports. A crash is written to the app's private storage (nothing leaves the
 * phone); on the next launch the app offers to open a prefilled GitHub issue or share it.
 * Server addresses are replaced with "<server>" so reports are safe to post.
 */
object CrashReporter {
    private const val DIR = "crashes"
    private const val MAX_FILES = 5
    private const val ISSUES = "https://github.com/JellyGlance/Companion-App/issues/new"

    /** Recent non-fatal problems (API errors and the like), newest last, included in reports. */
    private val recent = ArrayDeque<String>()

    data class Report(val file: File, val title: String, val text: String)

    private var settings: () -> AppSettings = { AppSettings() }

    fun install(context: Context, settings: () -> AppSettings) {
        this.settings = settings
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val s = settings()
                if (s.crashReports) write(app, thread, error, s)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Remember a non-fatal error (kept in memory only, last 30). */
    @Synchronized
    fun note(what: String) {
        // Scrub as it's recorded: a token that is later replaced is still caught by the patterns.
        recent.addLast("${Instant.now()}  ${scrub(what, settings())}")
        while (recent.size > 30) recent.removeFirst()
    }

    @Synchronized
    fun recentErrors(): List<String> = recent.toList()

    /** [text] with server addresses and anything credential-like taken out, as reports are. */
    fun scrubbed(text: String): String = scrub(text, settings())

    private fun scrub(text: String, s: AppSettings): String {
        var t = text
        listOf(s.baseUrl, s.jellyfinUrl).filter { it.isNotBlank() }.forEach { url ->
            val host = runCatching { Uri.parse(url).host }.getOrNull()
            t = t.replace(url.trimEnd('/'), "<server>")
            if (!host.isNullOrBlank()) t = t.replace(host, "<server>")
        }
        // Tokens never belong in a report, even if an exception message carried one.
        listOf(s.sessionToken, s.apiKey, s.jellyfinToken).filter { it.length >= 8 }.forEach { t = t.replace(it, "<redacted>") }
        // Anything that looks like a credential, current or not: JWTs, bearer/token/key values, long hex keys.
        t = t.replace(Regex("""eyJ[\w-]{8,}\.[\w-]{8,}\.[\w-]{8,}"""), "<redacted>")
            .replace(Regex("""(?i)(bearer\s+|(?:api[_-]?key|token|x-api-token|access_token)["'=:\s]+)[\w.\-~+/]{8,}"""), "$1<redacted>")
            .replace(Regex("""\b[0-9a-fA-F]{32,}\b"""), "<redacted>")
        return t
    }

    fun deviceSummary(): String =
        "JellyGlance Companion ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · " +
            "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    private fun write(context: Context, thread: Thread, error: Throwable, s: AppSettings) {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val text = buildString {
            appendLine(deviceSummary())
            appendLine("Time: ${Instant.now()}")
            appendLine("Thread: ${thread.name}")
            appendLine()
            appendLine(trace.trim())
            val errs = recentErrors()
            if (errs.isNotEmpty()) {
                appendLine()
                appendLine("Recent errors:")
                errs.takeLast(10).forEach { appendLine("  $it") }
            }
        }
        File(dir, "crash-${System.currentTimeMillis()}.txt").writeText(scrub(text, s))
        dir.listFiles()?.sortedByDescending { it.name }?.drop(MAX_FILES)?.forEach { it.delete() }
    }

    /** The newest crash the user hasn't dealt with yet. */
    fun pending(context: Context): Report? {
        val f = File(context.filesDir, DIR).listFiles { f -> f.name.endsWith(".txt") }?.maxByOrNull { it.name } ?: return null
        val text = runCatching { f.readText() }.getOrNull() ?: return null
        return Report(f, titleFor(text), text)
    }

    /** "crash: IllegalStateException in RequestManage.kt" from the first app frame. */
    private fun titleFor(text: String): String {
        val exception = text.lines().firstOrNull { it.contains("Exception") || it.contains("Error:") }
            ?.substringBefore(':')?.substringAfterLast('.')?.trim().orEmpty().ifBlank { "Crash" }
        val frame = Regex("""at dev\.nerdytech\.jellyglance\.[\w.$]+\((\w+\.kt):\d+\)""").find(text)?.groupValues?.get(1)
        return "crash: $exception" + (frame?.let { " in $it" } ?: "")
    }

    /** Marks every stored crash as dealt with. */
    fun clear(context: Context) {
        File(context.filesDir, DIR).listFiles()?.forEach { it.delete() }
    }

    /** A prefilled "new issue" link (GitHub caps URLs, so the trace is trimmed). */
    fun issueUrl(r: Report): String {
        val body = buildString {
            appendLine("**What were you doing when it closed?**")
            appendLine()
            appendLine("<!-- e.g. opened Requests and tapped Approve -->")
            appendLine()
            appendLine("**Crash report**")
            appendLine("```")
            appendLine(r.text.take(5500))
            appendLine("```")
        }
        return "$ISSUES?labels=bug,crash&title=${Uri.encode(r.title)}&body=${Uri.encode(body)}"
    }
}
