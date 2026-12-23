package com.pj.ledger.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.pj.ledger.data.local.entity.IncomeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IncomeDao {
    @Query("SELECT * FROM non_taxable_income ORDER BY name COLLATE NOCASE, id")
    fun observeAll(): Flow<List<IncomeEntity>>

    @Upsert
    suspend fun save(record: IncomeEntity)

    @Query("DELETE FROM non_taxable_income WHERE id = :id")
    suspend fun delete(id: String)
}
