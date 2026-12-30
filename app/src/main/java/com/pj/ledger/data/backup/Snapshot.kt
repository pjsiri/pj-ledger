package com.pj.ledger.data.backup

import com.pj.ledger.data.preferences.AccentTheme
import com.pj.ledger.data.preferences.ThemeMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
internal data class PortableSettings(val theme: ThemeMode, val accent: AccentTheme, val milestones: List<Long>?) {
    init {
        require(milestones == null || (milestones.all { it > 0 } && milestones == milestones.distinct().sorted()))
    }
}

// Keep the existing v3 archive intact inside an authenticated envelope. Dates are UTC epoch millis.
@Serializable
internal data class Snapshot(
    val format: Int,
    val schema: Int,
    val created: Long,
    val settings: PortableSettings?,
    val records: Archive
) {
    fun sameData(other: Snapshot) = settings == other.settings && records == other.records

    fun seal(password: String): ByteArray {
        records.validated()
        val bytes = archiveJson.encodeToString(serializer(), this).encodeToByteArray()
        return try { PortableFile.encrypt(bytes, password) } finally { bytes.fill(0) }
    }

    companion object {
        fun current(records: Archive, settings: PortableSettings) =
            Snapshot(1, 12, System.currentTimeMillis(), settings, records)

        fun decode(bytes: ByteArray): Snapshot {
            val doc = archiveJson.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)).jsonObject
            if ("format" !in doc) return Snapshot(0, 0, 0, null, Archive.decode(bytes))
            val snapshot = archiveJson.decodeFromJsonElement(serializer(), doc)
            require(snapshot.format == 1 && snapshot.schema == 12 && snapshot.created > 0)
            require(snapshot.settings != null && "deposits" in doc.getValue("records").jsonObject)
            snapshot.records.validated()
            return snapshot
        }

        fun open(ciphertext: ByteArray, password: String): Snapshot {
            val (profile, bytes) = PortableFile.decrypt(ciphertext, password)
            return try {
                require(!profile)
                decode(bytes)
            } finally { bytes.fill(0) }
        }
    }
}
