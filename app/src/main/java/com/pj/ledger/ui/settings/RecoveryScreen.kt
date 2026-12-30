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
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.pj.ledger.data.backup.*
import kotlinx.serialization.json.*
import com.pj.ledger.ui.components.formatNzd
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.*
import com.pj.ledger.data.local.entity.plannedExpenses
import com.pj.ledger.data.repository.EmploymentRecords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
internal fun RecoverySettings(model: RecoveryViewModel, last: String?, hidden: Boolean, tools: Boolean) {
    if (hidden) {
        Text("Show amounts to manage financial files.")
    } else if (tools) {
        OutlinedButton({ model.begin(Task.CSV) }, Modifier.fillMaxWidth()) { Text("Export section as CSV") }
        OutlinedButton({ model.begin(Task.SEAL) }, Modifier.fillMaxWidth()) { Text("Encrypt a JSON profile") }
        HorizontalDivider()
        TextButton({ model.begin(Task.WIPE) }, Modifier.fillMaxWidth()) {
            Text("Wipe financial records", color = MaterialTheme.colorScheme.error)
        }
    } else {
        ScheduledBackups(model)
        HorizontalDivider()
        Text("External files", style = MaterialTheme.typography.titleMedium)
        Text("Last verified export · " + (last ?: "None on this phone"))
        Button({ model.begin(Task.BACKUP) }, Modifier.fillMaxWidth()) { Text("Create encrypted backup") }
        OutlinedButton({ model.begin(Task.OPEN) }, Modifier.fillMaxWidth()) { Text("Restore or import encrypted file") }
        Text("Save locally. Keep a second encrypted copy off your phone and store its password separately.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun displayField(field: String, value: JsonElement?): String {
    if (value == null) return "Missing"
    if (value is JsonNull) return "Unknown"
    val raw = value.jsonPrimitive
    val number = raw.longOrNull
    if (number != null && field in setOf("cents", "salary", "allowance", "hourly", "extras",
            "loanBalance", "voluntary", "balance", "original", "payment", "target",
            "contribution", "saved", "extra", "dailyOverride", "paidCents")) return formatNzd(number)
    if (number != null && field.endsWith("Bps")) return java.math.BigDecimal.valueOf(number, 2).toPlainString() + "%"
    if (number != null && (field.endsWith("Day") || field == "firstDue"))
        return runCatching { LocalDate.ofEpochDay(number).toString() }.getOrDefault("Invalid date")
    return raw.content
}

private fun comparison(before: Archive, after: Archive): List<String> {
    val date = aucklandToday()
    fun values(snapshot: Archive): Map<String, Long?> {
        val jobs = EmploymentRecords(snapshot.jobs, snapshot.payroll.singleOrNull(), snapshot.leave, snapshot.cadences)
        val income = IncomeState(jobs, snapshot.income.map {
            RecurringIncome(it.id, it.name, it.cents, it.frequency, it.status, it.interval,
                it.startDay?.let(LocalDate::ofEpochDay), it.endDay?.let(LocalDate::ofEpochDay), it.notes)
        }, date)
        val expenses = plannedExpenses(snapshot.expenses, snapshot.debts).expensePlanOn(date)
        val cashFlow = CashFlow(income, expenses, snapshot.allocations.singleOrNull(), snapshot.goals)
        return linkedMapOf(
            "Annual regular gross" to income.current?.regularRate()?.yearlyCents(),
            "Annual leave payouts" to income.pay?.cashOut,
            "Annual take-home estimate" to income.pay?.takeHome,
            "Confirmed non-taxable" to income.confirmed?.yearlyCents(),
            "Including proposed non-taxable" to income.potential?.yearlyCents(),
            "Annual net income" to income.net?.yearlyCents(),
            "Average monthly net" to income.net?.monthlyCents(),
            "Monthly expenses" to cashFlow.spending?.monthlyCents(),
            "Monthly savings" to cashFlow.savings?.monthlyCents()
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
    fun openPicker(name: String? = null) {
        try {
            launcher.launch(documentIntent(name))
        } catch (_: android.content.ActivityNotFoundException) {
            model.pickerFailed()
        } catch (_: SecurityException) {
            model.pickerFailed()
        } catch (_: IllegalArgumentException) {
            model.pickerFailed()
        }
    }
    DriveConsentHost(model, visible)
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
            openPicker(file)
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
                    Task.KEY -> "Drive recovery passphrase"
                    Task.DRIVE -> "Restore from Drive"
                    Task.WIPE -> "Wipe financial records"
                }, style = MaterialTheme.typography.titleLarge)
                if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                model.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Box(Modifier.weight(1f)) {
                    val review = model.review
                    when {
                        review != null -> ReviewRecords(review, model)
                        task == Task.KEY || task == Task.DRIVE -> DrivePassword(task == Task.KEY, model)
                        task == Task.CSV -> CsvOptions(model)
                        task == Task.WIPE -> WipeForm(model)
                        task != Task.BACKUP && model.source == null -> Column {
                            Text(if (task == Task.SEAL) "Choose a local JSON object. The plaintext original stays where it is. Only supported profile fields can later be imported."
                                else "Choose an encrypted PJ’s Ledger backup or profile. You can review it before making changes.")
                            Button({ openPicker() }) { Text("Choose local file") }
                        }
                        else -> PasswordForm(task == Task.OPEN, model.busy, model::prepare)
                    }
                }
                TextButton(close, enabled = !model.busy) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun WipeForm(model: RecoveryViewModel) {
    var typed by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val count = model.wipeCount
    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("This removes all income, payroll, leave, expenses, debts, assets, snapshots, goals, allocations and scenarios on this phone.")
            Text("Your settings, local backups, Drive copy and exported files stay unchanged.")
        }
        item {
            OutlinedButton({ model.begin(Task.BACKUP) }, enabled = !model.busy) { Text("Back up first") }
        }
        if (count != null && count > 0) item {
            OutlinedTextField(typed, { typed = it }, label = { Text("Type WIPE to continue") },
                singleLine = true, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
            Button({ confirm = true }, enabled = typed == "WIPE" && !model.busy,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Text("Review deletion")
            }
        } else if (count == 0) item { Text("Your ledger is already empty.") }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Delete all $count records?") },
        text = { Text("This cannot be undone without a separate backup.") },
        confirmButton = { TextButton({ confirm = false; model.wipe(typed) }) {
            Text("Delete all records", color = MaterialTheme.colorScheme.error)
        } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}

@Composable
internal fun PasswordForm(opening: Boolean, busy: Boolean, submit: (String) -> Unit) {
    // Passwords must never enter saved instance state.
    val password = remember(opening) { TextFieldState() }
    val repeat = remember(opening) { TextFieldState() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(if (opening) "Enter the password used for this file."
                else "Use a unique passphrase of 12–256 characters. A lost password cannot be recovered. Lock and privacy settings stay on this phone.")
        }
        item { Password("File password", password) }
        if (!opening) item { Password("Repeat password", repeat) }
        item {
            Button({
                val value = password.text.toString()
                password.clearText()
                repeat.clearText()
                submit(value)
            }, enabled = !busy && password.text.length in 12..256 &&
                (opening || repeat.text.contentEquals(password.text))) {
                Text(if (opening) "Decrypt and review" else "Encrypt and choose location")
            }
        }
    }
}

@Composable
internal fun Password(label: String, state: TextFieldState) {
    OutlinedSecureTextField(state, Modifier.fillMaxWidth(), label = { Text(label) },
        textObfuscationMode = TextObfuscationMode.Hidden,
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
    val accepted = remember(review) {
        mutableStateMapOf<String, Set<String>>().apply {
            review.profile?.takeIf { it.source != null }?.recommended?.forEach {
                put(it.token, it.fields.toSet())
            }
        }
    }
    var confirm by remember { mutableStateOf(false) }
    val profile = review.profile
    var allReview by remember(review) { mutableStateOf(false) }
    var onlyRemaining by remember(review) { mutableStateOf(false) }
    val left = profile?.rows.orEmpty().filter { it.token !in accepted }
    fun select(rows: List<Candidate>) {
        rows.filter { it.current == null }.forEach { accepted[it.token] = it.fields.toSet() }
    }
    var due by remember { mutableStateOf("") }
    var earned by remember { mutableStateOf("") }
    var details by remember { mutableStateOf(false) }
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
            item {
                review.snapshot?.let {
                    Text(if (it.format == 0) "Legacy archive · creation date unavailable"
                        else "${backupDate(it.created)} · format ${it.format} · database ${it.schema}")
                    if (it.settings != null) Text("Includes theme, accent and career targets. Security settings stay on this phone.")
                }
                Text("Full restore replaces financial records and snapshots. Counts show current → backup.")
            }
            items(primaryKeys.keys.toList()) { table ->
                Text("$table · ${old.getValue(table).jsonArray.size} → ${replacement.getValue(table).jsonArray.size}")
            }
        } else if (profile != null) {
            item {
                Text("Review each change. Money is shown in NZD. Scenario overrides use cents or basis points. Keep newer records unless verified. Missing fields leave current values unchanged. Null means unknown.")
                Text("${profile.newRows.size} new · ${profile.rows.size - profile.newRows.size} conflicts · ${profile.identical} already match")
                if (profile.deferred > 0) Text("${profile.deferred} notes or deferred items remain in the encrypted source.")
            }
            if (profile.source != null) {
                item {
                    Text("New current records are preselected, including payroll and saved bills. Check older costs, goals and existing records individually.")
                    Text("Optional dates", style = MaterialTheme.typography.titleMedium)
                    Text("Apply dates before selecting rows. Applying them restores the recommended selection. Blank dates leave the mortgage or earned leave pending.")
                    OutlinedTextField(due, { due = it }, label = { Text("First mortgage payment · YYYY-MM-DD") }, singleLine = true)
                    OutlinedTextField(earned, { earned = it }, label = { Text("Leave earned · YYYY-MM-DD") }, singleLine = true)
                    OutlinedButton({ model.dates(due, earned) }, enabled = !model.busy) { Text("Apply dates") }
                    TextButton({ details = !details }) { Text(if (details) "Hide original notes" else "Review deferred details and assumptions") }
                    if (details) profile.unresolved.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            item {
                Text("Selected ${accepted.size} of ${profile.rows.size} changes", style = MaterialTheme.typography.titleMedium)
                if (profile.recommended.isNotEmpty()) OutlinedButton({ select(profile.recommended) }) {
                    Text("Select current records (${profile.recommended.size})")
                }
                if (profile.newRows.isNotEmpty()) Button({
                    if (profile.manual.isEmpty()) select(profile.newRows) else allReview = true
                }) { Text("Select all new records (${profile.newRows.size})") }
                Text("Existing records only change when you choose individual fields.")
                TextButton({ accepted.clear() }) { Text("Clear selections") }
                FilterChip(onlyRemaining, { onlyRemaining = !onlyRemaining }, { Text("Only unselected (${left.size})") })
            }
            items(if (onlyRemaining) left else profile.rows, key = { it.token }) { row ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(row.incoming["name"]?.jsonPrimitive?.content ?: row.incoming["employer"]?.jsonPrimitive?.content
                            ?: row.table, style = MaterialTheme.typography.titleMedium)
                        Text(row.token, style = MaterialTheme.typography.labelSmall)
                        profile.warnings[row.token]?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                        val selected = accepted[row.token].orEmpty()
                        if (row.current == null) {
                            FilterChip(row.token in accepted, {
                                if (row.token in accepted) accepted.remove(row.token)
                                else accepted[row.token] = row.fields.toSet()
                            }, { Text("Include new record") })
                        }
                        row.fields.forEach { field ->
                            Text("$field · " + displayField(field, row.current?.get(field)) + " → " + displayField(field, row.incoming[field]))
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
            if (profile != null) {
                Text("${accepted.size} selected · ${left.size} excluded · ${profile.identical} already match")
                if (left.isNotEmpty()) Text("Excluded by section · " + left.groupingBy { it.table }.eachCount()
                    .entries.joinToString { "${it.key} ${it.value}" })
                OutlinedButton({ model.saveProfile(choices) }, enabled = !model.busy &&
                    metrics?.isSuccess == true && (accepted.isNotEmpty() || profile.identical > 0)) {
                    Text("Save reviewed encrypted copy")
                }
                Text("A copy includes selected and matching records, with the original profile retained separately. Open the saved copy to import.")
            }
            Button({ confirm = true }, enabled = !model.busy && metrics?.isSuccess == true &&
                (replacement != null || accepted.isNotEmpty())) {
                Text(if (replacement != null) "Review replacement" else "Review selected changes")
            }
        }
    }
    if (allReview && profile != null) {
        val checked = remember(profile) { mutableStateMapOf<String, Boolean>() }
        AlertDialog(onDismissRequest = { allReview = false },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text("Review before selecting all") },
            text = {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    item { Text("Confirm each flagged entry or go back to choose individually.") }
                    items(profile.manual, key = { it.token }) { row ->
                        val label = row.incoming["name"] ?: row.incoming["employer"] ?: row.incoming["reason"]
                        Text(label?.jsonPrimitive?.content ?: row.token, style = MaterialTheme.typography.titleMedium)
                        Text(profile.warnings[row.token].orEmpty())
                        Text(row.fields.joinToString { field -> "$field · " + displayField(field, row.incoming[field]) })
                        FilterChip(checked[row.token] == true, { checked[row.token] = checked[row.token] != true },
                            { Text("Reviewed and include") })
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { Button({ select(profile.newRows); allReview = false },
                enabled = profile.manual.all { checked[it.token] == true }) { Text("Select all new") } },
            dismissButton = { TextButton({ allReview = false }) { Text("Go back") } })
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(if (replacement != null) "Replace all financial records?" else "Update ${accepted.size} records?") },
        text = { Text((if (profile != null) "${left.size} unselected records will be skipped. " else "") +
            "A verified local safety copy will be saved before changing this ledger. It replaces the previous safety copy.") },
        confirmButton = { TextButton({ confirm = false; model.applyReview(accepted.toMap()) }) { Text("Confirm") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Go back") } })
}
