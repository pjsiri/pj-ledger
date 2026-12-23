package com.pj.ledger.data.repository

import com.pj.ledger.data.local.dao.ExpenseDao
import com.pj.ledger.data.local.entity.Expense
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import com.pj.ledger.data.local.entity.Debt
import com.pj.ledger.data.local.entity.plannedExpenses

private val defaults = listOf(
    "Housing", "Mortgage", "Food and dining", "Groceries", "Transport", "Petrol",
    "Insurance", "Electricity", "Water", "Broadband", "Health and fitness", "Gym",
    "Subscriptions", "Entertainment", "Shopping", "Other"
)

class ExpenseRepository(private val dao: ExpenseDao, debts: Flow<List<Debt>> = flowOf(emptyList())) {
    val records = combine(dao.expenses(), debts, ::plannedExpenses)
    val categories = dao.categories().map { defaults + it }

    suspend fun save(expense: Expense) {
        val input = expense.category.trim()
        val name = categories.first().firstOrNull { it.equals(input, ignoreCase = true) } ?: input
        dao.save(expense.copy(category = name), custom = name !in defaults)
    }

    suspend fun setPaused(id: String, paused: Boolean) = dao.setPaused(id, paused)
    suspend fun delete(id: String) = dao.delete(id)
}
