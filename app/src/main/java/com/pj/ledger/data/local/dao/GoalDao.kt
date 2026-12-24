package com.pj.ledger.data.local.dao

import androidx.room.*
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.aucklandToday
import com.pj.ledger.domain.calculator.nextDeposit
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
    @Query("SELECT * FROM goal_deposits ORDER BY recordedDay DESC, dueDay DESC, id")
    fun receipts(): Flow<List<GoalDeposit>>

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun findGoal(id: String): Goal?

    @Query("SELECT MAX(dueDay) FROM goal_deposits WHERE goalId = :id")
    suspend fun lastHandled(id: String): Long?

    @Query("SELECT * FROM assets WHERE id = :id")
    suspend fun findAsset(id: String): Asset?

    @Query("UPDATE assets SET cents = :balance WHERE id = :id")
    suspend fun setAssetBalance(id: String, balance: Long): Int

    @Insert suspend fun insertReceipt(row: GoalDeposit)

    /** Re-read both sides in the transaction so stale dialogs and repeated taps cannot post twice. */
    @Transaction
    suspend fun record(expected: Goal, due: Long, decision: DepositDecision, amount: Long, shownBalance: Long?) {
        val today = aucklandToday().toEpochDay()
        val goal = requireNotNull(findGoal(expected.id)) { "Goal no longer exists." }
        require(goal == expected && goal.nextDeposit(lastHandled(goal.id))?.toEpochDay() == due && due <= today) {
            "This schedule changed. Review the next deposit."
        }
        require(if (decision == DepositDecision.SKIP) amount == 0L else amount > 0L) { "Enter a positive deposit." }
        if (decision != DepositDecision.SKIP) {
            val asset = goal.assetId?.let { findAsset(it) }
            val balance = requireNotNull(if (goal.assetId == null) goal.saved else asset?.cents) {
                "Set the current balance before confirming."
            }
            require(balance == shownBalance) { "Balance changed. Check it again." }
            if (decision == DepositDecision.ADD) {
                require(asset?.kind != AssetKind.PROPERTY && asset?.kind != AssetKind.VEHICLE) {
                    "Update the valuation directly for this asset."
                }
                val next = Math.addExact(balance, amount)
                if (asset == null) write(goal.copy(saved = next))
                else check(setAssetBalance(asset.id, next) == 1)
            }
        }
        insertReceipt(GoalDeposit("${goal.id}:$due", goal.id, goal.name, goal.assetId, due, today, amount, decision))
    }

    @Delete suspend fun remove(goal: Goal)
}
