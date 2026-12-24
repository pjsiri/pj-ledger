package com.pj.ledger

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PayrollTest {
    private val rules = PayrollRules.year2027
    private val date = LocalDate.of(2026, 10, 1)
    private val job = Employment("demo", "Example", "Example", "2026-01", null, 8_000_000)
    private fun estimate(cents: Long, settings: PayrollSettings = PayrollSettings()) =
        rules.estimate(job.copy(salary = cents), settings, emptyList(), date)

    @Test fun effectiveDates() {
        assertNull(PayrollRules.on(rules.start.minusDays(1)))
        assertSame(rules, PayrollRules.on(rules.start))
        assertSame(rules, PayrollRules.on(rules.end))
        val next = PayrollRules.year2028
        assertSame(next, PayrollRules.on(rules.end.plusDays(1)))
        assertSame(next, PayrollRules.on(next.end))
        assertNull(PayrollRules.on(next.end.plusDays(1)))
    }

    @Test fun newLevyAndStudentThreshold() {
        val next = PayrollRules.year2028
        fun calc(amount: Long) = next.estimate(job.copy(salary = amount),
            PayrollSettings(loanBalance = 9000000), emptyList(), next.start)
        assertEquals(183L, calc(10000).levy)
        assertEquals(293247L, calc(16024400).levy)
        assertEquals(293247L, calc(20000000).levy)
        assertEquals(0L, calc(2412800).compulsory)
        assertEquals(12L, calc(2412900).compulsory)
    }

    @Test fun bracketsAndMarginalRates() {
        assertEquals(0L, rules.incomeTax(0))
        for ((amount, expected) in listOf(
            1_560_000L to 163800L, 5_350_000L to 827050L,
            7_810_000L to 1565050L, 18_000_000L to 4927750L,
            18_000_100L to 4927789L
        )) assertEquals(expected, rules.incomeTax(amount))
        for ((lower, rate) in rules.brackets) {
            assertEquals(rate.toLong(), rules.incomeTax(lower + 10_000) - rules.incomeTax(lower))
        }
    }

    @Test fun levyCeiling() {
        assertEquals(0L, estimate(0).levy)
        assertEquals(175L, estimate(10000).levy)
        assertEquals(274122L, estimate(15_664_100).levy)
        assertEquals(274122L, estimate(25_000_000).levy)
    }

    @Test fun employerIsSeparate() {
        val pay = estimate(8_000_000, PayrollSettings(employerBps = 400))
        assertEquals(280000L, pay.employee)
        assertEquals(320000L, pay.employer!!)
        assertEquals(estimate(8_000_000).takeHome, pay.takeHome)
        for (rate in rules.employeeRates)
            assertEquals(rate.toLong(), estimate(10000, PayrollSettings(employeeBps = rate)).employee)
    }

    @Test fun loanThresholdAndFinalPayment() {
        val choices = PayrollSettings(loanBalance = 100, voluntary = 500)
        assertEquals(0L, estimate(2_412_800, choices).compulsory)
        val partial = estimate(2_412_900, choices)
        assertEquals(12L, partial.compulsory)
        assertEquals(88L, partial.additional)
        val paid = estimate(8_000_000, choices)
        assertEquals(100L, paid.compulsory)
        assertEquals(0L, paid.additional)
        assertEquals(estimate(8_000_000).takeHome, estimate(8_000_000, choices.copy(loanBalance = 0)).takeHome)
    }

    @Test fun cashOutOnlyOnceWithinYear() {
        val grant = LeaveGrant("one", "Example", "2025-01-01", 4, true, 1, 1, "2026-06-01", 30000)
        val previous = grant.copy(id = "two", paidDate = "2026-03-31")
        val pending = LeaveGrant("three", "Example", "2026-08-01", 3, false)
        val pay = rules.estimate(job.copy(allowance = 6000, frequency = Frequency.WEEKLY,
            interval = 6, extras = 5000), PayrollSettings(), listOf(grant, previous, pending), date)
        assertEquals(8052000L, pay.regular)
        assertEquals(8087000L, pay.taxable)
        assertEquals(2, grant.remaining())
        assertEquals(0, pending.remaining())
        assertEquals(60000L, leaveValue(7800000, null, 2)!!)
        assertEquals(40000L, leaveValue(null, 20000, 2)!!)
        assertThrows(IllegalArgumentException::class.java) { grant.copy(taken = 4) }
    }
}
