package com.pj.ledger

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class RepaymentTest {
    private val date = LocalDate.of(2026, 5, 31)
    private val debt = Debt("x", "Example", DebtKind.MORTGAGE, 10000, 10000,
        1200, 6000, 0, Frequency.MONTHLY, date.toEpochDay(), 12, null, null,
        proposed = false, inPlan = true, expenseId = null)

    @Test fun interestAndPartialFinalPayment() {
        val plan = debt.project()
        assertEquals(ProjectionStop.PAID, plan.stop)
        assertEquals(141L, plan.totalInterest!!)
        assertEquals(5900L, plan.rows.first().principal)
        assertEquals(4141L, plan.rows.last().paid)
        assertEquals(0L, plan.rows.last().remaining)
        assertEquals(LocalDate.of(2026, 6, 30), plan.payoff)
        assertEquals(debt.balance, plan.rows.sumOf { it.principal })
    }

    @Test fun extraAndClearedDebt() {
        assertTrue(debt.copy(balance = 0).project().rows.isEmpty())
        val payment = debt.copy(extra = 8000).project().rows.single()
        assertEquals(10100L, payment.paid)
        assertEquals(10000L, payment.principal)
        assertEquals(0L, payment.remaining)
    }

    @Test fun fixedExpiryChangesNextPaymentInterest() {
        val plan = debt.copy(expiry = date.toEpochDay(), nextRateBps = 0).project()
        assertEquals(100L, plan.totalInterest!!)
        assertEquals(4100L, plan.rows.last().paid)
        assertEquals(100L, plan.rows.first().interest)
    }

    @Test fun insufficientAndLimitAreNotPayoff() {
        val failed = debt.copy(payment = 100).project()
        assertEquals(ProjectionStop.INSUFFICIENT, failed.stop)
        assertNull(failed.totalInterest)
        assertNull(failed.payoff)
        assertEquals(ProjectionStop.LIMIT, debt.copy(rateBps = 0, payment = 1).project().stop)
    }

    @Test fun datesRemainAnchoredAcrossShortMonths() {
        val loan = debt.copy(payment = 4000, rateBps = 0)
        assertEquals(LocalDate.of(2026, 7, 31), loan.project().payoff)
        assertEquals(date.plusWeeks(4), loan.copy(frequency = Frequency.FORTNIGHTLY).project().payoff)
        assertEquals(date.plusWeeks(2), loan.copy(frequency = Frequency.WEEKLY).project().payoff)
        assertEquals(date.plusMonths(6), loan.copy(frequency = Frequency.QUARTERLY).project().payoff)
        assertEquals(date.plusYears(2), loan.copy(frequency = Frequency.YEARLY).project().payoff)
    }

    @Test fun proposedAndLinkedPaymentsRemainSeparateFromOwnership() {
        val manual = listOf(Expense("bill", "Example", "Mortgage", 5000, Frequency.MONTHLY))
        val linked = debt.copy(expenseId = "bill", proposed = true, extra = 300)
        fun amount(day: LocalDate, record: Debt) = plannedExpenses(manual, listOf(record))
            .expensePlanOn(day).total.complete!!.monthlyCents()
        assertEquals(0L, amount(date.minusDays(1), linked))
        assertEquals(6300L, amount(date, linked))
        assertEquals(0L, amount(date, linked.copy(balance = 0)))
        assertEquals(manual, plannedExpenses(manual, emptyList()))
        assertTrue(plannedExpenses(emptyList(), listOf(debt.copy(inPlan = false))).isEmpty())
    }

    @Test fun studentLoanStopsAndDoesNotChangeActuals() {
        val job = Employment("test", "Example", "Role", "2026-01", null, 2512800)
        val settings = PayrollSettings(loanBalance = 1250, voluntary = 6000)
        val jobs = EmploymentRecords(listOf(job), settings, emptyList(), emptyList())
        val loan = jobs.studentProjection(date)!!
        assertEquals(1000L, loan.compulsory)
        assertEquals(250L, loan.voluntary)
        assertEquals(0L, loan.after(1))
        assertEquals(date.plusMonths(1), loan.payoff)
        val outlook = OverviewInputs(jobs, emptyList(), emptyList(), null).outlook(date)
        assertEquals(0L, outlook[1].income.pay!!.compulsory)
        assertEquals(0L, outlook[1].income.pay!!.additional)
        assertEquals(1250L, settings.loanBalance!!)
        assertNotNull(jobs.studentProjection(LocalDate.of(2028, 1, 1)))
        assertNull(jobs.studentProjection(LocalDate.of(2028, 4, 1)))
    }
}
