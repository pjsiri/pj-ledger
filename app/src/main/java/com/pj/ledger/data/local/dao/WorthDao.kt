package com.pj.ledger.data.local.dao

import androidx.room.*
import com.pj.ledger.data.local.entity.*

@Dao
interface WorthDao {
    @Query("SELECT * FROM assets ORDER BY name COLLATE NOCASE, id")
    suspend fun assets(): List<Asset>

    @Query("SELECT * FROM debts ORDER BY name COLLATE NOCASE, id")
    suspend fun debts(): List<Debt>

    @Query("SELECT loanBalance FROM payroll_settings WHERE id = 1")
    suspend fun studentBalance(): Long?

    @Query("SELECT * FROM worth_snapshots ORDER BY month")
    suspend fun history(): List<WorthSnapshot>

    @Upsert suspend fun save(asset: Asset)
    @Delete suspend fun remove(asset: Asset)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(snapshot: WorthSnapshot): Long
}
