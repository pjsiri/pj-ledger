package com.pj.ledger.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.pj.ledger.data.local.entity.AllocationPlan
import kotlinx.coroutines.flow.Flow

@Dao
interface AllocationDao {
    @Query("SELECT * FROM allocation_plan WHERE id = 1")
    fun observe(): Flow<AllocationPlan?>

    @Upsert suspend fun save(plan: AllocationPlan)
}
