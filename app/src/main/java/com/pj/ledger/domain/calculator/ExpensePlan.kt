package com.pj.ledger.domain.calculator

import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.data.local.entity.ExpenseStatus
import java.time.LocalDate

fun Expense.rate() = cents?.let { AnnualRate.of(it, frequency, interval) }

data class ExpenseTotal(val known: AnnualRate, val missing: Int) {
    // Consumers such as net savings must not treat a partial subtotal as the full expense.
    val complete: AnnualRate? get() = known.takeIf { missing == 0 }
}

data class ExpensePlan(
    val total: ExpenseTotal,
    val byCategory: Map<String, ExpenseTotal>,
    val missingRows: List<Expense> = emptyList(),
    val activeRows: List<Expense> = emptyList()
)

private fun List<Expense>.subtotal(): ExpenseTotal {
    val known = mapNotNull { it.rate() }
    return ExpenseTotal(known.fold(AnnualRate.ZERO, AnnualRate::plus), size - known.size)
}

/** Current planning rates, not transactions due within a calendar month. */
fun List<Expense>.expensePlanOn(date: LocalDate): ExpensePlan {
    val active = filter { it.statusOn(date) == ExpenseStatus.ACTIVE }
    return ExpensePlan(active.subtotal(), active.groupBy { it.category }.mapValues { it.value.subtotal() },
        active.filter { it.cents == null }, active)
}
