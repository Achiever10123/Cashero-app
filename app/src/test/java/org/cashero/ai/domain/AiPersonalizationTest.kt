package org.cashero.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AiPersonalizationTest {

    @Test
    fun extractFirstName_handlesDisplayNameGuestAndEmailFallback() {
        assertEquals("Tobi", AiPersonalization.extractFirstName("Tobi Adeyemi", "tobi@example.com"))
        assertEquals("", AiPersonalization.extractFirstName("Guest (Local)", ""))
        assertEquals("Maya", AiPersonalization.extractFirstName("", "maya.chen@example.com"))
    }

    @Test
    fun sanitizeAiNoteAndFollowUps_stripEmDashesAndCapLength() {
        val note = AiPersonalization.sanitizeAiNote("Saving for rent\u2014urgent   goal\n" + "x".repeat(300))
        assertFalse(note.contains("\u2014"))
        assertEquals(AiPersonalization.MAX_PERSONAL_NOTE_LENGTH, note.length)

        val followUps = AiPersonalization.sanitizeFollowUps(
            listOf("Check food spend", "check food spend", "a", "See upcoming bills\u2014now", "Third option", "Fourth option")
        )
        assertEquals(3, followUps.size)
        assertFalse(followUps.any { it.contains("\u2014") })
    }

    @Test
    fun buildContextBlock_includesRichContextAndRespectsPrivacyToggles() {
        val today = LocalDate.of(2026, 12, 15)
        val workspace = WorkspaceData(
            expenses = listOf(
                Expense(id = "e1", amountMinor = 120_00L, currency = "USD", category = "Food & Dining", date = "2026-12-10", note = "Groceries", wallet = "Card"),
                Expense(id = "e2", amountMinor = 80_00L, currency = "USD", category = "Food & Dining", date = "2026-11-10", note = "Groceries", wallet = "Card"),
            ),
            incomeRecords = listOf(
                IncomeRecord(id = "i1", description = "Acme Retainer", amountMinor = 300_000L, currency = "USD", date = "2026-12-05", baseAmountMinor = 300_000L, baseCurrency = "USD"),
            ),
            recurring = listOf(
                RecurringRule(id = "r1", name = "Apartment Rent", amountMinor = 100_000L, currency = "USD", category = "Housing", dayOfMonth = 18),
            ),
            debts = listOf(
                DebtAccount(id = "d1", name = "Visa Card", originalBalanceMinor = 200_000L, balanceMinor = 150_000L, aprPercent = 22.0, minimumPaymentMinor = 5_000L),
            ),
            clients = listOf(Client(id = "c1", name = "Studio Nova")),
            invoices = listOf(
                Invoice(
                    id = "inv1",
                    clientId = "c1",
                    issuedDate = "2026-11-20",
                    dueDate = "2026-12-10",
                    currency = "USD",
                    status = "sent",
                    lineItems = listOf(InvoiceLineItem("Design sprint", 90_000L)),
                ),
            ),
        )

        val sharedSettings = UserSettings(
            currency = "USD",
            aiTone = "strict",
            aiPersonalNote = "Paying off card debt before March.",
            taxReserveRate = 15.0,
            aiShareIncome = true,
            aiShareDebts = true,
            aiShareInvoices = true,
        )
        val fullPrompt = AiPersonalization.buildContextBlock(
            userMessage = "Can I afford dinner out?",
            history = emptyList(),
            workspace = workspace,
            settings = sharedSettings,
            activeMonthKey = "2026-12",
            userDisplayName = "Tobi Ade",
            today = today,
        )
        assertTrue(fullPrompt.contains("User first name: Tobi"))
        assertTrue(fullPrompt.contains("Response tone (Strict):"))
        assertTrue(fullPrompt.contains("Paying off card debt before March."))
        assertTrue(fullPrompt.contains("Apartment Rent"))
        assertTrue(fullPrompt.contains("Visa Card"))
        assertTrue(fullPrompt.contains("Studio Nova"))
        assertTrue(fullPrompt.contains("Tax reserve rate: 15.0%"))
        assertTrue(fullPrompt.contains("+50% vs last mo"))

        val privateSettings = sharedSettings.copy(
            aiShareIncome = false,
            aiShareDebts = false,
            aiShareInvoices = false,
        )
        val privatePrompt = AiPersonalization.buildContextBlock(
            userMessage = "How is my month?",
            history = emptyList(),
            workspace = workspace,
            settings = privateSettings,
            activeMonthKey = "2026-12",
            userDisplayName = "Tobi Ade",
            today = today,
        )
        assertFalse(privatePrompt.contains("Visa Card"))
        assertFalse(privatePrompt.contains("Studio Nova"))
        assertFalse(privatePrompt.contains("Monthly payout/income:"))
        assertFalse(privatePrompt.contains("Tax reserve rate:"))
        assertTrue(privatePrompt.contains("Privacy setting: The user chose NOT to share"))
    }

    @Test
    fun buildSmartPromptSuggestions_prioritizesUpcomingBillAndUsesCurrencyAwareFallback() {
        val today = LocalDate.of(2026, 12, 15)
        val billWorkspace = WorkspaceData(
            recurring = listOf(
                RecurringRule(id = "r1", name = "Internet", amountMinor = 6_000L, currency = "USD", category = "Housing", dayOfMonth = 17),
            ),
        )
        val billSuggestions = AiPersonalization.buildSmartPromptSuggestions(
            workspace = billWorkspace,
            settings = UserSettings(currency = "USD"),
            activeMonthKey = "2026-12",
            today = today,
        )
        assertTrue(billSuggestions.any { it.kind == "bill" && it.title.contains("Internet") })

        val ngnFallback = AiPersonalization.buildSmartPromptSuggestions(
            workspace = WorkspaceData(),
            settings = UserSettings(currency = "NGN"),
            activeMonthKey = "2026-12",
            today = today,
        )
        assertEquals(1, ngnFallback.size)
        assertTrue(ngnFallback.first().prompt.contains("150"))
    }
}
