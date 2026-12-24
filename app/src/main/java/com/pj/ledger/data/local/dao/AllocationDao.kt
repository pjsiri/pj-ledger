package com.pj.ledger.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.Transaction
import com.pj.ledger.data.local.entity.Goal
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.data.local.entity.AllocationPlan
import kotlinx.coroutines.flow.Flow

@Dao
interface AllocationDao {
    @Query("SELECT * FROM allocation_plan WHERE id = 1")
    fun observe(): Flow<AllocationPlan?>

    @Upsert suspend fun save(plan: AllocationPlan)

    @Query("UPDATE goals SET contribution = :amount, frequency = :frequency, interval = :periods, firstDepositDay = :firstDay WHERE id = :id")
    suspend fun updateContribution(id: String, amount: Long, frequency: Frequency, periods: Int, firstDay: Long?): Int

    @Transaction
    suspend fun saveContributions(plan: AllocationPlan, changed: List<Goal>) {
        save(plan)
        for (goal in changed) {
            check(updateContribution(goal.id, goal.contribution, goal.frequency, goal.interval, goal.firstDepositDay) == 1)
        }
    }
}
