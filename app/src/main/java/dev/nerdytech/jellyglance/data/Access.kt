package dev.nerdytech.jellyglance.data

/**
 * What the signed-in account may do, as JellyGlance itself reports it (GET /api/getconfig,
 * settings.auth.role and settings.auth.permissions). Roles and per-role permissions are set on
 * the server (Settings > Users and roles) and can change at any time, so the app reads them from
 * there instead of deciding from the role name it saw at sign-in.
 *
 * Permission keys and defaults follow apps/api/classes/role-permissions.js.
 */
data class Access(val role: String, val permissions: Set<String>) {
    /**
     * Owner or Admin. JellyGlance checks the role itself (not a permission) for approving and
     * declining requests, stopping streams and refreshing items, so those actions follow this.
     */
    val isAdmin: Boolean get() = role in ADMIN_ROLES

    fun can(permission: String): Boolean = permission in permissions

    /** Tasks, backups, webhooks, logs and the other admin screens need the Settings permission. */
    val adminTools: Boolean get() = can(SETTINGS)

    companion object {
        const val DASHBOARD = "dashboard"
        const val HOME = "home"
        const val MY_GLANCE = "myGlance"
        const val REQUESTS = "requests"
        const val DOWNLOADS = "downloads"
        const val REPAIR = "repair"
        const val USERS = "users"
        const val SETTINGS = "settings"
        const val API_KEYS = "apiKeys"

        val ALL = setOf(DASHBOARD, HOME, MY_GLANCE, REQUESTS, DOWNLOADS, REPAIR, USERS, SETTINGS, API_KEYS)
        val ADMIN_ROLES = setOf("Owner", "Admin")

        /** The server's defaults for a role, used until the server has told us otherwise. */
        fun defaults(role: String): Set<String> = when (role) {
            "Owner", "Admin" -> ALL
            "Manager" -> setOf(DASHBOARD, HOME, MY_GLANCE, REQUESTS, DOWNLOADS, USERS)
            "Household" -> setOf(DASHBOARD, MY_GLANCE, REQUESTS)
            "Disabled" -> emptySet()
            else -> setOf(DASHBOARD, HOME, MY_GLANCE, REQUESTS)
        }

        /**
         * Reads settings.auth from a /api/getconfig answer. Null when the server doesn't say (older
         * servers, or local accounts on a server with no sign-in settings saved yet).
         */
        fun fromConfig(config: Any?): Access? {
            val auth = ((config as? Map<*, *>)?.get("settings") as? Map<*, *>)?.get("auth") as? Map<*, *> ?: return null
            val role = (auth["role"] as? String)?.takeIf { it.isNotBlank() } ?: return null
            val perms = (auth["permissions"] as? Map<*, *>)
                ?.filter { (k, v) -> k is String && v == true }
                ?.keys?.map { it as String }?.toSet()
                ?: defaults(role)
            return Access(role, perms)
        }

        /** Asks the server; null when it can't be reached or doesn't say. */
        suspend fun load(api: JellyGlanceApi): Access? = runCatching {
            val config = api.get("/api/getconfig")
            // The same answer says what the server can do (newer servers).
            ServerCaps.update(api.currentBaseUrl(), config)
            fromConfig(config)
        }.getOrNull()
    }
}
