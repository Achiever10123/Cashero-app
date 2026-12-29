package org.cashero.ai.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class UnusualTransaction(
    val expense: Expense,
    val typicalAmountMinor: Long,
)

data class CategorySpendingChange(
    val category: ExpenseCategory,
    val currentMinor: Long,
    val previousMinor: Long,
    val increasePercent: Int,
)

data class SpendingPatterns(
    val expenses: List<Expense>,
    val categoryChanges: List<CategorySpendingChange>,
    val unusualTransactions: List<UnusualTransaction>,
    val recurringCount: Int,
    val oneTimeCount: Int,
    val advice: String,
)

data class CategorySuggestion(
    val category: String,
    val count: Int,
)

data class InvoiceBalance(
    val totalMinor: Long,
    val paidMinor: Long,
    val outstandingMinor: Long,
    val status: String,
)

data class TaxReserveSummary(
    val earnedMinor: Long,
    val expectedMinor: Long,
    val reservedMinor: Long,
    val paidMinor: Long,
    val remainingMinor: Long,
)

data class ProjectProfitability(
    val project: Project,
    val revenueMinor: Long,
    val costsMinor: Long,
    val profitMinor: Long,
    val marginPercent: Double?,
    val unpaidMinor: Long,
)

data class EmergencyFundSummary(
    val balanceMinor: Long,
    val monthlyTargetMinor: Long,
    val averageMonthlyEssentialMinor: Long,
    val recommendedMinMinor: Long,
    val recommendedMaxMinor: Long,
)

object FinanceEngine {

    fun monthExpenses(workspace: WorkspaceData, monthKey: String, includeExcluded: Boolean = false): List<Expense> =
        workspace.expenses.filter {
            (includeExcluded || !it.excludedFromSpending) &&
                MoneyUtils.expenseMonthKey(it.date) == monthKey
        }.sortedByDescending { it.date }

    fun monthIncomeMinor(workspace: WorkspaceData, monthKey: String): Long {
        val (year, zeroMonth) = MoneyUtils.parseMonthKey(monthKey)
        val payoutSum = workspace.payouts
            .filter { it.year == year && it.month == zeroMonth }
            .sumOf { it.amountMinor }
        val incomeRecordSum = workspace.incomeRecords
            .filter { MoneyUtils.expenseMonthKey(it.date) == monthKey }
            .sumOf { it.baseAmountMinor }
        return payoutSum + incomeRecordSum
    }

    data class FinancialHealthBreakdown(
        val score: Int?,
        val label: String,
        val savingsRatePct: Int?,
        val volatilityPct: Int?,
        val discretionaryPct: Int?,
        val reason: String,
    )

    /**
     * Exact Cashero Financial Health formula:
     * Weighted: savings rate (50%), volatility (25%), discretionary ratio (25%).
     * Withholds a numeric score when no income is recorded for the period.
     */
    fun computeFinancialHealthResult(expenses: List<Expense>, incomeMinor: Long): FinancialHealthBreakdown {
        if (incomeMinor <= 0L) {
            return FinancialHealthBreakdown(
                score = null,
                label = "Needs income",
                savingsRatePct = null,
                volatilityPct = null,
                discretionaryPct = null,
                reason = "Record income or a monthly payout first so Cashero can calculate your savings rate and financial health."
            )
        }
        val spent = expenses.sumOf { it.amountMinor }.toDouble()
        val income = incomeMinor.toDouble()
        val saved = max(0.0, income - spent)
        val savePct = ((saved / income) * 100.0).coerceIn(0.0, 100.0)

        val avg = if (expenses.isNotEmpty()) spent / expenses.size else 0.0
        val sd = if (expenses.isNotEmpty()) {
            sqrt(expenses.sumOf { (it.amountMinor - avg) * (it.amountMinor - avg) } / expenses.size)
        } else 0.0
        val volatility = if (avg > 0) ((sd / avg) * 100.0).coerceIn(0.0, 100.0) else 0.0

        val discCats = ExpenseCategory.entries.filter { it.isDiscretionary }.map { it.label }.toSet()
        val discSpent = expenses.filter { it.category in discCats }.sumOf { it.amountMinor }.toDouble()
        val discPct = ((discSpent / income) * 100.0).coerceIn(0.0, 100.0)

        val score = (savePct * 0.5 + (100.0 - volatility) * 0.25 + (100.0 - discPct) * 0.25)
            .roundToInt()
            .coerceIn(0, 100)
        val label = healthLabel(score)
        return FinancialHealthBreakdown(
            score = score,
            label = label,
            savingsRatePct = savePct.roundToInt(),
            volatilityPct = volatility.roundToInt(),
            discretionaryPct = discPct.roundToInt(),
            reason = "Weighted from savings rate (50%), spending steadiness (25%), and discretionary ratio (25%)."
        )
    }

    fun computeFinancialHealthOrNull(expenses: List<Expense>, incomeMinor: Long): Int? =
        computeFinancialHealthResult(expenses, incomeMinor).score

    fun computeFinancialHealth(expenses: List<Expense>, incomeMinor: Long): Int =
        computeFinancialHealthResult(expenses, incomeMinor).score ?: 0

    fun healthLabel(score: Int?): String = when {
        score == null -> "Needs income"
        score >= 80 -> "Thriving"
        score >= 60 -> "Healthy"
        score >= 40 -> "Watchful"
        else -> "At Risk"
    }

    fun computeLoggingStreakDays(expenses: List<Expense>, today: LocalDate = LocalDate.now()): Int {
        val loggedDates = expenses.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.toSet()
        if (loggedDates.isEmpty()) return 0
        var cursor = if (today in loggedDates) today else today.minusDays(1)
        var streak = 0
        while (cursor in loggedDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun walletTotals(expenses: List<Expense>): List<Pair<String, Long>> =
        expenses.groupBy { it.wallet.ifBlank { "Cash" } }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value }

    fun quickBudgetPresets(currencyCode: String): List<String> = when (currencyCode.uppercase()) {
        "NGN" -> listOf("50000", "100000", "250000", "500000")
        "JPY" -> listOf("50000", "100000", "200000", "350000")
        "INR" -> listOf("15000", "30000", "60000", "100000")
        else -> listOf("500", "1000", "2000", "3500")
    }

    fun computeBudgetPace(
        budgetMinor: Long,
        spentMinor: Long,
        monthKey: String,
        today: LocalDate = LocalDate.now(),
    ): BudgetPaceSummary {
        val (year, zeroMonth) = MoneyUtils.parseMonthKey(monthKey)
        val ym = YearMonth.of(year, zeroMonth + 1)
        val daysInMonth = ym.lengthOfMonth()
        val currentYm = YearMonth.from(today)
        val remainingMinor = budgetMinor - spentMinor
        val percentUsed = if (budgetMinor > 0L) {
            ((spentMinor.toDouble() / budgetMinor.toDouble()) * 100.0).roundToInt()
        } else 0

        val daysElapsed: Int
        val daysRemaining: Int
        val status: BudgetPaceStatus
        val expectedByNow: Long
        val dailyRemaining: Long

        when {
            ym.isBefore(currentYm) -> {
                daysElapsed = daysInMonth
                daysRemaining = 0
                expectedByNow = budgetMinor
                dailyRemaining = 0L
                status = if (spentMinor > budgetMinor) BudgetPaceStatus.OVER else BudgetPaceStatus.COMPLETED
            }
            ym.isAfter(currentYm) -> {
                daysElapsed = 0
                daysRemaining = daysInMonth
                expectedByNow = 0L
                dailyRemaining = if (daysInMonth > 0 && remainingMinor > 0L) remainingMinor / daysInMonth else 0L
                status = BudgetPaceStatus.UPCOMING
            }
            else -> {
                daysElapsed = today.dayOfMonth.coerceIn(1, daysInMonth)
                daysRemaining = (daysInMonth - daysElapsed).coerceAtLeast(0)
                expectedByNow = ((budgetMinor.toDouble() * daysElapsed.toDouble()) / daysInMonth.toDouble()).roundToLong()
                val divisor = (daysRemaining + 1).coerceAtLeast(1)
                dailyRemaining = if (remainingMinor > 0L) remainingMinor / divisor else 0L
                status = when {
                    spentMinor > budgetMinor -> BudgetPaceStatus.OVER
                    expectedByNow > 0L && spentMinor > (expectedByNow * 1.12).roundToLong() -> BudgetPaceStatus.FAST
                    expectedByNow > 0L && spentMinor < (expectedByNow * 0.85).roundToLong() -> BudgetPaceStatus.UNDER
                    else -> BudgetPaceStatus.ON_TRACK
                }
            }
        }

        return BudgetPaceSummary(
            budgetMinor = budgetMinor,
            spentMinor = spentMinor,
            remainingMinor = remainingMinor,
            percentUsed = percentUsed,
            daysElapsed = daysElapsed,
            daysInMonth = daysInMonth,
            daysRemaining = daysRemaining,
            expectedSpentByNowMinor = expectedByNow,
            dailyRemainingMinor = dailyRemaining,
            status = status,
        )
    }

    fun unsettledSplits(expenses: List<Expense>): List<Expense> =
        expenses.filter { it.splitOwedMinor > 0L && !it.splitSettled }
            .sortedByDescending { it.date }

    fun median(values: List<Long>): Long {
        if (values.isEmpty()) return 0L
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2L
    }

    fun getUnusualTransaction(allExpenses: List<Expense>, expense: Expense): UnusualTransaction? {
        val date = runCatching { LocalDate.parse(expense.date) }.getOrNull() ?: return null
        val baseline = allExpenses.filter { candidate ->
            if (candidate.id == expense.id || candidate.category != expense.category) return@filter false
            val candDate = runCatching { LocalDate.parse(candidate.date) }.getOrNull() ?: return@filter false
            val daysBefore = ChronoUnit.DAYS.between(candDate, date)
            daysBefore in 1..90
        }.map { it.amountMinor }

        if (baseline.size < 3) return null
        val typical = median(baseline)
        if (typical <= 0L || expense.amountMinor < typical * 3L) return null
        return UnusualTransaction(expense, typical)
    }

    fun getSpendingPatterns(
        workspace: WorkspaceData,
        monthKey: String,
        currency: String
    ): SpendingPatterns {
        val currentMonthAll = monthExpenses(workspace, monthKey)
        val prevKey = MoneyUtils.offsetMonthKey(monthKey, -1)
        val prevMonthAll = monthExpenses(workspace, prevKey)
        val isCurrentMonth = monthKey == MoneyUtils.currentMonthKey()
        val today = LocalDate.now()
        val dayCutoff = if (isCurrentMonth) today.dayOfMonth else 31

        val currentToDate = currentMonthAll.filter {
            val d = runCatching { LocalDate.parse(it.date) }.getOrNull()
            d != null && d.dayOfMonth <= dayCutoff
        }
        val prevToDate = prevMonthAll.filter {
            val d = runCatching { LocalDate.parse(it.date) }.getOrNull()
            d != null && d.dayOfMonth <= dayCutoff
        }

        val categoryChanges = ExpenseCategory.entries.mapNotNull { cat ->
            val current = currentToDate.filter { it.category == cat.label }.sumOf { it.amountMinor }
            val previous = prevToDate.filter { it.category == cat.label }.sumOf { it.amountMinor }
            if (previous <= 0L || current <= previous * 1.5) null
            else CategorySpendingChange(
                category = cat,
                currentMinor = current,
                previousMinor = previous,
                increasePercent = (((current.toDouble() / previous.toDouble()) - 1.0) * 100.0).roundToInt()
            )
        }.sortedByDescending { it.increasePercent }

        // Detect likely recurring charges across months
        val recurringIds = currentToDate.filter { it.recurringId != null }.map { it.id }.toMutableSet()
        val groups = workspace.expenses
            .filter { !it.excludedFromSpending && it.note.isNotBlank() }
            .groupBy { "${it.category}|${it.note.trim().lowercase().replace(Regex("\\s+"), " ")}" }

        groups.values.forEach { group ->
            val distinctMonths = group.map { MoneyUtils.expenseMonthKey(it.date) }.toSet()
            if (distinctMonths.size < 2) return@forEach
            val amounts = group.map { it.amountMinor }
            val typical = median(amounts)
            val maxDiff = (amounts.maxOrNull() ?: 0L) - (amounts.minOrNull() ?: 0L)
            if (typical > 0L && maxDiff <= typical * 0.1) {
                group.filter { MoneyUtils.expenseMonthKey(it.date) == monthKey }.forEach {
                    recurringIds.add(it.id)
                }
            }
        }

        val unusual = currentToDate.take(100)
            .mapNotNull { getUnusualTransaction(workspace.expenses, it) }
            .take(3)

        val income = monthIncomeMinor(workspace, monthKey)
        val spent = currentToDate.sumOf { it.amountMinor }
        val (yr, zm) = MoneyUtils.parseMonthKey(monthKey)
        val daysInMonth = YearMonth.of(yr, zm + 1).lengthOfMonth()
        val daysRemaining = if (isCurrentMonth) max(0, daysInMonth - today.dayOfMonth) else 0

        val advice = when {
            income > 0L && isCurrentMonth && daysRemaining > 0 -> {
                if (spent < income) {
                    val left = income - spent
                    val perDay = left / daysRemaining
                    "You have ${MoneyUtils.formatMinor(left, currency)} left this month. Aim for ${MoneyUtils.formatMinor(perDay, currency)}/day over the next $daysRemaining days."
                } else {
                    "Spending is ${MoneyUtils.formatMinor(spent - income, currency)} over this month's income. Pause non-essentials for the remaining $daysRemaining days."
                }
            }
            categoryChanges.isNotEmpty() -> {
                val top = categoryChanges.first()
                "Review ${top.category.label}: spending is ${top.increasePercent}% higher than the same point last month."
            }
            income <= 0L && isCurrentMonth && daysRemaining > 0 ->
                "Add this month's payout or income to unlock a daily spending target."
            else -> ""
        }

        val recCount = currentToDate.count { it.id in recurringIds }
        return SpendingPatterns(
            expenses = currentToDate,
            categoryChanges = categoryChanges,
            unusualTransactions = unusual,
            recurringCount = recCount,
            oneTimeCount = currentToDate.size - recCount,
            advice = advice,
        )
    }

    fun normalizeNote(note: String): String =
        note.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /**
     * Exact Cashero local category learning rule: >= 2 matches and >= 75% consistency
     */
    fun getLearnedCategorySuggestion(expenses: List<Expense>, note: String): CategorySuggestion? {
        val norm = normalizeNote(note)
        if (norm.isEmpty()) return null
        val counts = mutableMapOf<String, Int>()
        var total = 0
        expenses.forEach { expense ->
            if (normalizeNote(expense.note) != norm) return@forEach
            counts[expense.category] = (counts[expense.category] ?: 0) + 1
            total++
        }
        val top = counts.maxByOrNull { it.value } ?: return null
        return if (top.value >= 2 && top.value.toDouble() / total >= 0.75) {
            CategorySuggestion(top.key, top.value)
        } else null
    }

    fun calculateInvoiceTotalMinor(invoice: Invoice): Long {
        val subtotal = invoice.lineItems.sumOf { it.amountMinor.coerceAtLeast(0L) }
        val discount = invoice.discountMinor.coerceIn(0L, subtotal)
        val taxable = subtotal - discount
        val taxRate = invoice.taxRate.coerceIn(0.0, 100.0)
        val taxMinor = (taxable * (taxRate / 100.0)).roundToLong()
        return subtotal - discount + taxMinor
    }

    fun getInvoiceBalances(invoice: Invoice, today: String = MoneyUtils.todayIso()): InvoiceBalance {
        val total = calculateInvoiceTotalMinor(invoice)
        val paid = invoice.payments.sumOf { it.amountMinor.coerceAtLeast(0L) }
        val status = when {
            invoice.status == "cancelled" || invoice.status == "draft" -> invoice.status
            total > 0L && paid >= total -> "paid"
            invoice.dueDate.isNotBlank() && invoice.dueDate < today -> "overdue"
            paid > 0L -> "partially paid"
            else -> "sent"
        }
        return InvoiceBalance(
            totalMinor = total,
            paidMinor = paid,
            outstandingMinor = max(0L, total - paid),
            status = status
        )
    }

    fun calculateTaxReserve(workspace: WorkspaceData, settings: UserSettings): TaxReserveSummary {
        val earned = workspace.incomeRecords.sumOf { it.baseAmountMinor }
        val expected = if (settings.includeExpectedTaxIncome) {
            workspace.invoices.sumOf { invoice ->
                val balance = getInvoiceBalances(invoice)
                if (balance.status == "cancelled" || balance.status == "draft") 0L
                else MoneyUtils.convertMinor(
                    balance.outstandingMinor,
                    invoice.currency,
                    settings.currency,
                    invoice.baseExchangeRate
                )
            }
        } else 0L
        val basis = earned + expected
        val reserved = ((basis * settings.taxReserveRate) / 100.0).roundToLong()
        val paid = settings.taxPaidMinor.coerceAtLeast(0L)
        return TaxReserveSummary(
            earnedMinor = earned,
            expectedMinor = expected,
            reservedMinor = reserved,
            paidMinor = paid,
            remainingMinor = max(0L, reserved - paid)
        )
    }

    fun calculateProjectProfitability(
        workspace: WorkspaceData,
        baseCurrency: String
    ): List<ProjectProfitability> {
        return workspace.projects.map { project ->
            val revenue = workspace.incomeRecords
                .filter { it.projectId == project.id }
                .sumOf { it.baseAmountMinor }
            val costs = workspace.expenses
                .filter { it.projectId == project.id && !it.excludedFromSpending }
                .sumOf { it.amountMinor }
            val unpaid = workspace.invoices
                .filter { it.projectId == project.id }
                .sumOf { invoice ->
                    val bal = getInvoiceBalances(invoice)
                    if (bal.status == "cancelled" || bal.status == "draft") 0L
                    else MoneyUtils.convertMinor(
                        bal.outstandingMinor,
                        invoice.currency,
                        baseCurrency,
                        invoice.baseExchangeRate
                    )
                }
            val profit = revenue - costs
            ProjectProfitability(
                project = project,
                revenueMinor = revenue,
                costsMinor = costs,
                profitMinor = profit,
                marginPercent = if (revenue > 0L) (profit.toDouble() / revenue.toDouble()) * 100.0 else null,
                unpaidMinor = unpaid
            )
        }
    }

    fun calculateEmergencyFund(
        workspace: WorkspaceData,
        settings: UserSettings,
        now: LocalDate = LocalDate.now()
    ): EmergencyFundSummary {
        val essentialLabels = ExpenseCategory.entries.filter { it.isEssential }.map { it.label }.toSet()
        val monthBuckets = mutableMapOf<String, Long>()
        workspace.expenses.forEach { expense ->
            if (expense.excludedFromSpending || expense.category !in essentialLabels) return@forEach
            val date = runCatching { LocalDate.parse(expense.date) }.getOrNull() ?: return@forEach
            val ageMonths = (now.year - date.year) * 12 + (now.monthValue - date.monthValue)
            if (ageMonths !in 0..2) return@forEach
            val key = "${date.year}-${date.monthValue}"
            monthBuckets[key] = (monthBuckets[key] ?: 0L) + expense.amountMinor
        }
        val avgMonthly = monthBuckets.values.sum() / 3L
        val balance = workspace.fundTransactions.sumOf {
            if (it.type == "contribution") it.amountMinor else -it.amountMinor
        }
        return EmergencyFundSummary(
            balanceMinor = balance,
            monthlyTargetMinor = settings.emergencyFundMonthlyTargetMinor,
            averageMonthlyEssentialMinor = avgMonthly,
            recommendedMinMinor = avgMonthly * 3L,
            recommendedMaxMinor = avgMonthly * 6L,
        )
    }

    fun createDemoWorkspace(currencyCode: String = "USD"): WorkspaceData {
        val scale = when (currencyCode) {
            "NGN", "JPY" -> 1.0
            "INR" -> 0.1
            else -> 0.01
        }
        fun scaledMinor(base: Double): Long = MoneyUtils.doubleToMinorUnits(base * scale, currencyCode)

        val now = LocalDate.now()
        val currentMonth = YearMonth.from(now)
        val prevMonth = currentMonth.minusMonths(1)
        val safeDay = min(now.dayOfMonth, 25).coerceAtLeast(1)

        val expenses = listOf(
            Expense(
                id = "demo-prev-groceries",
                amountMinor = scaledMinor(28500.0),
                currency = currencyCode,
                category = "Food & Dining",
                date = prevMonth.atDay(5).toString(),
                note = "Groceries",
                tags = listOf("demo"),
                demo = true
            ),
            Expense(
                id = "demo-prev-tools",
                amountMinor = scaledMinor(18000.0),
                currency = currencyCode,
                category = "Software & Tools",
                date = prevMonth.atDay(12).toString(),
                note = "Design software",
                tags = listOf("demo", "work"),
                demo = true
            ),
            Expense(
                id = "demo-prev-transport",
                amountMinor = scaledMinor(12000.0),
                currency = currencyCode,
                category = "Transport",
                date = prevMonth.atDay(21).toString(),
                note = "Client meeting transport",
                tags = listOf("demo", "work"),
                demo = true
            ),
            Expense(
                id = "demo-curr-groceries",
                amountMinor = scaledMinor(34200.0),
                currency = currencyCode,
                category = "Food & Dining",
                date = currentMonth.atDay(min(safeDay, 7)).toString(),
                note = "Groceries",
                tags = listOf("demo"),
                demo = true
            ),
            Expense(
                id = "demo-curr-software",
                amountMinor = scaledMinor(18000.0),
                currency = currencyCode,
                category = "Software & Tools",
                date = currentMonth.atDay(min(safeDay, 12)).toString(),
                note = "Design software",
                tags = listOf("demo", "work"),
                demo = true
            ),
            Expense(
                id = "demo-curr-transport",
                amountMinor = scaledMinor(15500.0),
                currency = currencyCode,
                category = "Transport",
                date = currentMonth.atDay(safeDay).toString(),
                note = "Client meeting transport",
                tags = listOf("demo", "work"),
                demo = true
            ),
        )

        val payouts = listOf(
            Payout(
                id = "demo-payout-prev",
                year = prevMonth.year,
                month = prevMonth.monthValue - 1,
                amountMinor = scaledMinor(320000.0),
                currency = currencyCode,
                note = "Monthly client payout",
                demo = true
            ),
            Payout(
                id = "demo-payout-curr",
                year = currentMonth.year,
                month = currentMonth.monthValue - 1,
                amountMinor = scaledMinor(350000.0),
                currency = currencyCode,
                note = "Monthly client payout",
                demo = true
            ),
        )

        val goals = listOf(
            SavingsGoal(
                id = "demo-goal-laptop",
                name = "Workstation Upgrade",
                targetMinor = scaledMinor(450000.0),
                savedMinor = scaledMinor(180000.0),
                deadline = now.plusMonths(4).toString(),
            )
        )

        val debts = listOf(
            DebtAccount(
                id = "demo-debt-card",
                name = "Rewards Credit Card",
                category = "Credit Card",
                originalBalanceMinor = scaledMinor(240000.0),
                balanceMinor = scaledMinor(165000.0),
                aprPercent = 21.9,
                minimumPaymentMinor = scaledMinor(6500.0),
                dueDayOfMonth = 18,
                note = "Travel & software card"
            ),
            DebtAccount(
                id = "demo-debt-medical",
                name = "Dental Payment Plan",
                category = "Medical",
                originalBalanceMinor = scaledMinor(90000.0),
                balanceMinor = scaledMinor(52000.0),
                aprPercent = 0.0,
                minimumPaymentMinor = scaledMinor(7500.0),
                dueDayOfMonth = 5,
                note = "0% promo installment"
            ),
            DebtAccount(
                id = "demo-debt-auto",
                name = "Compact Auto Loan",
                category = "Auto Loan",
                originalBalanceMinor = scaledMinor(1200000.0),
                balanceMinor = scaledMinor(780000.0),
                aprPercent = 6.8,
                minimumPaymentMinor = scaledMinor(26000.0),
                dueDayOfMonth = 24,
                note = "36-month remaining term"
            ),
        )

        val clients = listOf(
            Client(
                id = "demo-client-northstar",
                name = "Northstar Studio",
                email = "billing@northstar.example",
                defaultCurrency = currencyCode
            )
        )

        val projects = listOf(
            Project(
                id = "demo-proj-redesign",
                name = "Brand Redesign",
                clientId = "demo-client-northstar"
            )
        )

        val streams = listOf(
            IncomeStream(
                id = "demo-stream-retainer",
                name = "Design Retainer",
                type = "Retainer"
            )
        )

        val invoices = listOf(
            Invoice(
                id = "demo-inv-101",
                clientId = "demo-client-northstar",
                projectId = "demo-proj-redesign",
                incomeStreamId = "demo-stream-retainer",
                issuedDate = currentMonth.atDay(1).toString(),
                dueDate = currentMonth.atDay(min(safeDay + 10, 28)).toString(),
                currency = currencyCode,
                baseExchangeRate = 1.0,
                status = "sent",
                lineItems = listOf(
                    InvoiceLineItem("UX Audit & Wireframes", scaledMinor(150000.0))
                )
            )
        )

        return WorkspaceData(
            expenses = expenses,
            payouts = payouts,
            goals = goals,
            debts = debts,
            clients = clients,
            projects = projects,
            incomeStreams = streams,
            invoices = invoices,
        )
    }

    fun newId(): String = UUID.randomUUID().toString()

    fun dailyQuoteFallback(date: LocalDate = LocalDate.now()): DailyQuote {
        val quotes = listOf(
            "Well done is better than well said.",
            "Energy and persistence conquer all things.",
            "Diligence is the mother of good luck.",
            "Never leave that till tomorrow which you can do today.",
            "Lost time is never found again."
        )
        return DailyQuote(
            quote = quotes[date.dayOfYear % quotes.size],
            author = "Benjamin Franklin",
            date = date.toString()
        )
    }
}
