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

internal enum class Task { BACKUP, OPEN, SEAL, CSV, WIPE, KEY, DRIVE }
internal data class Review(val original: Archive, val restore: Archive?, val profile: Profile?, val snapshot: Snapshot? = null)

internal class RecoveryViewModel(private val app: LedgerApplication) : ViewModel() {
    private val backups = app.backups
    val backupState = backups.state
    var needsReconnect by mutableStateOf(false)
        private set
    var pickAccount by mutableStateOf(false)
    var consent by mutableStateOf<android.app.PendingIntent?>(null)
        private set
    private var account: String? = null

    fun connect(name: String) {
        work("Could not connect. Check Google Play services, network access and the Android OAuth registration.") {
            val pending = withContext(Dispatchers.IO) { backups.identity.consent(name) }
            if (pending == null) {
                withContext(Dispatchers.IO) { backups.connect(name) }
                needsReconnect = false
            } else {
                account = name
                consent = pending
            }
        }
    }

    fun launchedConsent() { consent = null }

    fun authorised(intent: android.content.Intent?) {
        val name = account
        account = null
        consent = null
        if (intent == null || name == null) {
            message = "Google Drive authorisation cancelled. Reconnect to try again."
            return
        }
        work("Drive access was not granted. Reconnect to try again.") {
            withContext(Dispatchers.IO) {
                backups.identity.accepted(intent)
                backups.connect(name)
            }
            needsReconnect = false
        }
    }

    fun disconnect() = work("Could not disconnect. Check your Google account permissions.") {
        val revoked = withContext(Dispatchers.IO) { backups.disconnect() }
        needsReconnect = false
        message = if (revoked) "Disconnected. Your encrypted Drive backup stays in Google Drive."
            else "Disconnected on this phone. Revoke access in your Google account when online."
    }

    fun configure(local: Boolean? = null, cloud: Boolean? = null, wifi: Boolean? = null) =
        work("Could not update backup settings.") {
            withContext(Dispatchers.IO) { backups.configure(local, cloud, wifi) }
        }

    fun backupNow(cloud: Boolean) = work("Backup failed.") {
        message = try {
            val saved = withContext(Dispatchers.IO) { backups.backup(cloud, automatic = false) }
            if (saved) "Encrypted backup saved and verified." else "Already backed up. Nothing changed."
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: Exception) { failureMessage(error, cloud) }
    }

    fun forget() = work("Could not remove the saved passphrase.") {
        withContext(Dispatchers.IO) { backups.forgetPassword() }
    }

    private suspend fun preview(snapshot: Snapshot) =
        Review(repo.read(), snapshot.records, null, snapshot)

    fun restoreLocal(name: String) = work("Could not verify this copy. Try an earlier backup.") {
        val plan = withContext(Dispatchers.IO) { preview(backups.localCopy(name)) }
        clear()
        review = plan
        task = Task.OPEN
    }

    fun drivePassword(value: String) {
        val action = task
        work("Could not verify the backup. Check your passphrase and Drive access.") {
            try {
                if (action == Task.KEY) {
                    withContext(Dispatchers.IO) { backups.rememberPassword(value) }
                    clear()
                    message = "Passphrase secured on this phone. Review any existing Drive copy before enabling weekly backup."
                } else if (action == Task.DRIVE) {
                    review = withContext(Dispatchers.IO) { preview(backups.driveCopy(value)) }
                }
                needsReconnect = false
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                if (error is NeedsConsent) needsReconnect = true
                message = failureMessage(error)
            }
        }
    }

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
    var lastBackup by mutableStateOf<String?>(null)
        private set
    private var payload: ByteArray? = null
    private var payloadAction: Task? = null
    private var corrected: ByteArray? = null

    fun saveProfile(accepted: Map<String, Set<String>>) {
        val plan = review ?: return
        val profile = plan.profile ?: return
        work("Could not create a complete profile. Check linked records and selected changes.") {
            val bytes = withContext(Dispatchers.Default) {
                val encoded = profile.reviewedBytes(plan.original, accepted)
                val empty = Archive.empty()
                val copy = Profile.read(encoded, empty)
                copy.merge(empty, copy.newRows.associate { it.token to it.fields.toSet() })
                encoded
            }
            corrected = bytes
            review = null
            task = Task.SEAL
            message = "Create a separate encrypted copy. Your phone records will not change. Open the new copy to import it."
        }
    }

    var generation by mutableIntStateOf(0)
        private set
    private var wipeSnapshot: Archive? = null
    var wipeCount by mutableStateOf<Int?>(null)
        private set

    fun wipe(confirmation: String) {
        val snapshot = wipeSnapshot ?: return
        if (task != Task.WIPE || confirmation != "WIPE" || busy) return
        work("Nothing cleared. Reopen the wipe screen and check for recent changes.") {
            withContext(Dispatchers.IO) { repo.replace(snapshot, Archive.empty()) }
            app.scenarios.reset()
            clear()
            generation++
            message = "Financial records cleared. Your settings and exported files are unchanged."
        }
    }

    fun begin(action: Task?) {
        if (busy) return
        clear()
        message = null
        task = action
        if (action == Task.WIPE) work("Could not check your ledger. Cancel and retry.") {
            val snapshot = repo.read()
            wipeSnapshot = snapshot
            wipeCount = withContext(Dispatchers.Default) {
                val doc = snapshot.document()
                primaryKeys.keys.sumOf { doc.getValue(it).jsonArray.size }
            }
        }
    }

    private fun clear() {
        wipeSnapshot = null
        wipeCount = null
        corrected?.fill(0)
        corrected = null
        payload?.fill(0)
        payload = null
        payloadAction = null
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
        val action = payloadAction ?: return
        val bytes = requireNotNull(payload)
        work("Export could not be verified. Keep your previous backup and retry with a new local file.") {
            try {
                require(uri != source)
                withContext(Dispatchers.IO) { resolver.writeVerified(uri, bytes) }
                if (action == Task.BACKUP) {
                    val stamp = ZonedDateTime.now(ZoneId.of("Pacific/Auckland"))
                        .format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"))
                    app.displayPreferences.backedUp(stamp)
                    lastBackup = stamp
                }
                message = if (action == Task.CSV) "Plaintext CSV saved." else "Encrypted file saved and verified."
            } finally {
                clear()
            }
        }
    }

    fun launched() { output = null }

    fun pickerFailed() {
        clear()
        message = "Couldn’t open the Android file picker. Check that the system Files app is enabled, then try again. No records were changed."
    }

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
                            else Snapshot.decode(bytes).let { Review(original, it.records, null, it) }
                        } finally {
                            bytes.fill(0)
                        }
                    }
                    Task.KEY, Task.DRIVE, Task.WIPE -> error("Wipe requires explicit confirmation")
                    Task.CSV -> repo.read().csv(table)
                    Task.SEAL, Task.BACKUP -> {
                        val bytes = if (action == Task.SEAL) corrected?.copyOf() ?: resolver.readDocument(requireNotNull(input))
                            else backups.snapshot().let {
                                it.records.validated()
                                archiveJson.encodeToString(Snapshot.serializer(), it).encodeToByteArray()
                            }
                        try {
                            if (action == Task.SEAL) require(archiveJson.parseToJsonElement(
                                bytes.decodeToString(throwOnInvalidSequence = true)) is JsonObject)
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
                payloadAction = action
                output = when (action) {
                    Task.SEAL -> if (corrected == null) "initial-data.json.enc" else "PJ-Ledger-reviewed-${System.currentTimeMillis()}.json.enc"
                    Task.CSV -> "$table.csv"
                    else -> "ledger-${System.currentTimeMillis()}.enc"
                }
            }
        }
    }

    fun dates(first: String, earned: String) {
        val previous = review ?: return
        val source = previous.profile?.source ?: return
        work("Check both dates. Use YYYY-MM-DD or leave blank if unknown.") {
            fun date(text: String) = text.trim().takeIf { it.isNotBlank() }?.let(java.time.LocalDate::parse)
            val days = ProfileDates(date(first), date(earned))
            review = previous.copy(profile = Profile.fromDocument(source, previous.original, days))
        }
    }

    fun applyReview(accepted: Map<String, Set<String>>) {
        val plan = review ?: return
        work("Restore stopped. Check free space for a safety copy, linked records and dates. Reopen if the ledger changed.") {
            withContext(Dispatchers.IO) {
                val next = plan.restore ?: requireNotNull(plan.profile).merge(plan.original, accepted)
                backups.restore(plan.original, next, plan.snapshot?.settings)
            }
            app.scenarios.reset()
            clear()
            generation++
            // A completed restore exits first-run setup. Never retry a successful DB write
            // if only the preferences update failed.
            message = try {
                app.displayPreferences.setup(false, com.pj.ledger.data.preferences.SetupStep.WELCOME, null)
                "Ledger updated. Scenario selections cleared."
            } catch (_: java.io.IOException) {
                "Ledger updated. Setup progress could not be saved."
            }
        }
    }
}
