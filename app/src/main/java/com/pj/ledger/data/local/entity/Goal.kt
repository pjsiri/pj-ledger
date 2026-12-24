package com.pj.ledger.data.local.entity

import androidx.room.*
import com.pj.ledger.domain.model.Frequency

@Entity(tableName = "goals", indices = [Index(value = ["assetId"], unique = true)],
    foreignKeys = [ForeignKey(entity = Asset::class, parentColumns = ["id"],
        childColumns = ["assetId"], onDelete = ForeignKey.RESTRICT)])
@kotlinx.serialization.Serializable
data class Goal(
    @PrimaryKey val id: String,
    val name: String,
    val target: Long,
    val saved: Long?,
    val contribution: Long,
    val frequency: Frequency,
    val interval: Int = 1,
    val investment: Boolean = false,
    val targetDay: Long? = null,
    val assetId: String? = null,
    val firstDepositDay: Long? = null
) {
    init {
        firstDepositDay?.let { require(java.time.LocalDate.ofEpochDay(it).year in 1..9999) }
        require(name.isNotBlank() && target > 0 && contribution >= 0 && interval > 0)
        require((saved ?: 0) >= 0 && (assetId == null || saved == null))
    }
}

/** A durable receipt, kept even if a goal is later renamed or removed. */
@Entity(tableName = "goal_deposits", indices = [Index(value = ["goalId", "dueDay"], unique = true)])
@kotlinx.serialization.Serializable
data class GoalDeposit(
    @PrimaryKey val id: String,
    val goalId: String,
    val goalName: String,
    val assetId: String?,
    val dueDay: Long,
    val recordedDay: Long,
    val cents: Long,
    val decision: DepositDecision
) {
    init {
        require(goalId.isNotBlank() && goalName.isNotBlank() && id == "$goalId:$dueDay")
        require(assetId == null || assetId.isNotBlank())
        require(dueDay <= recordedDay && cents >= 0 && (cents == 0L) == (decision == DepositDecision.SKIP))
    }
}

enum class DepositDecision { ADD, INCLUDED, SKIP }
