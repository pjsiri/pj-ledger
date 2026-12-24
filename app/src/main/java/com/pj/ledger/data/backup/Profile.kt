package com.pj.ledger.data.backup

import com.pj.ledger.domain.calculator.toNzdCents
import com.pj.ledger.data.local.entity.isPlaceholderTitle
import kotlinx.serialization.json.*

/** Stable table and row keys. Never infer amounts from labels, plans or notes. */
private val money = mapOf(
    "jobs" to setOf("salary", "hourly", "allowance", "extras"),
    "payroll" to setOf("loanBalance", "voluntary", "dailyOverride"),
    "leave" to setOf("paidCents"),
    "income" to setOf("cents"),
    "expenses" to setOf("cents"),
    "allocations" to setOf("investments", "cash"),
    "debts" to setOf("balance", "original", "payment", "extra"),
    "assets" to setOf("cents"),
    "goals" to setOf("target", "saved", "contribution")
)

internal data class Candidate(val table: String, val key: String, val current: JsonObject?, val incoming: JsonObject) {
    val fields = incoming.keys.filter { it != primaryKeys[table] && incoming[it] != current?.get(it) }
    val token = "$table/$key"
}

internal class Profile(
    val rows: List<Candidate>,
    val deferred: Int,
    val warnings: Map<String, String> = emptyMap(),
    val unresolved: List<String> = emptyList(),
    val source: JsonObject? = null,
    val needsReview: Set<String> = emptySet(),
    val identical: Int = 0,
    private val matched: Map<String, JsonObject> = emptyMap(),
    private val preserved: JsonObject? = null
) {
    val newRows = rows.filter { it.current == null }
    val recommended = newRows.filterNot { it.token in needsReview }
    val manual = newRows.filter { it.token in needsReview }

    /** Re-export only reviewed and unchanged profile records. Retain unmapped source separately. */
    fun reviewedBytes(base: Archive, accepted: Map<String, Set<String>>): ByteArray {
        val merged = merge(base, accepted).document()
        val selected = accepted.keys + matched.keys
        val doc = buildJsonObject {
            put("profileVersion", 1)
            put("reviewedVersion", 1)
            (source ?: preserved)?.let { put("originalProfile", it) }
            primaryKeys.forEach { (table, key) ->
                val entries = merged.getValue(table).jsonArray.filter {
                    "$table/" + it.jsonObject.getValue(key).jsonPrimitive.content in selected
                }
                if (entries.isNotEmpty()) put(table, JsonArray(entries))
            }
        }
        return doc.toString().encodeToByteArray()
    }

    fun merge(base: Archive, accepted: Map<String, Set<String>>): Archive {
        val document = base.document().toMutableMap()
        for ((table, key) in primaryKeys) {
            val records = document.getValue(table).jsonArray.associateBy {
                it.jsonObject.getValue(key).jsonPrimitive.content
            }.toMutableMap()
            for (row in rows.filter { it.table == table }) {
                val fields = accepted[row.token] ?: continue
                require(row.current != null || fields.containsAll(row.fields))
                val updated = row.incoming.filterKeys { it == key || it in fields }
                records[row.key] = JsonObject(row.current.orEmpty() + updated)
            }
            document[table] = JsonArray(records.values.toList())
        }
        return archiveJson.decodeFromJsonElement<Archive>(JsonObject(document)).validated()
    }

    companion object {
        fun read(bytes: ByteArray, base: Archive): Profile {
            val source = archiveJson.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)).jsonObject
            return fromDocument(source, base, ProfileDates())
        }

        /** Desktop tool uses the exact same mapper and validators as the on-device preview. */
        fun normalize(bytes: ByteArray): ByteArray {
            val original = archiveJson.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)).jsonObject
            val records = PersonalProfile(original, ProfileDates()).map()
            val normalized = buildJsonObject {
                put("normalizedVersion", 1)
                put("records", records)
                put("originalProfile", original)
            }
            val empty = Archive.empty()
            val preview = fromDocument(normalized, empty, ProfileDates())
            val baseline = preview.merge(empty, preview.recommended.associate { it.token to it.fields.toSet() })
            require(baseline.jobs.any { it.end == null } && baseline.payroll.size == 1)
            preview.merge(empty, preview.newRows.associate { it.token to it.fields.toSet() })
            return normalized.toString().encodeToByteArray()
        }

        fun fromDocument(inputDoc: JsonObject, base: Archive, dates: ProfileDates): Profile {
            val normalized = inputDoc["normalizedVersion"] == JsonPrimitive(1)
            val source = if (normalized) inputDoc.getValue("originalProfile").jsonObject else inputDoc
            val personal = if ("schemaVersion" in source) PersonalProfile(source, dates) else null
            val mapped = personal?.map()
            val doc = if (normalized && dates == ProfileDates()) {
                inputDoc.getValue("records").jsonObject.also { require(it == mapped) }
            } else mapped ?: source
            require(doc["profileVersion"] == JsonPrimitive(1))
            val originals = base.document()
            val result = mutableListOf<Candidate>()
            val seen = mutableSetOf<String>()
            val matched = mutableMapOf<String, JsonObject>()
            val reviewed = doc["reviewedVersion"] == JsonPrimitive(1)
            var deferred = 0
            for ((table, values) in doc) {
                if (table == "profileVersion" || (reviewed && table in setOf("reviewedVersion", "originalProfile"))) continue
                val key = primaryKeys[table]
                if (key == null || table == "deposits" || table == "history" || (table == "scenarios" && personal == null && !reviewed) || values !is JsonArray) {
                    deferred++
                    continue
                }
                val existing = originals.getValue(table).jsonArray.associateBy {
                    it.jsonObject.getValue(key).jsonPrimitive.content
                }
                for (value in values) {
                    val row = value as? JsonObject
                    val id = (row?.get(key) as? JsonPrimitive)?.contentOrNull
                    if (row == null || id.isNullOrBlank() || row.values.any { it !is JsonPrimitive }) {
                        deferred++
                        continue
                    }
                    require(seen.add("$table/$id"))
                    val input = row.toMutableMap()
                    if (table == "goals") input.remove("firstDepositDay")
                    for (field in money[table].orEmpty()) {
                        val decimal = input.remove(field + "Nzd") ?: continue
                        require(field !in input)
                        val text = decimal.jsonPrimitive.contentOrNull
                        input[field] = if (text == null) JsonNull else {
                            require(text.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?")))
                            JsonPrimitive(text.toBigDecimal().toNzdCents())
                        }
                    }
                    val current = existing[id]?.jsonObject
                    if (personal != null && current != null) {
                        // The reconstructed profile has no authority to clear known values or links.
                        input.entries.removeAll { it.value is JsonNull }
                        if (table == "jobs" && !current.getValue("title").jsonPrimitive.content.isPlaceholderTitle()) input.remove("title")
                        if (table == "leave") listOf("taken", "paidDays", "paidDate", "paidCents").forEach(input::remove)
                    }
                    val item = Candidate(table, id, current, JsonObject(input))
                    if (current == null || item.fields.isNotEmpty()) result.add(item)
                    else matched[item.token] = current
                }
            }
            val notes = personal?.deferred.orEmpty()
            return Profile(result, deferred + notes.size, personal?.warnings.orEmpty(), notes,
                source.takeIf { personal != null }, personal?.needsReview.orEmpty(),
                matched.size, matched, if (reviewed) doc["originalProfile"]?.jsonObject else null)
        }
    }
}
