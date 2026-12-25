package org.cashero.ai.domain

import java.time.LocalDate
import java.time.YearMonth

sealed interface LedgerEntry {
    val id: String
    val date: String
    val title: String
    val subtitle: String
    val amountMinor: Long
    val currency: String
    val wallet: String

    data class ExpenseItem(val expense: Expense) : LedgerEntry {
        override val id: String = "exp_${expense.id}"
        override val date: String = expense.date
        override val title: String = expense.note.ifBlank { expense.category }
        override val subtitle: String = "${ExpenseCategory.fromLabel(expense.category).label} · ${expense.wallet.ifBlank { "Cash" }} · ${expense.date}"
        override val amountMinor: Long = expense.amountMinor
        override val currency: String = expense.currency
        override val wallet: String = expense.wallet.ifBlank { "Cash" }
    }

    data class IncomeItem(
        val recordId: String,
        override val date: String,
        override val title: String,
        val sourceLabel: String,
        override val amountMinor: Long,
        override val currency: String,
        val isMonthlyPayout: Boolean,
    ) : LedgerEntry {
        override val id: String = if (isMonthlyPayout) "pay_$recordId" else "inc_$recordId"
        override val subtitle: String = "$sourceLabel · $date"
        override val wallet: String = "Income"
    }
}

enum class LedgerTypeFilter(val label: String) {
    ALL("All"),
    EXPENSES("Expenses"),
    INCOME("Income"),
}

object UnifiedLedger {

    fun buildEntries(
        workspace: WorkspaceData,
        currency: String,
        typeFilter: LedgerTypeFilter = LedgerTypeFilter.ALL,
        filters: HistoryFilters = HistoryFilters(),
        today: LocalDate = LocalDate.now(),
    ): List<LedgerEntry> {
        val result = ArrayList<LedgerEntry>(workspace.expenses.size + workspace.payouts.size + workspace.incomeRecords.size)

        if (typeFilter != LedgerTypeFilter.INCOME) {
            val matchedExpenses = IntelligenceEngine.searchAndFilterExpenses(
                expenses = workspace.expenses,
                filters = filters,
                currency = currency,
                today = today,
            )
            matchedExpenses.forEach { result.add(LedgerEntry.ExpenseItem(it)) }
        }

        if (typeFilter != LedgerTypeFilter.EXPENSES && filters.category.isBlank() && filters.wallet.isBlank()) {
            val q = filters.query.trim().lowercase()
            val minMinor = MoneyUtils.toMinorUnits(filters.minAmount, currency)
            val maxMinor = MoneyUtils.toMinorUnits(filters.maxAmount, currency)
            val startRange = filters.startDate.takeIf { it.isNotBlank() }
            val endRange = filters.endDate.takeIf { it.isNotBlank() }

            var nlpStart: String? = null
            var nlpEnd: String? = null
            var keywords = q
            if (keywords.contains("last month")) {
                val prev = YearMonth.from(today).minusMonths(1)
                nlpStart = prev.atDay(1).toString()
                nlpEnd = prev.atEndOfMonth().toString()
                keywords = keywords.replace("last month", "").trim()
            } else if (keywords.contains("this month")) {
                val curr = YearMonth.from(today)
                nlpStart = curr.atDay(1).toString()
                nlpEnd = curr.atEndOfMonth().toString()
                keywords = keywords.replace("this month", "").trim()
            } else if (keywords.contains("today")) {
                nlpStart = today.toString()
                nlpEnd = today.toString()
                keywords = keywords.replace("today", "").trim()
            }
            val tokens = keywords.split(Regex("\\s+")).filter { it.isNotBlank() }

            workspace.payouts.forEach { payout ->
                val date = String.format("%04d-%02d-01", payout.year, (payout.month + 1).coerceIn(1, 12))
                val title = payout.note.ifBlank { "Monthly payout" }
                val source = "Payout · ${MoneyUtils.monthShortName(payout.month)} ${payout.year}"
                if (matchesIncomeFilters(date, title, source, payout.amountMinor, minMinor, maxMinor, startRange, endRange, nlpStart, nlpEnd, tokens)) {
                    result.add(
                        LedgerEntry.IncomeItem(
                            recordId = payout.id,
                            date = date,
                            title = title,
                            sourceLabel = source,
                            amountMinor = payout.amountMinor,
                            currency = payout.currency.ifBlank { currency },
                            isMonthlyPayout = true,
                        )
                    )
                }
            }

            workspace.incomeRecords.forEach { inc ->
                val title = inc.description.ifBlank { "Income received" }
                val source = "Income record"
                val amount = if (inc.baseAmountMinor > 0L) inc.baseAmountMinor else inc.amountMinor
                if (matchesIncomeFilters(inc.date, title, source, amount, minMinor, maxMinor, startRange, endRange, nlpStart, nlpEnd, tokens)) {
                    result.add(
                        LedgerEntry.IncomeItem(
                            recordId = inc.id,
                            date = inc.date,
                            title = title,
                            sourceLabel = source,
                            amountMinor = amount,
                            currency = currency,
                            isMonthlyPayout = false,
                        )
                    )
                }
            }
        }

        return result.sortedWith(compareByDescending<LedgerEntry> { it.date }.thenBy { it.id })
    }

    private fun matchesIncomeFilters(
        date: String,
        title: String,
        source: String,
        amountMinor: Long,
        minMinor: Long?,
        maxMinor: Long?,
        startDate: String?,
        endDate: String?,
        nlpStart: String?,
        nlpEnd: String?,
        tokens: List<String>,
    ): Boolean {
        if (startDate != null && date < startDate) return false
        if (endDate != null && date > endDate) return false
        if (nlpStart != null && date < nlpStart) return false
        if (nlpEnd != null && date > nlpEnd) return false
        if (minMinor != null && amountMinor < minMinor) return false
        if (maxMinor != null && amountMinor > maxMinor) return false
        if (tokens.isNotEmpty()) {
            val haystack = "$title $source $date income payout".lowercase()
            if (!tokens.all { haystack.contains(it) }) return false
        }
        return true
    }
}
