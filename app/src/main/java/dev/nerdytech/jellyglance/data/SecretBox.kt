package dev.nerdytech.jellyglance.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the sign-in secrets kept in settings (API key, session JWT, Jellyfin token) with an
 * AES-256-GCM key that lives in the Android Keystore and never leaves it.
 *
 * Stored form: "enc1:" + base64(12-byte IV + ciphertext and tag). Anything without that prefix is
 * a value saved by an older version of the app; it is still read as-is and rewritten encrypted on
 * the next start (see SettingsStore).
 *
 * If a value can't be decrypted (for example the Keystore key was wiped) it reads as blank, so the
 * app asks to sign in again rather than sending garbage to the server.
 */
class SecretBox(private val key: () -> SecretKey) {
    fun seal(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            PREFIX + Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
        }.getOrElse {
            // Without a working Keystore the app would be unusable; keep the old behaviour and retry next start.
            warn("Couldn't encrypt a stored secret", it)
            plain
        }
    }

    fun open(stored: String): String {
        if (!isSealed(stored)) return stored
        return runCatching {
            val bytes = Base64.getDecoder().decode(stored.removePrefix(PREFIX))
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        }.getOrElse {
            warn("Couldn't decrypt a stored secret; sign in again", it)
            ""
        }
    }

    companion object {
        const val PREFIX = "enc1:"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val ALIAS = "jellyglance.settings"

        fun isSealed(stored: String) = stored.startsWith(PREFIX)

        /** The app's Keystore-backed box. The key is created on first use. */
        fun keystore() = SecretBox(::keystoreKey)

        @Synchronized
        private fun keystoreKey(): SecretKey {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            return generator.generateKey()
        }

        private fun warn(message: String, error: Throwable) {
            runCatching { Log.w("JellyGlance", "$message: ${error.javaClass.simpleName}") }
        }
    }
}
