package com.pj.ledger

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.NetWorth
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.networth.AssetDraft
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class NetWorthTest {
    private val cash = Asset("cash", "Example", AssetKind.CASH, 10000, false)
    private val home = Asset("home", "Property", AssetKind.PROPERTY, 800000, true, "loan")
    private val loan = Debt("loan", "Mortgage", DebtKind.MORTGAGE, 600000, 700000, 500,
        5000, 500, Frequency.MONTHLY, 21000, null, null, null, false, true, null)

    @Test fun proposedPairExcludedEvenWhenPaymentPlanned() {
        val pending = NetWorth(listOf(cash, home), listOf(loan.copy(proposed = true)), 3000)
        assertEquals(7000L, pending.net!!)
        assertNull(pending.propertyEquity)
        assertFalse(pending.estimated)
        val owned = NetWorth(listOf(cash, home), listOf(loan), 3000)
        assertEquals(200000L, owned.propertyEquity!!)
        assertEquals(207000L, owned.net!!)
        assertEquals(603000L, owned.totalLiabilities)
        assertTrue(owned.estimated)
    }

    @Test fun propertyWithoutLoanRequiresConfirmation() {
        val standalone = home.copy(mortgageId = null)
        assertNull(NetWorth(listOf(standalone), emptyList(), null).net)
        val confirmed = NetWorth(listOf(standalone.copy(ownedOutright = true)), emptyList(), null)
        assertEquals(800000L, confirmed.propertyEquity!!)
        assertEquals(confirmed.net, confirmed.propertyEquity)
    }

    @Test fun missingBlocksSnapshotButZeroAllowsNegativeNet() {
        val month = YearMonth.of(2027, 1)
        val unknown = NetWorth(listOf(cash.copy(cents = null)), emptyList(), 1000)
        assertNull(unknown.net)
        assertEquals(-1000L, unknown.knownNet)
        val mixed = NetWorth(listOf(cash, cash.copy(id = "other", cents = null)), emptyList(), 15000L)
        assertEquals(10000L, mixed.knownAssets)
        assertEquals(-5000L, mixed.knownNet)
        assertNull(mixed.net)
        assertThrows(IllegalArgumentException::class.java) { unknown.snapshot(month) }
        val zero = NetWorth(listOf(cash.copy(cents = 0)), emptyList(), 1000)
        assertEquals(-1000L, zero.snapshot(month).net())
        assertNull(NetWorth(emptyList(), emptyList(), null).net)
    }

    @Test fun groupBalancesAndRejectOverflow() {
        val second = cash.copy(id = "second", cents = 2)
        assertEquals(10002L, NetWorth(listOf(cash, second), emptyList(), null).assetGroups[AssetKind.CASH]!!)
        assertThrows(ArithmeticException::class.java) {
            NetWorth(listOf(cash.copy(cents = Long.MAX_VALUE), second), emptyList(), null)
        }
    }

    @Test fun editorDoesNotInferOrRound() {
        val form = AssetDraft(cash)
        form.amount = ""
        assertNull(form.record().cents)
        form.amount = "23.456"
        assertThrows(IllegalArgumentException::class.java) { form.record() }
        form.amount = "0.01"
        assertEquals(1L, form.record().cents!!)
    }
}
