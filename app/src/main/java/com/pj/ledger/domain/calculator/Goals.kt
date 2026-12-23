package com.pj.ledger.domain.calculator

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.model.Frequency
import java.time.LocalDate

/** Assume the first contribution is one full interval away. No growth or scheduled deposits. */
class GoalProgress(val goal: Goal, worth: NetWorth, today: LocalDate) {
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
                if (count > 600000L / goal.interval) return@let null
                val n = count * goal.interval
                when (goal.frequency) {
                    Frequency.WEEKLY -> today.plusWeeks(n)
                    Frequency.FORTNIGHTLY -> today.plusWeeks(n * 2)
                    Frequency.MONTHLY -> today.plusMonths(n)
                    Frequency.QUARTERLY -> today.plusMonths(n * 3)
                    Frequency.YEARLY -> today.plusYears(n)
                }.takeIf { it.year <= 9999 }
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
