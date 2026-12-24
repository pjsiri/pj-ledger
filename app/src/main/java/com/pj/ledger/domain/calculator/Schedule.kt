package com.pj.ledger.domain.calculator

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.model.Frequency
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Always advance from the original date. A January 31 schedule returns to March 31. */
internal class Schedule(firstDay: Long, frequency: Frequency, interval: Int) {
    private val first = LocalDate.ofEpochDay(firstDay)
    private val weekly = frequency == Frequency.WEEKLY || frequency == Frequency.FORTNIGHTLY
    private val step = interval.toLong() * when (frequency) {
        Frequency.WEEKLY -> 7
        Frequency.FORTNIGHTLY -> 14
        Frequency.MONTHLY -> 1
        Frequency.QUARTERLY -> 3
        Frequency.YEARLY -> 12
    }
    private val end = LocalDate.of(9999, 12, 31)
    init { require(interval > 0 && first.year in 1..9999) }

    private fun units(to: LocalDate) = if (weekly) ChronoUnit.DAYS.between(first, to)
        else ChronoUnit.MONTHS.between(YearMonth.from(first), YearMonth.from(to))

    fun date(index: Long): LocalDate? {
        if (index < 0 || index > units(end) / step) return null
        return if (weekly) first.plusDays(index * step) else first.plusMonths(index * step)
    }

    /** Number of occurrences strictly before the given day. */
    fun before(day: LocalDate): Long {
        if (day <= first) return 0
        val index = units(day) / step
        return index + if (date(index)?.isBefore(day) == true) 1L else 0L
    }
}

internal fun Goal.nextDeposit(lastHandled: Long?): LocalDate? {
    if (contribution == 0L) return null
    val schedule = Schedule(firstDepositDay ?: return null, frequency, interval)
    val index = lastHandled?.let { schedule.before(LocalDate.ofEpochDay(it).plusDays(1)) } ?: 0L
    return schedule.date(index)
}

internal data class UpcomingBill(val expense: Expense, val due: LocalDate, val proposed: Boolean)

/** Inclusive 30-day planning window. A bill's start date is an estimated anchor, never a receipt. */
internal fun upcomingBills(bills: List<Expense>, debts: List<Debt>, today: LocalDate): List<UpcomingBill> {
    val loans = debts.associateBy { "debt:" + it.id }
    val last = today.plusDays(29)
    return buildList {
        for (bill in bills) {
            if (bill.paused) continue
            val debt = loans[bill.id]
            val start = debt?.firstDue ?: bill.startDay ?: continue
            val schedule = Schedule(start, bill.frequency, bill.interval)
            var index = schedule.before(today)
            while (true) {
                val date = schedule.date(index++) ?: break
                if (date > last || date.toEpochDay() > (bill.endDay ?: Long.MAX_VALUE)) break
                add(UpcomingBill(bill, date, debt?.proposed == true))
            }
        }
    }.sortedWith(compareBy({ it.due }, { it.expense.name }))
}
