package dev.nerdytech.jellyglance.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class AppSettings(
    val baseUrl: String = "",
    val apiKey: String = "",
    val refreshSeconds: Int = 30,
    val insecure: Boolean = false,
    /** With [insecure]: SHA-256 of the server certificate's public key, remembered on first connect (see PinnedTrust). */
    val certPin: String = "",
    val dashboard: List<String> = Catalogue.DEFAULT_DASHBOARD,
    val pinned: Map<String, String> = emptyMap(),
    val alerts: Boolean = false,
    val streamAlerts: Boolean = false,
    /** Keep a live connection open in the background so alerts arrive within seconds (see InstantAlerts). */
    val instantAlerts: Boolean = false,
    val alertMinutes: Int = 15,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val themeName: String = "JellyGlance",
    /** The palette from the user's JellyGlance web preferences when themeName is "Server" (primary, secondary, background, surface). */
    val serverTheme: List<Long> = emptyList(),
    /** Dismissed issue key -> epoch ms; a newer occurrence of the same issue shows it again. */
    val dismissed: Map<String, Long> = emptyMap(),
    /** JellyGlance account session (Bearer JWT). The API key stays as the fallback and for background work. */
    val sessionToken: String = "",
    val sessionUser: String = "",
    val sessionRole: String = "",
    /** Jellyfin user id from the session (Quick Connect / Jellyfin sign-in), used by My Glance. */
    val sessionUserId: String = "",
    /** JWT expiry in epoch seconds, 0 when the token has none (local accounts). */
    val sessionExp: Long = 0,
    /** When the session was issued (JWT iat, seconds); renewal starts halfway through its life. */
    val sessionIssued: Long = 0,
    val sessionExpired: Boolean = false,
    /** Direct Jellyfin link, used to make the Jellyfin app open a title (see JellyfinRemote). */
    val jellyfinUrl: String = "",
    val jellyfinToken: String = "",
    val jellyfinUserId: String = "",
    val jellyfinDeviceId: String = "",
    /** Check GitHub for new app releases (daily in the background, and on launch). */
    val updateChecks: Boolean = true,
    /** Admins: notify about new pending requests, with Approve / Decline buttons. */
    val requestAlerts: Boolean = true,
    /** Ask for fingerprint / face / screen lock when opening the app. */
    val appLock: Boolean = false,
    /** Keep crash reports on the phone and offer to share them on the next launch. */
    val crashReports: Boolean = false,
    /** Tell me when something I requested is available. */
    val readyAlerts: Boolean = true,
    /** Home sections in order; a leading "-" hides one. Empty = default layout. */
    val homeLayout: List<String> = emptyList(),
    /** App language tag ("" = follow the phone). */
    val language: String = "",
    /** A release version the user chose to skip. */
    val skippedUpdate: String = "",
    /** Permissions JellyGlance reported for the signed-in account; null until it has said (see Access). */
    val sessionPermissions: Set<String>? = null,
) {
    /** What the signed-in account may do; the server's answer, or its defaults for the role until then. */
    val access: Access get() = Access(sessionRole.ifBlank { "Viewer" }, sessionPermissions ?: Access.defaults(sessionRole.ifBlank { "Viewer" }))
    val jellyfinLinked: Boolean get() = jellyfinUrl.isNotBlank() && jellyfinToken.isNotBlank() && jellyfinUserId.isNotBlank()
    val configured: Boolean get() = baseUrl.isNotBlank() && (apiKey.isNotBlank() || sessionToken.isNotBlank())
    val signedIn: Boolean get() = sessionToken.isNotBlank() && (sessionExp == 0L || sessionExp * 1000 > System.currentTimeMillis())
}

/** SharedPreferences-backed settings exposed as a StateFlow so Compose and workers see one copy. */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val secrets = SecretBox.keystore()

    init {
        // Older versions kept these in plain text; encrypt them once.
        val plain = SECRET_KEYS.mapNotNull { k -> prefs.getString(k, null)?.takeIf { it.isNotEmpty() && !SecretBox.isSealed(it) }?.let { k to it } }
        if (plain.isNotEmpty()) prefs.edit().apply { plain.forEach { (k, v) -> putString(k, secrets.seal(v)) } }.apply()
    }

    private val state = MutableStateFlow(read())
    val flow: StateFlow<AppSettings> = state.asStateFlow()
    val value: AppSettings get() = state.value

    private fun secret(key: String): String = secrets.open(prefs.getString(key, "") ?: "")

    private fun read(): AppSettings {
        val dash = prefs.getString("dashboard2", null)
        return AppSettings(
            baseUrl = prefs.getString("baseUrl", "") ?: "",
            apiKey = secret("apiKey"),
            refreshSeconds = prefs.getInt("refreshSeconds", 30),
            insecure = prefs.getBoolean("insecure", false),
            certPin = prefs.getString("certPin", "") ?: "",
            dashboard = if (dash == null) Catalogue.DEFAULT_DASHBOARD else dash.split(',').filter { it.isNotBlank() },
            pinned = (prefs.getStringSet("pinned", emptySet()) ?: emptySet()).mapNotNull {
                val i = it.indexOf('=')
                if (i > 0) it.substring(0, i) to it.substring(i + 1) else null
            }.toMap(),
            alerts = prefs.getBoolean("alerts", false),
            streamAlerts = prefs.getBoolean("streamAlerts", false),
            instantAlerts = prefs.getBoolean("instantAlerts", false),
            alertMinutes = prefs.getInt("alertMinutes", 15),
            theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", "SYSTEM")!!) }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = prefs.getBoolean("dynamicColor", false),
            themeName = prefs.getString("themeName", "JellyGlance") ?: "JellyGlance",
            serverTheme = (prefs.getString("serverTheme", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.takeIf { it.size == 4 } ?: emptyList(),
            sessionToken = secret("sessionToken"),
            sessionUser = prefs.getString("sessionUser", "") ?: "",
            sessionRole = prefs.getString("sessionRole", "") ?: "",
            sessionUserId = prefs.getString("sessionUserId", "") ?: "",
            sessionExp = prefs.getLong("sessionExp", 0),
            sessionIssued = prefs.getLong("sessionIssued", 0),
            sessionExpired = prefs.getBoolean("sessionExpired", false),
            jellyfinUrl = prefs.getString("jellyfinUrl", "") ?: "",
            jellyfinToken = secret("jellyfinToken"),
            jellyfinUserId = prefs.getString("jellyfinUserId", "") ?: "",
            updateChecks = prefs.getBoolean("updateChecks", true),
            requestAlerts = prefs.getBoolean("requestAlerts", true),
            appLock = prefs.getBoolean("appLock", false),
            crashReports = prefs.getBoolean("crashReports", false),
            readyAlerts = prefs.getBoolean("readyAlerts", true),
            homeLayout = prefs.getString("homeLayout", "")!!.split(',').filter { it.isNotBlank() },
            language = prefs.getString("language", "") ?: "",
            skippedUpdate = prefs.getString("skippedUpdate", "") ?: "",
            sessionPermissions = prefs.getStringSet("sessionPermissions", null)?.toSet(),
            jellyfinDeviceId = prefs.getString("jellyfinDeviceId", null) ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString("jellyfinDeviceId", it).apply() },
            dismissed = (prefs.getStringSet("dismissed", emptySet()) ?: emptySet()).mapNotNull {
                val i = it.lastIndexOf('@')
                if (i > 0) it.substring(0, i) to (it.substring(i + 1).toLongOrNull() ?: Long.MAX_VALUE) else null
            }.toMap(),
        )
    }

    // Synchronized: the network thread saves a newly seen certificate while the UI may be editing.
    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val old = state.value
        val s = transform(old).let {
            // A new server, or the option switched off or on, forgets the remembered certificate.
            val sameServer = it.baseUrl.trim().trimEnd('/') == old.baseUrl.trim().trimEnd('/')
            if (it.insecure && old.insecure && sameServer) it else it.copy(certPin = "")
        }
        if (s.baseUrl.trim().trimEnd('/') != old.baseUrl.trim().trimEnd('/') || s.insecure != old.insecure) PinnedTrust.forget()
        prefs.edit()
            .putString("baseUrl", s.baseUrl.trim().trimEnd('/'))
            .putString("apiKey", secrets.seal(s.apiKey.trim()))
            .putInt("refreshSeconds", s.refreshSeconds)
            .putBoolean("insecure", s.insecure)
            .putString("certPin", s.certPin)
            .putString("dashboard2", s.dashboard.joinToString(","))
            .putStringSet("pinned", s.pinned.map { (k, v) -> "$k=$v" }.toSet())
            .putBoolean("alerts", s.alerts)
            .putBoolean("streamAlerts", s.streamAlerts)
            .putBoolean("instantAlerts", s.instantAlerts)
            .putInt("alertMinutes", s.alertMinutes)
            .putString("theme", s.theme.name)
            .putBoolean("dynamicColor", s.dynamicColor)
            .putString("themeName", s.themeName)
            .putString("serverTheme", s.serverTheme.joinToString(","))
            .putString("sessionToken", secrets.seal(s.sessionToken))
            .putString("sessionUser", s.sessionUser)
            .putString("sessionRole", s.sessionRole)
            .putString("sessionUserId", s.sessionUserId)
            .putLong("sessionExp", s.sessionExp)
            .putLong("sessionIssued", s.sessionIssued)
            .putBoolean("sessionExpired", s.sessionExpired)
            .putString("jellyfinUrl", s.jellyfinUrl)
            .putString("jellyfinToken", secrets.seal(s.jellyfinToken))
            .putString("jellyfinUserId", s.jellyfinUserId)
            .putBoolean("updateChecks", s.updateChecks)
            .putBoolean("requestAlerts", s.requestAlerts)
            .putBoolean("appLock", s.appLock)
            .putBoolean("crashReports", s.crashReports)
            .putBoolean("readyAlerts", s.readyAlerts)
            .putString("homeLayout", s.homeLayout.joinToString(","))
            .putString("language", s.language)
            .putString("skippedUpdate", s.skippedUpdate)
            .also { e -> if (s.sessionPermissions == null) e.remove("sessionPermissions") else e.putStringSet("sessionPermissions", s.sessionPermissions) }
            .putStringSet("dismissed", s.dismissed.map { (k, v) -> "$k@$v" }.toSet())
            .apply()
        state.value = read()
    }

    private companion object {
        /** Settings that hold sign-in secrets and are stored encrypted (see SecretBox). */
        val SECRET_KEYS = listOf("apiKey", "sessionToken", "jellyfinToken")
    }

    fun clearServer() = update { AppSettings(theme = it.theme, themeName = it.themeName, serverTheme = it.serverTheme, dynamicColor = it.dynamicColor) }
}
