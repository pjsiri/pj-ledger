package com.pj.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import com.pj.ledger.domain.calculator.aucklandToday
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.*
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.components.LocalAmountsHidden
import com.pj.ledger.ui.debt.DebtDraft
import com.pj.ledger.ui.debt.DebtViewModel
import com.pj.ledger.ui.debt.DebtContent
import com.pj.ledger.ui.theme.PJsLedgerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class DebtFlowTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun sharesBalancesAndLinksOnce() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        try {
            val jobs = EmploymentRepository(db.employmentDao())
            val repo = DebtRepository(db.debtDao(), db.expenseDao(), jobs)
            val bills = ExpenseRepository(db.expenseDao(), db.debtDao().observe())
            jobs.save(PayrollSettings(employeeBps = 600))
            repo.updateLoan(10000, 200)
            assertEquals(PayrollSettings(employeeBps = 600, loanBalance = 10000, voluntary = 200),
                jobs.records.first().settings)
            val original = Expense("bill", "Example", "Mortgage", 5000, Frequency.MONTHLY)
            bills.save(original)
            val draft = DebtDraft().apply {
                name = "Example loan"
                payment = "100"
                extra = "2.50"
                rate = "5.25"
                due = "2027-01-01"
                balance = "2000"
                linked = "bill"
            }
            draft.persist(repo)
            assertEquals(10250L, bills.records.first().single().cents!!)
            try {
                repo.save(draft.debt().copy(id = "another"))
                fail("Duplicate link should fail")
            } catch (_: IllegalArgumentException) {
                assertEquals(1, repo.records.first().debts.size)
            }
            repo.delete(draft.debt())
            assertEquals(listOf(original), bills.records.first())
        } finally {
            db.close()
        }
    }

    @Test fun scheduleAndMasking() {
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        try {
            val repo = DebtRepository(db.debtDao(), db.expenseDao(), EmploymentRepository(db.employmentDao()))
            val model = DebtViewModel(repo)
            val hidden = mutableStateOf(false)
            runBlocking {
                repo.save(Debt("sample", "Demo", DebtKind.CARD, 12345, null, 0, 10000, 0,
                    Frequency.MONTHLY, aucklandToday().plusDays(1).toEpochDay(), null, null, null, false, false, null))
            }
            compose.setContent {
                PJsLedgerTheme(false) {
                    CompositionLocalProvider(LocalAmountsHidden provides hidden.value) {
                        Column(Modifier.verticalScroll(rememberScrollState())) { DebtContent(model) {} }
                    }
                }
            }
            compose.waitUntil(10000) { compose.onAllNodesWithText("Demo").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Debt outlook").assertExists()
            val bars = compose.onNodeWithContentDescription("Debt projection by month").performScrollTo()
            bars.performTouchInput {
                down(centerRight)
                moveTo(center, 150)
            }
            bars.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Month 6"))
            bars.performTouchInput {
                moveTo(centerLeft, 150)
                up()
            }
            bars.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Today"))
            bars.performTouchInput { click(centerRight) }
            bars.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Month 12"))
            compose.onNodeWithText("Demo").performScrollTo().performClick()
            compose.onNodeWithText("Repayment schedule").performScrollTo().performClick()
            compose.onNodeWithText("Estimated repayments").assertIsDisplayed()
            compose.onNodeWithText("Close").performClick()
            compose.runOnIdle { hidden.value = true }
            compose.onNodeWithText("Debt outlook").assertDoesNotExist()
            compose.onNodeWithText("Repayment schedule").assertDoesNotExist()
            compose.onNodeWithText("Add debt").assertIsNotEnabled()
            compose.onAllNodes(hasContentDescription(" NZD", substring = true), useUnmergedTree = true)
                .assertCountEquals(0)
        } finally {
            db.close()
        }
    }
}
