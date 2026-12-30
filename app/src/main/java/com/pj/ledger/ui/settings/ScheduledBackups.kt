package com.pj.ledger.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import com.pj.ledger.ui.components.Glyph
import com.pj.ledger.ui.components.GlyphIcon
import com.pj.ledger.data.backup.*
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

private fun exportTime(export: String?) = export?.let {
        runCatching {
            java.time.LocalDateTime.parse(it, DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"))
                .atZone(ZoneId.of("Pacific/Auckland")).toInstant().toEpochMilli()
        }.getOrNull()
    }

private fun BackupState.latest(export: String?): Pair<String, Long>? {
    return listOfNotNull(
        copies.firstOrNull { !it.safety }?.let { "Local" to it.time },
        lastDrive.takeIf { it > 0 }?.let { "Drive" to it },
        exportTime(export)?.let { "Export" to it }
    ).maxByOrNull { it.second }
}

internal fun BackupState.summary(export: String?): String {
    val latest = latest(export)
    val attention = localError != null || cloudError != null
    return when {
        attention -> "Needs attention" + (latest?.let { " · " + backupDate(it.second) } ?: "")
        latest != null -> latest.first + " · " + backupDate(latest.second)
        account != null && !ready -> "Drive setup incomplete"
        local || cloud -> "Waiting for first backup"
        else -> "Automatic backups off"
    }
}

@Composable
internal fun BackupGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(content = content)
    }
}

@Composable
internal fun BackupRow(
    glyph: Glyph, title: String, detail: String? = null, enabled: Boolean = true,
    warning: Boolean = false, action: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = action)
        .heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CompositionLocalProvider(LocalContentColor provides if (warning) colors.error else colors.primary) {
            GlyphIcon(glyph)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall,
                color = if (warning) colors.error else colors.onSurfaceVariant)
        }
        CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) { GlyphIcon(Glyph.Next) }
    }
}

@Composable
private fun DividerLine() = HorizontalDivider(Modifier.padding(start = 50.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))

@Composable
private fun Hint(text: String, warning: Boolean = false) {
    Text(text, style = MaterialTheme.typography.bodySmall,
        color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Health(status: BackupState, export: String?) {
    val last = status.latest(export)
    val failed = status.localError != null || status.cloudError != null
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = if (failed) colors.errorContainer else colors.primaryContainer,
        contentColor = if (failed) colors.onErrorContainer else colors.onPrimaryContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (failed) "Needs attention" else "Latest backup", Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge)
                GlyphIcon(Glyph.Shield)
                Text(" Encrypted", style = MaterialTheme.typography.labelLarge)
            }
            Text(last?.let { backupDate(it.second) } ?: "No verified backup",
                style = MaterialTheme.typography.headlineSmall)
            Text(when {
                last != null -> when (last.first) {
                    "Local" -> "Local storage"
                    "Drive" -> "Google Drive"
                    else -> "Encrypted file export"
                }
                status.copies.any { it.safety } -> "A pre-restore safety copy is available."
                else -> "Back up now or export a file to keep off this phone."
            }, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun NotificationRow() {
    val context = LocalContext.current
    val manager = context.getSystemService(android.app.NotificationManager::class.java)
    var allowed by remember { mutableStateOf(manager.areNotificationsEnabled()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        allowed = manager.areNotificationsEnabled()
        onPauseOrDispose {}
    }
    var showSettings by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = manager.areNotificationsEnabled()
        showSettings = !allowed
    }
    fun settings() {
        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    if (showSettings) AlertDialog(
        onDismissRequest = { showSettings = false },
        title = { Text("Backup notifications") },
        text = { Text("Allow notifications in Android settings to hear about backup failures.") },
        confirmButton = { TextButton({ showSettings = false; settings() }) { Text("Open settings") } },
        dismissButton = { TextButton({ showSettings = false }) { Text("Cancel") } }
    )
    BackupRow(Glyph.Bell, "Backup notifications", if (allowed) "Failures only" else "Off · Manage alerts") {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        else settings()
    }
}

internal enum class BackupPage { Hub, Local, Drive }

@Composable
internal fun BackupScreen(
    model: RecoveryViewModel, state: BackupState, lastExport: String?, page: BackupPage,
    openLocal: () -> Unit, openDrive: () -> Unit
) {
    val account = state.account
    val enabled = !model.busy && model.task == null
    val reconnect = model.needsReconnect || state.cloudError == failureMessage(NeedsConsent())
    val actionRequired = reconnect || state.cloudError == failureMessage(RemoteChanged())
    val localStatus = when {
        state.localError != null -> "Failed"
        state.local -> "Enabled"
        else -> "Disabled"
    }
    val driveStatus = when {
        account == null -> "Disconnected"
        actionRequired -> "Action required"
        state.cloudError != null -> "Failed"
        !state.ready -> "Setup incomplete"
        state.lastDrive == 0L -> "No verified copy"
        state.cloud -> "Enabled"
        else -> "Connected · Auto off"
    }
    var confirm by remember { mutableStateOf<String?>(null) }
    var chooser by remember { mutableStateOf<String?>(null) }
    val export = model.lastBackup ?: lastExport
    when (page) {
        BackupPage.Local -> {
            BackupGroup {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    BackupToggle("Automatic local backup", state.local, enabled) { model.configure(local = it) }
                    Hint("Daily when changed · Latest 3 encrypted copies")
                    state.localError?.let { Hint(it, true) }
                }
                HorizontalDivider()
                BackupRow(Glyph.Archive, "Back up now", enabled = enabled) { model.backupNow(false) }
            }
            Hint("Uninstalling Ledger or clearing storage removes these copies. Keep an encrypted export off this phone.")
            if (state.copies.isEmpty()) Hint("No local backups available.")
            else {
                Text("Restore a copy", style = MaterialTheme.typography.titleMedium)
                BackupGroup {
                    state.copies.forEachIndexed { index, copy ->
                        if (index > 0) DividerLine()
                        BackupRow(Glyph.Restore, backupDate(copy.time),
                            if (copy.safety) "Before restore · Safety copy" else "Local copy", enabled) {
                            model.restoreLocal(copy.name)
                        }
                    }
                }
            }
        }
        BackupPage.Drive -> {
            if (account == null) {
                BackupGroup {
                    BackupRow(Glyph.Profile, "Connect Google account", "Disconnected", enabled) {
                        model.pickAccount = true
                    }
                }
                Hint("Optional · Weekly when changed, one encrypted copy. To restore, use the original Google account and recovery passphrase.")
            } else {
                BackupGroup {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Hint("Connected account")
                        Text(account, style = MaterialTheme.typography.titleSmall)
                        Hint(if (state.lastDrive > 0) "Last verified · " + backupDate(state.lastDrive)
                            else "No backup verified on this phone")
                        state.cloudError?.let { Hint(it, true) }
                    }
                    if (reconnect) {
                        DividerLine()
                        BackupRow(Glyph.Profile, "Reconnect", "Google access required", enabled, true) {
                            model.connect(account)
                        }
                    }
                }
                if (!state.ready) BackupGroup {
                    BackupRow(Glyph.Key, "Finish setup", "Set or verify your recovery passphrase to enable backups.",
                        enabled, true) { model.begin(Task.KEY) }
                }
                BackupGroup {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        BackupToggle("Automatic backup", state.cloud, enabled && state.ready) {
                            if (it) confirm = "Enable weekly backup" else model.configure(cloud = false)
                        }
                        Hint("Weekly when changed · Latest encrypted copy")
                        BackupToggle("Wi-Fi only", state.wifi, enabled) { model.configure(wifi = it) }
                    }
                }
                BackupGroup {
                    if (state.ready) {
                        BackupRow(Glyph.Cloud, "Back up to Drive", enabled = enabled) { confirm = "Back up to Drive" }
                        DividerLine()
                    }
                    BackupRow(Glyph.Restore, "Restore from Drive", enabled = enabled) { model.begin(Task.DRIVE) }
                    if (state.ready) {
                        DividerLine()
                        BackupRow(Glyph.Key, "Manage recovery key", enabled = enabled) { chooser = "Recovery key" }
                    }
                }
                Hint("Keep your passphrase off this phone. A lost passphrase cannot be recovered.")
                TextButton({ confirm = "Disconnect" }, enabled = enabled,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text("Disconnect Google account")
                }
            }
        }
        BackupPage.Hub -> {
            Health(state, export)
            BackupGroup {
                BackupRow(Glyph.Archive, "Local storage", "$localStatus · Daily when changed · 3 copies",
                    warning = state.localError != null, action = openLocal)
                DividerLine()
                BackupRow(Glyph.Cloud, "Google Drive", "$driveStatus · Weekly when changed · 1 copy",
                    warning = state.cloudError != null || actionRequired || account != null && !state.ready, action = openDrive)
            }
            BackupGroup {
                BackupRow(Glyph.Archive, "Back up now", enabled = enabled) {
                    if (state.ready && account != null) chooser = "Back up now" else model.backupNow(false)
                }
                DividerLine()
                BackupRow(Glyph.Restore, "Restore backup", enabled = enabled) { chooser = "Restore backup" }
                DividerLine()
                BackupRow(Glyph.Key, "Manage recovery key", enabled = enabled) {
                    if (account == null) openDrive() else if (!state.ready) model.begin(Task.KEY) else chooser = "Recovery key"
                }
                DividerLine()
                BackupRow(Glyph.Out, "Export encrypted file",
                    if (state.latest(export)?.first != "Export") exportTime(export)?.let { "Last export · " + backupDate(it) } else null,
                    enabled) { model.begin(Task.BACKUP) }
                DividerLine()
                BackupRow(Glyph.In, "Import backup file", enabled = enabled) { model.begin(Task.OPEN) }
                DividerLine()
                NotificationRow()
            }
            Hint("Local copies are lost on uninstall. Keep an encrypted backup off this phone.")
        }
    }
    chooser?.let { title ->
        AlertDialog(onDismissRequest = { chooser = null },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text(title) }, text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    when (title) {
                        "Back up now" -> {
                            BackupRow(Glyph.Archive, "Local storage") { chooser = null; model.backupNow(false) }
                            BackupRow(Glyph.Cloud, "Google Drive") { chooser = null; confirm = "Back up to Drive" }
                        }
                        "Recovery key" -> {
                            BackupRow(Glyph.Key, "Verify passphrase") { chooser = null; model.begin(Task.KEY) }
                            BackupRow(Glyph.Shield, "Forget passphrase") { chooser = null; confirm = "Forget passphrase" }
                        }
                        else -> {
                            BackupRow(Glyph.Archive, "Local storage", if (state.copies.isEmpty()) "No copies available" else null,
                                state.copies.isNotEmpty()) { chooser = null; openLocal() }
                            BackupRow(Glyph.Cloud, "Google Drive", if (account == null) "Connect to restore" else null) {
                                chooser = null
                                if (account == null) openDrive() else model.begin(Task.DRIVE)
                            }
                            BackupRow(Glyph.In, "Import backup file") { chooser = null; model.begin(Task.OPEN) }
                        }
                    }
                }
            }, confirmButton = { TextButton({ chooser = null }) { Text("Cancel") } })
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
