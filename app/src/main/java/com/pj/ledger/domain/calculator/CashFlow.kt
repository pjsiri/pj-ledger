package com.pj.ledger.domain.calculator

import com.pj.ledger.data.local.entity.AllocationPlan
import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.data.local.entity.Goal
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.domain.model.RecurringIncome
import java.time.LocalDate
import java.time.YearMonth

data class IncomeState(
    val employment: EmploymentRecords,
    val other: List<RecurringIncome>,
    val today: LocalDate
) {
    val month = YearMonth.from(today).toString()
    val current = employment.jobs.singleOrNull { it.active(month) }
    val rules = PayrollRules.on(today)
    val choices = employment.settings
    val pay = if (rules != null && current != null && choices != null)
        rules.estimate(current, choices, employment.grants, today) else null
    val confirmed = other.incomeRateOn(today)
    val potential = other.incomeRateOn(today, includeProposed = true)
    val net = pay?.let { p ->
        confirmed?.plus(AnnualRate.of(p.takeHome, Frequency.YEARLY))
    }
}

data class CashFlow(
    val income: IncomeState,
    val expenses: ExpensePlan,
    val allocations: AllocationPlan?,
    val goals: List<Goal> = emptyList()
) {
    val investments = allocations?.let { goals.allocation(true, it.investments) }
    val cash = allocations?.let { goals.allocation(false, it.cash) }
    val spending = expenses.total.complete
    val savings = income.net?.let { net -> spending?.let { net - it } }
    val savingsRate = income.net?.let { savings?.percentageOf(it) }
    val unallocated = if (investments != null && cash != null) savings?.minus(investments + cash) else null
}

data class OverviewInputs(
    val employment: EmploymentRecords,
    val other: List<RecurringIncome>,
    val bills: List<Expense>,
    val allocations: AllocationPlan?,
    val goals: List<Goal> = emptyList()
) {
    /** Monthly snapshots of run rates. Roll forward a separate student balance at monthly intervals.
     * Past paid leave is included in the current year estimate only, never repeated as future pay.
     */
    fun outlook(today: LocalDate): List<CashFlow> {
        var recurring = employment.copy(grants = emptyList())
        return List(12) { offset ->
            val date = today.plusMonths(offset.toLong())
            val income = IncomeState(if (offset == 0) employment else recurring, other, date)
            recurring.studentProjection(date)?.let { loan ->
                recurring = recurring.copy(settings = recurring.settings?.copy(loanBalance = loan.after(1)))
            }
            CashFlow(income, bills.expensePlanOn(date), allocations, goals)
        }
    }
}
