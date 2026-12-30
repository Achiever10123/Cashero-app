package org.cashero.ai.data

import org.cashero.ai.domain.AppNotification
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.Client
import org.cashero.ai.domain.DebtAccount
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.FundTransaction
import org.cashero.ai.domain.IncomeRecord
import org.cashero.ai.domain.IncomeStream
import org.cashero.ai.domain.Invoice
import org.cashero.ai.domain.Payout
import org.cashero.ai.domain.Project
import org.cashero.ai.domain.RecurringRule
import org.cashero.ai.domain.SavingsGoal
import org.cashero.ai.domain.UserSettings
import org.cashero.ai.domain.WorkspaceData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceMergeUtilsTest {

    @Test
    fun mergesGuestDataIntoEmptyAccount() {
        val guest = WorkspaceData(
            expenses = listOf(
                Expense(id = "e1", amountMinor = 1500, category = "Food & Dining", date = "2026-12-20", note = "Lunch"),
            ),
            payouts = listOf(
                Payout(id = "p1", year = 2026, month = 11, amountMinor = 250000),
            ),
            goals = listOf(
                SavingsGoal(id = "g1", name = "Laptop", targetMinor = 120000, savedMinor = 30000),
            ),
        )

        val result = mergeWorkspaces(remote = WorkspaceData(), guest = guest)

        assertEquals(3, result.mergedFinancialCount)
        assertEquals(0, result.mergedExtraCount)
        assertEquals(1, result.merged.expenses.size)
        assertEquals(1, result.merged.payouts.size)
        assertEquals(1, result.merged.goals.size)
        assertEquals(1, result.toUpload.expenses.size)
        assertEquals(1, result.toUpload.payouts.size)
        assertEquals(1, result.toUpload.goals.size)
    }

    @Test
    fun mergesGuestAndExistingAccountKeepingRemoteOnIdCollision() {
        val remote = WorkspaceData(
            expenses = listOf(
                Expense(id = "shared", amountMinor = 5000, category = "Housing", date = "2026-12-01", note = "Remote wins"),
                Expense(id = "remote_only", amountMinor = 2000, category = "Transport", date = "2026-12-10", note = "Bus"),
            ),
            goals = listOf(
                SavingsGoal(id = "g_remote", name = "Emergency", targetMinor = 500000, savedMinor = 100000),
            ),
        )
        val guest = WorkspaceData(
            expenses = listOf(
                Expense(id = "shared", amountMinor = 9999, category = "Other", date = "2026-12-02", note = "Guest duplicate"),
                Expense(id = "guest_only", amountMinor = 1200, category = "Food & Dining", date = "2026-12-15", note = "Coffee"),
            ),
            debts = listOf(
                DebtAccount(
                    id = "d_guest",
                    name = "Card",
                    originalBalanceMinor = 50000,
                    balanceMinor = 25000,
                    minimumPaymentMinor = 2500,
                ),
            ),
        )

        val result = mergeWorkspaces(remote = remote, guest = guest)

        assertEquals(3, result.merged.expenses.size)
        assertEquals("Remote wins", result.merged.expenses.first { it.id == "shared" }.note)
        assertEquals(listOf("guest_only"), result.toUpload.expenses.map { it.id })
        assertEquals(listOf("d_guest"), result.toUpload.debts.map { it.id })
        assertEquals(2, result.mergedFinancialCount)
        assertEquals(1, result.skippedDuplicateCount)
        assertTrue(result.toUpload.goals.isEmpty())
        assertEquals(1, result.merged.goals.size)
    }

    @Test
    fun contentDedupSkipsSameDateAmountCurrencyAndNoteWithDifferentIds() {
        val remote = WorkspaceData(
            expenses = listOf(
                Expense(id = "r1", amountMinor = 4500, currency = "USD", category = "Food & Dining", date = "2026-12-18", note = "Dinner "),
            ),
        )
        val guest = WorkspaceData(
            expenses = listOf(
                Expense(id = "g_dup", amountMinor = 4500, currency = "usd", category = "Food & Dining", date = "2026-12-18", note = "dinner"),
                Expense(id = "g_new", amountMinor = 1800, currency = "USD", category = "Transport", date = "2026-12-18", note = "Uber"),
            ),
        )

        val result = mergeWorkspaces(remote = remote, guest = guest, useContentDedup = true)

        assertEquals(listOf("r1", "g_new"), result.merged.expenses.map { it.id })
        assertEquals(listOf("g_new"), result.toUpload.expenses.map { it.id })
        assertEquals(1, result.skippedDuplicateCount)
        assertEquals(1, result.mergedFinancialCount)
    }

    @Test
    fun excludesDemoRecordsFromMergedFinancialData() {
        val guest = WorkspaceData(
            expenses = listOf(
                Expense(id = "demo_e", amountMinor = 1000, category = "Food & Dining", date = "2026-12-01", demo = true),
                Expense(id = "real_e", amountMinor = 2000, category = "Food & Dining", date = "2026-12-02", demo = false),
            ),
            payouts = listOf(
                Payout(id = "demo_p", year = 2026, month = 11, amountMinor = 50000, demo = true),
            ),
        )

        val result = mergeWorkspaces(remote = WorkspaceData(), guest = guest)

        assertEquals(listOf("real_e"), result.merged.expenses.map { it.id })
        assertEquals(listOf("real_e"), result.toUpload.expenses.map { it.id })
        assertTrue(result.merged.payouts.isEmpty())
        assertEquals(1, result.mergedFinancialCount)
    }

    @Test
    fun mergesAndDeduplicatesMessagesAndNotifications() {
        val remote = WorkspaceData(
            assistantMessages = listOf(
                AssistantMessage(id = "m1", isUser = true, text = "Remote question", timestamp = 100L),
            ),
            notifications = listOf(
                AppNotification(id = "n1", type = "info", message = "Remote notif", timestamp = 200L),
            ),
        )
        val guest = WorkspaceData(
            assistantMessages = listOf(
                AssistantMessage(id = "m1", isUser = true, text = "Guest dup", timestamp = 101L),
                AssistantMessage(id = "m2", isUser = false, text = "Guest reply", timestamp = 150L),
            ),
            notifications = listOf(
                AppNotification(id = "n2", type = "budget", message = "Guest notif", timestamp = 300L),
            ),
        )

        val result = mergeWorkspaces(remote = remote, guest = guest)

        assertEquals(listOf("m1", "m2"), result.merged.assistantMessages.map { it.id })
        assertEquals("Remote question", result.merged.assistantMessages.first { it.id == "m1" }.text)
        assertEquals(listOf("n2", "n1"), result.merged.notifications.map { it.id })
        assertEquals(0, result.mergedFinancialCount)
        assertEquals(2, result.mergedExtraCount)
    }

    @Test
    fun hasAnyUserDataDetectsSecondaryCollections() {
        assertFalse(WorkspaceData().hasAnyUserData())
        assertTrue(WorkspaceData(recurring = listOf(RecurringRule("r1", "Gym", 3000, category = "Health"))).hasAnyUserData())
        assertTrue(WorkspaceData(clients = listOf(Client("c1", "Acme"))).hasAnyUserData())
        assertTrue(WorkspaceData(incomeStreams = listOf(IncomeStream("s1", "Design"))).hasAnyUserData())
        assertTrue(WorkspaceData(projects = listOf(Project("p1", "Site"))).hasAnyUserData())
        assertTrue(
            WorkspaceData(
                invoices = listOf(Invoice("inv1", clientId = "c1", issuedDate = "2026-12-01", dueDate = "2026-12-15"))
            ).hasAnyUserData()
        )
        assertTrue(
            WorkspaceData(
                incomeRecords = listOf(
                    IncomeRecord(id = "i1", amountMinor = 1000, currency = "USD", date = "2026-12-01", baseAmountMinor = 1000, baseCurrency = "USD")
                )
            ).hasAnyUserData()
        )
        assertTrue(
            WorkspaceData(
                fundTransactions = listOf(FundTransaction("f1", "contribution", 5000, "2026-12-01"))
            ).hasAnyUserData()
        )
    }

    @Test
    fun mergeSettingsOnSignInPreservesRemoteAndFillsMissingFieldsFromGuest() {
        val remote = RemoteProfileSettings(
            currency = "EUR",
            profile = "freelancer",
            monthlyBudgetMinor = null,
            categoryBudgets = mapOf("Food & Dining" to 30000L),
            taxReserveRate = 0.2,
            taxPaidMinor = 0L,
            includeExpectedTaxIncome = true,
            emergencyFundMonthlyTargetMinor = 0L,
            businessName = "Existing Studio",
            businessEmail = "",
            businessAddress = "",
            paymentDetails = "",
        )
        val guestLocal = UserSettings(
            currency = "USD",
            profile = "personal",
            monthlyBudgetMinor = 150000L,
            categoryBudgets = mapOf("Food & Dining" to 99999L, "Transport" to 15000L),
            taxReserveRate = 0.1,
            taxPaidMinor = 40000L,
            includeExpectedTaxIncome = false,
            emergencyFundMonthlyTargetMinor = 25000L,
            businessName = "Guest Studio",
            businessEmail = "guest@example.com",
            businessAddress = "",
            paymentDetails = "IBAN 123",
        )

        val result = mergeSettingsOnSignIn(remote = remote, local = guestLocal)

        assertTrue(result.changedFromRemote)
        assertEquals("EUR", result.merged.currency)
        assertEquals("freelancer", result.merged.profile)
        assertEquals(150000L, result.merged.monthlyBudgetMinor)
        assertEquals(mapOf("Food & Dining" to 30000L, "Transport" to 15000L), result.merged.categoryBudgets)
        assertEquals(0.2, result.merged.taxReserveRate, 0.0001)
        assertEquals(40000L, result.merged.taxPaidMinor)
        assertEquals(true, result.merged.includeExpectedTaxIncome)
        assertEquals(25000L, result.merged.emergencyFundMonthlyTargetMinor)
        assertEquals("Existing Studio", result.merged.businessName)
        assertEquals("guest@example.com", result.merged.businessEmail)
        assertEquals("IBAN 123", result.merged.paymentDetails)
    }

    @Test
    fun mergeSettingsOnSignInRespectsExplicitGuestCurrencyAndBudgetChoices() {
        val remote = RemoteProfileSettings(
            currency = "EUR",
            profile = "personal",
            monthlyBudgetMinor = 100000L,
            categoryBudgets = emptyMap(),
            taxReserveRate = 0.0,
            taxPaidMinor = 0L,
            includeExpectedTaxIncome = false,
            emergencyFundMonthlyTargetMinor = 0L,
        )
        val guestLocal = UserSettings(
            currency = "USD",
            monthlyBudgetMinor = 200000L,
        )

        val preferGuest = mergeSettingsOnSignIn(
            remote = remote,
            local = guestLocal,
            currencyChoice = MergePreferenceChoice.PREFER_GUEST,
            budgetChoice = MergePreferenceChoice.PREFER_GUEST,
        )
        assertEquals("USD", preferGuest.merged.currency)
        assertEquals(200000L, preferGuest.merged.monthlyBudgetMinor)
        assertTrue(preferGuest.changedFromRemote)

        val preferAccount = mergeSettingsOnSignIn(
            remote = remote,
            local = guestLocal,
            currencyChoice = MergePreferenceChoice.PREFER_ACCOUNT,
            budgetChoice = MergePreferenceChoice.PREFER_ACCOUNT,
        )
        assertEquals("EUR", preferAccount.merged.currency)
        assertEquals(100000L, preferAccount.merged.monthlyBudgetMinor)
        assertFalse(preferAccount.changedFromRemote)
    }

    @Test
    fun applyPendingOpsReconcilesOfflineUpsertsDeletesAndClears() {
        val remote = WorkspaceData(
            expenses = listOf(
                Expense(id = "e_keep", amountMinor = 1000, category = "Food & Dining", date = "2026-12-01"),
                Expense(id = "e_del", amountMinor = 2000, category = "Transport", date = "2026-12-02"),
            ),
            notifications = listOf(
                AppNotification(id = "n1", type = "info", message = "Old notif", timestamp = 100L),
            ),
        )
        val local = WorkspaceData(
            expenses = listOf(
                Expense(id = "e_keep", amountMinor = 1000, category = "Food & Dining", date = "2026-12-01"),
                Expense(id = "e_new", amountMinor = 3500, category = "Shopping", date = "2026-12-03"),
            ),
            notifications = listOf(
                AppNotification(id = "n2", type = "budget", message = "After clear", timestamp = 200L),
            ),
        )
        val ops = listOf(
            PendingSyncOp(collection = "expenses", docId = "e_del", action = PendingSyncOp.ACTION_DELETE, updatedAt = 1L),
            PendingSyncOp(collection = "expenses", docId = "e_new", action = PendingSyncOp.ACTION_UPSERT, updatedAt = 2L),
            PendingSyncOp(collection = RecordCollections.NOTIFICATIONS, docId = "__clear__", action = PendingSyncOp.ACTION_CLEAR, updatedAt = 3L),
            PendingSyncOp(collection = RecordCollections.NOTIFICATIONS, docId = "n2", action = PendingSyncOp.ACTION_UPSERT, updatedAt = 4L),
        )

        val reconciled = applyPendingOpsToRemote(remote, local, ops)

        assertEquals(listOf("e_new", "e_keep"), reconciled.expenses.map { it.id })
        assertEquals(listOf("n2"), reconciled.notifications.map { it.id })
    }
}
