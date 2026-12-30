package com.pj.ledger.data.backup

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.work.*
import com.pj.ledger.LedgerApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as LedgerApplication
        val cloud = inputData.getBoolean(CLOUD, false)
        if (!app.getDatabasePath("ledger.db").exists()) return@withContext Result.success()
        try {
            app.backups.backup(cloud, automatic = true)
            Result.success()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            if (error is NeedsConsent || error is RemoteChanged || runAttemptCount >= 3) Result.failure()
            else Result.retry()
        }
    }

    companion object {
        private const val CLOUD = "cloud"
        private const val CHANNEL = "ledger.backup.failures"
        private fun id(cloud: Boolean) = if (cloud) 2202 else 2201

        internal fun request(cloud: Boolean, wifi: Boolean): PeriodicWorkRequest {
            val constraints = Constraints.Builder()
            if (cloud && wifi) {
                constraints.setRequiredNetworkRequest(NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(), NetworkType.CONNECTED)
            } else if (cloud) constraints.setRequiredNetworkType(NetworkType.CONNECTED)
            return PeriodicWorkRequestBuilder<BackupWorker>(if (cloud) 7L else 1L, TimeUnit.DAYS)
                .setInputData(workDataOf(CLOUD to cloud))
                .setConstraints(constraints.build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
        }

        internal fun schedule(context: Context, state: BackupState) {
            val manager = WorkManager.getInstance(context)
            for (cloud in listOf(false, true)) {
                val name = if (cloud) "ledger.drive" else "ledger.local"
                val enabled = if (cloud) state.cloud && state.ready && state.account != null else state.local
                val operation = if (enabled) manager.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.UPDATE,
                    request(cloud, state.wifi))
                else manager.cancelUniqueWork(name)
                operation.result.get(30, TimeUnit.SECONDS)
            }
        }

        internal fun clearAlert(context: Context, cloud: Boolean) {
            context.getSystemService(NotificationManager::class.java).cancel(id(cloud))
        }

        internal fun alert(context: Context, cloud: Boolean) {
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Backup problems", NotificationManager.IMPORTANCE_LOW))
            manager.notify(id(cloud), Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Backup needs attention")
                .setContentText("Open Settings → Backup and recovery in PJ’s Ledger.")
                .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).build())
        }
    }
}
