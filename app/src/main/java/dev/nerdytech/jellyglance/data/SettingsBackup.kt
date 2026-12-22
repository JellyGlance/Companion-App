package dev.nerdytech.jellyglance.data

import android.net.Uri
import android.util.Base64
import dev.nerdytech.jellyglance.R
import org.json.JSONArray
import org.json.JSONObject

/**
 * Non-secret preferences carried to another phone (the set-up QR code) or into a backup file.
 * Never holds the API key, session or Jellyfin tokens, the certificate pin or any user id.
 * Links and files are untrusted: everything read back is checked, capped and unknown keys ignored.
 */
object SettingsBackup {
    const val FORMAT = 1
    const val MAX_FILE_BYTES = 64 * 1024
    private const val MAX_LINK_CHARS = 4096
    private const val MAX_LIST = 64
    private val ID = Regex("^-?[A-Za-z0-9_.:/-]{1,120}$")
    private val WIDGET_THEMES = setOf("dark", "light", "you")

    /** A set-up link or backup file, read and checked. [server] is null when absent or not a usable http(s) address. */
    data class Incoming(val server: String?, val insecure: Boolean, val prefs: JSONObject)

    fun prefs(s: AppSettings): JSONObject = JSONObject().apply {
        put("theme", s.theme.name)
        put("themeName", s.themeName)
        put("dynamicColor", s.dynamicColor)
        put("widgetTheme", s.widgetTheme)
        put("dashboard", JSONArray(s.dashboard))
        put("homeLayout", JSONArray(s.homeLayout))
        put("alerts", s.alerts)
        put("streamAlerts", s.streamAlerts)
        put("instantAlerts", s.instantAlerts)
        put("requestAlerts", s.requestAlerts)
        put("readyAlerts", s.readyAlerts)
        put("transcodeAlerts", s.transcodeAlerts)
        put("alertMinutes", s.alertMinutes)
        put("quietHours", s.quietHours)
        put("quietStart", s.quietStart)
        put("quietEnd", s.quietEnd)
        put("digest", s.digest)
        put("digestHour", s.digestHour)
        put("weeklyRecap", s.weeklyRecap)
    }

    /** [s] with the preferences in [j] applied; missing, unknown or out-of-range values leave the current one. */
    fun apply(s: AppSettings, j: JSONObject): AppSettings {
        fun bool(k: String, cur: Boolean) = (j.opt(k) as? Boolean) ?: cur
        fun int(k: String, cur: Int, range: IntRange) = (j.opt(k) as? Number)?.toInt()?.takeIf { it in range } ?: cur
        fun ids(k: String, cur: List<String>): List<String> {
            val a = j.optJSONArray(k) ?: return cur
            if (a.length() > MAX_LIST) return cur
            return (0 until a.length()).map { a.opt(it) as? String ?: return cur }.filter { ID.matches(it) }.distinct()
        }
        return s.copy(
            theme = (j.opt("theme") as? String)?.let { t -> ThemeMode.entries.firstOrNull { it.name == t } } ?: s.theme,
            themeName = (j.opt("themeName") as? String)?.takeIf { it.length in 1..40 && it.none(Char::isISOControl) } ?: s.themeName,
            dynamicColor = bool("dynamicColor", s.dynamicColor),
            widgetTheme = (j.opt("widgetTheme") as? String)?.takeIf { it in WIDGET_THEMES } ?: s.widgetTheme,
            dashboard = ids("dashboard", s.dashboard),
            homeLayout = ids("homeLayout", s.homeLayout),
            alerts = bool("alerts", s.alerts),
            streamAlerts = bool("streamAlerts", s.streamAlerts),
            instantAlerts = bool("instantAlerts", s.instantAlerts),
            requestAlerts = bool("requestAlerts", s.requestAlerts),
            readyAlerts = bool("readyAlerts", s.readyAlerts),
            transcodeAlerts = bool("transcodeAlerts", s.transcodeAlerts),
            alertMinutes = int("alertMinutes", s.alertMinutes, 15..1440),
            quietHours = bool("quietHours", s.quietHours),
            quietStart = int("quietStart", s.quietStart, 0..23),
            quietEnd = int("quietEnd", s.quietEnd, 0..23),
            digest = bool("digest", s.digest),
            digestHour = int("digestHour", s.digestHour, 0..23),
            weeklyRecap = bool("weeklyRecap", s.weeklyRecap),
        )
    }

    /** Groups of preferences that differ between [old] and [new], as labels for the confirm dialogs. */
    fun changes(old: AppSettings, new: AppSettings): List<Int> = listOfNotNull(
        R.string.backup_item_appearance.takeIf { old.theme != new.theme || old.themeName != new.themeName || old.dynamicColor != new.dynamicColor },
        R.string.backup_item_widgets.takeIf { old.widgetTheme != new.widgetTheme },
        R.string.backup_item_dashboard.takeIf { old.dashboard != new.dashboard },
        R.string.backup_item_home.takeIf { old.homeLayout != new.homeLayout },
        R.string.backup_item_alerts.takeIf {
            old.alerts != new.alerts || old.streamAlerts != new.streamAlerts || old.instantAlerts != new.instantAlerts ||
                old.requestAlerts != new.requestAlerts || old.readyAlerts != new.readyAlerts ||
                old.transcodeAlerts != new.transcodeAlerts || old.alertMinutes != new.alertMinutes
        },
        R.string.backup_item_quiet.takeIf { old.quietHours != new.quietHours || old.quietStart != new.quietStart || old.quietEnd != new.quietEnd },
        R.string.backup_item_digest.takeIf { old.digest != new.digest || old.digestHour != new.digestHour || old.weeklyRecap != new.weeklyRecap },
    )

    /** A trimmed http(s) server address without credentials, or null. */
    fun cleanServer(raw: String?): String? {
        val t = raw?.trim()?.trimEnd('/')?.takeIf { it.length in 8..2048 } ?: return null
        val u = runCatching { java.net.URI(t) }.getOrNull() ?: return null
        val ok = u.scheme?.lowercase() in setOf("http", "https") && !u.host.isNullOrBlank() && u.rawUserInfo == null
        return if (ok) t else null
    }

    // --- Set-up link (QR code) ---

    fun link(s: AppSettings): String {
        val p = Base64.encodeToString(prefs(s).toString().toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "jellyglance://setup?server=" + Uri.encode(s.baseUrl) + "&insecure=" + s.insecure + "&prefs=" + p
    }

    /** jellyglance://setup?server=…&insecure=…&prefs=…, or null when it isn't one. */
    fun parseLink(uri: Uri?): Incoming? {
        if (uri == null || uri.scheme != "jellyglance" || uri.host != "setup" || uri.toString().length > MAX_LINK_CHARS) return null
        val prefs = runCatching {
            JSONObject(String(Base64.decode(uri.getQueryParameter("prefs").orEmpty(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)))
        }.getOrDefault(JSONObject())
        return Incoming(cleanServer(uri.getQueryParameter("server")), uri.getQueryParameter("insecure") == "true", prefs)
    }

    // --- Backup file ---

    fun backup(s: AppSettings): String = JSONObject().apply {
        put("app", "jellyglance")
        put("format", FORMAT)
        put("server", s.baseUrl)
        put("insecure", s.insecure)
        put("prefs", prefs(s))
    }.toString(2)

    /** A backup file's contents, or null when it isn't a JellyGlance settings file this version understands. */
    fun parseBackup(text: String): Incoming? {
        if (text.length > MAX_FILE_BYTES) return null
        val j = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val format = (j.opt("format") as? Number)?.toInt() ?: return null
        if (j.opt("app") != "jellyglance" || format !in 1..FORMAT) return null
        return Incoming(cleanServer(j.opt("server") as? String), j.opt("insecure") == true, j.optJSONObject("prefs") ?: JSONObject())
    }

    /** A set-up link waiting to be used: prefills the setup screen, or asks to apply its preferences (see SetupLinkPrompt). */
    val pending = kotlinx.coroutines.flow.MutableStateFlow<Incoming?>(null)
}
