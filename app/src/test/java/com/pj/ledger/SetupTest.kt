package com.pj.ledger

import com.pj.ledger.data.preferences.shouldStartSetup
import org.junit.Assert.*
import org.junit.Test

class SetupTest {
    @Test fun onlyNewInstallWithoutExistingStateIsEligible() {
        assertTrue(shouldStartSetup(false, false, false))
        assertFalse(shouldStartSetup(true, false, false))
        assertFalse(shouldStartSetup(false, true, false))
        assertFalse(shouldStartSetup(false, false, true))
    }
}
