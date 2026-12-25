package org.cashero.ai.security

import org.cashero.ai.data.AvatarManager
import org.cashero.ai.domain.AuthValidator
import org.cashero.ai.domain.CasheroBackup
import org.cashero.ai.domain.CsvAndBackupUtils
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.PinSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHardeningTest {

    @Test
    fun validateChangePasswordRejectsInvalidInputs() {
        assertNotNull(AuthValidator.validateChangePassword("", "NewPass123", "NewPass123"))
        assertNotNull(AuthValidator.validateChangePassword("OldPass123", "short", "short"))
        assertNotNull(AuthValidator.validateChangePassword("OldPass123", "New Pass123", "New Pass123"))
        assertNotNull(AuthValidator.validateChangePassword("OldPass123", "OldPass123", "OldPass123"))
        assertNotNull(AuthValidator.validateChangePassword("OldPass123", "NewPass123", "Mismatch123"))
        assertNull(AuthValidator.validateChangePassword("OldPass123", "NewPass123", "NewPass123"))
    }

    @Test
    fun spreadsheetFormulaInjectionProtectionGuardsDangerousPrefixes() {
        assertEquals("'=SUM(A1:A2)", CsvAndBackupUtils.protectSpreadsheetText("=SUM(A1:A2)"))
        assertEquals("'+cmd|'/C calc'!A0", CsvAndBackupUtils.protectSpreadsheetText("+cmd|'/C calc'!A0"))
        assertEquals("'\t=1+1", CsvAndBackupUtils.protectSpreadsheetText("\t=1+1"))
        assertEquals("'-500", CsvAndBackupUtils.protectSpreadsheetText("-500"))
        assertEquals("'@IMPORTXML()", CsvAndBackupUtils.protectSpreadsheetText("@IMPORTXML()"))
        assertEquals("'%100", CsvAndBackupUtils.protectSpreadsheetText("%100"))
        assertEquals("Coffee shop", CsvAndBackupUtils.protectSpreadsheetText("Coffee\u0000 shop"))
    }

    @Test
    fun backupParserRejectsNegativeAmountsAndOversizedPayloads() {
        val badJson = """{"version":2,"currency":"USD","profile":"personal","expenses":[{"id":"1","amountMinor":-50,"currency":"USD","category":"Food","date":"2026-12-01","note":"Bad"}]}"""
        assertTrue(CsvAndBackupUtils.parseBackupJson(badJson).isFailure)

        val validBackup = CasheroBackup(
            version = 2,
            currency = "usd",
            profile = "personal",
            expenses = listOf(
                Expense(
                    id = "exp-1",
                    amountMinor = 1250L,
                    currency = "USD",
                    category = "Food",
                    date = "2026-12-01",
                    note = "Lunch",
                )
            ),
        )
        val raw = CsvAndBackupUtils.exportBackupJson(
            org.cashero.ai.domain.WorkspaceData(expenses = validBackup.expenses),
            org.cashero.ai.domain.UserSettings(currency = "USD", profile = "personal"),
        )
        val parsed = CsvAndBackupUtils.parseBackupJson(raw)
        assertTrue(parsed.isSuccess)
        assertEquals(1, parsed.getOrThrow().expenses.size)

        val hugePayload = "a".repeat(CsvAndBackupUtils.MAX_BACKUP_BYTES + 1)
        assertTrue(CsvAndBackupUtils.parseBackupJson(hugePayload).isFailure)
    }

    @Test
    fun pinSecurityHashesV4AndRejectsInvalidSaltOrHash() {
        val salt = PinSecurity.generateSaltHex()
        val hash = PinSecurity.hashPin("4829", salt)
        assertTrue(hash.startsWith("v4:"))
        assertFalse(PinSecurity.needsUpgrade(hash))
        assertTrue(PinSecurity.verifyPin("4829", hash, salt))
        assertFalse(PinSecurity.verifyPin("4828", hash, salt))
        assertFalse(PinSecurity.verifyPin("4829", hash, "not-hex-salt"))
        assertFalse(PinSecurity.verifyPin("4829", "v4:1000:short", salt))
        assertTrue(PinSecurity.needsUpgrade("v3:4096:" + "a".repeat(64)))
    }

    @Test
    fun avatarManagerEnforcesSafeFileKeysTrustedUrlsAndMagicBytes() {
        val keyA = AvatarManager.safeFileKey("../etc/passwd")
        val keyB = AvatarManager.safeFileKey("user-123")
        assertTrue(keyA.matches(Regex("^[0-9a-f]{32}$")))
        assertFalse(keyA == keyB)

        assertTrue(AvatarManager.isAllowedRemoteAvatarUrl("https://lh3.googleusercontent.com/a/avatar"))
        assertTrue(AvatarManager.isAllowedRemoteAvatarUrl("https://yt3.ggpht.com/photo"))
        assertFalse(AvatarManager.isAllowedRemoteAvatarUrl("http://lh3.googleusercontent.com/a/avatar"))
        assertFalse(AvatarManager.isAllowedRemoteAvatarUrl("https://evil.example.com/avatar.jpg"))
        assertFalse(AvatarManager.isAllowedRemoteAvatarUrl("https://googleusercontent.com.evil.com/x.jpg"))

        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0)
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0, 0, 0, 0, 0)
        val fakeText = "not an image file".toByteArray()
        assertTrue(AvatarManager.isSupportedImageHeader(jpegHeader))
        assertTrue(AvatarManager.isSupportedImageHeader(pngHeader))
        assertFalse(AvatarManager.isSupportedImageHeader(fakeText))
    }
}
