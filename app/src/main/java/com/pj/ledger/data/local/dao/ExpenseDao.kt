package com.pj.ledger.data.local.dao

import androidx.room.*
import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.data.local.entity.ExpenseCategory
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ExpenseDao {
    @Query("SELECT * FROM recurring_expenses ORDER BY name COLLATE NOCASE, id")
    abstract fun expenses(): Flow<List<Expense>>

    @Query("SELECT name FROM custom_expense_categories ORDER BY name COLLATE NOCASE")
    abstract fun categories(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun addCategory(category: ExpenseCategory)

    @Upsert protected abstract suspend fun write(expense: Expense)

    @Transaction
    open suspend fun save(expense: Expense, custom: Boolean) {
        if (custom) addCategory(ExpenseCategory(expense.category))
        write(expense)
    }

    @Query("UPDATE recurring_expenses SET paused = :paused WHERE id = :id")
    abstract suspend fun setPaused(id: String, paused: Boolean)

    @Query("DELETE FROM recurring_expenses WHERE id = :id")
    abstract suspend fun delete(id: String)
}
