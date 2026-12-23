package com.pj.ledger.data.backup

import com.pj.ledger.domain.calculator.toNzdCents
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

internal class Profile(val rows: List<Candidate>, val deferred: Int) {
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
            val doc = archiveJson.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)).jsonObject
            require(doc["profileVersion"] == JsonPrimitive(1))
            val originals = base.document()
            val result = mutableListOf<Candidate>()
            val seen = mutableSetOf<String>()
            var deferred = 0
            for ((table, values) in doc) {
                if (table == "profileVersion") continue
                val key = primaryKeys[table]
                if (key == null || table in setOf("history", "scenarios") || values !is JsonArray) {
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
                    for (field in money[table].orEmpty()) {
                        val decimal = input.remove(field + "Nzd") ?: continue
                        require(field !in input)
                        val text = decimal.jsonPrimitive.contentOrNull
                        input[field] = if (text == null) JsonNull else {
                            require(text.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?")))
                            JsonPrimitive(text.toBigDecimal().toNzdCents())
                        }
                    }
                    val item = Candidate(table, id, existing[id]?.jsonObject, JsonObject(input))
                    if (item.current == null || item.fields.isNotEmpty()) result.add(item)
                }
            }
            return Profile(result, deferred)
        }
    }
}
