package com.pj.ledger.data.repository

import com.pj.ledger.data.local.dao.DebtDao
import com.pj.ledger.data.local.dao.ExpenseDao
import com.pj.ledger.data.local.entity.Debt
import com.pj.ledger.data.local.entity.Expense
import kotlinx.coroutines.flow.combine

data class DebtRecords(val debts: List<Debt>, val expenses: List<Expense>, val jobs: EmploymentRecords)

class DebtRepository(
    private val dao: DebtDao, expenses: ExpenseDao, jobs: EmploymentRepository
) {
    val records = combine(dao.observe(), expenses.expenses(), jobs.records, ::DebtRecords)
    suspend fun save(debt: Debt) = dao.save(debt)
    suspend fun delete(debt: Debt) = dao.delete(debt.id)
    suspend fun updateLoan(balance: Long?, voluntary: Long) {
        require((balance ?: 0) >= 0 && voluntary >= 0 && (balance != null || voluntary == 0L))
        check(dao.updateLoan(balance, voluntary) == 1)
    }
}
