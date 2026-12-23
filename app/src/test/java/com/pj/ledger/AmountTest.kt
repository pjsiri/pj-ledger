package com.pj.ledger

import com.pj.ledger.ui.components.formatNzd
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountTest {
    @Test fun formatsCentsAndGrouping() {
        assertEquals("$1,234.05", formatNzd(123405))
        assertEquals("$0.00", formatNzd(0))
        assertEquals("-$0.01", formatNzd(-1))
    }

    @Test fun preservesCentsBeyondFloatingPointPrecision() {
        assertEquals("$92,233,720,368,547,758.07", formatNzd(Long.MAX_VALUE))
    }
}
