package com.pj.ledger.ui.settings

import android.Manifest
import android.accounts.AccountManager
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun backupDate(time: Long): String = DateTimeFormatter.ofPattern("d MMM uuuu · HH:mm")
    .withZone(ZoneId.of("Pacific/Auckland")).format(Instant.ofEpochMilli(time))

@Composable
internal fun DriveConsentHost(model: RecoveryViewModel, visible: Boolean) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.let(model::connect)
        }
    }

    LaunchedEffect(model.pickAccount, visible) {
        if (model.pickAccount && visible) {
            model.pickAccount = false
            try {
                picker.launch(AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"),
                    null, null, null, null))
            } catch (_: android.content.ActivityNotFoundException) { model.authorised(null) }
        }
    }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        model.authorised(if (it.resultCode == Activity.RESULT_OK) it.data else null)
    }
    val request = model.consent
    LaunchedEffect(request, visible) {
        if (visible && request != null) {
            model.launchedConsent()
            try { consent.launch(IntentSenderRequest.Builder(request).build()) }
            catch (_: Exception) { model.authorised(null) }
        }
    }
}

@Composable
private fun BackupToggle(label: String, value: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(value, enabled, Role.Switch, onValueChange = change), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Switch(value, null, enabled = enabled)
    }
}

@Composable
internal fun ScheduledBackups(model: RecoveryViewModel) {
    val state by model.backupState.collectAsState()
    val account = state.account
    val enabled = !model.busy && model.task == null
    val note = MaterialTheme.typography.bodySmall
    var showCopies by remember { mutableStateOf(false) }
    var showDrive by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }
    BackupToggle("Automatic local backup", state.local, enabled) { model.configure(local = it) }
    Text("Daily when changed · 3 encrypted copies. Uninstalling or clearing storage removes them.", style = note)
    Text("Last local · " + (state.copies.firstOrNull { !it.safety }?.let { backupDate(it.time) } ?: "None"), style = note)
    state.localError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = note) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ model.backupNow(false) }, enabled = enabled) { Text("Backup now") }
        TextButton({ showCopies = !showCopies }, enabled = enabled && state.copies.isNotEmpty()) {
            Text(if (showCopies) "Hide copies" else "Restore backup")
        }
    }
    if (showCopies) state.copies.forEach { copy ->
        OutlinedButton({ model.restoreLocal(copy.name) }, enabled = enabled) {
            Text((if (copy.safety) "Before restore · " else "Local · ") + backupDate(copy.time))
        }
    }

    HorizontalDivider()
    TextButton({ showDrive = !showDrive }, Modifier.fillMaxWidth()) {
        Text("Google Drive · " + (if (account == null) "Disconnected" else if (state.cloud) "Weekly" else "Connected") +
            if (showDrive) "  –" else "  +")
    }
    state.cloudError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = note) }
    if (showDrive) {
        Text("Optional · one encrypted copy in private app storage. Use the same Google account and recovery passphrase on a new phone.", style = note)
        if (account == null) {
            OutlinedButton({ model.pickAccount = true }, enabled = enabled) { Text("Connect Google account") }
        } else {
            Text(account)
            Text("Last verified · " + (state.lastDrive.takeIf { it > 0 }?.let(::backupDate) ?: "None on this phone"), style = note)
            BackupToggle("Wi-Fi only", state.wifi, enabled) { model.configure(wifi = it) }
            BackupToggle("Weekly when changed", state.cloud, enabled && state.ready) {
                if (it) confirm = "Enable weekly backup" else model.configure(cloud = false)
            }
            if (!state.ready) Text("Set or verify your recovery passphrase before uploading.", style = note)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ confirm = "Back up to Drive" }, enabled = enabled && state.ready) { Text("Back up to Drive") }
                TextButton({ model.begin(Task.DRIVE) }, enabled = enabled) { Text("Restore from Drive") }
                TextButton({ model.begin(Task.KEY) }, enabled = enabled) { Text("Manage recovery key") }
                if (state.ready) TextButton({ confirm = "Forget passphrase" }, enabled = enabled) { Text("Forget passphrase") }
                TextButton({ model.connect(account) }, enabled = enabled) { Text("Reconnect") }
                TextButton({ confirm = "Disconnect" }, enabled = enabled) { Text("Disconnect") }
            }
        }
    }
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT >= 33) {
        var granted by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
        if (!granted) TextButton({ ask.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow failure notifications") }
    }
    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text(action) },
            text = { Text(when (action) {
                "Disconnect" -> "Stop uploads and remove the passphrase here. Your Drive backup remains encrypted."
                "Forget passphrase" -> "Weekly backup will stop. You still need your original passphrase to restore from Drive."
                else -> "This phone will replace the previous Drive backup after verification. Restore first if Drive contains newer records."
            }) },
            confirmButton = { TextButton({
                confirm = null
                when (action) {
                    "Disconnect" -> model.disconnect()
                    "Forget passphrase" -> model.forget()
                    "Enable weekly backup" -> model.configure(cloud = true)
                    else -> model.backupNow(true)
                }
            }) { Text("Confirm") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } })
    }
    if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable
internal fun DrivePassword(rememberOnDevice: Boolean, model: RecoveryViewModel) {
    val first = remember { TextFieldState() }
    val second = remember { TextFieldState() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(if (rememberOnDevice)
                "Use a unique 16–256 character passphrase, ideally several random words. Keep it off this phone. If a Drive copy exists, enter its original passphrase. Saving protects it with Android Keystore and pauses weekly backup until you enable it."
            else "Enter the recovery passphrase for the latest Drive copy. You will review it before replacing records.")
        }
        item { Password("Recovery passphrase", first) }
        if (rememberOnDevice) item { Password("Repeat passphrase", second) }
        item {
            Button({
                val password = first.text.toString()
                first.clearText()
                second.clearText()
                model.drivePassword(password)
            }, enabled = !model.busy && first.text.length in 16..256 &&
                (!rememberOnDevice || first.text.contentEquals(second.text))) {
                Text(if (rememberOnDevice) "Verify and save" else "Decrypt and review")
            }
        }
    }
}
