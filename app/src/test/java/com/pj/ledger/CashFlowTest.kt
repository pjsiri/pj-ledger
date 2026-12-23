package com.pj.ledger

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CashFlowTest {
    private val day = LocalDate.of(2026, 12, 31)
    private val job = Employment("id", "Example", "Role", "2026-01", null, 0)
    private val jobs = EmploymentRecords(listOf(job), PayrollSettings(), emptyList(), emptyList())
    private val extra = RecurringIncome("x", "Example", 10000, Frequency.MONTHLY, IncomeStatus.CONFIRMED)
    private val expense = Expense("a", "Example", "Other", 6000, Frequency.MONTHLY)
    private val inputs = OverviewInputs(jobs, listOf(extra), listOf(expense), AllocationPlan(1000, 500))

    @Test fun allocationsOnlyReduceAvailableSavings() {
        val now = inputs.copy(other = listOf(extra, extra.copy(id = "p", status = IncomeStatus.PROPOSED)))
            .outlook(day).first()
        assertEquals(120000L, now.income.net!!.yearlyCents())
        assertEquals(4000L, now.savings!!.monthlyCents())
        assertEquals("40.0", now.savingsRate!!.toPlainString())
        assertEquals(30000L, now.unallocated!!.yearlyCents())
        assertNull(inputs.copy(allocations = null).outlook(day).first().unallocated)
    }

    @Test fun missingAndZeroStayDistinct() {
        val incomplete = inputs.copy(bills = listOf(expense.copy(cents = null))).outlook(day).first()
        assertNull(incomplete.savings)
        assertNull(incomplete.unallocated)
        assertNull(inputs.copy(other = listOf(extra.copy(cents = null))).outlook(day).first().income.net)
        val zero = inputs.copy(other = emptyList()).outlook(day).first()
        assertNull(zero.savingsRate)
        assertEquals(-6000L, zero.savings!!.monthlyCents())
        assertEquals("100.0", inputs.copy(bills = emptyList()).outlook(day).first().savingsRate!!.toPlainString())
    }

    @Test fun exactSavingsBeforeRounding() {
        val tiny = inputs.copy(other = listOf(extra.copy(cents = 7, frequency = Frequency.YEARLY)),
            bills = listOf(expense.copy(cents = 6, frequency = Frequency.YEARLY))).outlook(day).first()
        assertEquals(0L, tiny.savings!!.monthlyCents())
        assertEquals("14.3", tiny.savingsRate!!.toPlainString())
    }

    @Test fun datedChangesAndTaxYearBoundary() {
        val months = inputs.copy(bills = listOf(expense.copy(startDay = day.plusDays(1).toEpochDay())))
            .outlook(day)
        assertEquals(12, months.size)
        assertEquals(10000L, months.first().savings!!.monthlyCents())
        assertEquals(4000L, months[1].savings!!.monthlyCents())
        assertEquals(LocalDate.of(2027, 2, 28), months[2].income.today)
        assertNotNull(months[3].income.pay)
        assertNull(months[4].income.net)
        assertEquals(6000L, months[4].spending!!.monthlyCents())
    }

    @Test fun paidLeaveDoesNotRecur() {
        val paid = LeaveGrant("paid", "Example", "2025-01-01", 1, true,
            paidDays = 1, paidDate = "2026-10-01", paidCents = 10000)
        val rows = inputs.copy(employment = jobs.copy(grants = listOf(paid))).outlook(day)
        assertEquals(10000L, rows.first().income.pay!!.cashOut)
        assertEquals(0L, rows[1].income.pay!!.cashOut)
    }
}
