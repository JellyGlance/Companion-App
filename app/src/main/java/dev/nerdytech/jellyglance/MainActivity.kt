package dev.nerdytech.jellyglance

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import dev.nerdytech.jellyglance.ui.JellyGlanceRoot
import dev.nerdytech.jellyglance.ui.TabRequest

class MainActivity : FragmentActivity() {
    /** Tab requested by a launcher shortcut or notification ("streams", "requests", ...). */
    private val startTab = mutableStateOf<TabRequest?>(null)
    /** App lock: true until the user passes the biometric / screen-lock prompt. */
    private val locked = mutableStateOf(false)
    private var leftAt = 0L

    private val lockOn get() = (application as JellyGlanceApp).settings.value.appLock

    /** The language picked in Settings > Appearance (empty = follow the phone / Android's per-app setting). */
    override fun attachBaseContext(newBase: android.content.Context) {
        val tag = newBase.getSharedPreferences("settings", MODE_PRIVATE).getString("language", "").orEmpty()
        if (tag.isBlank()) return super.attachBaseContext(newBase)
        val config = android.content.res.Configuration(newBase.resources.configuration)
        config.setLocales(android.os.LocaleList.forLanguageTags(tag))
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start: when Android rebuilds the screen (dark mode, rotation) the intent is
        // the old one, and following it again would jump back to that tab.
        if (savedInstanceState == null) startTab.value = requestFrom(intent)
        locked.value = lockOn
        setContent {
            JellyGlanceRoot(startTab.value, locked = locked.value, onUnlock = ::unlock)
            dev.nerdytech.jellyglance.ui.screens.SetupLinkPrompt(androidx.lifecycle.viewmodel.compose.viewModel(), locked.value)
        }
    }

    override fun onStart() {
        super.onStart()
        dev.nerdytech.jellyglance.work.SessionWatch.expireIfNeeded(this)
        lifecycleScope.launch { dev.nerdytech.jellyglance.work.SessionWatch.renewIfDue(this@MainActivity) }
        dev.nerdytech.jellyglance.work.InstantAlerts.sync(this)
        (application as JellyGlanceApp).live.start()
        // Lock again after more than 5 minutes away.
        if (lockOn && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 5 * 60_000) locked.value = true
        if (locked.value) unlock()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            leftAt = SystemClock.elapsedRealtime()
            // Instant alerts keep the connection open in the background.
            if (!dev.nerdytech.jellyglance.work.InstantAlerts.keepsLiveOpen) (application as JellyGlanceApp).live.stop()
        }
    }

    private fun unlock() {
        val allowed = if (Build.VERSION.SDK_INT >= 30) Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL
        else Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock JellyGlance")
            .setSubtitle("Use your fingerprint, face or screen lock")
            .setAllowedAuthenticators(allowed)
            .build()
        // Android 11+: unlocking must also unlock a key in the phone's secure hardware and use it,
        // so the lock can't be passed by faking the "succeeded" callback.
        val cipher = if (Build.VERSION.SDK_INT >= 30) runCatching { lockCipher() }.getOrNull() else null
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (cipher == null) { locked.value = false; return }
                val proven = runCatching { result.cryptoObject?.cipher?.doFinal(byteArrayOf(1)) != null }.getOrDefault(false)
                if (proven) locked.value = false
            }
        })
        if (cipher != null) prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher)) else prompt.authenticate(info)
    }

    /** AES key that only works right after the user authenticates (fingerprint, face or screen lock). */
    @androidx.annotation.RequiresApi(30)
    private fun lockCipher(): javax.crypto.Cipher {
        val alias = "jellyglance-app-lock"
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        fun create(): javax.crypto.SecretKey {
            val gen = javax.crypto.KeyGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(
                android.security.keystore.KeyGenParameterSpec.Builder(alias, android.security.keystore.KeyProperties.PURPOSE_ENCRYPT)
                    .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setUserAuthenticationRequired(true)
                    .setUserAuthenticationParameters(0, android.security.keystore.KeyProperties.AUTH_BIOMETRIC_STRONG or android.security.keystore.KeyProperties.AUTH_DEVICE_CREDENTIAL)
                    .build(),
            )
            return gen.generateKey()
        }
        fun init(key: javax.crypto.SecretKey) = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").apply { init(javax.crypto.Cipher.ENCRYPT_MODE, key) }
        val key = (ks.getKey(alias, null) as? javax.crypto.SecretKey) ?: create()
        return try {
            init(key)
        } catch (_: android.security.keystore.KeyPermanentlyInvalidatedException) {
            // Screen lock or fingerprints changed: start over with a fresh key.
            ks.deleteEntry(alias)
            init(create())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // TabRequest carries a timestamp, so the same shortcut twice in a row still navigates.
        startTab.value = requestFrom(intent)
    }

    /** A tab from a shortcut/notification, or a title shared from another app ("Share to JellyGlance"). */
    private fun requestFrom(intent: Intent?): TabRequest? {
        // jellyglance://setup from another phone's QR code: held for SetupScreen / SetupLinkPrompt, not a tab.
        if (intent?.action == Intent.ACTION_VIEW && intent.data?.scheme == "jellyglance") {
            dev.nerdytech.jellyglance.data.SettingsBackup.parseLink(intent.data)?.let { dev.nerdytech.jellyglance.data.SettingsBackup.pending.value = it }
            return null
        }
        if (intent?.action == Intent.ACTION_SEND) {
            val text = listOfNotNull(intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getStringExtra(Intent.EXTRA_TEXT)).joinToString("\n")
            if (text.isNotBlank()) return TabRequest("share", share = text)
        }
        intent?.getStringExtra(EXTRA_ITEM)?.let { return TabRequest("item", item = it, itemTitle = intent.getStringExtra(EXTRA_ITEM_TITLE).orEmpty()) }
        return intent?.getStringExtra(EXTRA_TAB)?.let { TabRequest(it) }
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val EXTRA_ITEM = "item"
        const val EXTRA_ITEM_TITLE = "itemTitle"
    }
}
