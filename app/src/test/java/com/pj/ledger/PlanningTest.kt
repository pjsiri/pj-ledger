package com.pj.ledger

import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.*
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class PlanningTest {
    private val date = LocalDate.of(2028, 2, 29)
    private val item = RecurringIncome("fiction", "Example", 100L, Frequency.WEEKLY, IncomeStatus.CONFIRMED)

    @Test fun exactInputAndOverflow() {
        assertEquals(105L, "1.05".toBigDecimal().toNzdCents())
        assertEquals(-1L, "-0.01".toBigDecimal().toNzdCents())
        assertThrows(ArithmeticException::class.java) { "0.001".toBigDecimal().toNzdCents() }
        assertThrows(ArithmeticException::class.java) { Long.MAX_VALUE.toBigDecimal().toNzdCents() }
        val huge = AnnualRate.of(Long.MAX_VALUE, Frequency.MONTHLY)
        assertEquals(Long.MAX_VALUE, huge.monthlyCents())
        assertThrows(ArithmeticException::class.java) { huge.yearlyCents() }
    }

    @Test fun frequencyConversions() {
        for ((frequency, periods) in mapOf(
            Frequency.WEEKLY to 52, Frequency.FORTNIGHTLY to 26, Frequency.MONTHLY to 12,
            Frequency.QUARTERLY to 4, Frequency.YEARLY to 1
        )) assertEquals(periods * 100L, AnnualRate.of(100, frequency).yearlyCents())
        assertThrows(IllegalArgumentException::class.java) { AnnualRate.of(1, Frequency.WEEKLY, 0) }
    }

    @Test fun roundOnceAfterCombiningRates() {
        val rate = AnnualRate.of(1, Frequency.WEEKLY, 6)
        assertEquals(9L, rate.yearlyCents())
        assertEquals(26L, (rate + rate + rate).yearlyCents())
        assertEquals(2L, (rate + rate + rate).monthlyCents())
        assertEquals(0L, AnnualRate.of(6, Frequency.YEARLY).monthlyCents())
        assertEquals(2L, AnnualRate.of(18, Frequency.YEARLY).monthlyCents())
        assertEquals(1L, AnnualRate.of(1, Frequency.WEEKLY, 8).monthlyCents())
    }

    @Test fun dateLimitsAndProposals() {
        val proposal = item.copy(id = "alternative", status = IncomeStatus.PROPOSED)
        val rows = listOf(item.copy(start = date, end = date), proposal)
        assertEquals(5200L, rows.incomeRateOn(date)!!.yearlyCents())
        assertEquals(10400L, rows.incomeRateOn(date, includeProposed = true)!!.yearlyCents())
        assertEquals(0L, rows.incomeRateOn(date.minusDays(1))!!.yearlyCents())
        assertEquals(0L, rows.incomeRateOn(date.plusDays(1))!!.yearlyCents())
        assertThrows(IllegalArgumentException::class.java) { item.copy(start = date, end = date.minusDays(1)) }
    }

    @Test fun unknownIsDifferentFromZero() {
        assertNull(listOf(item, item.copy(id = "missing", cents = null)).incomeRateOn(date))
        assertEquals(0L, listOf(item.copy(cents = 0)).incomeRateOn(date)!!.monthlyCents())
    }

    @Test fun localDateUsesAucklandInSummerAndWinter() {
        fun local(iso: String) = aucklandToday(Clock.fixed(Instant.parse(iso), ZoneOffset.UTC))
        assertEquals(LocalDate.of(2028, 1, 2), local("2028-01-01T11:00:00Z"))
        assertEquals(LocalDate.of(2028, 7, 1), local("2028-07-01T11:00:00Z"))
    }
}
