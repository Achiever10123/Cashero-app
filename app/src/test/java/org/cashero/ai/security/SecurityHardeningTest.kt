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

        assertFalse(AvatarManager.isValidBase64Length(0))
        assertFalse(AvatarManager.isValidBase64Length(15))
        assertTrue(AvatarManager.isValidBase64Length(16))
        assertTrue(AvatarManager.isValidBase64Length(AvatarManager.MAX_AVATAR_BASE64_LENGTH))
        assertFalse(AvatarManager.isValidBase64Length(AvatarManager.MAX_AVATAR_BASE64_LENGTH + 1))
    }

    @Test
    fun backupParserRestoresExactWebAppBackupFormat() {
        val webBackupJson = """
            {
              "expenses": [
                {
                  "id": 1797603430494,
                  "amount": 3000,
                  "amountMinor": 300000,
                  "currency": "USD",
                  "category": "Software & Tools",
                  "note": "ID",
                  "date": "2026-12-15",
                  "tags": []
                }
              ],
              "payouts": [
                {
                  "id": 1798285377748,
                  "amount": 89765,
                  "amountMinor": 8976500,
                  "currency": "USD",
                  "month": 11,
                  "year": 2026,
                  "note": ""
                }
              ],
              "goals": [],
              "recurring": [],
              "clients": [],
              "invoices": [],
              "incomeStreams": [],
              "incomeRecords": [],
              "projects": [],
              "fundTransactions": [],
              "aiConversation": [],
              "taxReserveRate": 0,
              "taxPaidMinor": 0,
              "includeExpectedTaxIncome": false,
              "emergencyFundMonthlyTargetMinor": 0,
              "moneySchemaVersion": 1,
              "lastAnalysis": null,
              "lastAnalysisDate": null,
              "lastCheckin": null,
              "lastCheckinDate": null,
              "lastAnalysisMonthKey": null,
              "theme": "dark",
              "currency": "USD",
              "autoLockTimeout": 15,
              "profile": "personal",
              "monthlyBudget": null,
              "monthlyBudgetMinor": null,
              "debts": [],
              "categoryBudgets": {},
              "budgetAlertThresholdPct": 80,
              "debtStrategy": "avalanche",
              "debtExtraMonthlyMinor": 0,
              "businessProfile": {
                "name": "Cashero Studio",
                "email": "studio@example.com",
                "address": "123 Main St",
                "paymentDetails": "Bank 0001"
              },
              "soundEnabled": false,
              "hapticEnabled": true
            }
        """.trimIndent()

        val result = CsvAndBackupUtils.parseBackupJson(webBackupJson)
        assertTrue("Expected web backup to parse cleanly: ${result.exceptionOrNull()}", result.isSuccess)
        val backup = result.getOrThrow()
        assertEquals(1, backup.moneySchemaVersion)
        assertEquals("USD", backup.currency)
        assertEquals("personal", backup.profile)
        assertNull(backup.monthlyBudgetMinor)
        assertEquals(80, backup.budgetAlertThresholdPct)
        assertEquals("avalanche", backup.debtStrategy)
        assertEquals("Cashero Studio", backup.businessProfile.name)
        assertEquals("studio@example.com", backup.businessProfile.email)

        assertEquals(1, backup.expenses.size)
        assertEquals("1797603430494", backup.expenses[0].id)
        assertEquals(300000L, backup.expenses[0].amountMinor)
        assertEquals("Software & Tools", backup.expenses[0].category)
        assertEquals("ID", backup.expenses[0].note)
        assertEquals("2026-12-15", backup.expenses[0].date)

        assertEquals(1, backup.payouts.size)
        assertEquals("1798285377748", backup.payouts[0].id)
        assertEquals(8976500L, backup.payouts[0].amountMinor)
        assertEquals(11, backup.payouts[0].month)
        assertEquals(2026, backup.payouts[0].year)
    }

    @Test
    fun backupParserFallsBackToMajorAmountWhenMinorIsMissing() {
        val legacyJson = """
            {
              "moneySchemaVersion": 1,
              "currency": "USD",
              "profile": "freelancer",
              "monthlyBudget": 1250.5,
              "expenses": [
                { "id": 99, "amount": 42.75, "category": "Food & Dining", "date": "2026-12-10" }
              ],
              "payouts": [
                { "id": 100, "amount": 1500, "month": 11, "year": 2026 }
              ]
            }
        """.trimIndent()
        val parsed = CsvAndBackupUtils.parseBackupJson(legacyJson).getOrThrow()
        assertEquals("freelancer", parsed.profile)
        assertEquals(125050L, parsed.monthlyBudgetMinor)
        assertEquals(4275L, parsed.expenses[0].amountMinor)
        assertEquals("99", parsed.expenses[0].id)
        assertEquals(150000L, parsed.payouts[0].amountMinor)
        assertEquals("100", parsed.payouts[0].id)
    }
}
