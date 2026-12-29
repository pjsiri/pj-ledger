package com.pj.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.pj.ledger.ui.components.*
import com.pj.ledger.ui.theme.PJsLedgerTheme
import org.junit.Rule
import org.junit.Test

class DashboardInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun inspectSeriesAndAllocationThenHide() {
        val hidden = mutableStateOf(false)
        compose.setContent {
            PJsLedgerTheme(true) {
                CompositionLocalProvider(LocalAmountsHidden provides hidden.value) {
                    Column {
                        Series(listOf("Jan", "Feb"), listOf(500L, 800L))
                        AllocationRing(listOf("Cash" to 200L, "Other" to 300L))
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("$8.00 NZD").assertExists()
        compose.onNodeWithText("Previous").performClick()
        compose.onNodeWithContentDescription("$5.00 NZD").assertExists()
        val chart = compose.onNodeWithContentDescription("Allocation chart")
        chart.performTouchInput {
            down(percentOffset(.9f, .5f))
            moveTo(percentOffset(.1f, .5f), 150)
        }
        compose.onNodeWithText("Other").assertIsSelected()
        chart.performTouchInput { up() }
        chart.performTouchInput { click(percentOffset(.9f, .5f)) }
        compose.onNodeWithText("Cash").assertIsSelected()
        compose.onNodeWithText("Other").performClick().assertIsSelected()
        compose.runOnIdle { hidden.value = true }
        compose.onAllNodes(hasContentDescription("NZD", substring = true), useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodes(hasText("%", substring = true), useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Previous").assertDoesNotExist()
    }
}
