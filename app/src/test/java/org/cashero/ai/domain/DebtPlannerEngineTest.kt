package org.cashero.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class DebtPlannerEngineTest {

    private val start = YearMonth.of(2026, 1)

    private fun sampleDebts(): List<DebtAccount> = listOf(
        DebtAccount(
            id = "small_low_apr",
            name = "Dental Plan",
            category = "Medical",
            originalBalanceMinor = 100_000L, // $1,000
            balanceMinor = 60_000L, // $600 remaining (40% paid)
            aprPercent = 0.0,
            minimumPaymentMinor = 10_000L, // $100/mo
        ),
        DebtAccount(
            id = "large_high_apr",
            name = "Rewards Card",
            category = "Credit Card",
            originalBalanceMinor = 500_000L, // $5,000
            balanceMinor = 400_000L, // $4,000 remaining (20% paid)
            aprPercent = 24.0,
            minimumPaymentMinor = 12_000L, // $120/mo
        ),
        DebtAccount(
            id = "medium_mid_apr",
            name = "Auto Loan",
            category = "Auto Loan",
            originalBalanceMinor = 300_000L, // $3,000
            balanceMinor = 250_000L, // $2,500 remaining
            aprPercent = 6.0,
            minimumPaymentMinor = 10_000L, // $100/mo
        ),
    )

    @Test
    fun snowballOrdersBySmallestBalanceFirst() {
        val sorted = DebtPlannerEngine.sortForStrategy(sampleDebts(), DebtStrategy.SNOWBALL)
        assertEquals(listOf("small_low_apr", "medium_mid_apr", "large_high_apr"), sorted.map { it.id })
    }

    @Test
    fun avalancheOrdersByHighestAprFirst() {
        val sorted = DebtPlannerEngine.sortForStrategy(sampleDebts(), DebtStrategy.AVALANCHE)
        assertEquals(listOf("large_high_apr", "medium_mid_apr", "small_low_apr"), sorted.map { it.id })
    }

    @Test
    fun avalancheSavesMoreInterestThanSnowball() {
        val cmp = DebtPlannerEngine.compareStrategies(
            debts = sampleDebts(),
            activeStrategy = DebtStrategy.AVALANCHE,
            extraMonthlyMinor = 20_000L, // $200/mo extra
            startMonth = start,
        )
        assertTrue(cmp.avalanchePlan.totalInterestMinor < cmp.snowballPlan.totalInterestMinor)
        assertTrue(cmp.avalancheInterestSavedMinor > 0L)
        assertEquals(DebtStrategy.AVALANCHE, cmp.recommendedStrategy)
    }

    @Test
    fun extraMonthlyPaymentReducesTimeAndInterest() {
        val cmp = DebtPlannerEngine.compareStrategies(
            debts = sampleDebts(),
            activeStrategy = DebtStrategy.SNOWBALL,
            extraMonthlyMinor = 25_000L,
            startMonth = start,
        )
        assertTrue(cmp.activePlan.monthsToPayoff < cmp.baselineMinOnlyPlan.monthsToPayoff)
        assertTrue(cmp.activePlan.totalInterestMinor < cmp.baselineMinOnlyPlan.totalInterestMinor)
        assertTrue(cmp.extraPaymentMonthsSaved > 0)
        assertTrue(cmp.extraPaymentInterestSavedMinor > 0L)
    }

    @Test
    fun zeroAprDebtAccruesZeroInterest() {
        val zeroApr = listOf(
            DebtAccount(
                id = "z1",
                name = "Interest-Free Laptop",
                originalBalanceMinor = 120_000L,
                balanceMinor = 120_000L,
                aprPercent = 0.0,
                minimumPaymentMinor = 20_000L,
            )
        )
        val plan = DebtPlannerEngine.simulate(zeroApr, DebtStrategy.SNOWBALL, 0L, start)
        assertEquals(0L, plan.totalInterestMinor)
        assertEquals(6, plan.monthsToPayoff)
        assertEquals(YearMonth.of(2026, 7), plan.debtFreeDate)
        assertFalse(plan.hitHorizonCap)
        assertEquals(0L, plan.timeline.last().totalRemainingMinor)
    }

    @Test
    fun milestonesTrackProgressAndProjectFutureDates() {
        val debts = listOf(
            DebtAccount(
                id = "m1",
                name = "Personal Loan",
                originalBalanceMinor = 100_000L,
                balanceMinor = 70_000L, // 30% already paid -> 25% reached, 50/75/100 upcoming
                aprPercent = 0.0,
                minimumPaymentMinor = 10_000L,
            )
        )
        val plan = DebtPlannerEngine.simulate(debts, DebtStrategy.SNOWBALL, 0L, start)
        assertEquals(30, plan.progressPercent)
        assertEquals(4, plan.milestones.size)

        val ms25 = plan.milestones.first { it.percentThreshold == 25 }
        val ms50 = plan.milestones.first { it.percentThreshold == 50 }
        val ms75 = plan.milestones.first { it.percentThreshold == 75 }
        val ms100 = plan.milestones.first { it.percentThreshold == 100 }

        assertTrue(ms25.reached)
        assertFalse(ms50.reached)
        assertEquals(2, ms50.targetMonthIndex) // 70k -> 50k in 2 months
        assertFalse(ms75.reached)
        assertEquals(5, ms75.targetMonthIndex) // 70k -> 20k <= 25k in month 5
        assertFalse(ms100.reached)
        assertEquals(7, ms100.targetMonthIndex)
        assertNotNull(ms100.projectedYearMonth)
    }

    @Test
    fun insufficientMinimumPaymentHitsCapSafely() {
        val underwater = listOf(
            DebtAccount(
                id = "bad",
                name = "High APR Card",
                originalBalanceMinor = 1_000_000L, // $10,000
                balanceMinor = 1_000_000L,
                aprPercent = 36.0, // $300/mo interest
                minimumPaymentMinor = 5_000L, // $50/mo min
            )
        )
        val plan = DebtPlannerEngine.simulate(underwater, DebtStrategy.AVALANCHE, 0L, start)
        assertTrue(plan.hitHorizonCap)
        assertNull(plan.debtFreeDate)
        assertEquals(600, plan.monthsToPayoff)
    }

    @Test
    fun paidOffAndEmptyDebtListsReturnCleanState() {
        val emptyPlan = DebtPlannerEngine.simulate(emptyList(), DebtStrategy.SNOWBALL, 10_000L, start)
        assertEquals(0, emptyPlan.monthsToPayoff)
        assertEquals(0L, emptyPlan.totalInterestMinor)
        assertEquals(100, emptyPlan.progressPercent)
        assertFalse(emptyPlan.hitHorizonCap)

        val paidOff = listOf(
            DebtAccount(
                id = "done",
                name = "Old Loan",
                originalBalanceMinor = 50_000L,
                balanceMinor = 0L,
                aprPercent = 12.0,
                minimumPaymentMinor = 5_000L,
            )
        )
        val paidPlan = DebtPlannerEngine.simulate(paidOff, DebtStrategy.AVALANCHE, 0L, start)
        assertEquals(0, paidPlan.monthsToPayoff)
        assertEquals(100, paidPlan.progressPercent)
        assertTrue(paidPlan.milestones.all { it.reached })
    }
}
