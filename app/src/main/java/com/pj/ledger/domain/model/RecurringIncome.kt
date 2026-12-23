package com.pj.ledger.domain.model

import java.time.LocalDate

enum class Frequency { WEEKLY, FORTNIGHTLY, MONTHLY, QUARTERLY, YEARLY }
enum class IncomeStatus { PROPOSED, CONFIRMED }

/** A planning classification supplied by the owner. Dates are inclusive Auckland dates. */
data class RecurringIncome(
    val id: String,
    val name: String,
    val cents: Long?,
    val frequency: Frequency,
    val status: IncomeStatus,
    val interval: Int = 1,
    val start: LocalDate? = null,
    val end: LocalDate? = null,
    val notes: String? = null,
) {
    init {
        require(id.isNotBlank() && name.isNotBlank())
        require(cents == null || cents >= 0)
        require(interval > 0)
        require(start == null || end == null || start <= end)
    }

    fun isActiveOn(date: LocalDate) =
        (start == null || date >= start) && (end == null || date <= end)
}
