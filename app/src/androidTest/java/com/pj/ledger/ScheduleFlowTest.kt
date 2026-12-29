package com.pj.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.data.repository.WorthRecords
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.components.LocalAmountsHidden
import com.pj.ledger.ui.overview.*
import com.pj.ledger.ui.theme.PJsLedgerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ScheduleFlowTest {
    @get:Rule val compose = createComposeRule()
    private val today = aucklandToday()
    private val goal = Goal("demo", "Demo fund", 10000, 0, 100, Frequency.WEEKLY)

    @Test fun selectingTodaySavesScheduleWithoutPosting() {
        var edited: Goal? = null
        compose.setContent {
            PJsLedgerTheme(false) {
                AllocationEditor(null, listOf(goal), { _, _, changed -> edited = changed.single() }) {}
            }
        }
        compose.onNodeWithText("Demo fund", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Today").performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertEquals(goal.copy(firstDepositDay = today.toEpochDay()), edited) }
    }

    @Test fun remindersAndPaymentsAreHiddenWithAmounts() {
        val hidden = mutableStateOf(false)
        val bill = Expense("b", "Fictional bill", "Other", 150, Frequency.MONTHLY, startDay = today.toEpochDay())
        val records = EmploymentRecords(emptyList(), null, emptyList(), emptyList())
        val now = OverviewInputs(records, emptyList(), listOf(bill), null,
            listOf(goal.copy(firstDepositDay = today.toEpochDay()))).outlook(today).first()
        val worth = WorthRecords(NetWorth(emptyList(), emptyList(), 0L), emptyList())
        val state = ReviewState(worth, emptyList(), upcomingBills(listOf(bill), emptyList(), today), emptyList())
        var opened = false
        compose.setContent {
            PJsLedgerTheme(false) {
                CompositionLocalProvider(LocalAmountsHidden provides hidden.value) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ReviewPanel(now, state, {}, {}, {}, { opened = true })
                    }
                }
            }
        }
        compose.onNodeWithText("Needs attention", substring = true).performClick()
        compose.onAllNodesWithText("Review due deposits (1)").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Next 30 days").performScrollTo().performClick()
        compose.onNodeWithText("Fictional bill").assertExists()
        compose.onNodeWithText("Monthly snapshot", substring = true).assertExists()
        compose.runOnIdle { assertTrue(opened); hidden.value = true }
        compose.onNodeWithText("Needs attention", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Fictional bill").assertDoesNotExist()
        compose.onAllNodes(hasContentDescription("NZD", substring = true), useUnmergedTree = true).assertCountEquals(0)
    }
}
