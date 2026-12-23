package com.pj.ledger.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pj.ledger.domain.model.Frequency
import java.time.LocalDate

/** One spending commitment. Dates are inclusive local epoch days. Null cents means unknown. */
@Entity(tableName = "recurring_expenses")
@kotlinx.serialization.Serializable
data class Expense(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val cents: Long?,
    val frequency: Frequency,
    val interval: Int = 1,
    val paused: Boolean = false,
    val startDay: Long? = null,
    val endDay: Long? = null,
    val notes: String? = null
) {
    init {
        require(id.isNotBlank() && name.isNotBlank() && category.isNotBlank())
        require(cents == null || cents >= 0)
        require(interval > 0)
        require(startDay == null || endDay == null || endDay >= startDay)
    }

    fun statusOn(date: LocalDate): ExpenseStatus = when {
        paused -> ExpenseStatus.PAUSED
        startDay != null && date.toEpochDay() < startDay -> ExpenseStatus.UPCOMING
        endDay != null && date.toEpochDay() > endDay -> ExpenseStatus.ENDED
        else -> ExpenseStatus.ACTIVE
    }
}

enum class ExpenseStatus { ACTIVE, PAUSED, UPCOMING, ENDED }

@Entity(tableName = "custom_expense_categories")
@kotlinx.serialization.Serializable
data class ExpenseCategory(@PrimaryKey val name: String)
