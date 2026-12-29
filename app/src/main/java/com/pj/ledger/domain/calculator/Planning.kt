package com.pj.ledger.domain.calculator

import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.domain.model.IncomeStatus
import com.pj.ledger.domain.model.RecurringIncome
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

fun aucklandToday(clock: Clock = Clock.systemUTC()): LocalDate =
    LocalDate.now(clock.withZone(ZoneId.of("Pacific/Auckland")))

/** Exact NZD conversion. Reject fractional cents and values outside Long range. */
fun BigDecimal.toNzdCents(): Long = movePointRight(2).longValueExact()

/** Annualised cents as an exact fraction. These are run rates, not scheduled receipts. */
class AnnualRate private constructor(
    private val numerator: BigInteger,
    private val denominator: BigInteger
) {
    companion object {
        val ZERO = AnnualRate(BigInteger.ZERO, BigInteger.ONE)

        fun of(cents: Long, frequency: Frequency, interval: Int = 1): AnnualRate {
            require(interval > 0)
            val periods = when (frequency) {
                Frequency.WEEKLY -> 52
                Frequency.FORTNIGHTLY -> 26
                Frequency.MONTHLY -> 12
                Frequency.QUARTERLY -> 4
                Frequency.YEARLY -> 1
            }
            return AnnualRate(cents.toBigInteger() * periods.toBigInteger(), interval.toBigInteger())
        }
    }

    operator fun plus(other: AnnualRate): AnnualRate {
        val common = denominator.gcd(other.denominator)
        val left = other.denominator / common
        val right = denominator / common
        return AnnualRate(numerator * left + other.numerator * right, denominator * left)
    }

    operator fun minus(other: AnnualRate) = this + AnnualRate(-other.numerator, other.denominator)

    /** Drawing only. Tiny categories must not disappear due to percentage label rounding. */
    internal fun chartShare(total: AnnualRate): Float {
        if (!total.isPositive()) return 0f
        return (numerator * total.denominator).toBigDecimal()
            .divide((denominator * total.numerator).toBigDecimal(), 12, RoundingMode.HALF_EVEN).toFloat()
    }

    /** Divide exact rates before rounding the percentage for display. */
    fun percentageOf(base: AnnualRate): BigDecimal? {
        if (base.numerator.signum() == 0) return null
        return (numerator * base.denominator).toBigDecimal().movePointRight(2)
            .divide((denominator * base.numerator).toBigDecimal(), 1, RoundingMode.HALF_EVEN)
    }

    // Round once at the reporting boundary, including for recurring fractional cents.
    private fun rounded(divisor: Int): Long = numerator.toBigDecimal()
        .divide((denominator * divisor.toBigInteger()).toBigDecimal(), 0, RoundingMode.HALF_EVEN)
        .longValueExact()

    internal fun isPositive() = numerator.signum() > 0
    fun yearlyCents(): Long = rounded(1)
    /** Average over 26 fortnights, retaining fractional cents until display. */
    fun fortnightlyCents(): Long = rounded(26)
    fun monthlyCents(): Long = rounded(12)
}

/** Unknown amounts make the selected total incomplete. An empty selection is zero. */
fun Iterable<RecurringIncome>.incomeRateOn(date: LocalDate, includeProposed: Boolean = false): AnnualRate? {
    var total = AnnualRate.ZERO
    for (record in this) {
        if (!record.isActiveOn(date)) continue
        if (!includeProposed && record.status == IncomeStatus.PROPOSED) continue
        total += AnnualRate.of(record.cents ?: return null, record.frequency, record.interval)
    }
    return total
}
