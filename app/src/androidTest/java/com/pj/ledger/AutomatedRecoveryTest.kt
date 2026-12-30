package com.pj.ledger

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import com.pj.ledger.data.backup.*
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.local.entity.Asset
import com.pj.ledger.data.local.entity.AssetKind
import com.pj.ledger.data.preferences.*
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AutomatedRecoveryTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as LedgerApplication
    private val settings = PortableSettings(ThemeMode.Light, AccentTheme.Blue, listOf(500L))
    private val ledger = Archive.empty().copy(assets = listOf(Asset("demo", "Example", AssetKind.CASH, 20, false)))

    @Test fun wrappedKeyReopensAndTamperingIsRejected() {
        val alias = "test-" + UUID.randomUUID()
        val directory = File(app.cacheDir, alias)
        check(directory.mkdir())
        try {
            val keys = BackupSecrets(directory, alias)
            val password = keys.local()
            val second = UUID.randomUUID().toString()
            keys.store("drive", second)
            val fresh = BackupSecrets(directory, alias)
            assertEquals(password, fresh.local())
            assertEquals(second, fresh.read("drive"))
            val encrypted = File(directory, "wrapped-drive")
            assertFalse(encrypted.readBytes().decodeToString().contains(second))
            encrypted.writeBytes(encrypted.readBytes().apply { this[lastIndex] = (last().toInt() xor 1).toByte() })
            assertThrows(Exception::class.java) { fresh.read("drive") }
            assertEquals(password, fresh.local())
        } finally {
            directory.deleteRecursively()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }

    @Test fun safetyCopyAndFailedPreferenceWriteProtectTheOriginal() = runBlocking(Dispatchers.IO) {
        val directory = File(app.cacheDir, UUID.randomUUID().toString())
        val password = UUID.randomUUID().toString()
        val local = LocalBackups(directory)
        val db = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).build()
        try {
            val repo = RecoveryRepository(db)
            repo.replace(Archive.empty(), ledger)
            val before = Snapshot.current(repo.read(), settings)
            assertTrue(local.save(before, password, safety = true))
            try {
                repo.replace(ledger, Archive.empty()) { throw IOException() }
                fail("A failed preference write must abort replacement")
            } catch (_: IOException) { /* Expected. */ }
            assertEquals(ledger, repo.read())
            val copy = local.entries().single()
            assertTrue(copy.safety)
            assertEquals(before, LocalBackups(directory).open(copy.name, password))
        } finally {
            db.close()
            directory.deleteRecursively()
        }
        Unit
    }

    @Test fun schedulesSurviveReconciliationWithoutDuplicates() = runBlocking(Dispatchers.IO) {
        val manager = WorkManager.getInstance(app)
        app.backups.schedule()
        app.backups.schedule()
        val state = app.backups.state.value
        fun count(name: String) = manager.getWorkInfosForUniqueWork(name).get(30, TimeUnit.SECONDS)
            .count { !it.state.isFinished }
        assertEquals(if (state.local) 1 else 0, count("ledger.local"))
        assertEquals(if (state.cloud) 1 else 0, count("ledger.drive"))
    }
}
