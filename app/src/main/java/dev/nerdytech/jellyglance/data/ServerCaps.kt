package dev.nerdytech.jellyglance.data

/**
 * What the connected JellyGlance server says it supports (GET /api/getconfig → capabilities, 1.4.5 and
 * later). Read alongside the account's role, kept per server address. Servers that don't report it
 * are "unknown": the app then tries a route and falls back on failure, as it always has.
 */
object ServerCaps {
    data class Caps(val version: String, val apiVersion: Int, val features: Set<String>)

    private val byServer = java.util.concurrent.ConcurrentHashMap<String, Caps>()
    @Volatile private var current: () -> String = { "" }

    fun install(currentServer: () -> String) { current = currentServer }

    private fun key(base: String) = base.trim().trimEnd('/').lowercase()

    /** Takes capabilities from a getconfig answer for [baseUrl]; ignores answers without them. */
    fun update(baseUrl: String, config: Any?) {
        val c = ((config as? Map<*, *>)?.get("capabilities") as? Map<*, *>) ?: return
        byServer[key(baseUrl)] = Caps(
            (c["version"] as? String).orEmpty(), (c["apiVersion"] as? Double)?.toInt() ?: 0,
            (c["features"] as? List<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet(),
        )
    }

    fun get(): Caps? = byServer[key(current())]

    /** The server said it has [feature]. False when it said otherwise or hasn't said (older servers). */
    fun has(feature: String): Boolean = get()?.features?.contains(feature) == true

    /** The server reports capabilities and [feature] isn't among them: no need to try the route. */
    fun lacks(feature: String): Boolean = get()?.let { feature !in it.features } ?: false
}
