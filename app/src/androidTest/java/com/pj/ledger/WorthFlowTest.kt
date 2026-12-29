package com.pj.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.WorthRepository
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.components.LocalAmountsHidden
import com.pj.ledger.ui.networth.WorthContent
import com.pj.ledger.ui.networth.WorthViewModel
import com.pj.ledger.ui.theme.PJsLedgerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WorthFlowTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun database() = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()

    @Test fun snapshotCannotBeReplacedOrChangedByLiveEdits() = runBlocking {
        val db = database()
        try {
            val repo = WorthRepository(db)
            val loan = Debt("loan", "Demo", DebtKind.MORTGAGE, 5000, null, 500,
                100, 0, Frequency.MONTHLY, 20000, null, null, null, true, true, null)
            db.debtDao().save(loan)
            db.employmentDao().save(PayrollSettings(loanBalance = 1000))
            val home = Asset("home", "Demo home", AssetKind.PROPERTY, 10000, true, loan.id)
            repo.save(home)
            assertEquals(-1000L, repo.records.first().current.net!!)
            db.debtDao().save(loan.copy(proposed = false))
            repo.capture()
            repo.save(home.copy(cents = 12000))
            db.debtDao().save(loan.copy(proposed = false, balance = 4000))
            db.debtDao().updateLoan(500, 0)
            try {
                repo.capture()
                fail("Duplicate month")
            } catch (_: IllegalArgumentException) {
                assertEquals(4000L, repo.records.first().history.single().net())
            }
            assertEquals(7500L, repo.records.first().current.net!!)
            try {
                db.debtDao().delete(loan.id)
                fail("Linked mortgage deleted")
            } catch (_: IllegalArgumentException) {
                assertTrue(db.debtDao().linked(loan.id))
            }
            repo.remove(home)
            assertEquals(-4500L, repo.records.first().current.net!!)
            assertEquals(4000L, repo.records.first().history.single().net())
        } finally { db.close() }
    }

    @Test fun chartReportsHistoricalValuesAndDisappearsWhenMasked() {
        val db = database()
        try {
            val repo = WorthRepository(db)
            val model = WorthViewModel(repo)
            val hidden = mutableStateOf(false)
            val records = runBlocking {
                db.worthDao().insert(WorthSnapshot("2024-01", 100, 300, null, false))
                db.worthDao().insert(WorthSnapshot("2024-04", 400, 100, null, true))
                repo.records.first()
            }
            compose.setContent {
                PJsLedgerTheme(true) {
                    CompositionLocalProvider(LocalAmountsHidden provides hidden.value) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            WorthContent(records, model, false) {}
                        }
                    }
                }
            }
            compose.onNodeWithText("History").performClick()
            val chart = hasContentDescription("Jan 2024 -$2.00, Apr 2024 $3.00")
            compose.onNode(chart).performScrollTo().assertIsDisplayed()
            val change = compose.onNodeWithContentDescription("$5.00 NZD")
            change.assertDoesNotExist()
            compose.onNode(hasText("Apr 2024 · includes estimates") and hasClickAction())
                .performScrollTo().performClick()
            change.performScrollTo().assertIsDisplayed()
            compose.runOnIdle { hidden.value = true }
            compose.onNode(chart, useUnmergedTree = true).assertDoesNotExist()
        } finally { db.close() }
    }

    @Test fun assetEntryHistoryAndPrivacy() {
        val db = database()
        try {
            val repo = WorthRepository(db)
            val model = WorthViewModel(repo)
            val hidden = mutableStateOf(false)
            compose.setContent {
                val records by repo.records.collectAsState(null)
                PJsLedgerTheme(false) {
                    CompositionLocalProvider(LocalAmountsHidden provides hidden.value) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            records?.let { WorthContent(it, model, false) {} }
                        }
                    }
                }
            }
            fun waitFor(label: String) = compose.waitUntil(10000) {
                compose.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            waitFor("Add asset")
            compose.onNodeWithText("Add asset").performClick()
            compose.onNodeWithText("Asset name").performTextInput("Example cash")
            compose.onNodeWithText("Current value (NZD)").performTextInput("12.34")
            compose.onNodeWithText("Save").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            waitFor("Example cash")
            compose.onNodeWithText("Example cash").performScrollTo().performClick()
            waitFor("Edit asset")
            compose.onNodeWithText("History").performScrollTo().performClick()
            compose.onNodeWithText("Save snapshot", substring = true).performScrollTo().performClick()
            compose.onNodeWithText("Save").performClick()
            waitFor("Saved ·")
            compose.onNodeWithText("Saved ·", substring = true).assertIsNotEnabled()
            compose.runOnIdle { hidden.value = true }
            compose.onNodeWithText("Monthly snapshots").assertDoesNotExist()
            compose.onAllNodes(hasContentDescription(" NZD", substring = true), useUnmergedTree = true)
                .assertCountEquals(0)
        } finally { db.close() }
    }
}
