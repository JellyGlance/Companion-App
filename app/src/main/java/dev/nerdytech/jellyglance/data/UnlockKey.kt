package dev.nerdytech.jellyglance.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.annotation.RequiresApi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Proof that the person really unlocked: an AES key in the phone's secure hardware that only works
 * right after a fingerprint, face or screen-lock check. The prompt hands back a cipher made from it,
 * and using that cipher is what lets the action go ahead, so a faked "succeeded" callback can't.
 */
object UnlockKey {
    /** A cipher ready to use once the prompt succeeds; [alias] keeps each use's key separate. */
    @RequiresApi(30)
    fun cipher(alias: String): Cipher {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        fun create(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setUserAuthenticationRequired(true)
                    .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
                    .build(),
            )
        }.generateKey()
        fun init(key: SecretKey) = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        val key = (ks.getKey(alias, null) as? SecretKey) ?: create()
        return try {
            init(key)
        } catch (_: KeyPermanentlyInvalidatedException) {
            // Screen lock or fingerprints changed: start over with a fresh key.
            ks.deleteEntry(alias)
            init(create())
        }
    }

    /** True when [cipher] (from the prompt's result) works, which it only does after a real unlock. */
    fun proven(cipher: Cipher?): Boolean = runCatching { cipher?.doFinal(byteArrayOf(1)) != null }.getOrDefault(false)
}
