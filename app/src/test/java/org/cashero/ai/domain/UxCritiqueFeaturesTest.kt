package org.cashero.ai.domain

import org.cashero.ai.data.GeminiAiService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UxCritiqueFeaturesTest {

    @Test
    fun parseTransactionCsv_extractsCreditsAndSuggestsClassifications() {
        val csv = """
            Date,Description,Debit,Credit,Wallet
            2026-12-01,Monthly salary payroll,,300000,Bank
            2026-12-02,Client invoice payout,,120000,Bank
            2026-12-03,Store refund reversal,,15000,Card
            2026-12-04,Transfer own account,,50000,Bank
            2026-12-05,Friend lunch repay,,4000,Cash
            2026-12-06,Unknown POS merchant XYZ,8500,,Card
            2026-12-07,Uber ride downtown,3200,,Card
        """.trimIndent()

        val result = CsvAndBackupUtils.parseTransactionCsv(csv, "NGN")

        assertEquals(2, result.expenses.size)
        assertEquals(5, result.credits.size)
        assertEquals(0, result.errors.size)

        val classes = result.credits.associate { it.description to it.suggestedClassification }
        assertEquals(CreditClassification.SALARY, classes["Monthly salary payroll"])
        assertEquals(CreditClassification.FREELANCE_INCOME, classes["Client invoice payout"])
        assertEquals(CreditClassification.REFUND, classes["Store refund reversal"])
        assertEquals(CreditClassification.PERSONAL_TRANSFER, classes["Transfer own account"])
        assertEquals(CreditClassification.FRIEND_REPAYMENT, classes["Friend lunch repay"])

        assertTrue(CreditClassification.SALARY.countsAsIncome)
        assertTrue(CreditClassification.FREELANCE_INCOME.countsAsIncome)
        assertFalse(CreditClassification.REFUND.countsAsIncome)
        assertFalse(CreditClassification.PERSONAL_TRANSFER.countsAsIncome)
        assertFalse(CreditClassification.FRIEND_REPAYMENT.countsAsIncome)
        assertFalse(CreditClassification.IGNORE.countsAsIncome)

        val unknownExp = result.expenses.first { it.note.contains("Unknown POS") }
        val uberExp = result.expenses.first { it.note.contains("Uber") }
        assertTrue(unknownExp.id in result.uncertainExpenseIds)
        assertFalse(uberExp.id in result.uncertainExpenseIds)
        assertEquals("Card", unknownExp.wallet)
    }

    @Test
    fun parseTransactionCsv_supportsCreditsOnlyStatementAndHandlesBadRows() {
        val csv = """
            Date,Description,Type,Amount
            2026-12-01,Freelance gig,credit,500
            bad-date,Broken row,debit,abc
        """.trimIndent()

        val result = CsvAndBackupUtils.parseTransactionCsv(csv, "USD")

        assertEquals(0, result.expenses.size)
        assertEquals(1, result.credits.size)
        assertEquals(1, result.errors.size)
        assertEquals(CreditClassification.FREELANCE_INCOME, result.credits.first().suggestedClassification)
    }

    @Test
    fun computeBudgetPace_calculatesStatusesAndRemainingCorrectly() {
        val today = LocalDate.of(2026, 12, 15) // day 15 of 31

        val fast = FinanceEngine.computeBudgetPace(
            budgetMinor = 250_000_00L,
            spentMinor = 175_000_00L, // 70% spent on day 15 (~48% elapsed)
            monthKey = "2026-12",
            today = today,
        )
        assertEquals(BudgetPaceStatus.FAST, fast.status)
        assertEquals(75_000_00L, fast.remainingMinor)
        assertEquals(70, fast.percentUsed)
        assertEquals(16, fast.daysRemaining)

        val onTrack = FinanceEngine.computeBudgetPace(
            budgetMinor = 310_000_00L,
            spentMinor = 150_000_00L,
            monthKey = "2026-12",
            today = today,
        )
        assertEquals(BudgetPaceStatus.ON_TRACK, onTrack.status)

        val under = FinanceEngine.computeBudgetPace(
            budgetMinor = 310_000_00L,
            spentMinor = 80_000_00L,
            monthKey = "2026-12",
            today = today,
        )
        assertEquals(BudgetPaceStatus.UNDER, under.status)

        val over = FinanceEngine.computeBudgetPace(
            budgetMinor = 100_000_00L,
            spentMinor = 120_000_00L,
            monthKey = "2026-12",
            today = today,
        )
        assertEquals(BudgetPaceStatus.OVER, over.status)
        assertEquals(-20_000_00L, over.remainingMinor)

        val past = FinanceEngine.computeBudgetPace(
            budgetMinor = 100_000_00L,
            spentMinor = 80_000_00L,
            monthKey = "2026-11",
            today = today,
        )
        assertEquals(BudgetPaceStatus.COMPLETED, past.status)
        assertEquals(0, past.daysRemaining)

        val future = FinanceEngine.computeBudgetPace(
            budgetMinor = 100_000_00L,
            spentMinor = 0L,
            monthKey = "2027-01",
            today = today,
        )
        assertEquals(BudgetPaceStatus.UPCOMING, future.status)
        assertEquals(31, future.daysRemaining)
    }

    @Test
    fun quickBudgetPresets_scalesByCurrency() {
        assertEquals(listOf("50000", "100000", "250000", "500000"), FinanceEngine.quickBudgetPresets("NGN"))
        assertEquals(listOf("50000", "100000", "200000", "350000"), FinanceEngine.quickBudgetPresets("JPY"))
        assertEquals(listOf("15000", "30000", "60000", "100000"), FinanceEngine.quickBudgetPresets("INR"))
        assertEquals(listOf("500", "1000", "2000", "3500"), FinanceEngine.quickBudgetPresets("USD"))
    }

    @Test
    fun parseEnvelope_preservesActionContextFields() {
        val ai = GeminiAiService()
        val raw = """
            {
              "reply": "Proposed setting Transport limit to 12,000 for December.",
              "hasAction": true,
              "actionType": "category-budget",
              "amountMinor": 1200000,
              "category": "Transport",
              "description": "Monthly Transport cap",
              "date": "2026-12-29",
              "reason": "Matches your explicit request to cap Transport spending."
            }
        """.trimIndent()

        val result = ai.parseEnvelope(
            raw = raw,
            modelUsed = "test-model",
            sourceQuestion = "Set my transport limit to 12000",
            periodLabel = "Dec 2026",
        )

        val action = result.pendingAction
        assertNotNull(action)
        assertEquals("category-budget", action!!.type)
        assertEquals("Transport", action.category)
        assertEquals(1200000L, action.amountMinor)
        assertEquals("Set my transport limit to 12000", action.sourceQuestion)
        assertEquals("Dec 2026", action.periodLabel)
        assertEquals("Matches your explicit request to cap Transport spending.", action.reason)
    }

    @Test
    fun parseEnvelope_withoutReasonRemainsCompatible() {
        val ai = GeminiAiService()
        val raw = """
            {
              "reply": "Got it, tap Confirm to log coffee.",
              "hasAction": true,
              "actionType": "expense",
              "amountMinor": 450,
              "category": "Food & Dining",
              "description": "Coffee",
              "date": "2026-12-29"
            }
        """.trimIndent()

        val result = ai.parseEnvelope(raw = raw, modelUsed = "test-model")
        val action = result.pendingAction
        assertNotNull(action)
        assertEquals("", action!!.reason)
        assertEquals("", action.sourceQuestion)
        assertEquals("", action.periodLabel)
    }
}
