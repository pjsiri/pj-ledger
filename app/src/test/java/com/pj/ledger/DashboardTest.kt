package com.pj.ledger

import com.pj.ledger.ui.components.growth
import com.pj.ledger.domain.calculator.AnnualRate
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.income.annualGrowth
import com.pj.ledger.ui.income.parseTargets
import org.junit.Assert.*
import org.junit.Test

class DashboardTest {
    @Test fun fortnightlyTotalsRoundOnlyAfterCombiningRates() {
        val part = AnnualRate.of(13, Frequency.YEARLY)
        assertEquals(0L, part.fortnightlyCents())
        assertEquals(1L, (part + part).fortnightlyCents())
        assertEquals(2L, (part + part + part).fortnightlyCents())
    }

    @Test fun milestoneInputRequiresPositiveExactCents() {
        assertEquals(listOf(5000000L, 7500025L), parseTargets("75000.25, 50000, 50000.00"))
        for (value in listOf("", "100,", "0", "-100", "1.001", "92233720368547758.08"))
            assertNull(parseTargets(value))
    }

    @Test fun growthUsesPositiveBaselinesAndEffectiveMonths() {
        assertEquals("<0.1% gain", growth(100001, 100000))
        assertEquals("<0.1% loss", growth(99999, 100000))
        assertEquals("0.0%", growth(100000, 100000))
        assertNull(growth(100, 0))
        assertNull(growth(100, -1))
        assertEquals("-50.0%", growth(50, 100))
        assertEquals("+50.0%", growth(150, 100))
        assertNull(annualGrowth(100, 110, 11))
        assertNull(annualGrowth(0, 110, 12))
        assertEquals("10.0%", annualGrowth(100, 121, 24))
    }
}
