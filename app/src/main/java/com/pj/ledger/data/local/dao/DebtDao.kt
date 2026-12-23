package com.pj.ledger.data.local.dao

import androidx.room.*
import com.pj.ledger.data.local.entity.Debt
import kotlinx.coroutines.flow.Flow

@Dao
interface DebtDao {
    @Query("SELECT * FROM debts ORDER BY name COLLATE NOCASE, id")
    fun observe(): Flow<List<Debt>>

    @Query("""SELECT EXISTS(SELECT 1 FROM recurring_expenses WHERE id = :expenseId)
        AND NOT EXISTS(SELECT 1 FROM debts WHERE expenseId = :expenseId AND id != :debtId)""")
    suspend fun available(expenseId: String, debtId: String): Boolean

    @Upsert suspend fun write(debt: Debt)

    @Query("SELECT EXISTS(SELECT 1 FROM assets WHERE mortgageId = :id)")
    suspend fun linked(id: String): Boolean

    @Transaction
    suspend fun save(debt: Debt) {
        require(debt.kind == com.pj.ledger.data.local.entity.DebtKind.MORTGAGE || !linked(debt.id)) {
            "Unlink the property in Net Worth before changing the mortgage type."
        }
        debt.expenseId?.let {
            require(available(it, debt.id)) { "This expense is no longer available. Choose another link." }
        }
        write(debt)
    }

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun remove(id: String)

    @Transaction
    suspend fun delete(id: String) {
        require(!linked(id)) { "Unlink the property in Net Worth before deleting its mortgage." }
        remove(id)
    }

    @Query("UPDATE payroll_settings SET loanBalance = :balance, voluntary = :voluntary WHERE id = 1")
    suspend fun updateLoan(balance: Long?, voluntary: Long): Int
}
