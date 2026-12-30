package org.cashero.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementImportAnalyzerTest {

    @Test
    fun normalizeSenderKey_stripsBankPrefixesAndLongRefs() {
        val k1 = StatementImportAnalyzer.normalizeSenderKey("NIP TRF FROM ACME CORP 0001234567")
        val k2 = StatementImportAnalyzer.normalizeSenderKey("TRANSFER FROM ACME CORP 0009876543")
        assertEquals("acme corp", k1)
        assertEquals(k1, k2)
    }

    @Test
    fun analyze_deduplicatesExistingIncomeWithoutCollidingDistinctSenders() {
        val existingIncome = listOf(
            IncomeRecord(
                id = "inc-1",
                description = "Acme Corp",
                amountMinor = 250_000L,
                currency = "USD",
                date = "2026-11-15",
                exchangeRate = 1.0,
                baseAmountMinor = 250_000L,
                baseCurrency = "USD",
            )
        )
        val result = CsvImportResult(
            expenses = emptyList(),
            errors = emptyList(),
            ignoredCount = 2,
            credits = listOf(
                StatementCreditRow(
                    id = "c1",
                    date = "2026-11-15",
                    amountMinor = 250_000L,
                    description = "NIP FROM ACME CORP 12345678",
                    wallet = "Bank",
                    suggestedClassification = CreditClassification.SALARY,
                    suggestedSourceName = "Acme Corp",
                ),
                StatementCreditRow(
                    id = "c2",
                    date = "2026-11-15",
                    amountMinor = 250_000L,
                    description = "Beta Client Payout",
                    wallet = "Bank",
                    suggestedClassification = CreditClassification.FREELANCE_INCOME,
                    suggestedSourceName = "Beta Client",
                ),
            ),
        )

        val analyzed = StatementImportAnalyzer.analyze(result, emptyList(), existingIncome, emptyMap())
        assertEquals(1, analyzed.duplicateCreditCount)
        val dup = analyzed.creditDrafts.first { it.id == "c1" }
        val fresh = analyzed.creditDrafts.first { it.id == "c2" }
        assertTrue(dup.isDuplicate)
        assertEquals(CreditClassification.IGNORE, dup.classification)
        assertFalse(fresh.isDuplicate)
        assertEquals(CreditClassification.FREELANCE_INCOME, fresh.classification)
    }

    @Test
    fun analyze_appliesRememberedSenderRulesForFutureImports() {
        val rules = mapOf(
            "john doe" to SavedSenderRule(
                senderKey = "john doe",
                classification = CreditClassification.FREELANCE_INCOME,
                sourceName = "John Design Retainer",
            )
        )
        val result = CsvImportResult(
            expenses = emptyList(),
            errors = emptyList(),
            ignoredCount = 1,
            credits = listOf(
                StatementCreditRow(
                    id = "c1",
                    date = "2026-12-01",
                    amountMinor = 100_000L,
                    description = "NIP TRF FROM JOHN DOE 99887766",
                    wallet = "Bank",
                    suggestedClassification = CreditClassification.IGNORE,
                    suggestedSourceName = "John Doe",
                )
            ),
        )

        val analyzed = StatementImportAnalyzer.analyze(result, emptyList(), emptyList(), rules)
        val draft = analyzed.creditDrafts.single()
        assertEquals(CreditClassification.FREELANCE_INCOME, draft.classification)
        assertEquals("John Design Retainer", draft.sourceName)
    }

    @Test
    fun analyze_detectsPairedSelfTransferAndUnchecksBothSides() {
        val exp = Expense(
            id = "e1",
            amountMinor = 50_000L,
            currency = "USD",
            category = "Other",
            date = "2026-12-02",
            note = "Transfer to savings wallet",
            wallet = "Bank",
        )
        val result = CsvImportResult(
            expenses = listOf(exp),
            errors = emptyList(),
            ignoredCount = 1,
            credits = listOf(
                StatementCreditRow(
                    id = "c1",
                    date = "2026-12-03",
                    amountMinor = 50_000L,
                    description = "Self transfer in",
                    wallet = "Bank",
                    suggestedClassification = CreditClassification.IGNORE,
                    suggestedSourceName = "Self transfer",
                )
            ),
        )

        val analyzed = StatementImportAnalyzer.analyze(result, emptyList(), emptyList(), emptyMap())
        assertEquals(1, analyzed.pairedTransferCount)
        assertFalse(analyzed.expenseDrafts.single().included)
        assertTrue(analyzed.expenseDrafts.single().pairReason.contains("incoming transfer", ignoreCase = true))
        assertEquals(CreditClassification.PERSONAL_TRANSFER, analyzed.creditDrafts.single().classification)
        assertTrue(analyzed.creditDrafts.single().pairReason.contains("outgoing transfer", ignoreCase = true))
    }

    @Test
    fun analyze_detectsRefundAgainstRecentExistingExpense() {
        val existingExp = Expense(
            id = "e-old",
            amountMinor = 12_900L,
            currency = "USD",
            category = "Shopping",
            date = "2026-12-01",
            note = "Online Store",
            wallet = "Bank",
        )
        val result = CsvImportResult(
            expenses = emptyList(),
            errors = emptyList(),
            ignoredCount = 1,
            credits = listOf(
                StatementCreditRow(
                    id = "c-ref",
                    date = "2026-12-10",
                    amountMinor = 12_900L,
                    description = "POS Refund Reversal",
                    wallet = "Bank",
                    suggestedClassification = CreditClassification.IGNORE,
                    suggestedSourceName = "Online Store",
                )
            ),
        )

        val analyzed = StatementImportAnalyzer.analyze(result, listOf(existingExp), emptyList(), emptyMap())
        assertEquals(1, analyzed.pairedRefundCount)
        val credit = analyzed.creditDrafts.single()
        assertEquals(CreditClassification.REFUND, credit.classification)
        assertTrue(credit.pairReason.contains("2026-12-01"))
    }

    @Test
    fun computeMonthlyPayoutTotals_sumsIncomePerMonthDescending() {
        val drafts = listOf(
            StatementCreditDraft("1", "2026-10-05", 100_000L, "Salary", "Bank", CreditClassification.SALARY),
            StatementCreditDraft("2", "2026-10-20", 50_000L, "Freelance", "Bank", CreditClassification.FREELANCE_INCOME),
            StatementCreditDraft("3", "2026-10-22", 25_000L, "Refund", "Bank", CreditClassification.REFUND),
            StatementCreditDraft("4", "2026-11-05", 200_000L, "Salary", "Bank", CreditClassification.SALARY),
            StatementCreditDraft("5", "2026-11-08", 200_000L, "Salary Dup", "Bank", CreditClassification.IGNORE, isDuplicate = true),
        )
        val totals = StatementImportAnalyzer.computeMonthlyPayoutTotals(drafts)
        assertEquals(listOf("2026-11" to 200_000L, "2026-10" to 150_000L), totals)
    }
}
