package dev.nerdytech.jellyglance.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Server health over the last week, from the background sync: one sample per check, but at most
 * one every [GAP] while nothing changes, so a week stays a few hundred entries.
 */
object HealthLog {
    private const val FILE = "health-log.json"
    private const val GAP = 15 * 60_000L
    const val KEEP = 7 * 86_400_000L

    /** [failing] names the health checks that failed; [offline] means the server couldn't be reached at all. */
    data class Sample(val at: Long, val healthy: Boolean, val offline: Boolean, val failing: List<String>)

    /** One stretch of problems: from the first bad sample to the first good one after it ([end] null while it lasts). */
    data class Incident(val start: Long, val end: Long?, val offline: Boolean, val checks: List<String>)

    private val lock = Any()
    private var cache: MutableList<Sample>? = null
    private val _samples = MutableStateFlow<List<Sample>>(emptyList())
    /** Oldest first; empty until [load] (or a [record]) has read the file. */
    val samples: StateFlow<List<Sample>> = _samples

    /** Which server the samples are for: each saved server keeps its own history. */
    private var cacheFor: String? = null

    private fun server(context: Context) =
        (context.applicationContext as dev.nerdytech.jellyglance.JellyGlanceApp).settings.value.baseUrl.trim().trimEnd('/').lowercase()

    private fun file(context: Context): File {
        val dir = context.applicationContext.filesDir
        val key = server(context)
        if (key.isBlank()) return File(dir, FILE)
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
        val f = File(dir, "health-log-$hash.json")
        // Earlier versions kept one history for whichever server was set; it belongs to the current one.
        val legacy = File(dir, FILE)
        if (!f.exists() && legacy.exists()) legacy.renameTo(f)
        return f
    }

    private fun loaded(context: Context): MutableList<Sample> = cache?.takeIf { cacheFor == server(context) } ?: run {
        cacheFor = server(context)
        val list = runCatching {
            val f = file(context)
            if (!f.exists()) return@runCatching mutableListOf()
            val arr = JSONArray(f.readText())
            MutableList(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val names = o.optJSONArray("failing")
                Sample(o.optLong("at"), o.optBoolean("ok"), o.optBoolean("offline"), List(names?.length() ?: 0) { names!!.optString(it) })
            }
        }.getOrElse { mutableListOf() }
        cache = list
        list
    }

    private fun save(context: Context, list: List<Sample>) {
        val arr = JSONArray()
        list.forEach { s -> arr.put(JSONObject().put("at", s.at).put("ok", s.healthy).put("offline", s.offline).put("failing", JSONArray(s.failing))) }
        val f = file(context)
        val tmp = File(f.parentFile, "${f.name}.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(f)) { f.writeText(arr.toString()); tmp.delete() }
    }

    fun load(context: Context) {
        synchronized(lock) { _samples.value = loaded(context).toList() }
    }

    /** Adds a sample unless the last one is recent and says the same. Never throws. */
    fun record(context: Context, healthy: Boolean, offline: Boolean, failing: List<String>) {
        synchronized(lock) {
            runCatching {
                val now = System.currentTimeMillis()
                val list = loaded(context)
                val names = failing.distinct().sorted()
                val last = list.lastOrNull()
                val same = last != null && last.healthy == healthy && last.offline == offline && last.failing == names
                if (same && now - last!!.at < GAP) return@runCatching
                list += Sample(now, healthy, offline, names)
                list.removeAll { it.at < now - KEEP }
                save(context, list)
                _samples.value = list.toList()
            }
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            cache = mutableListOf()
            runCatching { file(context).delete() }
            _samples.value = emptyList()
        }
    }

    /** Problem stretches in [samples] (oldest first), newest first. */
    fun incidents(samples: List<Sample>): List<Incident> {
        val out = mutableListOf<Incident>()
        var start: Long? = null
        var offline = false
        val checks = linkedSetOf<String>()
        for (s in samples) {
            if (!s.healthy) {
                if (start == null) { start = s.at; offline = false; checks.clear() }
                offline = offline || s.offline
                checks += s.failing
            } else if (start != null) {
                out += Incident(start, s.at, offline, checks.toList())
                start = null
            }
        }
        if (start != null) out += Incident(start, null, offline, checks.toList())
        return out.asReversed()
    }
}
