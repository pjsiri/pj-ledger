package com.pj.ledger.ui.settings

import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.backup.*
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal enum class Task { BACKUP, OPEN, SEAL, CSV }
internal data class Review(val original: Archive, val restore: Archive?, val profile: Profile?)

internal class RecoveryViewModel(private val app: LedgerApplication) : ViewModel() {
    private val resolver = app.contentResolver
    private val repo = app.recovery
    var task by mutableStateOf<Task?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var review by mutableStateOf<Review?>(null)
        private set
    var source by mutableStateOf<Uri?>(null)
        private set
    var output by mutableStateOf<String?>(null)
        private set
    var section by mutableStateOf("expenses")
    private var payload: ByteArray? = null

    fun begin(action: Task?) {
        if (busy) return
        clear()
        message = null
        task = action
    }

    private fun clear() {
        payload?.fill(0)
        payload = null
        source = null
        review = null
        task = null
        output = null
    }

    private fun work(failure: String, operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            try {
                operation()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                message = failure
            } finally {
                busy = false
            }
        }
    }

    fun picked(uri: Uri?) {
        if (uri == null) {
            begin(null)
            return
        }
        if (payload == null) {
            source = uri
            return
        }
        val bytes = requireNotNull(payload)
        work("Export could not be verified. Keep your previous backup and retry with a new local file.") {
            try {
                require(uri != source)
                withContext(Dispatchers.IO) { resolver.writeVerified(uri, bytes) }
                if (task == Task.BACKUP) {
                    val stamp = ZonedDateTime.now(ZoneId.of("Pacific/Auckland"))
                        .format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"))
                    app.displayPreferences.backedUp(stamp)
                }
                message = if (task == Task.CSV) "Plaintext CSV saved." else "Encrypted file saved and verified."
            } finally {
                clear()
            }
        }
    }

    fun launched() { output = null }

    fun prepare(password: String) {
        val action = task ?: return
        val input = source
        val table = section
        work(when (action) {
            Task.OPEN -> "Could not open. Check password, version, file integrity and required records."
            Task.CSV -> "Section empty or unavailable."
            else -> "Export failed. Check the source, size and records."
        }) {
            val result = withContext(Dispatchers.IO) {
                when (action) {
                    Task.OPEN -> {
                        val (profile, bytes) = PortableFile.decrypt(resolver.readDocument(requireNotNull(input)), password)
                        try {
                            val original = repo.read()
                            if (profile) Review(original, null, Profile.read(bytes, original))
                            else Review(original, Archive.decode(bytes), null)
                        } finally {
                            bytes.fill(0)
                        }
                    }
                    Task.CSV -> repo.read().csv(table)
                    Task.SEAL, Task.BACKUP -> {
                        val bytes = if (action == Task.SEAL) resolver.readDocument(requireNotNull(input))
                            else repo.read().validated().bytes()
                        try {
                            if (action == Task.SEAL) archiveJson.parseToJsonElement(
                                bytes.decodeToString(throwOnInvalidSequence = true)).jsonObject
                            val encrypted = PortableFile.encrypt(bytes, password, action == Task.SEAL)
                            val (profile, verified) = PortableFile.decrypt(encrypted, password)
                            try {
                                check(verified.contentEquals(bytes) && profile == (action == Task.SEAL))
                            } finally {
                                verified.fill(0)
                            }
                            encrypted
                        } finally {
                            bytes.fill(0)
                        }
                    }
                }
            }
            if (result is Review) review = result
            else {
                payload = result as ByteArray
                output = when (action) {
                    Task.SEAL -> "initial-data.json.enc"
                    Task.CSV -> "$table.csv"
                    else -> "ledger-${System.currentTimeMillis()}.enc"
                }
            }
        }
    }

    fun applyReview(accepted: Map<String, Set<String>>) {
        val plan = review ?: return
        work("Import stopped. Check linked records, dates, required fields and conflicts. Reopen if the ledger changed.") {
            withContext(Dispatchers.IO) {
                val next = plan.restore ?: requireNotNull(plan.profile).merge(plan.original, accepted)
                repo.replace(plan.original, next)
            }
            app.scenarios.reset()
            clear()
            message = "Ledger updated. Scenario selections cleared."
        }
    }
}
