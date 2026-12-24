package com.pj.ledger.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pj.ledger.domain.model.Frequency
import java.time.LocalDate
import java.time.YearMonth

private val roleSeparator = Regex("""[\s\p{Z}]+[\p{Pd}−][\s\p{Z}]+|[·•∙⋅‧]""")
private val placeholder = Regex("""(?i)r{1,2}ole[\s\p{Z}]+(?:unspecified|unspecificied|unspecif(?:i)?ed)""")

internal fun String.isPlaceholderTitle() = placeholder.matches(trim())

internal fun splitLegacyRole(employer: String, title: String): Pair<String, String>? {
    if (!title.isPlaceholderTitle()) return null
    val parts = employer.split(roleSeparator, limit = 2).map { it.trim() }
    if (parts.size != 2 || parts.any { it.isBlank() }) return null
    return parts[0] to parts[1]
}

internal fun Employment.withRoleFields(): Employment {
    val (company, role) = splitLegacyRole(employer, title) ?: return this
    return copy(employer = company, title = role)
}

@Entity(tableName = "employment")
@kotlinx.serialization.Serializable
data class Employment(
    @PrimaryKey val id: String,
    val employer: String,
    val title: String,
    val start: String,
    val end: String?,
    val salary: Long,
    val hourly: Long? = null,
    val weeklyHours: String? = null,
    val allowance: Long = 0,
    val frequency: Frequency = Frequency.WEEKLY,
    val interval: Int = 1,
    val extras: Long = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val estimated: Boolean = false,
    val overtimeHours: String? = null
) {
    init {
        require(employer.isNotBlank() && title.isNotBlank())
        require(YearMonth.parse(start).year in 1..9999)
        require(end == null || (YearMonth.parse(end).year in 1..9999 && end >= start))
        require(listOf(salary, hourly ?: 0, allowance, extras).all { it >= 0 })
        require(interval > 0)
        if (overtimeHours != null) {
            require(overtimeHours.matches(Regex("[0-9]{1,4}([.][0-9]{1,2})?")) &&
                overtimeHours.toBigDecimal() <= 8784.toBigDecimal()) { "Enter annual overtime hours with up to two decimal places." }
            require(overtimeHours.toBigDecimal().signum() == 0 || (hourly ?: 0) > 0 ||
                (hourly == null && weeklyHours != null && salary > 0)) {
                "Enter a positive hourly rate or salary and contracted weekly hours for overtime."
            }
        }
        require(weeklyHours == null || weeklyHours.toBigDecimal().let { it.signum() > 0 && it <= 168.toBigDecimal() })
    }

    fun active(month: String) = start <= month && (end == null || end >= month)
}

@Entity(tableName = "payroll_settings")
@kotlinx.serialization.Serializable
data class PayrollSettings(
    @PrimaryKey val id: Int = 1,
    val employeeBps: Int = 350,
    val employerBps: Int? = null,
    val loanBalance: Long? = null,
    val voluntary: Long = 0,
    val eligibilityMonths: Int = 12,
    val dailyOverride: Long? = null
) {
    init {
        require(id == 1 && employeeBps in 0..10000 && (employerBps ?: 0) in 0..10000)
        require((loanBalance ?: 0) >= 0 && voluntary >= 0 && (dailyOverride ?: 0) >= 0)
        require(loanBalance != null || voluntary == 0L)
        require(eligibilityMonths in 0..1200)
    }
}

@Entity(tableName = "leave_grants")
@kotlinx.serialization.Serializable
data class LeaveGrant(
    @PrimaryKey val id: String,
    val reason: String,
    val earned: String,
    val days: Int,
    val approved: Boolean,
    val taken: Int = 0,
    val paidDays: Int = 0,
    val paidDate: String? = null,
    val paidCents: Long? = null
) {
    init {
        require(reason.isNotBlank() && days > 0 && taken in 0..days && paidDays in 0..(days - taken))
        require(approved || (taken == 0 && paidDays == 0))
        require((paidDays > 0) == (paidDate != null) && (paidDays > 0) == (paidCents != null))
        require((paidCents ?: 1) > 0)
        val date = LocalDate.parse(earned)
        require(paidDate == null || !LocalDate.parse(paidDate).isBefore(date))
    }

    fun remaining() = if (approved) days - taken - paidDays else 0
}

@Entity(tableName = "leave_cadences")
@kotlinx.serialization.Serializable
data class LeaveCadence(
    @PrimaryKey val id: String,
    val reason: String,
    val days: Int,
    val weeks: Int
) {
    init { require(reason.isNotBlank() && days > 0 && weeks > 0) }
}
