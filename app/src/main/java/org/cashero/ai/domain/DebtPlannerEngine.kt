package org.cashero.ai.domain

import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class DebtTimelinePoint(
    val monthIndex: Int, // 0 = starting snapshot
    val yearMonth: YearMonth,
    val totalRemainingMinor: Long,
    val cumulativeInterestMinor: Long,
    val cumulativePrincipalMinor: Long,
    val remainingByDebtId: Map<String, Long>,
)

data class DebtPayoffItem(
    val debtId: String,
    val name: String,
    val category: String,
    val orderIndex: Int, // 1-based payoff priority
    val payoffMonthIndex: Int,
    val payoffYearMonth: YearMonth,
    val startingBalanceMinor: Long,
    val interestPaidMinor: Long,
    val aprPercent: Double,
    val minimumPaymentMinor: Long,
)

data class DebtMilestone(
    val id: String,
    val title: String,
    val subtitle: String,
    val percentThreshold: Int, // 25, 50, 75, 100
    val reached: Boolean,
    val projectedYearMonth: YearMonth?,
    val targetMonthIndex: Int?,
)

data class DebtRepaymentPlan(
    val strategy: DebtStrategy,
    val extraMonthlyMinor: Long,
    val totalMinimumMonthlyMinor: Long,
    val totalMonthlyBudgetMinor: Long,
    val totalOriginalMinor: Long,
    val totalCurrentMinor: Long,
    val totalPaidSoFarMinor: Long,
    val progressPercent: Int,
    val totalInterestMinor: Long,
    val monthsToPayoff: Int,
    val debtFreeDate: YearMonth?,
    val hitHorizonCap: Boolean,
    val orderedPayoffs: List<DebtPayoffItem>,
    val timeline: List<DebtTimelinePoint>,
    val milestones: List<DebtMilestone>,
)

data class DebtComparison(
    val activePlan: DebtRepaymentPlan,
    val snowballPlan: DebtRepaymentPlan,
    val avalanchePlan: DebtRepaymentPlan,
    val baselineMinOnlyPlan: DebtRepaymentPlan,
    val recommendedStrategy: DebtStrategy,
    val avalancheInterestSavedMinor: Long,
    val snowballMonthsDelta: Int,
    val extraPaymentInterestSavedMinor: Long,
    val extraPaymentMonthsSaved: Int,
)

object DebtPlannerEngine {

    private const val MAX_MONTHS = 600 // 50-year safety horizon
    private val MONTH_YEAR_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy")

    fun formatYearMonth(ym: YearMonth?): String = ym?.format(MONTH_YEAR_FMT) ?: "Beyond 50 yrs"

    fun sortForStrategy(debts: List<DebtAccount>, strategy: DebtStrategy): List<DebtAccount> {
        return when (strategy) {
            DebtStrategy.SNOWBALL -> debts.sortedWith(
                compareBy<DebtAccount> { it.balanceMinor }
                    .thenByDescending { it.aprPercent }
                    .thenBy { it.name.lowercase() }
            )
            DebtStrategy.AVALANCHE -> debts.sortedWith(
                compareByDescending<DebtAccount> { it.aprPercent }
                    .thenBy { it.balanceMinor }
                    .thenBy { it.name.lowercase() }
            )
        }
    }

    fun compareStrategies(
        debts: List<DebtAccount>,
        activeStrategy: DebtStrategy,
        extraMonthlyMinor: Long,
        startMonth: YearMonth = YearMonth.now(),
    ): DebtComparison {
        val safeExtra = extraMonthlyMinor.coerceAtLeast(0L)
        val snowball = simulate(debts, DebtStrategy.SNOWBALL, safeExtra, startMonth)
        val avalanche = simulate(debts, DebtStrategy.AVALANCHE, safeExtra, startMonth)
        val baseline = simulate(debts, activeStrategy, 0L, startMonth)
        val active = if (activeStrategy == DebtStrategy.AVALANCHE) avalanche else snowball

        val recommended = when {
            avalanche.totalInterestMinor < snowball.totalInterestMinor -> DebtStrategy.AVALANCHE
            else -> DebtStrategy.SNOWBALL
        }
        val interestSaved = (snowball.totalInterestMinor - avalanche.totalInterestMinor).coerceAtLeast(0L)
        val monthsDelta = snowball.monthsToPayoff - avalanche.monthsToPayoff
        val extraInterestSaved = (baseline.totalInterestMinor - active.totalInterestMinor).coerceAtLeast(0L)
        val extraMonthsSaved = (baseline.monthsToPayoff - active.monthsToPayoff).coerceAtLeast(0)

        return DebtComparison(
            activePlan = active,
            snowballPlan = snowball,
            avalanchePlan = avalanche,
            baselineMinOnlyPlan = baseline,
            recommendedStrategy = recommended,
            avalancheInterestSavedMinor = interestSaved,
            snowballMonthsDelta = monthsDelta,
            extraPaymentInterestSavedMinor = extraInterestSaved,
            extraPaymentMonthsSaved = extraMonthsSaved,
        )
    }

    fun simulate(
        debts: List<DebtAccount>,
        strategy: DebtStrategy,
        extraMonthlyMinor: Long,
        startMonth: YearMonth = YearMonth.now(),
    ): DebtRepaymentPlan {
        val totalOriginal = debts.sumOf { max(it.originalBalanceMinor, it.balanceMinor).coerceAtLeast(0L) }
        val totalCurrent = debts.sumOf { it.balanceMinor.coerceAtLeast(0L) }
        val totalPaidSoFar = (totalOriginal - totalCurrent).coerceAtLeast(0L)
        val progressPct = if (totalOriginal > 0L) {
            ((totalPaidSoFar.toDouble() / totalOriginal.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        } else {
            100
        }

        val activeDebts = sortForStrategy(debts.filter { it.balanceMinor > 0L }, strategy)
        val totalMinMonthly = activeDebts.sumOf { it.minimumPaymentMinor.coerceAtLeast(0L) }
        val safeExtra = extraMonthlyMinor.coerceAtLeast(0L)
        val totalMonthlyBudget = totalMinMonthly + safeExtra

        if (activeDebts.isEmpty()) {
            val emptyMilestones = buildMilestones(
                totalOriginal = totalOriginal,
                totalCurrent = 0L,
                timeline = emptyList(),
                startMonth = startMonth,
            )
            return DebtRepaymentPlan(
                strategy = strategy,
                extraMonthlyMinor = safeExtra,
                totalMinimumMonthlyMinor = 0L,
                totalMonthlyBudgetMinor = safeExtra,
                totalOriginalMinor = totalOriginal,
                totalCurrentMinor = 0L,
                totalPaidSoFarMinor = totalPaidSoFar,
                progressPercent = 100,
                totalInterestMinor = 0L,
                monthsToPayoff = 0,
                debtFreeDate = startMonth,
                hitHorizonCap = false,
                orderedPayoffs = emptyList(),
                timeline = listOf(
                    DebtTimelinePoint(
                        monthIndex = 0,
                        yearMonth = startMonth,
                        totalRemainingMinor = 0L,
                        cumulativeInterestMinor = 0L,
                        cumulativePrincipalMinor = 0L,
                        remainingByDebtId = emptyMap(),
                    )
                ),
                milestones = emptyMilestones,
            )
        }

        val balances = activeDebts.associate { it.id to it.balanceMinor }.toMutableMap()
        val interestById = activeDebts.associate { it.id to 0L }.toMutableMap()
        val payoffMonthById = mutableMapOf<String, Int>()
        val timeline = mutableListOf(
            DebtTimelinePoint(
                monthIndex = 0,
                yearMonth = startMonth,
                totalRemainingMinor = totalCurrent,
                cumulativeInterestMinor = 0L,
                cumulativePrincipalMinor = 0L,
                remainingByDebtId = balances.toMap(),
            )
        )

        var cumulativeInterest = 0L
        var cumulativePrincipal = 0L
        var month = 0

        // Rollover budget stays constant as individual debts hit zero.
        while (month < MAX_MONTHS && balances.values.any { it > 0L }) {
            month += 1
            val currentYm = startMonth.plusMonths(month.toLong())

            // Step 1: Accrue monthly interest on remaining balances
            for (debt in activeDebts) {
                val bal = balances[debt.id] ?: 0L
                if (bal <= 0L) continue
                val monthlyRate = (debt.aprPercent.coerceIn(0.0, 100.0) / 100.0) / 12.0
                val interest = if (monthlyRate > 0.0) (bal * monthlyRate).roundToLong() else 0L
                if (interest > 0L) {
                    balances[debt.id] = bal + interest
                    interestById[debt.id] = (interestById[debt.id] ?: 0L) + interest
                    cumulativeInterest += interest
                }
            }

            // Step 2: Pay minimums across all active debts first; any leftover rolls into the priority pool
            var availableExtra = totalMonthlyBudget
            for (debt in activeDebts) {
                val bal = balances[debt.id] ?: 0L
                if (bal <= 0L) continue
                val minPay = debt.minimumPaymentMinor.coerceAtLeast(1L)
                val payment = minOf(bal, minPay, availableExtra)
                balances[debt.id] = (bal - payment).coerceAtLeast(0L)
                availableExtra -= payment
                if (balances[debt.id] == 0L && debt.id !in payoffMonthById) {
                    payoffMonthById[debt.id] = month
                }
            }

            // Step 3: Apply remaining rollover/extra payment to prioritized debts in strategy order
            if (availableExtra > 0L) {
                for (debt in activeDebts) {
                    if (availableExtra <= 0L) break
                    val bal = balances[debt.id] ?: 0L
                    if (bal <= 0L) continue
                    val payment = minOf(bal, availableExtra)
                    balances[debt.id] = (bal - payment).coerceAtLeast(0L)
                    availableExtra -= payment
                    if (balances[debt.id] == 0L && debt.id !in payoffMonthById) {
                        payoffMonthById[debt.id] = month
                    }
                }
            }

            val totalRem = balances.values.sum()
            cumulativePrincipal = (totalCurrent - totalRem).coerceAtLeast(0L)

            timeline.add(
                DebtTimelinePoint(
                    monthIndex = month,
                    yearMonth = currentYm,
                    totalRemainingMinor = totalRem,
                    cumulativeInterestMinor = cumulativeInterest,
                    cumulativePrincipalMinor = cumulativePrincipal,
                    remainingByDebtId = balances.toMap(),
                )
            )
        }

        val hitCap = balances.values.any { it > 0L }
        val orderedPayoffs = activeDebts.mapIndexed { idx, debt ->
            val pMonth = payoffMonthById[debt.id] ?: month
            DebtPayoffItem(
                debtId = debt.id,
                name = debt.name,
                category = debt.category,
                orderIndex = idx + 1,
                payoffMonthIndex = pMonth,
                payoffYearMonth = startMonth.plusMonths(pMonth.toLong()),
                startingBalanceMinor = debt.balanceMinor,
                interestPaidMinor = interestById[debt.id] ?: 0L,
                aprPercent = debt.aprPercent,
                minimumPaymentMinor = debt.minimumPaymentMinor,
            )
        }

        val milestones = buildMilestones(
            totalOriginal = totalOriginal.coerceAtLeast(totalCurrent),
            totalCurrent = totalCurrent,
            timeline = timeline,
            startMonth = startMonth,
        )

        return DebtRepaymentPlan(
            strategy = strategy,
            extraMonthlyMinor = safeExtra,
            totalMinimumMonthlyMinor = totalMinMonthly,
            totalMonthlyBudgetMinor = totalMonthlyBudget,
            totalOriginalMinor = totalOriginal,
            totalCurrentMinor = totalCurrent,
            totalPaidSoFarMinor = totalPaidSoFar,
            progressPercent = progressPct,
            totalInterestMinor = cumulativeInterest,
            monthsToPayoff = month,
            debtFreeDate = if (hitCap) null else startMonth.plusMonths(month.toLong()),
            hitHorizonCap = hitCap,
            orderedPayoffs = orderedPayoffs,
            timeline = timeline,
            milestones = milestones,
        )
    }

    private fun buildMilestones(
        totalOriginal: Long,
        totalCurrent: Long,
        timeline: List<DebtTimelinePoint>,
        startMonth: YearMonth,
    ): List<DebtMilestone> {
        if (totalOriginal <= 0L) return emptyList()
        val definitions = listOf(
            25 to ("Quarter Cleared" to "First 25% of principal eliminated"),
            50 to ("Halfway Free" to "50% of total debt paid off"),
            75 to ("Home Stretch" to "75% down, momentum is peaking"),
            100 to ("Debt Free" to "Every tracked balance hits zero"),
        )
        return definitions.map { (pct, copy) ->
            val targetRemaining = ((totalOriginal * (100 - pct)) / 100.0).roundToLong()
            val alreadyReached = totalCurrent <= targetRemaining
            val matchPoint = if (alreadyReached) {
                null
            } else {
                timeline.firstOrNull { it.totalRemainingMinor <= targetRemaining }
            }
            DebtMilestone(
                id = "milestone_$pct",
                title = copy.first,
                subtitle = copy.second,
                percentThreshold = pct,
                reached = alreadyReached,
                projectedYearMonth = if (alreadyReached) startMonth else matchPoint?.yearMonth,
                targetMonthIndex = if (alreadyReached) 0 else matchPoint?.monthIndex,
            )
        }
    }
}
