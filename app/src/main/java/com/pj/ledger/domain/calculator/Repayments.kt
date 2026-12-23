package com.pj.ledger.domain.calculator

import com.pj.ledger.data.local.entity.Debt
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.domain.model.Frequency
import java.math.RoundingMode.HALF_EVEN
import java.time.LocalDate

data class Instalment(val date: LocalDate, val principal: Long, val interest: Long, val remaining: Long) {
    val paid get() = Math.addExact(principal, interest)
}

enum class ProjectionStop { PAID, INSUFFICIENT, LIMIT }

data class RepaymentPlan(val rows: List<Instalment>, val stop: ProjectionStop) {
    val payoff = rows.lastOrNull()?.date?.takeIf { stop == ProjectionStop.PAID }
    val totalInterest = if (stop == ProjectionStop.PAID)
        rows.fold(0L) { sum, row -> Math.addExact(sum, row.interest) } else null
}

/** End-of-period payments, fixed nominal annual rate divided by periods per year.
 * Interest rounds to cents per period. The first due date anchors month ends.
 * An optional replacement rate applies to payments after the fixed expiry date.
 */
fun Debt.project(): RepaymentPlan {
    val periods = when (frequency) {
        Frequency.WEEKLY -> 52
        Frequency.FORTNIGHTLY -> 26
        Frequency.MONTHLY -> 12
        Frequency.QUARTERLY -> 4
        Frequency.YEARLY -> 1
    }
    val first = LocalDate.ofEpochDay(firstDue)
    val rows = mutableListOf<Instalment>()
    var left = balance
    val divisor = (10000L * periods).toBigDecimal()
    for (i in 0L until 100L * periods) {
        if (left == 0L) break
        val due = when (frequency) {
            Frequency.WEEKLY -> first.plusWeeks(i)
            Frequency.FORTNIGHTLY -> first.plusWeeks(2 * i)
            Frequency.MONTHLY -> first.plusMonths(i)
            Frequency.QUARTERLY -> first.plusMonths(3 * i)
            Frequency.YEARLY -> first.plusYears(i)
        }
        val rate = if (expiry != null && due.toEpochDay() > expiry) nextRateBps ?: rateBps else rateBps
        val interest = (left.toBigDecimal() * rate.toBigDecimal()).divide(divisor, 0, HALF_EVEN).longValueExact()
        if (instalment() <= interest) return RepaymentPlan(rows, ProjectionStop.INSUFFICIENT)
        val principal = minOf(left, instalment() - interest)
        left -= principal
        rows.add(Instalment(due, principal, interest, left))
    }
    return RepaymentPlan(rows, if (left == 0L) ProjectionStop.PAID else ProjectionStop.LIMIT)
}

data class StudentProjection(
    val balance: Long,
    val compulsory: Long,
    val voluntary: Long,
    val payoff: LocalDate?,
    val takeHomeAfter: Long?
) {
    val paid get() = compulsory + voluntary
    fun after(months: Int): Long {
        require(months >= 0)
        if (paid == 0L) return balance
        return if (months > balance / paid) 0 else balance - months * paid
    }
}

/** Interest-free planning assumption. Hold current ordinary pay and deductions constant for
 * the standalone payoff estimate. Do not repeat leave cash-outs or change stored balances.
 */
fun EmploymentRecords.studentProjection(date: LocalDate): StudentProjection? {
    val choices = settings ?: return null
    val balance = choices.loanBalance ?: return null
    val baseline = IncomeState(copy(grants = emptyList()), emptyList(), date)
    val job = baseline.current ?: return null
    val rules = baseline.rules ?: return null
    val regular = rules.estimate(job, choices.copy(loanBalance = Long.MAX_VALUE), emptyList(), date)
    fun monthly(cents: Long) = AnnualRate.of(cents, Frequency.YEARLY).monthlyCents()
    val compulsory = minOf(balance, monthly(regular.compulsory))
    val additional = minOf(balance - compulsory, monthly(regular.additional))
    val paid = compulsory + additional
    val count = if (paid == 0L) 0L else 1 + (balance - 1) / paid
    val payoff = if (count in 1L..1200L) date.plusMonths(count) else null
    val cleared = rules.estimate(job, choices.copy(loanBalance = 0), emptyList(), date)
    return StudentProjection(balance, compulsory, additional, payoff, monthly(cleared.takeHome))
}
