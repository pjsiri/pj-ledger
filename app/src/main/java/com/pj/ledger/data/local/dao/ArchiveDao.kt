package com.pj.ledger.data.local.dao

import androidx.room.*
import com.pj.ledger.data.local.entity.*

@Dao
interface ArchiveDao {
    @Query("SELECT * FROM goal_deposits ORDER BY id")
    suspend fun deposits(): List<GoalDeposit>
    @Query("DELETE FROM goal_deposits")
    suspend fun clearDeposits()
    @Insert suspend fun insertDeposits(rows: List<GoalDeposit>)

    @Query("SELECT * FROM employment ORDER BY id")
    suspend fun jobs(): List<Employment>
    @Query("DELETE FROM employment")
    suspend fun clearEmployment()
    @Insert suspend fun insertEmployment(rows: List<Employment>)

    @Query("SELECT * FROM payroll_settings ORDER BY id")
    suspend fun payroll(): List<PayrollSettings>
    @Query("DELETE FROM payroll_settings")
    suspend fun clearPayrollSettings()
    @Insert suspend fun insertPayrollSettings(rows: List<PayrollSettings>)

    @Query("SELECT * FROM leave_grants ORDER BY id")
    suspend fun leave(): List<LeaveGrant>
    @Query("DELETE FROM leave_grants")
    suspend fun clearLeaveGrant()
    @Insert suspend fun insertLeaveGrant(rows: List<LeaveGrant>)

    @Query("SELECT * FROM leave_cadences ORDER BY id")
    suspend fun cadences(): List<LeaveCadence>
    @Query("DELETE FROM leave_cadences")
    suspend fun clearLeaveCadence()
    @Insert suspend fun insertLeaveCadence(rows: List<LeaveCadence>)

    @Query("SELECT * FROM non_taxable_income ORDER BY id")
    suspend fun income(): List<IncomeEntity>
    @Query("DELETE FROM non_taxable_income")
    suspend fun clearIncomeEntity()
    @Insert suspend fun insertIncomeEntity(rows: List<IncomeEntity>)

    @Query("SELECT * FROM custom_expense_categories ORDER BY name")
    suspend fun categories(): List<ExpenseCategory>
    @Query("DELETE FROM custom_expense_categories")
    suspend fun clearExpenseCategory()
    @Insert suspend fun insertExpenseCategory(rows: List<ExpenseCategory>)

    @Query("SELECT * FROM recurring_expenses ORDER BY id")
    suspend fun expenses(): List<Expense>
    @Query("DELETE FROM recurring_expenses")
    suspend fun clearExpense()
    @Insert suspend fun insertExpense(rows: List<Expense>)

    @Query("SELECT * FROM allocation_plan ORDER BY id")
    suspend fun allocations(): List<AllocationPlan>
    @Query("DELETE FROM allocation_plan")
    suspend fun clearAllocationPlan()
    @Insert suspend fun insertAllocationPlan(rows: List<AllocationPlan>)

    @Query("SELECT * FROM debts ORDER BY id")
    suspend fun debts(): List<Debt>
    @Query("DELETE FROM debts")
    suspend fun clearDebt()
    @Insert suspend fun insertDebt(rows: List<Debt>)

    @Query("SELECT * FROM assets ORDER BY id")
    suspend fun assets(): List<Asset>
    @Query("DELETE FROM assets")
    suspend fun clearAsset()
    @Insert suspend fun insertAsset(rows: List<Asset>)

    @Query("SELECT * FROM worth_snapshots ORDER BY month")
    suspend fun history(): List<WorthSnapshot>
    @Query("DELETE FROM worth_snapshots")
    suspend fun clearWorthSnapshot()
    @Insert suspend fun insertWorthSnapshot(rows: List<WorthSnapshot>)

    @Query("SELECT * FROM goals ORDER BY id")
    suspend fun goals(): List<Goal>
    @Query("DELETE FROM goals")
    suspend fun clearGoal()
    @Insert suspend fun insertGoal(rows: List<Goal>)

    @Query("SELECT * FROM scenarios ORDER BY id")
    suspend fun scenarios(): List<Scenario>
    @Query("DELETE FROM scenarios")
    suspend fun clearScenario()
    @Insert suspend fun insertScenario(rows: List<Scenario>)
}
