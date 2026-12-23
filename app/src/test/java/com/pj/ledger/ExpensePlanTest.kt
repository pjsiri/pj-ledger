package com.pj.ledger

import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.domain.calculator.expensePlanOn
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.expenses.ExpenseDraft
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ExpensePlanTest {
    private val date = LocalDate.of(2028, 2, 29)
    private val day = date.toEpochDay()
    private val bill = Expense("test", "Example", "Water", 100, Frequency.MONTHLY)

    @Test fun onlyActiveDatesCountIncludingBothEndpoints() {
        val rows = listOf(bill.copy(startDay = day, endDay = day),
            bill.copy(id = "paused", paused = true, cents = null),
            bill.copy(id = "future", startDay = day + 1, category = "Future"),
            bill.copy(id = "past", endDay = day - 1, category = "Past"))
        val plan = rows.expensePlanOn(date)
        assertEquals(setOf("Water"), plan.byCategory.keys)
        assertEquals(100L, plan.total.complete!!.monthlyCents())
    }

    @Test fun incompleteAmountsNeverBecomeFree() {
        val plan = listOf(bill, bill.copy(id = "unknown", cents = null),
            bill.copy(id = "free", category = "Other", cents = 0)).expensePlanOn(date)
        assertNull(plan.total.complete)
        assertEquals(1, plan.byCategory.getValue("Water").missing)
        assertEquals(1200L, plan.total.known.yearlyCents())
        assertEquals(0L, plan.byCategory.getValue("Other").complete!!.yearlyCents())
    }

    @Test fun combineBeforeRounding() {
        val rows = (1..3).map { bill.copy(id = it.toString(), category = "Group $it",
            frequency = Frequency.WEEKLY, interval = 6, cents = 1) }
        val total = rows.expensePlanOn(date).total.complete!!
        assertEquals(26L, total.yearlyCents())
        assertEquals(2L, total.monthlyCents())
    }

    @Test fun fullMortgageIsOneExpense() {
        val mortgage = bill.copy(category = "Mortgage", frequency = Frequency.FORTNIGHTLY)
        assertEquals(2600L, listOf(mortgage).expensePlanOn(date).total.complete!!.yearlyCents())
    }

    @Test fun editorPreservesUnknownAndRejectsInvalidValues() {
        val draft = ExpenseDraft(bill)
        for (invalid in listOf("-1", "1.123", "NaN", "1e8")) {
            draft.amount = invalid
            assertThrows(IllegalArgumentException::class.java) { draft.record() }
        }
        draft.amount = ""
        assertNull(draft.record().cents)
        draft.amount = "0.00"
        assertEquals(0L, draft.record().cents!!)
        draft.interval = "0"
        assertThrows(IllegalArgumentException::class.java) { draft.record() }
        draft.interval = "1"
        draft.start = "2028-02-29"
        draft.end = "2028-02-28"
        assertThrows(IllegalArgumentException::class.java) { draft.record() }
    }
}
