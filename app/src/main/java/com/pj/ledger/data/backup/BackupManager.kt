package com.pj.ledger.data.backup

import android.content.SharedPreferences
import androidx.core.content.edit
import com.pj.ledger.LedgerApplication
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

internal data class BackupState(
    val local: Boolean = true,
    val cloud: Boolean = false,
    val wifi: Boolean = true,
    val account: String? = null,
    val ready: Boolean = false,
    val copies: List<BackupEntry> = emptyList(),
    val lastDrive: Long = 0,
    val localError: String? = null,
    val cloudError: String? = null
)

internal class BackupManager(private val app: LedgerApplication) {
    private val prefs = app.getSharedPreferences("backup-policy", 0)
    private val local = LocalBackups(File(app.noBackupFilesDir, "snapshots"))
    private val keys = BackupSecrets(app.noBackupFilesDir)
    private val mutex = Mutex()
    val identity = DriveIdentity(app)
    val state = MutableStateFlow(BackupState())

    // Do not report a successful opt-in, opt-out or verified Drive ID on a failed disk write.
    private fun persist(change: SharedPreferences.Editor.() -> Unit) {
        check(prefs.edit().apply(change).commit())
    }

    private fun refresh() {
        val entries = runCatching { local.entries() }
        state.value = BackupState(
            prefs.getBoolean("local", true), prefs.getBoolean("cloud", false),
            prefs.getBoolean("wifi", true), prefs.getString("account", null),
            prefs.getBoolean("ready", false), entries.getOrDefault(emptyList()), prefs.getLong("last", 0),
            if (entries.isFailure) "Local backup storage unavailable." else prefs.getString("localError", null), prefs.getString("cloudError", null)
        )
    }

    private fun scheduleWork() {
        refresh()
        BackupWorker.schedule(app, state.value)
    }

    suspend fun schedule() = mutex.withLock {
        try {
            scheduleWork()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            state.value = state.value.copy(localError = "Backup scheduling unavailable. Check storage and reopen the app.")
        }
    }

    suspend fun configure(local: Boolean? = null, cloud: Boolean? = null, wifi: Boolean? = null) =
        mutex.withLock {
            if (cloud == true) require(state.value.ready && state.value.account != null)
            persist {
                local?.let { putBoolean("local", it) }
                cloud?.let { putBoolean("cloud", it) }
                wifi?.let { putBoolean("wifi", it) }
            }
            scheduleWork()
        }

    suspend fun connect(name: String) = mutex.withLock {
        require(name.isNotBlank())
        val old = prefs.getString("account", null)
        require(old == null || old == name)
        persist { putString("account", name) }
        success(true)
        scheduleWork()
    }

    suspend fun disconnect(): Boolean = mutex.withLock {
        val name = prefs.getString("account", null) ?: return@withLock true
        persist {
            remove("account"); remove("ready"); remove("cloud"); remove("remote"); remove("last")
        }
        keys.forgetDrive()
        success(true)
        scheduleWork()
        runCatching { identity.revoke(name) }.isSuccess
    }

    private fun drive(): CloudBackups {
        val name = requireNotNull(prefs.getString("account", null))
        return CloudBackups(identity.files(name, prefs.getBoolean("wifi", true)))
    }

    // Linking a replacement phone requires the passphrase of any existing copy.
    // Never enable scheduled replacement on a newly connected phone without explicit consent.
    suspend fun rememberPassword(password: String) = mutex.withLock {
        require(password.length in 16..256 && password.trim().length >= 16)
        val cloud = drive()
        val current = cloud.latest()
        val previous = current?.let { cloud.restore(it.id, password) }
        keys.store("drive", password)
        persist {
            putBoolean("ready", true)
            putBoolean("cloud", false)
            putString("remote", current?.id)
            putLong("last", previous?.created ?: 0)
        }
        success(true)
        scheduleWork()
    }

    suspend fun forgetPassword() = mutex.withLock {
        persist { remove("ready"); remove("cloud"); remove("remote") }
        keys.forgetDrive()
        scheduleWork()
    }

    suspend fun snapshot() = Snapshot.current(app.recovery.read(), app.displayPreferences.portable())

    suspend fun localCopy(name: String) = mutex.withLock { local.open(name, keys.local()) }

    suspend fun driveCopy(password: String): Snapshot = mutex.withLock {
        val cloud = drive()
        val latest = cloud.latest() ?: throw NoSuchElementException()
        cloud.restore(latest.id, password)
    }

    suspend fun restore(reviewed: Archive, next: Archive, settings: PortableSettings?) = mutex.withLock {
        next.validated()
        val previous = app.displayPreferences.portable()
        check(app.recovery.read() == reviewed)
        local.save(Snapshot.current(reviewed, previous), keys.local(), safety = true)
        refresh()
        currentCoroutineContext().ensureActive()
        withContext(NonCancellable) {
            var changed = false
            try {
                app.recovery.replace(reviewed, next) {
                    if (settings != null && settings != previous) {
                        app.displayPreferences.applyPortable(settings)
                        changed = true
                    }
                }
            } catch (error: Exception) {
                if (changed) app.displayPreferences.applyPortable(previous)
                throw error
            }
            try {
                local.finishRestore()
            } catch (_: Exception) {
                // Leave extra verified safety files until a future successful restore.
            }
            refresh()
        }
    }

    private fun success(cloud: Boolean) {
        val prefix = if (cloud) "cloud" else "local"
        prefs.edit { remove(prefix + "Error"); remove(prefix + "Failures") }
        BackupWorker.clearAlert(app, cloud)
    }

    suspend fun backup(cloud: Boolean, automatic: Boolean): Boolean = mutex.withLock {
        val prefix = if (cloud) "cloud" else "local"
        if (automatic && !prefs.getBoolean(prefix, !cloud)) return@withLock false
        try {
            val snap = snapshot()
            // Don't replace a useful copy after a wipe or on an empty new installation.
            if (snap.records == Archive.empty()) {
                if (automatic) return@withLock false
                throw EmptyLedger()
            }
            val saved = if (cloud) {
                require(prefs.getBoolean("ready", false))
                drive().save(snap, keys.read("drive"), prefs.getString("remote", null)) { id, time ->
                    persist { putString("remote", id); putLong("last", time) }
                }
            } else local.save(snap, keys.local())
            success(cloud)
            saved
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            if (error is EmptyLedger || error is WifiRequired) throw error
            val count = prefs.getInt(prefix + "Failures", 0) + 1
            val message = failureMessage(error, cloud)
            prefs.edit { putInt(prefix + "Failures", count); putString(prefix + "Error", message) }
            if (count == 2 || count == 1 && (error is NeedsConsent || error is RemoteChanged)) {
                BackupWorker.alert(app, cloud)
            }
            throw error
        } finally {
            refresh()
        }
    }
}

internal class EmptyLedger : Exception()

internal fun failureMessage(error: Exception, cloud: Boolean = true) = when (error) {
    is EmptyLedger -> "No financial records to back up yet."
    is WifiRequired -> "Connect to Wi-Fi or change the backup network preference."
    is NeedsConsent -> "Check Drive access and storage, then reconnect your Google account."
    is RemoteChanged -> "Drive changed on another device. Review that copy and confirm your passphrase before uploading."
    is NoSuchElementException -> "No verified backup is available."
    else -> if (cloud) "Check your connection, Google access, recovery passphrase and Drive storage."
        else "Could not verify the local backup. Check free space and retry."
}
