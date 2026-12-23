package com.pj.ledger.data.local.dao

import androidx.room.*
import com.pj.ledger.data.local.entity.Goal
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY name COLLATE NOCASE, id")
    fun observe(): Flow<List<Goal>>

    @Query("SELECT EXISTS(SELECT 1 FROM goals WHERE assetId = :asset)")
    suspend fun linked(asset: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM goals WHERE assetId = :asset AND id != :id)")
    suspend fun usedByAnother(asset: String, id: String): Boolean

    @Upsert suspend fun write(goal: Goal)

    @Transaction
    suspend fun save(goal: Goal) {
        goal.assetId?.let {
            require(!usedByAnother(it, goal.id)) { "Another goal already uses this asset." }
        }
        write(goal)
    }
    @Delete suspend fun remove(goal: Goal)
}
