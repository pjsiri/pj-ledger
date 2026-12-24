package com.pj.ledger

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.pj.ledger.data.local.entity.Employment
import com.pj.ledger.ui.components.*
import org.junit.Rule
import org.junit.Test

class EmploymentChartTest {
    @get:Rule val compose = createComposeRule()

    @Test fun reverseOrderPointSelectionAndMasking() {
        val hide = mutableStateOf(false)
        compose.setContent {
            val charts = remember { ChartSelections() }
            CompositionLocalProvider(LocalAmountsHidden provides hide.value, LocalChartSelections provides charts) {
                Column(Modifier.dismissChartsOnTap(charts)) {
                    EmploymentChart(listOf(
                    Employment("n", "Current role", "Demo", "2026-01", null, 6000000),
                    Employment("o", "Earlier role", "Demo", "2022-01", "2024-02", 3000000, estimated = true)
                    ), gross = false, month = "2026-06")
                }
            }
        }
        compose.onNodeWithText("Current role").assertExists()
        compose.onNodeWithContentDescription("Employment history.", substring = true).performTouchInput {
            click(centerLeft)
        }
        compose.onNodeWithText("Earlier role").assertExists()
        compose.onNodeWithText("Estimated", substring = true).assertExists()
        compose.onNodeWithContentDescription("$30,000.00 NZD").assertExists()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Current role").assertExists()
        compose.onNodeWithContentDescription("Employment history.", substring = true).performTouchInput {
            swipeLeft()
        }
        compose.onNodeWithText("Earlier role").assertExists()
        compose.onNodeWithText("Earlier role").performTouchInput { click() }
        compose.onNodeWithText("Earlier role").assertDoesNotExist()
        compose.onNodeWithText("Current role").assertExists()
        compose.runOnIdle { hide.value = true }
        compose.onNodeWithText("Current role").assertDoesNotExist()
        compose.onAllNodes(hasContentDescription("NZD", substring = true)).assertCountEquals(0)
    }
}
