package com.pj.ledger.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.domain.model.IncomeStatus

@Entity(tableName = "non_taxable_income")
@kotlinx.serialization.Serializable
data class IncomeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val cents: Long?,
    val frequency: Frequency,
    val status: IncomeStatus,
    val interval: Int,
    val startDay: Long?,
    val endDay: Long?,
    val notes: String?,
)
