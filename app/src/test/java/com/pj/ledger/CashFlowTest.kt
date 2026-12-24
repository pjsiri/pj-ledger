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

    @Test fun overtimeAndCashoutsAreOptionalAndCountedOnce() {
        val role = job.copy(salary = 5200000, weeklyHours = "40", extras = 1000)
        assertNull(role.overtimeCents())
        assertNull(role.paidLeave(emptyList(), day))
        val extra = role.copy(overtimeHours = "2.5")
        assertEquals(9375L, extra.overtimeCents())
        assertEquals(11250L, extra.copy(hourly = 3000).overtimeCents())
        assertEquals(0L, job.copy(overtimeHours = "0").overtimeCents())
        assertThrows(IllegalArgumentException::class.java) { job.copy(overtimeHours = "1") }
        val grants = listOf(LeaveGrant("a", "Test", "2025-01-01", 2, true, paidDays = 1,
            paidDate = "2026-07-01", paidCents = 8000))
        assertNull(extra.copy(end = "2026-06").paidLeave(grants, day))
        assertNull(extra.paidLeave(grants, LocalDate.of(2027, 4, 1)))
        assertEquals(5218375L, extra.totalCompensation(grants, day).yearlyCents())
        assertEquals(5218375L, requireNotNull(PayrollRules.on(day)).estimate(extra, PayrollSettings(), grants, day).taxable)
    }

    @Test fun splitLegacyEmployerWithoutReplacingEditedTitles() {
        val legacy = job.copy(employer = "Example-Co – Senior Engineer", title = "Role unspecified")
        val split = legacy.withRoleFields()
        assertEquals("Example-Co", split.employer)
        assertEquals("Senior Engineer", split.title)
        assertEquals(split, split.withRoleFields())
        for (separator in listOf("\u00A0—\u00A0", " ‑ ", " • ", " · ", "·")) {
            val combined = legacy.copy(employer = "Example-Co" + separator + "Senior Engineer")
            assertEquals(split, combined.withRoleFields())
            val editor = com.pj.ledger.ui.income.IncomeEditor.job(combined)
            assertEquals("Example-Co", editor.fields[0].text)
            assertEquals("Senior Engineer", editor.fields[1].text)
        }
        assertEquals(job, job.withRoleFields())
        assertEquals(legacy.copy(title = "Lead"), legacy.copy(title = "Lead").withRoleFields())
        assertEquals("Engineer", legacy.copy(employer = "Company - Engineer").withRoleFields().title)
    }

    @Test fun outlookAccumulatesActualRatesAndKeepsMissingMonthsProvisional() {
        val rows = inputs.outlook(day)
        val end = rows.projectSavings().last()
        assertEquals(48000L, end.saved?.monthlyCents())
        assertEquals(12000L, end.investments.monthlyCents())
        assertEquals(6000L, end.cash.monthlyCents())
        assertEquals(30000L, end.free?.monthlyCents())
        val incomplete = inputs.copy(bills = listOf(expense, expense.copy(id = "x", cents = null))).outlook(day).first()
        assertNull(incomplete.savingsRate)
        assertEquals("40.0", incomplete.indicativeRate?.toPlainString())
        val mixed = listOf(incomplete, rows.first()).projectSavings().last()
        assertTrue(mixed.provisional)
        assertEquals(8000L, mixed.saved?.monthlyCents())
        val noIncome = inputs.copy(employment = jobs.copy(settings = null)).outlook(day).first()
        assertNull(listOf(noIncome, rows.first()).projectSavings().last().free)
        val short = inputs.copy(allocations = AllocationPlan(5000, 0)).outlook(day).projectSavings()
        assertEquals(-12000L, short.last().free?.monthlyCents())
    }

    @Test fun allocationsOnlyReduceAvailableSavings() {
        val now = inputs.copy(other = listOf(extra, extra.copy(id = "p", status = IncomeStatus.PROPOSED)))
            .outlook(day).first()
        assertEquals(120000L, now.income.net!!.yearlyCents())
        assertEquals(4000L, now.savings!!.monthlyCents())
        assertEquals("40.0", now.savingsRate!!.toPlainString())
        assertEquals(30000L, now.unallocated!!.yearlyCents())
        val initial = inputs.copy(allocations = null).outlook(day).first()
        assertEquals(4000L, initial.unallocated?.monthlyCents())
        val earmarked = inputs.copy(allocations = null,
            goals = listOf(Goal("g", "Emergency fund", 20000, 0, 700, Frequency.MONTHLY))).outlook(day).first()
        assertEquals(3300L, earmarked.unallocated?.monthlyCents())
    }

    @Test fun missingAndZeroStayDistinct() {
        val incomplete = inputs.copy(bills = listOf(expense.copy(cents = null))).outlook(day).first()
        assertNull(incomplete.savings)
        assertEquals(10000L, incomplete.beforeMissingCosts?.monthlyCents())
        assertEquals("a", incomplete.expenses.missingRows.single().id)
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
        assertTrue(months.all { it.savings != null })
        assertEquals(4000L, months[4].savings?.monthlyCents())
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
