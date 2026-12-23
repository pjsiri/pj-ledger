package com.pj.ledger.ui.debt

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.model.Frequency

@Composable
private fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Decimal, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false))
}

@Composable
private fun Toggle(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(value, change)
        Text(label)
    }
}

@Composable
internal fun DebtEditor(form: DebtDraft, state: DebtState, model: DebtViewModel) {
    var deleting by remember { mutableStateOf(false) }
    val close = { model.edit(null) }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp)) {
                Text(when {
                    form.student != null -> "Student loan"
                    form.old == null -> "Add debt"
                    else -> "Edit debt"
                }, style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Amounts in NZD", style = MaterialTheme.typography.labelLarge)
                    if (form.student != null) {
                        Text("Shared with Income. Leave the balance blank for no loan or enter 0 for a cleared loan.")
                        Field("Outstanding balance", form.balance) { form.balance = it }
                        Field("Additional annual repayments", form.extra) { form.extra = it }
                    } else {
                        DebtFields(form, state)
                        if (form.old != null) TextButton({ deleting = true }, enabled = !model.busy) {
                            Text("Delete debt", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(close, enabled = !model.busy) { Text("Cancel") }
                    Button({ model.submit(false) }, enabled = !model.busy) { Text("Save") }
                }
            }
        }
    }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false },
        title = { Text("Delete debt?") },
        text = { Text("This permanently removes the debt. Any linked manual expense will return to its previous state.") },
        confirmButton = { TextButton({ deleting = false; model.submit(true) }) { Text("Delete") } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
}

@Composable
private fun DebtFields(form: DebtDraft, state: DebtState) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DebtKind.entries.forEach { kind ->
            FilterChip(form.kind == kind, { form.kind = kind }, { Text(kind.label) })
        }
    }
    if (form.kind == DebtKind.MORTGAGE) {
        Toggle("Proposed · ownership pending", form.proposed) { form.proposed = it }
        Text("Keep household contributions in Income. Enter the full repayment here.")
    }
    Field("Name", form.name, KeyboardType.Text) { form.name = it }
    Field("Original principal (optional)", form.original) { form.original = it }
    Field("Outstanding balance", form.balance) { form.balance = it }
    Field("Annual interest %", form.rate) { form.rate = it }
    Field("Fixed expiry (optional YYYY-MM-DD)", form.expiry, KeyboardType.Text) { form.expiry = it }
    Field("Annual % after expiry (optional)", form.reset) { form.reset = it }
    Field("Months remaining (optional)", form.term, KeyboardType.Number) { form.term = it }
    Field("Next payment (YYYY-MM-DD)", form.due, KeyboardType.Text) { form.due = it }
    Field("Regular payment", form.payment) { form.payment = it }
    Field("Extra per payment", form.extra) { form.extra = it }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Frequency.entries.forEach { unit ->
            FilterChip(form.frequency == unit, { form.frequency = unit },
                { Text(unit.name.lowercase().replaceFirstChar { it.uppercase() }) })
        }
    }
    Toggle("Include repayments in cash flow", form.include) { form.include = it }
    if (form.include) {
        Text("Link a bill to replace its planned cost with this repayment, including extras. Unlinking restores the original bill.")
        if (form.proposed && form.kind == DebtKind.MORTGAGE)
            Text("Planned spending begins on the first due date.")
        val used = state.records.debts.filter { it.id != form.old?.id }.mapNotNull { it.expenseId }
        for (bill in state.records.expenses.filter { it.id !in used }) {
            FilterChip(form.linked == bill.id, {
                form.linked = bill.id
                form.separate = false
            }, { Text("Link · ${bill.name} (${bill.category})") })
        }
        FilterChip(form.separate, {
            form.separate = true
            form.linked = null
        }, { Text("Separate payment · no existing bill") })
    }
    if (form.old?.expenseId != null && (!form.include || form.old.expenseId != form.linked))
        Text("Saving restores the previously linked expense.", color = MaterialTheme.colorScheme.error)
}
