package com.pj.ledger.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.pj.ledger.data.backup.*
import kotlinx.serialization.json.*
import com.pj.ledger.ui.components.formatNzd
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.*
import com.pj.ledger.data.repository.EmploymentRecords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
internal fun RecoverySettings(model: RecoveryViewModel, last: String?, hidden: Boolean) {
    Text("Backup and recovery", style = MaterialTheme.typography.titleMedium)
    Text("Last verified backup · " + (last ?: "None on this phone"))
    Text("Use local storage. Keep a second encrypted copy off the phone and store its password separately.")
    if (hidden) Text("Show amounts to manage financial files.")
    else {
        Button({ model.begin(Task.BACKUP) }) { Text("Create encrypted backup") }
        OutlinedButton({ model.begin(Task.OPEN) }) { Text("Restore or import encrypted file") }
        OutlinedButton({ model.begin(Task.SEAL) }) { Text("Encrypt a JSON profile") }
        TextButton({ model.begin(Task.CSV) }) { Text("Export section as CSV") }
    }
}

private fun comparison(before: Archive, after: Archive): List<String> {
    val date = aucklandToday()
    fun values(snapshot: Archive): Map<String, Long?> {
        val jobs = EmploymentRecords(snapshot.jobs, snapshot.payroll.singleOrNull(), snapshot.leave, snapshot.cadences)
        val income = IncomeState(jobs, snapshot.income.map {
            RecurringIncome(it.id, it.name, it.cents, it.frequency, it.status, it.interval,
                it.startDay?.let(LocalDate::ofEpochDay), it.endDay?.let(LocalDate::ofEpochDay), it.notes)
        }, date)
        return linkedMapOf(
            "Annual regular gross" to income.current?.regularRate()?.yearlyCents(),
            "Annual leave payouts" to income.pay?.cashOut,
            "Annual take-home estimate" to income.pay?.takeHome,
            "Confirmed non-taxable" to income.confirmed?.yearlyCents(),
            "Including proposed non-taxable" to income.potential?.yearlyCents(),
            "Annual net income" to income.net?.yearlyCents(),
            "Average monthly net" to income.net?.monthlyCents()
        )
    }
    val original = values(before)
    return values(after).map { (label, amount) ->
        label + " · " + (original[label]?.let(::formatNzd) ?: "—") + " → " + (amount?.let(::formatNzd) ?: "—")
    }
}

private fun documentIntent(name: String? = null) =
    Intent(if (name == null) Intent.ACTION_OPEN_DOCUMENT else Intent.ACTION_CREATE_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        type = when {
            name == null -> "*/*"
            name.endsWith(".csv") -> "text/csv"
            else -> "application/octet-stream"
        }
        if (name != null) putExtra(Intent.EXTRA_TITLE, name)
    }

/** Keep the launcher registered while a system file picker temporarily locks the activity. */
@Composable
internal fun RecoveryHost(model: RecoveryViewModel, visible: Boolean) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.picked(if (it.resultCode == Activity.RESULT_OK) it.data?.data else null)
    }
    if (!visible) return
    val task = model.task
    if (task == null) {
        model.message?.let { message ->
            AlertDialog(onDismissRequest = { model.begin(null) }, text = { Text(message) },
                confirmButton = { TextButton({ model.begin(null) }) { Text("OK") } })
        }
        return
    }
    val file = model.output
    LaunchedEffect(file) {
        if (file != null) {
            model.launched()
            launcher.launch(documentIntent(file))
        }
    }
    val close = { model.begin(null) }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false,
        securePolicy = SecureFlagPolicy.SecureOn, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(when (task) {
                    Task.BACKUP -> "Encrypted backup"
                    Task.SEAL -> "Protect a private profile"
                    Task.OPEN -> "Review encrypted file"
                    Task.CSV -> "Plaintext export"
                }, style = MaterialTheme.typography.titleLarge)
                if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                model.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Box(Modifier.weight(1f)) {
                    val review = model.review
                    when {
                        review != null -> ReviewRecords(review, model)
                        task == Task.CSV -> CsvOptions(model)
                        task != Task.BACKUP && model.source == null -> Column {
                            Text(if (task == Task.SEAL) "Choose a local JSON object. The plaintext original stays where it is. Only supported profile fields can later be imported."
                                else "Choose an encrypted PJ’s Ledger backup or profile. You can review it before making changes.")
                            Button({ launcher.launch(documentIntent()) }) { Text("Choose local file") }
                        }
                        else -> PasswordForm(model, task == Task.OPEN)
                    }
                }
                TextButton(close, enabled = !model.busy) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun PasswordForm(model: RecoveryViewModel, opening: Boolean) {
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(if (opening) "Enter the password used for this file."
                else "Use a unique passphrase of 12–256 characters. A lost password cannot be recovered. Device lock and display settings stay on this phone.")
        }
        item { Password("File password", password) { password = it } }
        if (!opening) item { Password("Repeat password", repeat) { repeat = it } }
        item {
            Button({
                model.prepare(password)
                password = ""
                repeat = ""
            }, enabled = !model.busy && password.length in 12..256 && (opening || repeat == password)) {
                Text(if (opening) "Decrypt and review" else "Encrypt and choose location")
            }
        }
    }
}

@Composable
private fun Password(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
}

@Composable
private fun CsvOptions(model: RecoveryViewModel) {
    LazyColumn {
        item { Text("Unencrypted financial records. Save only to trusted local storage. Never put CSV in Git. Amounts use cents, rates use basis points and Day fields use epoch days.") }
        items(primaryKeys.keys.toList()) { table ->
            FilterChip(model.section == table, { model.section = table }, { Text(table) })
        }
        item { Button({ model.prepare("") }, enabled = !model.busy) { Text("Export unencrypted CSV") } }
    }
}

@Composable
private fun ReviewRecords(review: Review, model: RecoveryViewModel) {
    val accepted = remember(review) { mutableStateMapOf<String, Set<String>>() }
    var confirm by remember { mutableStateOf(false) }
    val profile = review.profile
    val choices = accepted.toMap()
    val summary by produceState<Result<List<String>>?>(null, review, choices) {
        value = null
        value = withContext(Dispatchers.Default) {
            runCatching {
                val proposed = review.restore ?: requireNotNull(profile).merge(review.original, choices)
                comparison(review.original, proposed)
            }
        }
    }
    val old = remember(review) { review.original.document() }
    val replacement = remember(review) { review.restore?.document() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (replacement != null) {
            item { Text("Full restore replaces all financial records, including snapshots. Counts show current → backup. Make a separate backup first.") }
            items(primaryKeys.keys.toList()) { table ->
                Text("$table · ${old.getValue(table).jsonArray.size} → ${replacement.getValue(table).jsonArray.size}")
            }
        } else if (profile != null) {
            item {
                Text("Review each change. Amounts are cents. Dates ending in Day are epoch days. Keep newer records unless verified. Missing fields leave current values unchanged. Null means unknown.")
                Text("${profile.rows.size} candidates · ${profile.deferred} unsupported entries kept in the encrypted file. Identical records skipped.")
            }
            items(profile.rows, key = { it.token }) { row ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(row.token, style = MaterialTheme.typography.titleMedium)
                        val selected = accepted[row.token].orEmpty()
                        if (row.current == null) {
                            FilterChip(row.token in accepted, {
                                if (row.token in accepted) accepted.remove(row.token)
                                else accepted[row.token] = row.fields.toSet()
                            }, { Text("Include new record") })
                        }
                        row.fields.forEach { field ->
                            val before = row.current?.get(field)?.toString() ?: "Missing"
                            Text("$field · $before → ${row.incoming[field]}")
                            if (row.current != null) FilterChip(field in selected, {
                                val next = if (field in selected) selected - field else selected + field
                                if (next.isEmpty()) accepted.remove(row.token) else accepted[row.token] = next
                            }, { Text("Use incoming value for $field") })
                        }
                    }
                }
            }
        }
        item {
            Text("Current → after import", style = MaterialTheme.typography.titleMedium)
            val metrics = summary
            when {
                metrics == null -> Text("Checking records…")
                metrics.isFailure -> Text("Resolve incomplete or conflicting records before importing. Check dates, amounts and linked IDs.",
                    color = MaterialTheme.colorScheme.error)
                else -> metrics.getOrThrow().forEach { Text(it) }
            }
            Button({ confirm = true }, enabled = !model.busy && metrics?.isSuccess == true &&
                (replacement != null || accepted.isNotEmpty())) {
                Text(if (replacement != null) "Review replacement" else "Review selected changes")
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(if (replacement != null) "Replace all financial records?" else "Update ${accepted.size} records?") },
        text = { Text("This changes the ledger on this phone. You cannot undo it without a separate backup.") },
        confirmButton = { TextButton({ confirm = false; model.applyReview(accepted.toMap()) }) { Text("Confirm") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Go back") } })
}
