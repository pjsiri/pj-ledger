package com.pj.ledger.ui.overview

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.local.entity.AllocationPlan
import java.math.BigDecimal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun AllocationEditor(plan: AllocationPlan?, save: suspend (String, String) -> Unit, close: () -> Unit) {
    fun Long?.input() = this?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty()
    var investments by remember { mutableStateOf(plan?.investments.input()) }
    var cash by remember { mutableStateOf(plan?.cash.input()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text("Monthly contributions") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Enter both NZD amounts. Use 0 if you have no planned contribution.")
                OutlinedTextField(investments, { investments = it }, label = { Text("Investments") },
                    singleLine = true, keyboardOptions = keyboard)
                OutlinedTextField(cash, { cash = it }, label = { Text("Cash savings") },
                    singleLine = true, keyboardOptions = keyboard)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        save(investments, cash)
                        close()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: IllegalArgumentException) {
                        error = "Enter non-negative amounts with up to 12 digits and two decimal places."
                    } catch (_: Exception) {
                        error = "Unable to save contributions. Check storage."
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(close, enabled = !busy) { Text("Cancel") } }
    )
}
