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

    @Test fun independentWorkedExamples2027And2028() {
        // 2026–27: $65,000 gross, 3.5% employee / 3% employer KiwiSaver, $15,000 loan, $1,200 voluntary.
        // Tax: 15,600*10.5% (1,638.00) + 37,900*17.5% (6,632.50) + 11,500*30% (3,450.00) = 11,720.50
        // ACC: 65,000*1.75% = 1,137.50; Loan: (65,000 - 24,128)*12% = 4,904.64
        val mid = rules.estimate(
            job.copy(salary = 6_500_000),
            PayrollSettings(employeeBps = 350, employerBps = 300, loanBalance = 1_500_000, voluntary = 120_000),
            emptyList(),
            LocalDate.of(2026, 7, 1)
        )
        assertEquals(1_172_050L, mid.tax)
        assertEquals(113_750L, mid.levy)
        assertEquals(227_500L, mid.employee)
        assertEquals(195_000L, mid.employer)
        assertEquals(490_464L, mid.compulsory)
        assertEquals(120_000L, mid.additional)
        assertEquals(4_376_236L, mid.takeHome)

        // 2027–28: $190,000 gross, 4% employee KiwiSaver, no loan.
        // Tax: 1,638.00 + 6,632.50 + 7,380.00 + 33,627.00 + 3,900.00 = 53,177.50
        // ACC: capped at 160,244 * 1.83% = 2,932.4652 -> HALF_EVEN 2,932.47
        val high = PayrollRules.year2028.estimate(
            job.copy(salary = 19_000_000),
            PayrollSettings(employeeBps = 400, employerBps = null, loanBalance = null),
            emptyList(),
            LocalDate.of(2027, 7, 1)
        )
        assertEquals(5_317_750L, high.tax)
        assertEquals(293_247L, high.levy)
        assertEquals(760_000L, high.employee)
        assertNull(high.employer)
        assertEquals(0L, high.compulsory)
        assertEquals(0L, high.additional)
        assertEquals(12_629_003L, high.takeHome)
    }

    @Test fun overtimeUsesExplicitOrDerivedHourlyRate() {
        val derived = job.copy(salary = 9_360_000, weeklyHours = "40", overtimeHours = "10")
        assertEquals(67_500L, derived.overtimeCents())
        val explicit = job.copy(hourly = 5_000, overtimeHours = "5.5")
        assertEquals(41_250L, explicit.overtimeCents())
        assertNull(job.overtimeCents())
        assertEquals(0L, job.copy(overtimeHours = "0").overtimeCents())
    }
}
