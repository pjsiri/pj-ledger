package com.pj.ledger

import com.pj.ledger.data.backup.*
import com.pj.ledger.data.local.entity.Asset
import com.pj.ledger.data.local.entity.AssetKind
import com.pj.ledger.data.preferences.*
import java.io.File
import java.io.IOException
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AutomaticBackupTest {
    @get:Rule val temp = TemporaryFolder()
    private val password = UUID.randomUUID().toString()
    private fun data(n: Long) = Snapshot.current(
        Archive.empty().copy(assets = listOf(Asset("fiction", "Demo", AssetKind.CASH, n, false))),
        PortableSettings(ThemeMode.Dark, AccentTheme.Wine, listOf(100L))
    )

    @Test fun interruptedWriteAndRotationKeepThreeVerifiedGenerations() {
        val files = LocalBackups(temp.root)
        for (n in 1L..4L) assertTrue(files.save(data(n), password))
        val pending = File(temp.root, "aborted.pending").apply { writeBytes(byteArrayOf(0)) }
        assertFalse(files.save(data(4), password))
        assertFalse(pending.exists())
        assertEquals(listOf(4L, 3L, 2L), files.entries().map {
            files.open(it.name, password).records.assets.single().cents
        })
        val names = files.entries()
        assertThrows(Exception::class.java) { files.save(data(0L).copy(schema = 99), password) }
        assertEquals(names, files.entries())
        assertTrue(files.save(data(5), password, safety = true))
        assertEquals(names, files.entries().filterNot { it.safety })
    }

    @Test fun interruptedRestorePreservesBothSafetyCopiesUntilCommit() {
        val local = LocalBackups(temp.root)
        local.save(data(1), password, safety = true)
        val first = local.entries().single()
        local.save(data(2), password, safety = true)
        val reopened = LocalBackups(temp.root)
        assertEquals(2, reopened.entries().size)
        assertTrue(reopened.open(first.name, password).sameData(data(1)))
        reopened.finishRestore()
        assertTrue(reopened.open(reopened.entries().single().name, password).sameData(data(2)))
    }

    @Test fun damagedNewestDoesNotDisplaceLastGoodCopy() {
        val files = LocalBackups(temp.root)
        files.save(data(1), password)
        val original = files.entries().single()
        files.save(data(2), password)
        File(temp.root, files.entries().first().name).writeBytes(byteArrayOf(1))
        assertTrue(files.save(data(2), password))
        assertTrue(files.open(original.name, password).sameData(data(1)))
    }

    @Test fun portableRecoveryNeedsOnlyFileAndPassphrase() {
        val snap = data(9)
        val bytes = snap.seal(password)
        assertNotEquals(bytes.decodeToString(), snap.seal(password).decodeToString())
        assertEquals(snap, Snapshot.open(bytes, password))
        assertThrows(Exception::class.java) { Snapshot.open(bytes, UUID.randomUUID().toString()) }
        val tampered = bytes.clone()
        tampered[tampered.size - 8] = if (tampered[tampered.size - 8] == 65.toByte()) 66 else 65
        assertThrows(Exception::class.java) { Snapshot.open(tampered, password) }
        assertThrows(Exception::class.java) { Snapshot.open(bytes.copyOf(bytes.size / 2), password) }
        val old = PortableFile.encrypt(snap.records.bytes(), password)
        assertEquals(snap.records, Snapshot.open(old, password).records)
        assertFalse(snap.sameData(snap.copy(settings = snap.settings?.copy(milestones = emptyList()))))
    }

    private class FakeDrive : CloudFiles {
        val files = linkedMapOf<String, ByteArray>()
        val pending = mutableSetOf<String>()
        var corrupt = false
        var interrupted = false
        var offline = false
        var revoked = false
        var failRemoval = false
        override fun list(): List<CloudEntry> {
            if (revoked) throw NeedsConsent()
            if (offline) throw IOException()
            return files.keys.reversed().map { CloudEntry(it, it in pending) }
        }
        override fun download(id: String) = files.getValue(id)
        override fun upload(bytes: ByteArray): String {
            val id = UUID.randomUUID().toString()
            pending.add(id)
            files[id] = if (corrupt) byteArrayOf(1) else bytes
            if (interrupted) throw IOException()
            return id
        }
        override fun publish(id: String) { check(pending.remove(id)) }
        override fun remove(id: String) {
            if (failRemoval) throw IOException()
            files.remove(id)
            pending.remove(id)
        }
    }

    @Test fun uploadVerifyPruneAndRestoreOnFreshClient() {
        val remote = FakeDrive()
        val client = CloudBackups(remote)
        var id: String? = null
        val save = { n: Long -> client.save(data(n), password, id) { key, _ -> id = key } }
        assertTrue(save(1))
        val first = requireNotNull(id)
        assertFalse(save(1))
        remote.interrupted = true
        assertThrows(IOException::class.java) { assertTrue(save(2)) }
        remote.interrupted = false
        remote.corrupt = true
        assertThrows(Exception::class.java) { assertTrue(save(2)) }
        assertEquals(first, client.latest()?.id)
        assertTrue(client.restore(first, password).sameData(data(1)))
        remote.corrupt = false
        assertTrue(save(2))
        assertEquals(1, remote.files.size)
        val phone = CloudBackups(remote)
        val latest = requireNotNull(phone.latest()).id
        assertTrue(phone.restore(latest, password).sameData(data(2)))
        assertThrows(RemoteChanged::class.java) { client.save(data(3), password, first) { _, _ -> } }
        assertThrows(Exception::class.java) {
            client.save(data(3), UUID.randomUUID().toString(), latest) { _, _ -> }
        }
        assertEquals(latest, client.latest()?.id)
    }

    @Test fun retryAfterPublishAndNetworkFailuresIsIdempotent() {
        val remote = FakeDrive()
        val cloud = CloudBackups(remote)
        cloud.save(data(1), password, null) { _, _ -> }
        val first = requireNotNull(cloud.latest()).id
        remote.offline = true
        assertThrows(IOException::class.java) { cloud.save(data(2), password, first) { _, _ -> } }
        remote.offline = false
        remote.revoked = true
        assertThrows(NeedsConsent::class.java) { cloud.save(data(2), password, first) { _, _ -> } }
        remote.revoked = false
        assertEquals(1, remote.files.size)
        remote.failRemoval = true
        assertThrows(IOException::class.java) { cloud.save(data(2), password, first) { _, _ -> } }
        assertEquals(2, remote.files.size)
        remote.failRemoval = false
        assertFalse(cloud.save(data(2), password, first) { _, _ -> })
        assertEquals(1, remote.files.size)
    }
}
