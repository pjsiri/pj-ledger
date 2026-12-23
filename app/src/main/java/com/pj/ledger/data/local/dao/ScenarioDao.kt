package com.pj.ledger.data.local.dao

import androidx.room.*
import com.pj.ledger.data.local.entity.Scenario
import kotlinx.coroutines.flow.Flow

@Dao
interface ScenarioDao {
    @Query("SELECT * FROM scenarios ORDER BY name COLLATE NOCASE, id")
    fun observe(): Flow<List<Scenario>>

    @Upsert suspend fun save(scenario: Scenario)
    @Delete suspend fun remove(scenario: Scenario)
}
