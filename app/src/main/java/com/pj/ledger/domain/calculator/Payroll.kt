package com.pj.ledger.domain.calculator

import com.pj.ledger.data.local.entity.Employment
import com.pj.ledger.data.local.entity.LeaveGrant
import com.pj.ledger.data.local.entity.PayrollSettings
import com.pj.ledger.domain.model.Frequency
import java.math.BigDecimal
import java.math.RoundingMode.HALF_EVEN
import java.time.LocalDate

/** Annual main-job planning rules. Amounts in cents, rates in basis points.
 * https://www.ird.govt.nz/income-tax/income-tax-for-individuals/tax-codes-and-tax-rates-for-individuals/tax-rates-for-individuals
 * https://www.ird.govt.nz/income-tax/income-tax-for-individuals/acc-clients-and-carers/acc-earners-levy-rates
 * https://www.acc.co.nz/for-business/received-an-invoice/calculate-your-levies
 * https://www.ird.govt.nz/-/media/project/ir/home/documents/forms-and-guides/ir300---ir399/ir335/ir335.pdf
 * https://www.ird.govt.nz/kiwisaver/kiwisaver-employers/contributions-and-deductions/gross-pay-for-kiwisaver-and-complying-funds
 * https://www.ird.govt.nz/kiwisaver/kiwisaver-individuals/growing-my-kiwisaver-account/employee-contributions-to-kiwisaver
 */
data class PayrollRules(
    val start: LocalDate, val end: LocalDate, val brackets: List<Pair<Long, Int>>,
    val levyCap: Long, val levyBps: Int, val threshold: Long, val repaymentBps: Int,
    val employeeRates: List<Int>
) {
    companion object {
        val year2027 = PayrollRules(
            LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31),
            listOf(0L to 1050, 1_560_000L to 1750, 5_350_000L to 3000,
                7_810_000L to 3300, 18_000_000L to 3900),
            15_664_100L, 175, 2_412_800L, 1200, listOf(0, 300, 350, 400, 600, 800, 1000)
        )
        // IRD payroll business rules 2027/28, §§1.7–1.8. Main-job tax brackets,
        // student loan threshold and employee KiwiSaver options remain unchanged.
        // https://www.ird.govt.nz/-/media/project/ir/home/documents/digital-service-providers/software-providers/payroll-calculations-business-rules-specifications/payroll-calculations-and-business-rules-specification.pdf
        // https://www.acc.co.nz/about-us/our-levies-2/levy-results
        val year2028 = year2027.copy(
            start = LocalDate.of(2027, 4, 1), end = LocalDate.of(2028, 3, 31),
            levyCap = 16_024_400L, levyBps = 183
        )
        fun on(date: LocalDate) = listOf(year2027, year2028).singleOrNull { date in it.start..it.end }
    }

    fun incomeTax(cents: Long): Long {
        require(cents >= 0)
        var total = BigDecimal.ZERO
        brackets.forEachIndexed { i, (lower, rate) ->
            val upper = brackets.getOrNull(i + 1)?.first ?: Long.MAX_VALUE
            val portion = (minOf(cents, upper) - lower).coerceAtLeast(0)
            total += portion.toBigDecimal() * rate.toBigDecimal()
        }
        return total.movePointLeft(4).setScale(0, HALF_EVEN).longValueExact()
    }
}

private fun Long.percent(bps: Int) = (toBigDecimal() * bps.toBigDecimal())
    .movePointLeft(4).setScale(0, HALF_EVEN).longValueExact()

fun Employment.regularRate() = AnnualRate.of(salary, Frequency.YEARLY) +
    AnnualRate.of(allowance, frequency, interval)

/** Annual planning hours at time and a half. Use the explicit rate when given.
 * Otherwise derive cents/hour from base and 52 contracted weeks. Round only the final payment.
 */
fun Employment.overtimeCents(): Long? {
    val hours = overtimeHours?.toBigDecimal() ?: return null
    if (hours.signum() == 0) return 0L
    val numerator = (hourly ?: salary).toBigDecimal() * hours * BigDecimal("1.5")
    val divisor = if (hourly != null) BigDecimal.ONE else requireNotNull(weeklyHours).toBigDecimal() * 52.toBigDecimal()
    return numerator.divide(divisor, 0, HALF_EVEN).longValueExact()
}

/** Only paid grants within this role's months in its latest NZ tax year. Never count accrued days. */
fun Employment.paidLeave(grants: List<LeaveGrant>, today: LocalDate): Long? {
    val until = end?.let { java.time.YearMonth.parse(it).atEndOfMonth() }?.let { minOf(it, today) } ?: today
    val from = LocalDate.of(if (until.monthValue < 4) until.year - 1 else until.year, 4, 1)
    var total: Long? = null
    for (grant in grants) {
        val date = grant.paidDate?.let(LocalDate::parse) ?: continue
        if (date in from..until && active(java.time.YearMonth.from(date).toString())) {
            total = Math.addExact(total ?: 0L, requireNotNull(grant.paidCents))
        }
    }
    return total
}

fun Employment.totalCompensation(grants: List<LeaveGrant>, today: LocalDate): AnnualRate =
    regularRate() + AnnualRate.of(extras, Frequency.YEARLY) +
        AnnualRate.of(overtimeCents() ?: 0L, Frequency.YEARLY) +
        AnnualRate.of(paidLeave(grants, today) ?: 0L, Frequency.YEARLY)

fun leaveValue(salary: Long?, overrideCents: Long?, days: Long): Long? {
    require(days >= 0)
    return when {
        overrideCents != null -> Math.multiplyExact(overrideCents, days)
        salary != null -> (salary.toBigDecimal() * days.toBigDecimal())
            .divide(260.toBigDecimal(), 0, HALF_EVEN).longValueExact()
        else -> null
    }
}

data class Payroll(
    val regular: Long, val cashOut: Long, val taxable: Long, val tax: Long, val levy: Long,
    val employee: Long, val employer: Long?, val compulsory: Long, val additional: Long,
    val takeHome: Long
)

/** Current annual run rate plus actual taxable cash-outs in this tax year.
 * All supplied extras must be ordinary liable employment pay. No tax credits or secondary job.
 * Round gross then each annual deduction once. This does not reproduce pay-period withholding.
 */
fun PayrollRules.estimate(
    job: Employment, choices: PayrollSettings, grants: List<LeaveGrant>, today: LocalDate
): Payroll {
    require(today in start..end && choices.employeeBps in employeeRates)
    val regular = job.regularRate().yearlyCents()
    val paid = grants.filter { it.paidDate?.let { day -> LocalDate.parse(day) in start..today } == true }
        .fold(0L) { sum, grant -> Math.addExact(sum, requireNotNull(grant.paidCents)) }
    val gross = Math.addExact(Math.addExact(Math.addExact(regular, job.extras), job.overtimeCents() ?: 0L), paid)
    val tax = incomeTax(gross)
    val levy = minOf(gross, levyCap).percent(levyBps)
    val employee = gross.percent(choices.employeeBps)
    val balance = choices.loanBalance ?: 0L
    val compulsory = minOf(balance, (gross - threshold).coerceAtLeast(0).percent(repaymentBps))
    val additional = minOf(balance - compulsory, choices.voluntary)
    val net = Math.subtractExact(gross - tax - levy - employee, compulsory + additional)
    return Payroll(regular, paid, gross, tax, levy, employee, choices.employerBps?.let { gross.percent(it) },
        compulsory, additional, net)
}
