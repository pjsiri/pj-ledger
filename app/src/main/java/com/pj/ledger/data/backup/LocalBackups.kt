package com.pj.ledger.data.backup

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.util.UUID

internal data class BackupEntry(val name: String, val time: Long, val safety: Boolean)

internal class LocalBackups(private val directory: File) {
    private fun files(safety: Boolean): List<File> {
        check(directory.isDirectory || directory.mkdirs())
        val prefix = if (safety) "safety-" else "daily-"
        return checkNotNull(directory.listFiles()).filter {
            it.name.startsWith(prefix) && it.name.endsWith(".enc")
        }.sortedByDescending { it.name }
    }

    fun entries() = listOf(false, true).flatMap { safety ->
        files(safety).map { BackupEntry(it.name, it.lastModified(), safety) }
    }

    fun open(name: String, password: String): Snapshot {
        val file = (files(false) + files(true)).first { it.name == name }
        require(file.length() in 1..PortableFile.LIMIT.toLong())
        return Snapshot.open(file.readBytes(), password)
    }

    // Called only under the coordinator mutex. Pending writes never participate in restores.
    fun save(snapshot: Snapshot, password: String, safety: Boolean = false): Boolean {
        val previous = files(safety)
        directory.listFiles()?.filter { it.name.endsWith(".pending") }?.forEach { it.delete() }
        val newest = previous.firstOrNull()?.takeUnless { safety }?.let { runCatching { open(it.name, password) }.getOrNull() }
        val unchanged = newest != null && newest.sameData(snapshot) && !safety
        if (!unchanged) {
            val sequence = (previous.firstOrNull()?.name?.substringAfter('-')?.substringBefore('-')?.toLong() ?: 0) + 1
            val prefix = if (safety) "safety" else "daily"
            val file = File(directory, "$prefix-${sequence.toString().padStart(16, '0')}-${UUID.randomUUID()}.enc")
            val pending = File(directory, file.name + ".pending")
            val bytes = snapshot.seal(password)
            try {
                FileOutputStream(pending).use { it.write(bytes); it.fd.sync() }
                check(pending.length() == bytes.size.toLong() && Snapshot.open(pending.readBytes(), password) == snapshot)
                Files.move(pending.toPath(), file.toPath(), ATOMIC_MOVE)
            } finally {
                pending.delete()
            }
        }
        // Keep the prior safety file until the database transaction has committed.
        if (safety) return true
        val limit = 3
        val all = files(false)
        if (all.size > limit) {
            var valid = 0
            for (file in all) {
                if (valid >= limit) check(file.delete())
                else if (runCatching { open(file.name, password) }.isSuccess) valid++
            }
        }
        return !unchanged
    }

    fun finishRestore() {
        // A cleanup failure must never turn a committed restore into a failed one.
        files(true).drop(1).forEach { it.delete() }
    }
}
