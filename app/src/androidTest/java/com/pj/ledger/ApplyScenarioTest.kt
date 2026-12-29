package com.pj.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.ui.components.LocalAmountsHidden
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.*
import com.pj.ledger.domain.calculator.aucklandToday
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.domain.model.IncomeStatus
import com.pj.ledger.ui.scenarios.*
import java.time.YearMonth
import kotlinx.coroutines.runBlocking
import org.junit.*

class ApplyScenarioTest {
    @get:Rule val compose = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, LedgerDatabase::class.java
    ).build()
    private val repo = ScenarioRepository(db, OverviewRepository(
        EmploymentRepository(db.employmentDao()), IncomeRepository(db.incomeDao()),
        ExpenseRepository(db.expenseDao()), db.allocationDao(), db.goalDao()
    ), WorthRepository(db))
    private val today = aucklandToday()
    private val day = today.toEpochDay()
    private val dao = db.archiveDao()
    @After fun close() = db.close()

    @Test fun chartTracksSelectionsPeriodAndPrivacy() {
        val hidden = mutableStateOf(false)
        runBlocking {
            db.employmentDao().save(Employment("job", "Example", "Engineer", "2020-01", null, 8000000))
            db.employmentDao().save(PayrollSettings())
            db.incomeDao().save(IncomeEntity("x", "Test", 10000, Frequency.MONTHLY, IncomeStatus.PROPOSED, 1, null, null, null))
            repo.save(Scenario("i", "Extra income", Change.INCOME, day, source = "x"))
        }
        compose.setContent {
            viewModel<ScenarioViewModel> { ScenarioViewModel(repo) }
            CompositionLocalProvider(LocalAmountsHidden provides hidden.value) {
                Column(Modifier.verticalScroll(rememberScrollState())) { ScenariosScreen() }
            }
        }
        fun expect(label: String) = compose.waitUntil(5000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        fun click(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()
        expect("Net income comparison")
        compose.onNodeWithText("No change").assertDoesNotExist()
        click("Net income comparison")
        expect("No change")
        compose.onNodeWithText("Gross employment").assertDoesNotExist()
        click("Preview")
        expect("+$100.00")
        click("Yearly")
        expect("+$1,200.00")
        click("View breakdown")
        compose.onNodeWithText("Gross employment").assertExists()
        compose.runOnIdle { hidden.value = true }
        compose.onNodeWithText("+$1,200.00").assertDoesNotExist()
        runBlocking { Assert.assertEquals(IncomeStatus.PROPOSED, dao.income().single().status) }
    }

    @Test fun raisePreservesHistoryAndCannotReplay() = runBlocking {
        val month = YearMonth.from(today)
        val old = Employment("job", "Example • Engineer", "Role unspecified", month.minusMonths(5).toString(), null, 8000000)
        db.employmentDao().save(old)
        db.employmentDao().save(PayrollSettings())
        val raise = Scenario("a", "Raise", Change.RAISE, day, 500)
        repo.save(raise)
        val review = repo.review(raise)
        Assert.assertEquals(listOf(old), dao.jobs())
        repo.confirm(review)
        Assert.assertTrue(runCatching { repo.confirm(review) }.isFailure)
        val jobs = dao.jobs().sortedBy { it.start }
        Assert.assertEquals(old.copy(end = month.minusMonths(1).toString()), jobs.first())
        Assert.assertEquals("Engineer", jobs.last().title)
        Assert.assertEquals(8400000L, jobs.last().salary)
        Assert.assertTrue(dao.scenarios().isEmpty())
    }

    @Test fun futureAndStalePreviewsLeaveLedgerIntact() = runBlocking {
        val row = Scenario("i", "Invest", Change.INVEST, day, 500)
        repo.save(row.copy(effectiveDay = day + 1))
        Assert.assertTrue(runCatching { repo.review(row.copy(effectiveDay = day + 1)) }.isFailure)
        repo.save(row)
        val review = repo.review(row)
        db.allocationDao().save(AllocationPlan(200, 300))
        Assert.assertTrue(runCatching { repo.confirm(review) }.isFailure)
        Assert.assertEquals(listOf(row), dao.scenarios())
        Assert.assertEquals(AllocationPlan(200, 300), dao.allocations().single())
    }

    @Test fun cancelThenConfirmOnlyOneChange() {
        val row = Scenario("i", "Invest", Change.INVEST, day, 500)
        val other = row.copy(id = "b", value = 600)
        runBlocking { repo.save(row); repo.save(other) }
        val model = ScenarioViewModel(repo)
        compose.setContent { ApplyScenarioButton(model, row) }
        fun review() {
            compose.onNodeWithText("Apply").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Confirm change").fetchSemanticsNodes().isNotEmpty() }
        }
        review()
        compose.onNodeWithText("Cancel").performClick()
        runBlocking { Assert.assertTrue(dao.allocations().isEmpty()) }
        review()
        compose.onNodeWithText("Confirm change").performClick()
        compose.waitUntil(5000) { runBlocking { dao.scenarios() == listOf(other) } }
        runBlocking { Assert.assertEquals(AllocationPlan(500, 0), dao.allocations().single()) }
    }

    @Test fun pairedWithdrawalPreservesProposedOwnershipAndSchedule() = runBlocking {
        val mortgage = Debt("m", "Example", DebtKind.MORTGAGE, 1000000, null, 500, 10000,
            0, Frequency.MONTHLY, day - 100, 240, null, null, true, false, null)
        db.debtDao().save(mortgage)
        db.worthDao().save(Asset("k", "Fund", AssetKind.KIWISAVER, 50000, false))
        val row = Scenario("w", "Deposit", Change.WITHDRAW, day, 30000, "m", "k")
        repo.save(row)
        repo.confirm(repo.review(row))
        Assert.assertEquals(mortgage.copy(balance = 970000, inPlan = true), dao.debts().single())
        Assert.assertEquals(20000L, dao.assets().single().cents)
    }

    @Test fun changeExistingCostsIncomeAndLeave() = runBlocking {
        val expense = Expense("e", "Test", "Other", 500, Frequency.WEEKLY)
        db.expenseDao().save(expense, false)
        db.incomeDao().save(IncomeEntity("x", "Test", 50, Frequency.WEEKLY, IncomeStatus.PROPOSED, 1, null, null, null))
        db.employmentDao().save(PayrollSettings(dailyOverride = 5000))
        db.employmentDao().save(Employment("job", "Example", "Engineer", "2020-01", null, 8000000))
        db.employmentDao().save(LeaveGrant("l", "Test", today.minusYears(2).toString(), 3, true, taken = 1))
        for (row in listOf(Scenario("a", "Test", Change.COST, day, 300, "e"),
            Scenario("b", "Test", Change.INCOME, day, source = "x"),
            Scenario("c", "Test", Change.LEAVE, day, source = "l"))) {
            repo.save(row)
            repo.confirm(repo.review(row))
        }
        Assert.assertEquals(expense.copy(cents = 300), dao.expenses().single())
        Assert.assertEquals(IncomeStatus.CONFIRMED, dao.income().single().status)
        Assert.assertEquals(10000L, dao.leave().single().paidCents)
        Assert.assertEquals(0, dao.leave().single().remaining())
    }
}
