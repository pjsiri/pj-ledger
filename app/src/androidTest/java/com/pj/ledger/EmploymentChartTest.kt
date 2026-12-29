package com.pj.ledger

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.pj.ledger.data.local.entity.Employment
import com.pj.ledger.ui.components.*
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.domain.calculator.IncomeState
import com.pj.ledger.ui.income.EmploymentTimeline
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class EmploymentChartTest {
    @get:Rule val compose = createComposeRule()

    @Test fun timelineKeepsEachRoleExpandableAndMasksCompensation() {
        val jobs = listOf(
            Employment("a", "Example", "Assistant", "2024-01", "2025-11", 1000000),
            Employment("b", "Example", "Analyst", "2026-01", null, 2000000)
        )
        val state = IncomeState(EmploymentRecords(jobs, null, emptyList(), emptyList()),
            emptyList(), LocalDate.of(2026, 6, 1))
        val hidden = mutableStateOf(false)
        var opened = false
        compose.setContent {
            CompositionLocalProvider(LocalAmountsHidden provides hidden.value) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    EmploymentTimeline(state) { opened = true }
                }
            }
        }
        compose.onNodeWithText("CURRENT").assertExists()
        compose.onNodeWithText("Employment gap", substring = true).assertExists()
        compose.onNodeWithText("Analyst").performClick()
        compose.onNodeWithText("Edit").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(opened); hidden.value = true }
        compose.onNodeWithText("Edit").assertIsNotEnabled()
        compose.onAllNodes(hasContentDescription("NZD", substring = true), useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Analyst").performScrollTo().performClick()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        compose.onNodeWithText("Assistant").performScrollTo().performClick()
        compose.onNodeWithText("Annual base").assertExists()
    }

    @Test fun steepDragFromLatestMarkerTracksBeforeLifting() {
        lateinit var scroll: androidx.compose.foundation.ScrollState
        compose.setContent {
            scroll = rememberScrollState()
            CompositionLocalProvider(LocalAmountsHidden provides false, LocalChartSelections provides remember { ChartSelections() }) {
                Column(Modifier.verticalScroll(scroll)) {
                    EmploymentChart(listOf(
                        Employment("a", "First", "Example", "2018-01", "2025-11", 1000000),
                        Employment("b", "Middle", "Example", "2025-12", "2025-12", 2000000),
                        Employment("c", "Latest", "Example", "2026-01", null, 9000000)
                    ), gross = false, month = "2026-06")
                    Spacer(Modifier.height(900.dp))
                }
            }
        }
        val plot = compose.onNodeWithContentDescription("Employment history.", substring = true)
        plot.performTouchInput {
            down(Offset(width * 0.99f, height * 0.10f))
            moveTo(Offset(width * 0.98f, height * 0.77f), 160)
        }
        compose.onNodeWithText("Middle").assertExists()
        compose.runOnIdle { assertEquals(0, scroll.value) }
        plot.performTouchInput { up() }
        plot.performTouchInput { swipeUp() }
        compose.runOnIdle { assertTrue(scroll.value > 0) }
    }

    @Test fun markerMovesBetweenRecordedPoints() {
        val points = listOf(Offset(0f, 100f), Offset(5f, 0f))
        val (point, nearest) = chartPosition(points, Offset(5f, 25f), true)
        assertTrue(point.y in 24f..26f)
        assertEquals(1, nearest)
        assertEquals(0, chartPosition(points, Offset(4f, 85f), true).second)
    }

    @Test fun totalCompLabelsOnlySelectedRolesWithOnCall() {
        compose.setContent {
            CompositionLocalProvider(LocalAmountsHidden provides false, LocalChartSelections provides remember { ChartSelections() }) {
                EmploymentChart(listOf(
                    Employment("a", "Earlier", "Assistant", "2024-01", "2025-12", 3000000),
                    Employment("b", "Current", "Engineer", "2026-01", null, 5000000, allowance = 500)
                ), gross = true, month = "2026-06")
            }
        }
        compose.onNodeWithText("on-call", substring = true).assertExists()
        compose.onNodeWithText("Previous").performClick()
        compose.onNodeWithText("on-call", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Annual rate · Base salary").assertExists()
    }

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
