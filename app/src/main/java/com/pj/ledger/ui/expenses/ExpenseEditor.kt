package com.pj.ledger.ui.expenses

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
import com.pj.ledger.domain.model.Frequency

internal fun Frequency.periodName() = when (this) {
    Frequency.WEEKLY -> "weeks"
    Frequency.FORTNIGHTLY -> "fortnights"
    Frequency.MONTHLY -> "months"
    Frequency.QUARTERLY -> "quarters"
    Frequency.YEARLY -> "years"
}

@Composable
internal fun ExpenseEditor(form: ExpenseDraft, categories: List<String>, model: ExpenseViewModel) {
    var deleting by remember { mutableStateOf(false) }
    val dismiss = { model.edit(null) }
    Dialog(dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 18.dp, vertical = 10.dp)) {
                Text(if (form.original == null) "New expense" else "Edit expense",
                    style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Enter spending only. Leave savings and investment contributions out.",
                        style = MaterialTheme.typography.bodyMedium)
                    Field("Name", form.name) { form.name = it }
                    Field("Amount per payment (NZD)", form.amount, KeyboardType.Decimal) { form.amount = it }
                    Text("Leave blank if unknown. Enter 0 for a free expense.",
                        style = MaterialTheme.typography.bodySmall)
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton({ expanded = true }) { Text("Choose category") }
                        DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 320.dp)) {
                            categories.forEach { item ->
                                DropdownMenuItem({ Text(item) }, {
                                    form.category = item
                                    expanded = false
                                })
                            }
                        }
                    }
                    Field("Category or new category", form.category) { form.category = it }
                    if (form.category.trim().equals("Mortgage", true)) {
                        Text("Enter the full repayment once. Record household support in Income.")
                    }
                    Text("Payment frequency", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Frequency.entries.forEach { unit ->
                            FilterChip(form.frequency == unit, { form.frequency = unit },
                                { Text(unit.name.lowercase().replaceFirstChar { it.uppercase() }) })
                        }
                    }
                    val period = form.frequency.periodName()
                    Field("Interval in $period", form.interval, KeyboardType.Number) { form.interval = it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(form.paused, { form.paused = it })
                        Text("Paused")
                    }
                    var more by remember { mutableStateOf(form.start.isNotBlank() || form.end.isNotBlank() || form.notes.isNotBlank()) }
                    TextButton({ more = !more }) { Text(if (more) "Hide dates and notes" else "Add dates or notes ›") }
                    if (more) {
                        Text("Optional dates · YYYY-MM-DD, inclusive")
                        Field("Start date", form.start) { form.start = it }
                        Field("End date", form.end) { form.end = it }
                        Field("Notes (optional)", form.notes) { form.notes = it }
                    }
                    if (form.original != null) {
                        TextButton({ deleting = true }, enabled = !model.busy) {
                            Text("Delete expense", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(dismiss, enabled = !model.busy) { Text("Cancel") }
                    Button(model::save, enabled = !model.busy) { Text("Save") }
                }
            }
        }
    }
    if (deleting && form.original != null) {
        AlertDialog(onDismissRequest = { deleting = false },
            title = { Text("Delete expense?") },
            text = { Text("This removes ${form.original.name} from your plan permanently.") },
            confirmButton = { TextButton({ deleting = false; model.delete(form.original) }) { Text("Delete") } },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
    }
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType = KeyboardType.Text, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false))
}
