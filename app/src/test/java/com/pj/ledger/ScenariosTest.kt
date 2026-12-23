package com.pj.ledger

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ScenariosTest {
    private val date = LocalDate.of(2026, 12, 24)
    private val day = date.toEpochDay()
    private val job = Employment("j", "Demo", "Role", "2024-01", null, 8_000_000)
    private val grant = LeaveGrant("l", "Demo", "2025-01-01", 3, true, paidDays = 1,
        paidDate = "2026-09-01", paidCents = 10000)
    private val jobs = EmploymentRecords(listOf(job), PayrollSettings(loanBalance = 50000, dailyOverride = 20000),
        listOf(grant), emptyList())
    private val benefit = RecurringIncome("i", "Demo", 10000, Frequency.MONTHLY, IncomeStatus.PROPOSED)
    private val cost = Expense("e", "Demo", "Gym", 4000, Frequency.MONTHLY)
    private val asset = Asset("a", "Demo", AssetKind.KIWISAVER, 80000, false)
    private val loan = Debt("d", "Demo", DebtKind.MORTGAGE, 100000, null, 500, 1000, 0,
        Frequency.MONTHLY, day, null, null, null, true, false, null)
    private val plan = OverviewInputs(jobs, listOf(benefit), listOf(cost), AllocationPlan(100, 200))
    private val inputs = ScenarioInputs(plan, listOf(cost), NetWorth(listOf(asset), listOf(loan), 50000))
    private fun change(kind: Change, value: Long? = null, source: String? = null) =
        Scenario(kind.name, "Demo", kind, day, value, source)

    @Test fun combinesWithoutDuplicatingOrChangingBaseline() {
        val confirm = change(Change.INCOME, source = "i")
        val pair = inputs.compare(date, listOf(confirm, confirm, change(Change.RAISE, 500),
            change(Change.COST, 2000, "e"), change(Change.STUDENT), change(Change.INVEST, 800),
            change(Change.KIWISAVER, 400), change(Change.LEAVE, source = "l")))
        val flow = pair.proposed.flow
        assertEquals(8_400_000L, flow.income.current?.salary)
        assertEquals(50000L, flow.income.pay?.cashOut)
        assertEquals(10000L, flow.income.confirmed?.monthlyCents())
        assertEquals(2000L, flow.spending?.monthlyCents())
        assertEquals(0L, flow.income.pay?.compulsory)
        assertEquals(400, flow.income.choices?.employeeBps)
        assertEquals(800L, flow.investments?.monthlyCents())
        assertEquals(0L, pair.baseline.flow.income.confirmed?.monthlyCents())
        assertEquals(10000L, pair.baseline.flow.income.pay?.cashOut)
        assertEquals(jobs, plan.employment)
        assertEquals(IncomeStatus.PROPOSED, plan.other.single().status)
        assertEquals(4000L, plan.bills.single().cents)
    }

    @Test fun delayedAndCompetingChanges() {
        val delayed = change(Change.SALARY, 9000000).copy(effectiveDay = day + 1)
        assertEquals(0, inputs.compare(date, listOf(delayed)).applied)
        assertEquals(9000000L, inputs.compare(date.plusDays(1), listOf(delayed)).proposed.flow.income.current?.salary)
        assertThrows(IllegalArgumentException::class.java) {
            inputs.compare(date.plusDays(1), listOf(delayed, change(Change.RAISE, 100)))
        }
        assertNull(inputs.compare(date.plusYears(1), listOf(delayed)).proposed.flow.income.pay)
    }

    @Test fun withdrawalOffsetsBorrowingOnceAndUsesOnePayment() {
        val deposit = change(Change.WITHDRAW, 30000, "d").copy(kiwiAsset = "a")
        val pair = inputs.compare(date, listOf(deposit, change(Change.PURCHASE, source = "d"),
            change(Change.PAYMENT, 2000, "d"), change(Change.RATE, 0, "d")))
        assertEquals(120000L, pair.proposed.remaining)
        assertEquals(50000L, pair.proposed.kiwi)
        assertEquals(6000L, pair.proposed.flow.spending?.monthlyCents())
        assertEquals(date.plusMonths(34).toString(), pair.proposed.payoff["d"])
        assertEquals(80000L, pair.baseline.kiwi)
        assertEquals(50000L, pair.baseline.remaining)
        assertEquals(100000L, inputs.worth.debts.single().balance)
        assertThrows(IllegalArgumentException::class.java) {
            inputs.compare(date, listOf(deposit.copy(value = 80001)))
        }
    }
}
