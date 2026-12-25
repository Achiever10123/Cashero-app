package org.cashero.ai.domain

import org.cashero.ai.data.ExchangeRateService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CodexSafetyFixesTest {

    @Test
    fun parseQuickAddNlpKeepsFullMultiDigitAndGroupedAmounts() {
        val today = LocalDate.of(2026, 12, 24)
        val cases = listOf(
            "2500 lunch" to 250_000L,
            "2,500 lunch" to 250_000L,
            "\$1,234.56 coffee" to 123_456L,
            "2500.50 dinner" to 250_050L,
            "spent ₦2500 on fuel" to 250_000L,
        )
        cases.forEach { (input, expectedMinor) ->
            val parsed = IntelligenceEngine.parseQuickAddNlp(input, "USD", today)
            assertEquals("Failed for input: $input", expectedMinor, parsed.amountMinor)
        }
    }

    @Test
    fun financialHealthWithholdsNumericScoreWhenIncomeIsZero() {
        val exps = listOf(
            Expense(
                id = "e1",
                amountMinor = 5000L,
                currency = "USD",
                category = ExpenseCategory.FOOD.label,
                date = "2026-12-20",
                note = "Groceries",
            )
        )
        val zeroIncomeResult = FinanceEngine.computeFinancialHealthResult(exps, 0L)
        assertNull(zeroIncomeResult.score)
        assertEquals("Needs income", zeroIncomeResult.label)

        val positiveIncomeResult = FinanceEngine.computeFinancialHealthResult(exps, 200_000L)
        val score = positiveIncomeResult.score
        assertNotNull(score)
        assertTrue(score != null && score in 0..100)
    }

    @Test
    fun detectDuplicatesSeparatesDifferentWallets() {
        val cashCoffee = Expense(
            id = "e1",
            amountMinor = 500L,
            currency = "USD",
            category = ExpenseCategory.FOOD.label,
            date = "2026-12-24",
            note = "Coffee",
            wallet = "Cash",
        )
        val cardCoffee = cashCoffee.copy(id = "e2", wallet = "Card")
        val cashCoffeeDup = cashCoffee.copy(id = "e3", wallet = "Cash")

        val diffWallets = IntelligenceEngine.detectDuplicates(listOf(cashCoffee, cardCoffee))
        assertTrue(diffWallets.isEmpty())

        val sameWallet = IntelligenceEngine.detectDuplicates(listOf(cashCoffee, cardCoffee, cashCoffeeDup))
        assertEquals(1, sameWallet.size)
        assertEquals(2, sameWallet.first().expenses.size)
    }

    @Test
    fun unifiedLedgerCombinesExpensesPayoutsAndIncomeWithTypeFilters() {
        val workspace = WorkspaceData(
            expenses = listOf(
                Expense(
                    id = "e1",
                    amountMinor = 3200L,
                    currency = "USD",
                    category = ExpenseCategory.FOOD.label,
                    date = "2026-12-10",
                    note = "Lunch",
                )
            ),
            payouts = listOf(
                Payout(
                    id = "p1",
                    year = 2026,
                    month = 11,
                    amountMinor = 250_000L,
                    currency = "USD",
                    note = "Salary",
                )
            ),
            incomeRecords = listOf(
                IncomeRecord(
                    id = "i1",
                    date = "2026-12-15",
                    description = "Design sprint",
                    amountMinor = 80_000L,
                    currency = "USD",
                    baseAmountMinor = 80_000L,
                    baseCurrency = "USD",
                )
            ),
        )

        val all = UnifiedLedger.buildEntries(workspace, "USD", LedgerTypeFilter.ALL)
        assertEquals(3, all.size)

        val expensesOnly = UnifiedLedger.buildEntries(workspace, "USD", LedgerTypeFilter.EXPENSES)
        assertEquals(1, expensesOnly.size)
        assertTrue(expensesOnly.first() is LedgerEntry.ExpenseItem)

        val incomeOnly = UnifiedLedger.buildEntries(workspace, "USD", LedgerTypeFilter.INCOME)
        assertEquals(2, incomeOnly.size)
        assertTrue(incomeOnly.all { it is LedgerEntry.IncomeItem })
    }

    @Test
    fun previewBackupCountsAllWorkspaceSections() {
        val backup = CasheroBackup(
            version = 3,
            currency = "USD",
            profile = "freelancer",
            monthlyBudgetMinor = 150_000L,
            expenses = listOf(
                Expense(id = "e1", amountMinor = 1000L, currency = "USD", category = "Food", date = "2026-12-01")
            ),
            payouts = listOf(Payout(id = "p1", year = 2026, month = 11, amountMinor = 100_000L, currency = "USD")),
            incomeRecords = listOf(
                IncomeRecord(
                    id = "i1",
                    date = "2026-12-02",
                    amountMinor = 50_000L,
                    currency = "USD",
                    baseAmountMinor = 50_000L,
                    baseCurrency = "USD",
                )
            ),
            goals = listOf(SavingsGoal(id = "g1", name = "Laptop", targetMinor = 100_000L, savedMinor = 20_000L)),
            recurring = listOf(RecurringRule(id = "r1", name = "Cloud", amountMinor = 2000L, category = "Software")),
            clients = listOf(Client(id = "c1", name = "Acme")),
            invoices = listOf(Invoice(id = "inv1", clientId = "c1", issuedDate = "2026-12-01", dueDate = "2026-12-15")),
            debts = listOf(DebtAccount(id = "d1", name = "Card", originalBalanceMinor = 50_000L, balanceMinor = 40_000L, minimumPaymentMinor = 2_000L)),
        )
        val preview = CsvAndBackupUtils.previewBackup(backup)
        assertEquals(1, preview.expenseCount)
        assertEquals(1, preview.payoutCount)
        assertEquals(1, preview.incomeCount)
        assertEquals(1, preview.goalCount)
        assertEquals(1, preview.recurringCount)
        assertEquals(1, preview.clientCount)
        assertEquals(1, preview.invoiceCount)
        assertEquals(1, preview.debtCount)
        assertEquals(8, preview.totalRecords)
    }

    @Test
    fun rateBetweenReturnsNullWhenForeignCurrencyRateIsMissing() {
        val rates = mapOf("EUR" to 0.92)
        assertNull(ExchangeRateService.rateBetween("JPY", "USD", "USD", rates))
        assertEquals(1.0, ExchangeRateService.rateBetween("USD", "USD", "USD", rates))
        assertNotNull(ExchangeRateService.rateBetween("EUR", "USD", "USD", rates))
    }
}
