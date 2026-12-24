package com.pj.ledger.domain.calculator

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.model.Frequency
import java.time.LocalDate

/** Unscheduled goals assume one interval from today. Do not count overdue unconfirmed
 * deposits as savings. Dated forecasts include today only if not already handled.
 */
class GoalProgress(val goal: Goal, worth: NetWorth, today: LocalDate, lastHandled: Long? = null) {
    private val schedule = Schedule(goal.firstDepositDay ?: today.toEpochDay(), goal.frequency, goal.interval)
    private val firstIndex = if (goal.firstDepositDay == null) 1L else
        schedule.before(maxOf(today, lastHandled?.let { LocalDate.ofEpochDay(it).plusDays(1) } ?: today))

    fun projectedThrough(day: LocalDate): Long? {
        val current = balance ?: return null
        val payments = (schedule.before(day.plusDays(1)) - firstIndex).coerceAtLeast(0L)
        return try {
            Math.addExact(current, Math.multiplyExact(payments, goal.contribution))
        } catch (_: ArithmeticException) { null }
    }
    val asset = worth.currentAssets.singleOrNull { it.id == goal.assetId }
    val balance = if (goal.assetId == null) goal.saved else asset?.cents
    val remaining = balance?.let { (goal.target - it).coerceAtLeast(0L) }
    val percent = balance?.let {
        AnnualRate.of(it, Frequency.YEARLY).percentageOf(AnnualRate.of(goal.target, Frequency.YEARLY))
    }
    val completion = remaining?.let { left ->
        when {
            left == 0L -> today
            goal.contribution == 0L -> null
            else -> {
                val count = 1 + (left - 1) / goal.contribution
                if (count > 4_000_000L) return@let null
                schedule.date(firstIndex + count - 1)
            }
        }
    }
}

/** Goals earmark aggregate targets. Keep contributing until the plan is explicitly edited. */
fun List<Goal>.allocation(investment: Boolean, monthly: Long): AnnualRate {
    val earmarked = filter { it.investment == investment }.fold(AnnualRate.ZERO) { sum, goal ->
        sum + AnnualRate.of(goal.contribution, goal.frequency, goal.interval)
    }
    val budget = AnnualRate.of(monthly, Frequency.MONTHLY)
    return if ((earmarked - budget).isPositive()) earmarked else budget
}
