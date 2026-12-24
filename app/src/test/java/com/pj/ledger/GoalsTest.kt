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

    @Test fun calendarDatesAreAnchoredAndNeverDoubleCountTodaysReceipt() {
        val dated = goal.copy(firstDepositDay = date.toEpochDay())
        val feb = LocalDate.of(2026, 2, 28)
        val march = LocalDate.of(2026, 3, 31)
        assertEquals(date, dated.nextDeposit(null))
        assertEquals(feb, dated.nextDeposit(date.toEpochDay()))
        assertEquals(march, dated.nextDeposit(feb.toEpochDay()))
        assertEquals(feb, progress(dated).completion)
        val confirmed = GoalProgress(dated.copy(saved = 60), NetWorth(emptyList(), emptyList(), null), date, date.toEpochDay())
        assertEquals(60L, confirmed.projectedThrough(date))
        assertEquals(110L, confirmed.projectedThrough(feb))
        assertEquals(feb, confirmed.completion)
        assertNull(goal.nextDeposit(null))
        assertNull(dated.copy(contribution = 0).nextDeposit(null))
        assertEquals(date.plusWeeks(4), dated.copy(frequency = Frequency.FORTNIGHTLY, interval = 2).nextDeposit(date.toEpochDay()))
    }

    @Test fun scheduledBillsRespectTheWindowAndMissingValues() {
        val bill = Expense("b", "Example", "Other", null, Frequency.WEEKLY,
            startDay = date.minusWeeks(5).toEpochDay(), endDay = date.plusWeeks(1).toEpochDay())
        val due = upcomingBills(listOf(bill, bill.copy(id="p", paused=true),
            bill.copy(id="u", startDay=null), bill.copy(id="old", endDay=date.minusDays(1).toEpochDay())), emptyList(), date)
        assertEquals(listOf(date, date.plusWeeks(1)), due.map { it.due })
        assertNull(due.first().expense.cents)
        assertEquals(5, upcomingBills(listOf(bill.copy(endDay=null)), emptyList(), date).size)
    }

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
