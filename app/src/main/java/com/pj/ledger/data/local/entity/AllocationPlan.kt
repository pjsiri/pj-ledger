package com.pj.ledger.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Monthly targets only. Never update actual balances from these fields. */
@Entity(tableName = "allocation_plan")
@kotlinx.serialization.Serializable
data class AllocationPlan(
    val investments: Long,
    val cash: Long,
    @PrimaryKey val id: Int = 1
) {
    init {
        require(id == 1 && investments >= 0 && cash >= 0)
        Math.multiplyExact(Math.addExact(investments, cash), 12L)
    }
}
