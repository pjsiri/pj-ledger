package com.pj.ledger.data.backup

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlinx.serialization.json.*

/** SAF only. Put hard limits on actual bytes even when provider metadata is missing. */
internal fun ContentResolver.readDocument(uri: Uri): ByteArray {
    require(uri.scheme == "content")
    return requireNotNull(openInputStream(uri)).use { input ->
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            require(count > 0 && out.size() + count <= PortableFile.LIMIT)
            out.write(buffer, 0, count)
        }
        out.toByteArray()
    }
}

internal fun ContentResolver.writeVerified(uri: Uri, bytes: ByteArray) {
    require(uri.scheme == "content" && bytes.size in 1..PortableFile.LIMIT)
    requireNotNull(openOutputStream(uri, "wt")).use { it.write(bytes) }
    check(readDocument(uri).contentEquals(bytes))
}

/** Preserve stored units in CSV. Neutralise formulas in user-controlled text cells. */
internal fun Archive.csv(section: String): ByteArray {
    require(section in primaryKeys)
    val rows = document().getValue(section).jsonArray
    require(rows.isNotEmpty())
    val columns = rows.first().jsonObject.keys
    return buildString {
        append(columns.joinToString(",")).append("\r\n")
        rows.forEach { row ->
            append(columns.joinToString(",") { key ->
                val cell = row.jsonObject.getValue(key).jsonPrimitive
                val value = cell.contentOrNull.orEmpty()
                val prefix = if (cell.isString && (value.trimStart().firstOrNull() in setOf('=', '+', '-', '@')
                    || value.firstOrNull() in setOf('\r', '\n', '\t'))) "'" else ""
                "\"" + prefix + value.replace("\"", "\"\"") + "\""
            }).append("\r\n")
        }
    }.encodeToByteArray()
}
