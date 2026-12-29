package com.pj.ledger

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.preferences.DisplaySettings
import com.pj.ledger.data.preferences.ThemeMode
import com.pj.ledger.data.repository.*
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.debt.DebtState
import com.pj.ledger.ui.income.IncomeEditor
import com.pj.ledger.ui.settings.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class AdminProfileTest {
    @get:Rule val compose = createComposeRule()
    private val settings = DisplaySettings(ThemeMode.Light, false, displayName = "Example Person")

    @Test fun profileIsHiddenWithAmounts() {
        var state by mutableStateOf(settings)
        compose.setContent { ProfileHeader(state) {} }
        compose.onNodeWithText("Example Person").assertExists()
        compose.onNodeWithText("EP").assertExists()
        compose.runOnIdle { state = state.copy(hidden = true) }
        compose.onNodeWithText("Example Person").assertDoesNotExist()
        compose.onNodeWithText("EP").assertDoesNotExist()
    }

    @Test fun screenshotPermissionRequiresUnlockedSessionWhenAppLockIsOn() {
        var state by mutableStateOf(settings)
        var approved by mutableStateOf(false)
        assertFalse(state.copy(setupActive = true).screenshotsAllowed(true, true))
        assertFalse(state.copy(lock = true).screenshotsAllowed(false, true))
        compose.setContent {
            SuperAdmin(state, state.screenshotsAllowed(true, approved), {
                if (state.lock) approved = it else state = state.copy(secure = !it)
            }) {}
        }
        val control = compose.onNodeWithText("Allow screenshots")
        control.assertIsOn().performClick()
        control.assertIsOff().performClick()
        control.assertIsOn()
        compose.runOnIdle { state = settings.copy(lock = true) }
        control.assertIsEnabled().assertIsOff().performClick()
        control.assertIsOn()
        compose.runOnIdle { approved = false }
        control.assertIsOff()
    }

    @Test fun leaveEarnedWithinRoleIsSharedAndCheckedOnSave() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        try {
            val repo = EmploymentRepository(db.employmentDao())
            val role = Employment("role", "Example", "Engineer", "2021-01", "2022-01", 5000000)
            repo.save(role, null)
            val form = IncomeEditor.grant(role = role)
            form.fields[0].text = "Release"
            form.fields[1].text = "2022-02-01"
            val income = IncomeRepository(db.incomeDao())
            assertTrue(runCatching { form.save(repo, income) }.isFailure)
            form.fields[1].text = "2022-01-31"
            form.save(repo, income)
            val grant = repo.records.first().grants.single()
            assertEquals("2022-01-31", grant.earned)
            assertEquals(0, grant.remaining())
            repo.delete(role)
            assertTrue(runCatching { form.save(repo, income) }.isFailure)
            assertEquals(grant, repo.records.first().grants.single())
        } finally { db.close() }
    }

    @Test fun chartUsesOnlyCurrentDebtAndStopsAtZero() {
        val now = LocalDate.of(2026, 12, 1)
        val debt = Debt("debt", "Example", DebtKind.MORTGAGE, 25000, null, 0, 10000, 0,
            Frequency.MONTHLY, now.plusMonths(1).toEpochDay(), null, null, null, false, true, null)
        val proposed = debt.copy(id = "proposal", proposed = true)
        val jobs = EmploymentRecords(emptyList(), null, emptyList(), emptyList())
        fun snapshot(actual: Debt) = DebtState(DebtRecords(listOf(actual, proposed), emptyList(), jobs), now)
        val points = requireNotNull(snapshot(debt).outlook)
        assertEquals(listOf(25000L, 15000L, 5000L, 0L), points.take(4))
        assertEquals(0L, points.last())
        assertNull(snapshot(debt.copy(firstDue = now.minusDays(1).toEpochDay())).outlook)
        assertNull(snapshot(debt.copy(payment = 0)).outlook)
    }
}
