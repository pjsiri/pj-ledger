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
    // No explicit plan means zero additional targets. Existing goal commitments still apply.
    private val activeGoals = goals.filter { (it.firstDepositDay ?: Long.MIN_VALUE) <= income.today.toEpochDay() }
    val investments = activeGoals.allocation(true, allocations?.investments ?: 0L)
    val cash = activeGoals.allocation(false, allocations?.cash ?: 0L)
    val spending = expenses.total.complete
    val savings = income.net?.let { net -> spending?.let { net - it } }
    val savingsRate = income.net?.let { savings?.percentageOf(it) }
    val unallocated = savings?.minus(investments + cash)
    val beforeMissingCosts = if (spending == null) income.net?.minus(expenses.total.known) else null
    // Preview only. Downstream financial calculations still require complete expenses.
    val indicativeRate = income.net?.let { beforeMissingCosts?.percentageOf(it) }
}

/** Sum exact monthly averages before rounding. These are flows, never changes to stored assets.
 * Missing costs make every subsequent total provisional. Missing income breaks the cumulative total.
 */
internal data class SavingsProjection(
    val saved: AnnualRate? = AnnualRate.ZERO,
    val investments: AnnualRate = AnnualRate.ZERO,
    val cash: AnnualRate = AnnualRate.ZERO,
    val provisional: Boolean = false
) {
    val free = saved?.minus(investments + cash)
}

internal fun List<CashFlow>.projectSavings() = runningFold(SavingsProjection()) { previous, month ->
    val available = month.savings ?: month.beforeMissingCosts
    SavingsProjection(
        previous.saved?.let { total -> available?.let { total + it } },
        previous.investments + month.investments,
        previous.cash + month.cash,
        previous.provisional || month.spending == null
    )
}.drop(1)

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
