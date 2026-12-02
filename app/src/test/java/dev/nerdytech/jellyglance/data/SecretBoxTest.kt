package dev.nerdytech.jellyglance.data

import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Same cipher as on the phone, with a software key standing in for the Keystore one. */
class SecretBoxTest {
    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val key = newKey()
    private val box = SecretBox { key }
    private val jwt = listOf("header", "payload", "signature").joinToString(".") { "test-$it" }

    @Test fun roundTrips() {
        val stored = box.seal(jwt)
        assertTrue(SecretBox.isSealed(stored))
        assertFalse(stored.contains(jwt))
        assertEquals(jwt, box.open(stored))
    }

    @Test fun eachSaveUsesAFreshIv() {
        assertNotEquals(box.seal(jwt), box.seal(jwt))
    }

    @Test fun valuesFromOlderVersionsStillRead() {
        assertEquals("3f1c0e9a-plain-api-key", box.open("3f1c0e9a-plain-api-key"))
    }

    @Test fun blankStaysBlank() {
        assertEquals("", box.seal(""))
        assertEquals("", box.open(""))
    }

    @Test fun aLostKeyReadsAsSignedOut() {
        val stored = box.seal(jwt)
        assertEquals("", SecretBox { newKey() }.open(stored))
    }

    @Test fun tamperedValuesAreRejected() {
        val bytes = java.util.Base64.getDecoder().decode(box.seal(jwt).removePrefix(SecretBox.PREFIX))
        for (i in listOf(0, 20, bytes.size - 1)) {
            val flipped = bytes.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertEquals("", box.open(SecretBox.PREFIX + java.util.Base64.getEncoder().encodeToString(flipped)))
        }
        assertEquals("", box.open(SecretBox.PREFIX + "not base64!"))
    }

    @Test fun keepsWorkingWithoutAKeystore() {
        val broken = SecretBox { throw IllegalStateException("no keystore") }
        assertEquals(jwt, broken.seal(jwt))
        assertEquals(jwt, broken.open(jwt))
    }
}
