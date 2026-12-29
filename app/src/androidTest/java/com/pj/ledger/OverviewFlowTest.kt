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
import com.pj.ledger.data.repository.*
import com.pj.ledger.domain.model.*
import com.pj.ledger.ui.components.*
import com.pj.ledger.ui.overview.Dashboard
import com.pj.ledger.ui.theme.PJsLedgerTheme
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

class OverviewFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun activeRecordsDriveTotalsAndPrivacy() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        val bills = ExpenseRepository(db.expenseDao())
        val income = IncomeRepository(db.incomeDao())
        val jobs = EmploymentRepository(db.employmentDao())
        val repo = OverviewRepository(jobs, income, bills, db.allocationDao(), db.goalDao())
        val hidden = mutableStateOf(false)
        val date = LocalDate.of(2026, 6, 1)
        try {
            runBlocking {
                jobs.save(Employment("a", "Example", "Role", "2025-01", null, 0), null)
                jobs.save(PayrollSettings())
                repo.save(Goal("g", "Demo goal", 10000L, 200L, 0L, Frequency.MONTHLY))
                income.save(RecurringIncome("n", "Example", 10000, Frequency.MONTHLY, IncomeStatus.CONFIRMED))
                bills.save(Expense("b", "Example", "Water", 4000, Frequency.MONTHLY))
            }
            compose.setContent {
                val state by repo.inputs.collectAsState(null)
                PJsLedgerTheme(false) {
                    val charts = remember { ChartSelections() }
                    CompositionLocalProvider(LocalAmountsHidden provides hidden.value, LocalChartSelections provides charts) {
                        Column(Modifier.dismissChartsOnTap(charts).verticalScroll(rememberScrollState())) {
                            state?.let {
                                Dashboard(it.outlook(date)) { investments, cash, changes ->
                                    repo.saveContributions(AllocationPlan(investments.toLong() * 100, cash.toLong() * 100), changes)
                                }
                            }
                        }
                    }
                }
            }
            fun waitFor(text: String) = compose.waitUntil(10000) {
                compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            }
            waitFor("60.0% saved")
            compose.onNodeWithText("Planning assumptions").assertDoesNotExist()
            compose.onNodeWithText("Spending by category").performScrollTo().performClick()
            compose.onNode(hasText("Known costs · monthly") and hasContentDescription("$40.00 NZD")).assertExists()
            compose.onNodeWithText("Monthly avg.").performScrollTo().performClick()
            compose.onNode(hasText("Yearly") and hasClickAction()).performClick()
            compose.onNode(hasText("Known costs · yearly") and hasContentDescription("$480.00 NZD")).assertExists()
            for (label in listOf("Savings", "Unallocated cash")) {
                compose.onNode(hasText(label) and hasContentDescription("$720.00 NZD")).assertExists()
            }
            compose.onNodeWithContentDescription("Spending breakdown.", substring = true)
                .performScrollTo().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.9f, center.y)) }
            compose.onNodeWithText("Edit Water ›").assertExists()
            compose.onNodeWithText("Known costs · yearly").performScrollTo().performTouchInput { click() }
            compose.onNodeWithText("Edit Water ›").assertDoesNotExist()
            val ring = compose.onNodeWithContentDescription("Spending breakdown.", substring = true)
            ring.performScrollTo().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.9f, center.y)) }
            compose.onNodeWithText("Edit Water ›").assertExists()
            ring.performTouchInput { click(center) }
            compose.onNodeWithText("Edit Water ›").assertDoesNotExist()
            compose.onNodeWithText("Cash flow").performScrollTo().performClick()
            compose.onNodeWithText("Set contributions").performScrollTo().performClick()
            compose.onNodeWithText("Investments").performTextInput("10")
            compose.onNodeWithText("Cash savings").performTextInput("5")
            compose.onNodeWithText("Demo goal", substring = true).performScrollTo().performClick()
            compose.onNodeWithText("Cash (NZD)").performScrollTo().performTextReplacement("8")
            compose.onNodeWithText("Save").performClick()
            waitFor("Edit contributions")
            compose.onNode(hasText("Unallocated cash") and hasContentDescription("$504.00 NZD")).assertExists()
            runBlocking { bills.setPaused("b", true) }
            waitFor("100.0% saved")
            compose.runOnIdle { hidden.value = true }
            waitFor("Charts and outlook hidden")
            compose.onAllNodesWithContentDescription("$1,200.00 NZD", useUnmergedTree = true).assertCountEquals(0)
            compose.onNodeWithText("100.0% saved").assertDoesNotExist()
            compose.onNodeWithText("Employment history").assertDoesNotExist()
        } finally {
            db.close()
        }
    }
}
