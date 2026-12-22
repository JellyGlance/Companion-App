package dev.nerdytech.jellyglance.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Alert history: every notification the app posts, newest last on disk, the last [MAX] kept in
 * one small JSON file. Read once into memory, then each new alert rewrites the file (a few dozen
 * KB at most), so posting stays cheap and the screen can read it any time.
 */
object AlertLog {
    const val STREAM = "stream"
    const val STREAM_ENDED = "stream_ended"
    const val TRANSCODE = "transcode"
    const val REQUEST = "request"
    const val READY = "ready"
    const val EPISODE = "episode"
    const val SERVER = "server"
    const val SIGN_IN = "signin"
    const val UPDATE = "update"
    const val DIGEST = "digest"
    const val WEEKLY = "weekly"
    /** The outcome of something done from a notification or widget: approved, declined, stopped, messaged. */
    const val ACTION = "action"
    const val STORAGE = "storage"

    private const val FILE = "alert-log.json"
    private const val MAX = 300

    /** One posted notification and where its tap goes: a tab, or an item when [item] is set. */
    data class Entry(val at: Long, val kind: String, val title: String, val text: String, val tab: String, val item: String? = null, val itemTitle: String = "")

    private val lock = Any()
    private var cache: MutableList<Entry>? = null
    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    /** Newest first; empty until [load] (or an [add]) has read the file. */
    val entries: StateFlow<List<Entry>> = _entries

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE)

    private fun loaded(context: Context): MutableList<Entry> = cache ?: run {
        val list = runCatching {
            val f = file(context)
            if (!f.exists()) return@runCatching mutableListOf()
            val arr = JSONArray(f.readText())
            MutableList(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Entry(
                    o.optLong("at"), o.optString("kind"), o.optString("title"), o.optString("text"), o.optString("tab", "dashboard"),
                    o.optString("item").ifBlank { null }, o.optString("itemTitle"),
                )
            }
        }.getOrElse { mutableListOf() }
        cache = list
        list
    }

    private fun save(context: Context, list: List<Entry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().put("at", e.at).put("kind", e.kind).put("title", e.title).put("text", e.text).put("tab", e.tab)
                    .apply { e.item?.let { put("item", it); put("itemTitle", e.itemTitle) } },
            )
        }
        // Written beside the real file and moved over it, so a crash mid-write can't leave half a log.
        val f = file(context)
        val tmp = File(f.parentFile, "$FILE.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(f)) { f.writeText(arr.toString()); tmp.delete() }
    }

    fun load(context: Context) {
        synchronized(lock) { _entries.value = loaded(context).asReversed().toList() }
    }

    /** Records one alert. Never throws: a full disk mustn't stop a notification. */
    fun add(context: Context, kind: String, title: String, text: String, tab: String, item: String? = null, itemTitle: String = "") {
        synchronized(lock) {
            runCatching {
                val list = loaded(context)
                list += Entry(System.currentTimeMillis(), kind, title, text, tab, item, itemTitle)
                while (list.size > MAX) list.removeAt(0)
                save(context, list)
                _entries.value = list.asReversed().toList()
            }
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            cache = mutableListOf()
            runCatching { file(context).delete() }
            _entries.value = emptyList()
        }
    }
}
