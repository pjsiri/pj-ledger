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

    @Test fun encryptedRestoreOnFreshDatabase() = runBlocking(Dispatchers.IO) {
        val first = fresh()
        val second = fresh()
        try {
            val source = RecoveryRepository(first)
            val target = RecoveryRepository(second)
            first.worthDao().save(Asset("a", "Fictional", AssetKind.SAVINGS, 100, false))
            first.goalDao().save(Goal("g", "Fund", 800, null, 5, Frequency.WEEKLY, assetId = "a"))
            val password = UUID.randomUUID().toString()
            val original = source.read()
            val file = PortableFile.encrypt(original.bytes(), password)
            first.close()
            val restored = Archive.decode(PortableFile.decrypt(file, password).second)
            target.replace(target.read(), restored)
            assertEquals(original, target.read())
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
