package dev.nerdytech.jellyglance.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** settings.auth from GET /api/getconfig (apps/api/routes/api.js) and role-permissions.js defaults. */
class AccessTest {
    private fun config(role: String?, permissions: Map<String, Boolean>?) = mapOf(
        "JF_HOST" to "http://jellyfin:8096",
        "settings" to mapOf("auth" to buildMap {
            put("mode", "quick-connect")
            role?.let { put("role", it) }
            permissions?.let { put("permissions", it) }
        }),
    )

    @Test fun readsRoleAndPermissionsFromTheServer() {
        val a = Access.fromConfig(config("Manager", mapOf("dashboard" to true, "home" to true, "requests" to true, "downloads" to true, "users" to true, "settings" to false)))!!
        assertEquals("Manager", a.role)
        assertEquals(setOf("dashboard", "home", "requests", "downloads", "users"), a.permissions)
        assertFalse(a.isAdmin)
        assertFalse(a.adminTools)
        assertTrue(a.can(Access.DOWNLOADS))
    }

    @Test fun anAdminWhoseSettingsPermissionWasRemovedLosesAdminTools() {
        val a = Access.fromConfig(config("Admin", Access.ALL.associateWith { it != Access.SETTINGS }))!!
        assertTrue(a.isAdmin)
        assertFalse(a.adminTools)
    }

    @Test fun aViewerGivenSettingsGetsAdminToolsButNotAdminActions() {
        val a = Access.fromConfig(config("Viewer", mapOf("dashboard" to true, "settings" to true)))!!
        assertTrue(a.adminTools)
        assertFalse(a.isAdmin)
    }

    @Test fun missingPermissionsFallBackToTheRoleDefaults() {
        assertEquals(Access.defaults("Household"), Access.fromConfig(config("Household", null))!!.permissions)
    }

    @Test fun noRoleMeansTheServerDidNotSay() {
        assertNull(Access.fromConfig(config(null, null)))
        assertNull(Access.fromConfig(mapOf("JF_HOST" to "x", "settings" to emptyMap<String, Any>())))
        assertNull(Access.fromConfig(null))
    }

    @Test fun defaultsMatchTheServer() {
        assertEquals(Access.ALL, Access.defaults("Owner"))
        assertEquals(Access.ALL, Access.defaults("Admin"))
        assertEquals(setOf("dashboard", "home", "myGlance", "requests", "downloads", "users"), Access.defaults("Manager"))
        assertEquals(setOf("dashboard", "home", "myGlance", "requests"), Access.defaults("Viewer"))
        assertEquals(setOf("dashboard", "myGlance", "requests"), Access.defaults("Household"))
        assertEquals(emptySet<String>(), Access.defaults("Disabled"))
    }

    @Test fun settingsUseTheSignInRoleUntilTheServerAnswers() {
        val signedIn = AppSettings(sessionToken = "t", sessionRole = "Admin")
        assertTrue(signedIn.access.isAdmin)
        assertTrue(signedIn.access.adminTools)
        val demoted = signedIn.copy(sessionRole = "Viewer", sessionPermissions = setOf("dashboard"))
        assertFalse(demoted.access.isAdmin)
        assertFalse(demoted.access.adminTools)
    }

    @Test fun readsARealGetconfigAnswer() {
        val body = """{"JF_HOST":"http://jf","settings":{"auth":{"mode":"oidc","role":"Manager","permissions":{"dashboard":true,"users":true,"settings":false}}}}"""
        assertEquals(Access("Manager", setOf("dashboard", "users")), Access.fromConfig(JellyGlanceApi.toKotlin(JSONObject(body))))
    }
}
