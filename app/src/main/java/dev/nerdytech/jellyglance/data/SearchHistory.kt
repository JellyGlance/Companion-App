package dev.nerdytech.jellyglance.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

/**
 * Recent and saved searches for one search box ([name]: "search" for search everything, "requests"
 * for the request search). Recent keeps the last ten; saved ones stay until removed. Kept on the phone only.
 */
class SearchHistory(context: Context, private val name: String) {
    data class State(val recent: List<String> = emptyList(), val saved: List<String> = emptyList())

    private val prefs = context.applicationContext.getSharedPreferences("search-history", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(State(read("$name.recent"), read("$name.saved")))
    val state: StateFlow<State> = _state

    private fun read(key: String): List<String> = runCatching {
        val a = JSONArray(prefs.getString(key, "[]"))
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    private fun write(s: State) {
        prefs.edit().putString("$name.recent", JSONArray(s.recent).toString()).putString("$name.saved", JSONArray(s.saved).toString()).apply()
        _state.value = s
    }

    private fun same(a: String, b: String) = a.equals(b, ignoreCase = true)

    /** Remembers [query] as the newest recent search (saved ones aren't repeated there). */
    fun record(query: String) {
        val q = query.trim().takeIf { it.length >= 2 } ?: return
        val s = _state.value
        if (s.saved.any { same(it, q) }) return
        write(s.copy(recent = (listOf(q) + s.recent.filterNot { same(it, q) }).take(10)))
    }

    fun isSaved(query: String) = _state.value.saved.any { same(it, query.trim()) }

    fun toggleSaved(query: String) {
        val q = query.trim().takeIf { it.length >= 2 } ?: return
        val s = _state.value
        write(
            if (isSaved(q)) s.copy(saved = s.saved.filterNot { same(it, q) })
            else s.copy(saved = (s.saved + q).takeLast(20), recent = s.recent.filterNot { same(it, q) }),
        )
    }

    fun forget(query: String) = write(_state.value.let { s -> s.copy(recent = s.recent.filterNot { same(it, query) }) })
    fun clearRecent() = write(_state.value.copy(recent = emptyList()))
}
