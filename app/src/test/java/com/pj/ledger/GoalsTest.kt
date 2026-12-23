package com.pj.ledger

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class GoalsTest {
    private val date = LocalDate.of(2026, 1, 31)
    private val goal = Goal("g", "Buffer", 100, 10, 50, Frequency.MONTHLY)
    private val asset = Asset("a", "Savings", AssetKind.SAVINGS, 55, false)
    private fun progress(g: Goal, a: Asset = asset) =
        GoalProgress(g, NetWorth(listOf(a), emptyList(), null), date)

    @Test fun estimatesFinalPartialContributionWithAnchoredDates() {
        assertEquals(LocalDate.of(2026, 3, 31), progress(goal).completion)
        assertEquals(date.plusWeeks(12), progress(goal.copy(frequency = Frequency.WEEKLY, interval = 6)).completion)
        assertNull(progress(goal.copy(contribution = 0)).completion)
        assertEquals(date, progress(goal.copy(saved = 150)).completion)
        assertNull(progress(goal.copy(target = Long.MAX_VALUE, contribution = 1)).completion)
    }

    @Test fun linkedBalanceTracksAssetAndPreservesUnknowns() {
        val linked = goal.copy(saved = null, assetId = "a")
        assertEquals(45L, progress(linked).remaining)
        assertEquals("55.0", progress(linked).percent.toString())
        assertNull(progress(linked, asset.copy(cents = null)).balance)
        assertNull(progress(linked, asset.copy(kind = AssetKind.PROPERTY)).completion)
        assertEquals(55L, asset.cents)
    }

    @Test fun usesHigherOfBudgetAndCombinedGoalRatePerBucket() {
        val rows = listOf(goal, goal.copy(id = "b", frequency = Frequency.WEEKLY, interval = 3),
            goal.copy(id = "c", investment = true))
        assertEquals(1467L, rows.allocation(false, 100).yearlyCents())
        assertEquals(100L, rows.allocation(true, 100).monthlyCents())
    }
}
