package com.pj.ledger

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.pj.ledger.data.backup.*
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.model.Frequency
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RecoveryDatabaseTest {
    private fun fresh() = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, LedgerDatabase::class.java
    ).build()

    @Test fun encryptedPersonalImportNeedsReviewAndIsRepeatable() = runBlocking(Dispatchers.IO) {
        val db = fresh()
        try {
            val repo = RecoveryRepository(db)
            val initial = repo.read()
            val input = """{
                "schemaVersion":1,"moneyUnit":"NZD dollars, including cents","currency":"NZD",
                "asOf":"2026-06-01",
                "employment":[{"name":"Demo","from":"2025-01","to":null,"annualBaseNZD":45000.25,
                    "onCall":{"payment":35,"everyWeeks":3}}],
                "payroll":{"employeeKiwiSaverPercent":3.5,"otherTaxableAnnual":0},
                "debts":{"studentLoan":{"balance":1000.50,"extraMonthly":2},
                    "mortgage":{"principal":50000,"annualRatePercent":5.2,"termYears":10,
                        "payment":450,"frequency":"Fortnightly","includeInBudget":true,"includeInActualNetWorth":false}},
                "nonTaxableIncome":[{"name":"Demo benefit","amount":10,"freq":"Weekly","status":"Proposed"}],
                "daysInLieu":{"recordedRelease":{"name":"Demo leave","status":"Approved","days":1,"earnedDate":null}},
                "assets":{"accounts":[{"id":"a","name":"Demo","category":"Cash","amount":null}],
                    "home":{"owned":false,"actualValue":null,"planningEstimate":60000}},
                "goalsToReview":[{"linkedAssetId":"a","name":"Example","target":123.45,"contribution":null}],
                "budgetFromEarlierRecordsToReview":[{"id":"b","name":"Example","cat":"Other","amount":null,"freq":"Monthly"}]
            }""".encodeToByteArray()
            val password = UUID.randomUUID().toString()
            val file = PortableFile.encrypt(input, password, true)
            val (kind, bytes) = PortableFile.decrypt(file, password)
            assertTrue(kind)
            val preview = Profile.read(bytes, initial)
            assertEquals(initial, preview.merge(initial, emptyMap()))
            assertFalse(preview.rows.any { it.table == "leave" || it.table == "debts" })
            val dates = ProfileDates(java.time.LocalDate.of(2027, 2, 1), java.time.LocalDate.of(2024, 5, 1))
            val mapped = Profile.fromDocument(requireNotNull(preview.source), initial, dates)
            val result = mapped.merge(initial, mapped.rows.associate { it.token to it.fields.toSet() })
            assertEquals(initial, repo.read())
            assertEquals(4500025L, result.jobs.single().salary)
            assertEquals(3, result.jobs.single().interval)
            assertEquals(2400L, result.payroll.single().voluntary)
            assertNull(result.expenses.single().cents)
            assertEquals("a", result.goals.single().assetId)
            assertNull(result.assets.single { it.id == "a" }.cents)
            assertEquals(1, result.leave.single().remaining())
            assertTrue(result.debts.single().proposed)
            assertEquals("PROPOSED", result.income.single().status.name)
            repo.replace(initial, result)
            val repeated = Profile.fromDocument(requireNotNull(preview.source), repo.read(), dates)
            assertTrue(repeated.rows.isEmpty())
        } finally {
            db.close()
        }
    }

    @Test fun wipeChecksForChangesAndRollsBackFailedDeletes() = runBlocking(Dispatchers.IO) {
        val db = fresh()
        try {
            val repo = RecoveryRepository(db)
            val empty = Archive.empty()
            db.worthDao().save(Asset("a", "Demo", AssetKind.CASH, 100, false))
            db.goalDao().save(Goal("g", "Goal", 500, null, 50, Frequency.MONTHLY, assetId = "a"))
            val before = repo.read()
            assertTrue(runCatching { repo.replace(empty, empty) }.isFailure)
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER stop_reset BEFORE DELETE ON assets BEGIN SELECT RAISE(ABORT, 'test'); END")
            assertTrue(runCatching { repo.replace(before, empty) }.isFailure)
            assertEquals(before, repo.read())
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER stop_reset")
            repo.replace(before, empty)
            assertEquals(empty, repo.read())
        } finally {
            db.close()
        }
    }

    @Test fun manualDepositsHandleSkipsMissingAmountsAndRollback() = runBlocking(Dispatchers.IO) {
        val db = fresh()
        try {
            val dao = db.goalDao()
            val today = com.pj.ledger.domain.calculator.aucklandToday().toEpochDay()
            val goal = Goal("g", "Example", 500, null, 30, Frequency.WEEKLY, firstDepositDay = today - 14)
            dao.save(goal)
            assertTrue(runCatching { dao.record(goal, today - 14, DepositDecision.ADD, 30, null) }.isFailure)
            dao.record(goal, today - 14, DepositDecision.SKIP, 0, null)
            val known = goal.copy(saved = 60)
            dao.save(known)
            dao.record(known, today - 7, DepositDecision.INCLUDED, 30, 60)
            assertEquals(60L, dao.findGoal("g")?.saved)
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER stop_receipt BEFORE INSERT ON goal_deposits BEGIN SELECT RAISE(ABORT, 'test'); END")
            assertTrue(runCatching { dao.record(known, today, DepositDecision.ADD, 20, 60) }.isFailure)
            assertEquals(60L, dao.findGoal("g")?.saved)
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER stop_receipt")
            dao.record(known, today, DepositDecision.ADD, 20, 60)
            assertEquals(80L, dao.findGoal("g")?.saved)
            dao.remove(known)
            assertEquals(3, db.archiveDao().deposits().size)
        } finally { db.close() }
    }

    @Test fun encryptedRestoreOnFreshDatabase() = runBlocking(Dispatchers.IO) {
        val first = fresh()
        val second = fresh()
        try {
            val source = RecoveryRepository(first)
            val target = RecoveryRepository(second)
            first.worthDao().save(Asset("a", "Fictional", AssetKind.SAVINGS, 100, false))
            val today = com.pj.ledger.domain.calculator.aucklandToday().toEpochDay()
            val goal = Goal("g", "Fund", 800, null, 5, Frequency.WEEKLY, assetId = "a", firstDepositDay = today)
            first.goalDao().save(goal)
            first.goalDao().record(goal, today, DepositDecision.ADD, 5, 100)
            assertEquals(105L, first.goalDao().findAsset("a")?.cents)
            assertTrue(runCatching { first.goalDao().record(goal, today, DepositDecision.ADD, 5, 105) }.isFailure)
            val password = UUID.randomUUID().toString()
            val original = source.read()
            val file = PortableFile.encrypt(original.bytes(), password)
            first.close()
            val restored = Archive.decode(PortableFile.decrypt(file, password).second)
            target.replace(target.read(), restored)
            assertEquals(original, target.read())
            assertEquals(1, restored.deposits.size)
            assertTrue(runCatching { second.goalDao().record(goal, today, DepositDecision.ADD, 5, 105) }.isFailure)
            target.replace(target.read(), Archive.empty())
            assertEquals(Archive.empty(), target.read())
        } finally {
            first.close()
            second.close()
        }
    }

    @Test fun rollsBackAbortedInsertAndRejectsStalePreview() = runBlocking(Dispatchers.IO) {
        val db = fresh()
        try {
            val repo = RecoveryRepository(db)
            val empty = repo.read()
            db.worthDao().save(Asset("a", "Demo", AssetKind.CASH, 500, false))
            val snapshot = repo.read()
            assertTrue(runCatching { repo.replace(empty, empty) }.isFailure)
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER abort_goal BEFORE INSERT ON goals BEGIN SELECT RAISE(ABORT, 'test'); END"
            )
            val replacement = empty.copy(goals = listOf(Goal("g", "Fund", 100, 10, 5, Frequency.MONTHLY)))
            assertTrue(runCatching { repo.replace(snapshot, replacement) }.isFailure)
            assertEquals(snapshot, repo.read())
        } finally {
            db.close()
        }
    }
}
