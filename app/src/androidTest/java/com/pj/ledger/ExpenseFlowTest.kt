package com.pj.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.repository.ExpenseRepository
import com.pj.ledger.ui.components.LocalAmountsHidden
import com.pj.ledger.ui.expenses.ExpenseContent
import com.pj.ledger.ui.expenses.ExpenseViewModel
import com.pj.ledger.ui.theme.PJsLedgerTheme
import org.junit.Rule
import org.junit.Test

class ExpenseFlowTest {
    @get:Rule val compose = createComposeRule()

    private fun waitFor(label: String) {
        compose.waitUntil(10000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun tappingIncompleteCategoryEditsExistingRecord() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        val repo = ExpenseRepository(db.expenseDao())
        val model = ExpenseViewModel(repo)
        try {
            kotlinx.coroutines.runBlocking {
                repo.save(com.pj.ledger.data.local.entity.Expense("bill", "Demo lunch", "Food & Dining",
                    null, com.pj.ledger.domain.model.Frequency.MONTHLY))
            }
            compose.setContent {
                PJsLedgerTheme(false) {
                    CompositionLocalProvider(LocalAmountsHidden provides false) {
                        Column(Modifier.verticalScroll(rememberScrollState())) { ExpenseContent(model) }
                    }
                }
            }
            waitFor("Food & Dining")
            compose.onNode(hasText("Food & Dining") and hasClickAction()).performScrollTo().performClick()
            compose.runOnIdle { org.junit.Assert.assertEquals("bill", model.draft?.original?.id) }
            compose.onNodeWithText("Amount per payment (NZD)").performTextInput("10.50")
            compose.onNodeWithText("Save").performSemanticsAction(SemanticsActions.OnClick)
            waitFor("Active expenses")
            val updated = model.state.value?.getOrNull()?.records?.single()
            org.junit.Assert.assertEquals("bill", updated?.id)
            org.junit.Assert.assertEquals(1050L, updated?.cents)
        } finally {
            db.close()
        }
    }

    @Test fun savePauseResumeMaskEditAndDelete() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        val hidden = mutableStateOf(false)
        val model = ExpenseViewModel(ExpenseRepository(db.expenseDao()))
        try {
            compose.setContent {
                PJsLedgerTheme(false) {
                    CompositionLocalProvider(LocalAmountsHidden provides hidden.value) {
                        Column(Modifier.verticalScroll(rememberScrollState())) { ExpenseContent(model) }
                    }
                }
            }
            waitFor("Add expense")
            compose.onNodeWithText("Add expense").performClick()
            compose.onNodeWithText("Name").performTextInput("Example bill")
            compose.onNodeWithText("Amount per payment (NZD)").performTextInput("12.34")
            compose.onNodeWithText("Category or new category").performTextReplacement("Example group")
            compose.onNodeWithText("Save").performClick()
            waitFor("Example bill")
            compose.onNodeWithText("Example group").assertExists()
            compose.onNodeWithText("Pause").assertDoesNotExist()
            compose.onNodeWithText("Example bill").performScrollTo().performClick()
            compose.onNodeWithText("Monthly").performScrollTo().performClick()
            compose.onNode(hasText("Yearly") and hasClickAction()).performClick()
            compose.onAllNodesWithContentDescription("$148.08 NZD").assertCountEquals(3)
            compose.onNodeWithText("Pause").performScrollTo().performClick()
            waitFor("Resume")
            compose.onNodeWithContentDescription("$0.00 NZD").assertExists()
            compose.onNodeWithText("Resume").performScrollTo().performClick()
            waitFor("Pause")
            compose.runOnIdle { hidden.value = true }
            compose.onNodeWithText("Spending by category").assertDoesNotExist()
            compose.onAllNodesWithContentDescription("$148.08 NZD", useUnmergedTree = true).assertCountEquals(0)
            compose.runOnIdle { hidden.value = false }
            compose.onNodeWithText("Edit").performScrollTo().performClick()
            compose.onNodeWithText("Amount per payment (NZD)").performTextReplacement("5.00")
            compose.onNodeWithText("5.00").assertExists()
            // The IME can move the action row during touch injection.
            compose.onNodeWithText("Save").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(10000) { compose.onAllNodesWithText("Save").fetchSemanticsNodes().isEmpty() }
            compose.waitUntil(10000) {
                compose.onAllNodesWithContentDescription("$60.00 NZD").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Edit").performScrollTo().performClick()
            compose.onNodeWithText("Delete expense").performScrollTo().performClick()
            compose.onNodeWithText("Delete").performClick()
            waitFor("No recurring expenses")
        } finally {
            db.close()
        }
    }
}
