package com.pj.ledger

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.data.repository.ExpenseRepository
import com.pj.ledger.data.repository.IncomeRepository
import com.pj.ledger.domain.model.*
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class LedgerDatabaseTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @get:Rule val helper = MigrationTestHelper(instrumentation, LedgerDatabase::class.java)

    @Test fun goalLinkIsUniqueAndCannotDeleteItsAsset() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        try {
            val worth = com.pj.ledger.data.repository.WorthRepository(db)
            val asset = com.pj.ledger.data.local.entity.Asset("a", "Buffer",
                com.pj.ledger.data.local.entity.AssetKind.SAVINGS, 100L, false)
            val goal = com.pj.ledger.data.local.entity.Goal("g", "Fund", 500L, null, 50L,
                Frequency.MONTHLY, assetId = asset.id)
            worth.save(asset)
            db.goalDao().save(goal)
            assertTrue(runCatching { db.goalDao().save(goal.copy(id = "other")) }.isFailure)
            assertTrue(runCatching { worth.remove(asset) }.isFailure)
            assertEquals(listOf(goal), db.goalDao().observe().first())
            val plan = com.pj.ledger.data.local.entity.AllocationPlan(100, 200)
            val changed = goal.copy(contribution = 75L, interval = 2)
            db.allocationDao().saveContributions(plan, listOf(changed))
            assertEquals(listOf(changed), db.goalDao().observe().first())
            assertTrue(runCatching {
                db.allocationDao().saveContributions(plan.copy(cash = 300L), listOf(goal, goal.copy(id = "deleted")))
            }.isFailure)
            assertEquals(plan, db.allocationDao().observe().first())
            assertEquals(listOf(changed), db.goalDao().observe().first())
            db.goalDao().remove(goal)
            assertEquals(listOf(asset), db.worthDao().assets())
        } finally {
            db.close()
        }
    }

    @Test fun observesEditsWithoutDuplicates() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        try {
            val repo = IncomeRepository(db.incomeDao())
            val row = RecurringIncome(
                "demo", "Example", null, Frequency.WEEKLY, IncomeStatus.PROPOSED, 6,
                LocalDate.of(2028, 2, 29), LocalDate.of(2029, 1, 1), "Fictional"
            )
            val edited = row.copy(cents = 0, status = IncomeStatus.CONFIRMED)
            withTimeout(10000) {
                val updates = kotlinx.coroutines.channels.Channel<List<RecurringIncome>>()
                val observer = launch { repo.records.take(4).collect { updates.send(it) } }
                assertTrue(updates.receive().isEmpty())
                repo.save(row)
                assertEquals(listOf(row), updates.receive())
                repo.save(edited)
                assertEquals(listOf(edited), updates.receive())
                repo.delete(row.id)
                assertTrue(updates.receive().isEmpty())
                observer.join()
            }
        } finally {
            db.close()
        }
    }

    @Test fun compensationChangesAreAtomic() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        try {
            val dao = db.employmentDao()
            val old = com.pj.ledger.data.local.entity.Employment(
                "old", "Example", "Team member", "2025-01", "2025-12", 6000000)
            val next = old.copy(id = "next", start = "2026-01", end = null)
            dao.save(old)
            dao.save(next)
            val raise = old.copy(id = "raise", start = "2025-04", salary = 6200000)
            try {
                dao.save(raise.copy(end = "2026-01"), old.id)
                fail("Expected overlap rejection")
            } catch (_: IllegalArgumentException) {
                assertEquals(listOf(old, next), dao.history().first())
            }
            dao.save(raise, old.id)
            assertEquals(listOf(old.copy(end = "2025-03"), raise, next), dao.history().first())
        } finally {
            db.close()
        }
    }

    @Test fun customCategoriesSurviveLastExpenseAndCaseChanges() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).build()
        try {
            val repo = ExpenseRepository(db.expenseDao())
            val sample = Expense("demo", "Example", "Example group", null, Frequency.WEEKLY, 6)
            repo.save(sample)
            repo.setPaused(sample.id, true)
            assertEquals(sample.copy(paused = true), repo.records.first().single())
            repo.delete(sample.id)
            assertTrue(repo.records.first().isEmpty())
            assertTrue("Example group" in repo.categories.first())
            repo.save(sample.copy(category = " example GROUP ", cents = 0))
            assertEquals(sample.copy(cents = 0), repo.records.first().single())
            assertEquals(1, repo.categories.first().count { it.equals("Example group", true) })
        } finally {
            db.close()
        }
    }

    @Test fun upgradePreservesExistingRecordAndAllowsNotes() {
        val name = "fictional-migration-test.db"
        helper.createDatabase(name, 1).use { old ->
            old.execSQL(
                """INSERT INTO non_taxable_income
                   (id, name, cents, frequency, status, interval, startDay, endDay)
                   VALUES ('legacy', 'Example', 12345, 'MONTHLY', 'CONFIRMED', 1, 0, NULL)"""
            )
        }
        helper.runMigrationsAndValidate(name, 2, true).close()
        helper.runMigrationsAndValidate(name, 3, true).close()
        helper.runMigrationsAndValidate(name, 4, true).close()
        helper.runMigrationsAndValidate(name, 5, true).close()
        helper.runMigrationsAndValidate(name, 6, true).close()
        helper.runMigrationsAndValidate(name, 7, true).close()
        helper.runMigrationsAndValidate(name, 8, true).close()
        helper.runMigrationsAndValidate(name, 9, true).close()
        helper.runMigrationsAndValidate(name, 10, true).use { old ->
            old.execSQL("INSERT INTO goals (id,name,target,saved,contribution,frequency,interval,investment) VALUES ('legacy','Example',500,100,25,'WEEKLY',1,0)")
        }
        helper.runMigrationsAndValidate(name, 11, true).use { upgraded ->
            upgraded.execSQL("""INSERT INTO employment
                (id, employer, title, start, salary, allowance, frequency, interval, extras, estimated)
                VALUES ('example', 'Example · Senior Software Engineer', 'RRole unspecificied', '2025-01', 500, 0, 'WEEKLY', 1, 0, 0)""")
            upgraded.query("SELECT saved, contribution, firstDepositDay FROM goals WHERE id='legacy'").use {
                assertTrue(it.moveToFirst())
                assertEquals(100L, it.getLong(0))
                assertEquals(25L, it.getLong(1))
                assertTrue(it.isNull(2))
            }
        }
        helper.runMigrationsAndValidate(name, 12, true).use { upgraded ->
            upgraded.query("SELECT employer, title, salary, overtimeHours FROM employment WHERE id='example'").use {
                assertTrue(it.moveToFirst())
                assertEquals("Example", it.getString(0))
                assertEquals("Senior Software Engineer", it.getString(1))
                assertEquals(500L, it.getLong(2))
                assertTrue(it.isNull(3))
            }
        }
        val db = Room.databaseBuilder(context, LedgerDatabase::class.java, name).build()
        try {
            runBlocking {
                val repo = IncomeRepository(db.incomeDao())
                val expected = RecurringIncome(
                    "legacy", "Example", 12345, Frequency.MONTHLY, IncomeStatus.CONFIRMED,
                    start = LocalDate.ofEpochDay(0)
                )
                assertEquals(listOf(expected), repo.records.first())
                val updated = expected.copy(notes = "Reviewed")
                repo.save(updated)
                assertEquals(listOf(updated), repo.records.first())
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
