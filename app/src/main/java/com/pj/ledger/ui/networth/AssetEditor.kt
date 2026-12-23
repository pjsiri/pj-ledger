package com.pj.ledger.ui.networth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.NetWorth

@Composable
internal fun AssetEditor(form: AssetDraft, worth: NetWorth, model: WorthViewModel) {
    val close = { model.edit(null) }
    var deleting by remember { mutableStateOf(false) }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(18.dp)) {
                Text(if (form.original == null) "New asset" else "Edit asset", style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(form.name, { form.name = it }, Modifier.fillMaxWidth(),
                        label = { Text("Asset name") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
                    OutlinedTextField(form.amount, { form.amount = it }, Modifier.fillMaxWidth(),
                        label = { Text("Current value (NZD)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, autoCorrectEnabled = false))
                    Text("Leave blank if unknown. Enter the full asset value before debt.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!form.estimated, { form.estimated = false }, { Text("Confirmed") })
                        FilterChip(form.estimated, { form.estimated = true }, { Text("Estimated") })
                    }
                    Text("Category", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssetKind.entries.forEach { kind ->
                            FilterChip(form.kind == kind, { form.kind = kind }, { Text(kind.label) })
                        }
                    }
                    if (form.kind == AssetKind.PROPERTY) {
                        Text("Ownership", style = MaterialTheme.typography.titleMedium)
                        Text("Linked property follows the mortgage status in Debt. Proposed ownership is excluded.")
                        FilterChip(form.mortgage == null && !form.outright,
                            { form.mortgage = null; form.outright = false }, { Text("Ownership pending") })
                        FilterChip(form.outright, { form.mortgage = null; form.outright = true },
                            { Text("Owned without a mortgage") })
                        val used = worth.assets.filter { it.id != form.original?.id }.mapNotNull { it.mortgageId }
                        worth.debts.filter { it.kind == DebtKind.MORTGAGE && it.id !in used }.forEach { debt ->
                            FilterChip(form.mortgage == debt.id, { form.mortgage = debt.id; form.outright = false },
                                { Text(debt.name + if (debt.proposed) " · proposed" else " · confirmed") })
                        }
                    }
                    if (form.original?.mortgageId != null &&
                        (form.mortgage != form.original.mortgageId || form.kind != AssetKind.PROPERTY)) {
                        Text("Unlinking keeps the mortgage in Debt. Current mortgages still count as liabilities.")
                    }
                    if (form.original != null) {
                        TextButton({ deleting = true }, enabled = !model.busy) {
                            Text("Delete asset", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(close, enabled = !model.busy) { Text("Cancel") }
                    Button({ model.save(form) }, enabled = !model.busy) { Text("Save") }
                }
            }
        }
    }
    if (deleting && form.original != null) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete asset?") },
        text = { Text("This removes the current asset. Existing debts and saved snapshots stay unchanged.") },
        confirmButton = { TextButton({ deleting = false; model.delete(form.original) }) { Text("Delete") } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } }
    )
}
