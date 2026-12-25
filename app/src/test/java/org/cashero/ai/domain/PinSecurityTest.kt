package org.cashero.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class PinSecurityTest {

    @Test
    fun hashAndVerifyV4Pin() {
        val salt = PinSecurity.generateSaltHex()
        val hash = PinSecurity.hashPin("4829", salt)

        assertTrue(hash.startsWith("v4:65536:"))
        assertFalse(PinSecurity.needsUpgrade(hash))
        assertTrue(PinSecurity.verifyPin("4829", hash, salt))
        assertFalse(PinSecurity.verifyPin("0000", hash, salt))
        assertFalse(PinSecurity.verifyPin("482", hash, salt))
    }

    @Test
    fun verifyV3HashAndFlagForUpgrade() {
        val salt = PinSecurity.generateSaltHex()
        val saltBytes = salt.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val v3Spec = PBEKeySpec("4829".toCharArray(), saltBytes, 4_096, 256)
        val v3Hex = factory.generateSecret(v3Spec).encoded.joinToString("") { "%02x".format(it) }
        val v3Stored = "v3:4096:$v3Hex"
        assertTrue(PinSecurity.needsUpgrade(v3Stored))
        assertTrue(PinSecurity.verifyPin("4829", v3Stored, salt))
    }

    @Test
    fun verifyV2AndLegacyHashesAndFlagForUpgrade() {
        val salt = PinSecurity.generateSaltHex()
        val saltBytes = salt.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")

        val v2Spec = PBEKeySpec("2468".toCharArray(), saltBytes, 20_000, 256)
        val v2Hex = factory.generateSecret(v2Spec).encoded.joinToString("") { "%02x".format(it) }
        val v2Stored = "v2:20000:$v2Hex"
        assertTrue(PinSecurity.needsUpgrade(v2Stored))
        assertTrue(PinSecurity.verifyPin("2468", v2Stored, salt))
        assertFalse(PinSecurity.verifyPin("9999", v2Stored, salt))

        val legacySpec = PBEKeySpec("1357".toCharArray(), saltBytes, 120_000, 256)
        val legacyHex = factory.generateSecret(legacySpec).encoded.joinToString("") { "%02x".format(it) }
        assertTrue(PinSecurity.needsUpgrade(legacyHex))
        assertTrue(PinSecurity.verifyPin("1357", legacyHex, salt))
        assertFalse(PinSecurity.verifyPin("9999", legacyHex, salt))

        val upgraded = PinSecurity.hashPin("1357", salt)
        assertFalse(PinSecurity.needsUpgrade(upgraded))
        assertTrue(PinSecurity.verifyPin("1357", upgraded, salt))
    }

    @Test
    fun rejectMalformedInputs() {
        val salt = PinSecurity.generateSaltHex()
        val validHash = PinSecurity.hashPin("2468", salt)

        assertFalse(PinSecurity.verifyPin("abcd", validHash, salt))
        assertFalse(PinSecurity.verifyPin("2468", "", salt))
        assertFalse(PinSecurity.verifyPin("2468", validHash, ""))
        assertFalse(PinSecurity.verifyPin("2468", "v3:bad:deadbeef", salt))
        assertEquals(false, PinSecurity.verifyPin("2468", "v3:99999999:deadbeef", salt))
    }
}
