package com.pj.ledger.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class Change(val label: String, val field: String? = null) {
    RAISE("Salary increase", "Increase (%)"),
    SALARY("Set salary", "Annual base (NZD)"),
    STUDENT("Clear student loan"),
    INCOME("Confirm proposed income"),
    LEAVE("Cash out remaining eligible days"),
    COST("Replace expense", "New cost per existing interval (NZD)"),
    PAYMENT("Change repayment", "Regular payment before extras (NZD)"),
    RATE("Replace interest rate", "Annual rate (%)"),
    INVEST("Change investment target", "Monthly investment target (NZD)"),
    KIWISAVER("Change KiwiSaver rate", "Employee rate (%)"),
    PURCHASE("Include proposed mortgage"),
    WITHDRAW("KiwiSaver deposit", "Withdrawal (NZD)")
}

/** Monetary overrides in cents, percentages in basis points. Selection is session-only. */
@Entity(tableName = "scenarios")
@kotlinx.serialization.Serializable
data class Scenario(
    @PrimaryKey val id: String,
    val name: String,
    val change: Change,
    val effectiveDay: Long,
    val value: Long? = null,
    val source: String? = null,
    val kiwiAsset: String? = null
) {
    val slot: String get() = when (change) {
        Change.RAISE, Change.SALARY -> "salary"
        Change.INCOME, Change.COST, Change.LEAVE, Change.PAYMENT, Change.RATE -> "$change:$source"
        else -> change.name
    }
}
