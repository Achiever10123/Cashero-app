package org.cashero.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class IntelligenceHumorTest {

    @Test
    fun structuredAnalysisIncludesHumorAndNoEmDashes() {
        val monthKey = MoneyUtils.currentMonthKey()
        val today = LocalDate.now().toString()
        val workspace = WorkspaceData(
            expenses = listOf(
                Expense(
                    id = "exp_1",
                    amountMinor = 4500L,
                    currency = "USD",
                    category = ExpenseCategory.FOOD.label,
                    date = today,
                    note = "Taco night"
                ),
                Expense(
                    id = "exp_2",
                    amountMinor = 1800L,
                    currency = "USD",
                    category = ExpenseCategory.FOOD.label,
                    date = today,
                    note = "Coffee run"
                )
            ),
            payouts = listOf(
                Payout(
                    id = "pay_1",
                    year = LocalDate.now().year,
                    month = LocalDate.now().monthValue - 1,
                    amountMinor = 300_000L,
                    currency = "USD"
                )
            )
        )
        val settings = UserSettings(currency = "USD")

        val summary = IntelligenceEngine.buildStructuredAnalysis(workspace, settings, monthKey)
        assertTrue(summary.headline.isNotBlank())
        assertTrue(summary.joke.isNotBlank())
        assertTrue(summary.joke.contains("delivery driver", ignoreCase = true))
        assertEquals(ExpenseCategory.FOOD.label, summary.topCategory)
        val score = summary.score
        assertTrue(score != null && score in 0..100)
        assertFalse(summary.asPlainText().contains("\u2014"))
    }

    @Test
    fun structuredCheckinHandlesEmptyAndActiveWeeksWithoutEmDashes() {
        val monthKey = MoneyUtils.currentMonthKey()
        val settings = UserSettings(currency = "USD")

        val empty = IntelligenceEngine.buildStructuredCheckin(WorkspaceData(), settings, monthKey)
        assertEquals("Spotless 7-day streak", empty.headline)
        assertTrue(empty.joke.isNotBlank())
        assertEquals(0, empty.transactionCount)
        assertFalse(empty.asPlainText().contains("\u2014"))

        val activeWorkspace = WorkspaceData(
            expenses = listOf(
                Expense(
                    id = "e1",
                    amountMinor = 1200L,
                    currency = "USD",
                    category = ExpenseCategory.TRANSPORT.label,
                    date = LocalDate.now().toString(),
                    note = "Metro"
                )
            )
        )
        val active = IntelligenceEngine.buildStructuredCheckin(activeWorkspace, settings, monthKey)
        assertEquals(1, active.transactionCount)
        assertTrue(active.tipText.isNotBlank())
        assertFalse(active.asPlainText().contains("\u2014"))
    }

    @Test
    fun localBudgetAnswerContainsNoEmDash() {
        val workspace = WorkspaceData(
            expenses = listOf(
                Expense(
                    id = "e1",
                    amountMinor = 2500L,
                    currency = "USD",
                    category = ExpenseCategory.FOOD.label,
                    date = LocalDate.now().toString(),
                    note = "Lunch"
                )
            )
        )
        val settings = UserSettings(currency = "USD", monthlyBudgetMinor = 10000L)
        val answer = IntelligenceEngine.buildLocalAnswer("How is my budget?", workspace, settings)
        assertTrue(answer.contains("Monthly budget"))
        assertFalse(answer.contains("\u2014"))
    }
}
