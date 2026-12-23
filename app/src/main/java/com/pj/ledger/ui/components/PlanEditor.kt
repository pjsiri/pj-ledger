package com.pj.ledger.ui.components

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
import com.pj.ledger.domain.calculator.toNzdCents
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun Long?.decimalText() = this?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty()

internal fun String.planUnits(): Long {
    val input = trim()
    require(input.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?"))) {
        "Enter a non-negative amount with up to 12 digits and two decimal places."
    }
    return input.toBigDecimal().toNzdCents()
}

internal fun String.planDate(): LocalDate = requireNotNull(
    runCatching { LocalDate.parse(trim()) }.getOrNull()?.takeIf { it.year in 1..9999 }
) { "Enter a valid date (YYYY-MM-DD)." }

@Composable
internal fun PlanField(label: String, value: String, type: KeyboardType = KeyboardType.Decimal, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false))
}

@Composable
internal fun PlanEditor(title: String, close: () -> Unit, save: suspend () -> Unit,
    remove: (suspend () -> Unit)?, fields: @Composable ColumnScope.() -> Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun submit(write: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                write()
                close()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (invalid: IllegalArgumentException) {
                error = invalid.message ?: "Check your entries."
            } catch (_: Exception) {
                error = "Could not save. Check links and device storage."
            } finally {
                busy = false
            }
        }
    }
    Dialog({ if (!busy) close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(18.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    fields()
                    if (remove != null) TextButton({ confirm = true }, enabled = !busy) { Text("Delete") }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(close, enabled = !busy) { Text("Cancel") }
                    Button({ submit(save) }, enabled = !busy) { Text("Save") }
                }
            }
        }
    }
    if (confirm && remove != null) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Delete this plan?") }, text = { Text("Linked records will be kept.") },
        confirmButton = { TextButton({ confirm = false; submit(remove) }) { Text("Delete plan") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}
