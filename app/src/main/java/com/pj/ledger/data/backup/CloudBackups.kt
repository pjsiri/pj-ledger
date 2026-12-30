package com.pj.ledger.data.backup

import java.io.IOException

internal data class CloudEntry(val id: String, val pending: Boolean)
internal class RemoteChanged : IOException()
internal class NeedsConsent : IOException()
internal class WifiRequired : IOException()

internal interface CloudFiles {
    fun list(): List<CloudEntry> // newest first, Drive creation time
    fun download(id: String): ByteArray
    fun upload(bytes: ByteArray): String
    fun publish(id: String)
    fun remove(id: String)
}

internal class CloudBackups(private val files: CloudFiles) {
    fun latest() = files.list().firstOrNull { !it.pending }

    fun restore(id: String, password: String) = Snapshot.open(files.download(id), password)

    // Never update an existing file in place. Delete only IDs observed before this operation.
    fun save(snapshot: Snapshot, password: String, expected: String?, verified: (String, Long) -> Unit): Boolean {
        val before = files.list()
        val current = before.firstOrNull { !it.pending }
        val existing = current?.let { restore(it.id, password) }
        if (current != null && existing != null && snapshot.sameData(existing)) {
            verified(current.id, existing.created)
            retire(before, current.id)
            return false
        }
        if (expected != current?.id) throw RemoteChanged()
        val bytes = snapshot.seal(password)
        val id = files.upload(bytes)
        check(before.none { it.id == id })
        val uploaded = files.download(id)
        check(bytes.contentEquals(uploaded) && Snapshot.open(uploaded, password) == snapshot)
        if (latest()?.id != expected) throw RemoteChanged()
        files.publish(id)
        check(latest()?.id == id)
        verified(id, snapshot.created)
        retire(before, id)
        return true
    }

    private fun retire(before: List<CloudEntry>, keep: String) {
        for (entry in before) {
            if (entry.id == keep) continue
            if (latest()?.id != keep) throw RemoteChanged()
            files.remove(entry.id)
        }
    }
}
