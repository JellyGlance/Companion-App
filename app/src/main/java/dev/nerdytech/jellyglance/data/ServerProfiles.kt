package dev.nerdytech.jellyglance.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Saved servers for the switcher. Each keeps everything that belongs to that server: address,
 * certificate pin, API key and sign-in (sealed with the same key as the live settings), dashboard,
 * pins, home layout and followed shows. App-wide preferences (theme, alerts, language) stay put.
 */
class ServerProfiles(context: Context) {
    data class Profile(
        val baseUrl: String, val insecure: Boolean, val certPin: String,
        val apiKey: String, val sessionToken: String, val sessionUser: String, val sessionRole: String, val sessionUserId: String,
        val sessionExp: Long, val sessionIssued: Long, val sessionPermissions: Set<String>?,
        val jellyfinUrl: String, val jellyfinToken: String, val jellyfinUserId: String,
        val dashboard: List<String>, val pinned: Map<String, String>, val homeLayout: List<String>, val followedShows: Set<String>,
    ) {
        /** One entry per server and account. */
        val key: String get() = baseUrl.trim().trimEnd('/').lowercase() + "|" + sessionUserId.ifBlank { sessionUser }
        val host: String get() = baseUrl.removePrefix("https://").removePrefix("http://").trimEnd('/')
    }

    private val prefs = context.getSharedPreferences("servers", Context.MODE_PRIVATE)
    private val secrets = SecretBox.keystore()

    fun all(): List<Profile> = runCatching {
        val a = JSONArray(prefs.getString("profiles", "[]"))
        (0 until a.length()).map { read(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    /** The live settings as a profile (secrets in the clear; they're sealed when saved). */
    fun of(s: AppSettings) = Profile(
        s.baseUrl, s.insecure, s.certPin, s.apiKey, s.sessionToken, s.sessionUser, s.sessionRole, s.sessionUserId,
        s.sessionExp, s.sessionIssued, s.sessionPermissions, s.jellyfinUrl, s.jellyfinToken, s.jellyfinUserId,
        s.dashboard, s.pinned, s.homeLayout, s.followedShows,
    )

    /** Saves [p], replacing any earlier copy of the same server and account. */
    @Synchronized
    fun save(p: Profile) {
        if (p.baseUrl.isBlank()) return
        write(all().filter { it.key != p.key } + p)
    }

    @Synchronized
    fun remove(key: String) = write(all().filter { it.key != key })

    /** [s] with [p]'s server, sign-in and per-server preferences; everything app-wide is kept. */
    fun apply(s: AppSettings, p: Profile) = s.copy(
        baseUrl = p.baseUrl, insecure = p.insecure, certPin = p.certPin, apiKey = p.apiKey,
        sessionToken = p.sessionToken, sessionUser = p.sessionUser, sessionRole = p.sessionRole, sessionUserId = p.sessionUserId,
        sessionExp = p.sessionExp, sessionIssued = p.sessionIssued, sessionExpired = false, sessionPermissions = p.sessionPermissions,
        jellyfinUrl = p.jellyfinUrl, jellyfinToken = p.jellyfinToken, jellyfinUserId = p.jellyfinUserId,
        dashboard = p.dashboard, pinned = p.pinned, homeLayout = p.homeLayout, followedShows = p.followedShows,
    )

    private fun write(list: List<Profile>) {
        prefs.edit().putString("profiles", JSONArray(list.map(::json)).toString()).apply()
    }

    private fun json(p: Profile) = JSONObject()
        .put("baseUrl", p.baseUrl).put("insecure", p.insecure).put("certPin", p.certPin)
        .put("apiKey", secrets.seal(p.apiKey)).put("sessionToken", secrets.seal(p.sessionToken))
        .put("sessionUser", p.sessionUser).put("sessionRole", p.sessionRole).put("sessionUserId", p.sessionUserId)
        .put("sessionExp", p.sessionExp).put("sessionIssued", p.sessionIssued)
        .put("sessionPermissions", p.sessionPermissions?.let { JSONArray(it.toList()) } ?: JSONObject.NULL)
        .put("jellyfinUrl", p.jellyfinUrl).put("jellyfinToken", secrets.seal(p.jellyfinToken)).put("jellyfinUserId", p.jellyfinUserId)
        .put("dashboard", JSONArray(p.dashboard)).put("pinned", JSONObject(p.pinned as Map<*, *>))
        .put("homeLayout", JSONArray(p.homeLayout)).put("followedShows", JSONArray(p.followedShows.toList()))

    private fun read(o: JSONObject): Profile {
        fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        return Profile(
            o.optString("baseUrl"), o.optBoolean("insecure"), o.optString("certPin"),
            secrets.open(o.optString("apiKey")), secrets.open(o.optString("sessionToken")),
            o.optString("sessionUser"), o.optString("sessionRole"), o.optString("sessionUserId"),
            o.optLong("sessionExp"), o.optLong("sessionIssued"),
            if (o.isNull("sessionPermissions")) null else list("sessionPermissions").toSet(),
            o.optString("jellyfinUrl"), secrets.open(o.optString("jellyfinToken")), o.optString("jellyfinUserId"),
            list("dashboard"), o.optJSONObject("pinned")?.let { p -> p.keys().asSequence().associateWith { p.getString(it) } }.orEmpty(),
            list("homeLayout"), list("followedShows").toSet(),
        )
    }
}
