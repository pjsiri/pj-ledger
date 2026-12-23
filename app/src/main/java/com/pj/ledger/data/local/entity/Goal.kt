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
    val assetId: String? = null
) {
    init {
        require(name.isNotBlank() && target > 0 && contribution >= 0 && interval > 0)
        require((saved ?: 0) >= 0 && (assetId == null || saved == null))
    }
}
