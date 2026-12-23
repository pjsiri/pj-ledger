package com.pj.ledger.ui.income

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun EditorDialog(draft: IncomeEditor, dismiss: () -> Unit, submit: (Boolean) -> Unit) {
    var deleting by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = { if (!draft.saving) dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 18.dp, vertical = 10.dp)) {
                Text(draft.title, style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Amounts in NZD · up to two decimal places", style = MaterialTheme.typography.labelLarge)
                    Text(draft.help)
                    for (input in draft.fields) {
                        if (input.options.isEmpty()) {
                            OutlinedTextField(
                                value = input.text,
                                onValueChange = { input.text = it; draft.error = null },
                                label = { Text(input.label) },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = input.keyboard,
                                    autoCorrectEnabled = false
                                ),
                                singleLine = true
                            )
                        } else {
                            Text(input.label, style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                input.options.forEach { option ->
                                    FilterChip(input.text == option, { input.text = option }, { Text(option) })
                                }
                            }
                        }
                    }
                    if (draft.remove != null) {
                        TextButton(onClick = { deleting = true }, enabled = !draft.saving) {
                            Text("Delete record", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                draft.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = dismiss, enabled = !draft.saving) { Text("Cancel") }
                    Button(onClick = { submit(false) }, enabled = !draft.saving) { Text("Save") }
                }
            }
        }
    }
    if (deleting) {
        AlertDialog(onDismissRequest = { deleting = false },
            title = { Text("Delete this record?") },
            text = { Text("This permanently removes the selected entry and updates income estimates.") },
            confirmButton = { TextButton({ deleting = false; submit(true) }) { Text("Delete") } },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
    }
}
