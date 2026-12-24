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
import com.pj.ledger.data.local.entity.Goal
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.components.PlanField
import com.pj.ledger.ui.components.decimalText
import com.pj.ledger.ui.components.planUnits
import java.math.BigDecimal
import java.time.LocalDate
import com.pj.ledger.ui.components.planDate
import com.pj.ledger.domain.calculator.aucklandToday
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private class GoalAmount(val goal: Goal) {
    var amount by mutableStateOf(goal.contribution.decimalText())
    var first by mutableStateOf(goal.firstDepositDay?.let { LocalDate.ofEpochDay(it).toString() }.orEmpty())
    var frequency by mutableStateOf(goal.frequency)
    var interval by mutableStateOf(goal.interval.toString())

    fun updated(): Goal {
        val step = requireNotNull(interval.toIntOrNull()?.takeIf { it in 1..1200 }) {
            "Enter an interval from 1 to 1200 for ${goal.name}."
        }
        val date = first.trim().takeIf { it.isNotEmpty() }?.let {
            requireNotNull(runCatching { it.planDate().toEpochDay() }.getOrNull()) { "Check the first date for ${goal.name} (YYYY-MM-DD)." }
        }
        return goal.copy(firstDepositDay = date, contribution = if (amount.isBlank()) 0L else amount.planUnits(),
            frequency = frequency, interval = step)
    }
}

@Composable
internal fun AllocationEditor(plan: AllocationPlan?, goals: List<Goal>,
    save: suspend (String, String, List<Goal>) -> Unit, close: () -> Unit) {
    val drafts = remember { goals.map(::GoalAmount) }
    var expanded by remember { mutableStateOf<String?>(null) }
    fun Long?.input() = this?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty()
    var investments by remember { mutableStateOf(plan?.investments.input()) }
    var cash by remember { mutableStateOf(plan?.cash.input()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text("Contributions") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Monthly targets · NZD")
                OutlinedTextField(investments, { investments = it }, label = { Text("Investments") },
                    singleLine = true, keyboardOptions = keyboard)
                OutlinedTextField(cash, { cash = it }, label = { Text("Cash savings") },
                    singleLine = true, keyboardOptions = keyboard)
                if (drafts.isNotEmpty()) {
                    HorizontalDivider()
                    Text("By goal", style = MaterialTheme.typography.titleMedium)
                    Text("Goal amounts count toward each target. The higher total applies.",
                        style = MaterialTheme.typography.bodySmall)
                    for (draft in drafts) {
                        val goal = draft.goal
                        val open = expanded == goal.id
                        TextButton({ expanded = if (open) null else goal.id }) {
                            Text(goal.name + if (open) "  −" else if (draft.amount.isBlank() || draft.amount == "0.00")
                                "  +" else " · $" + draft.amount + " · " + draft.frequency.name.lowercase() +
                                if (draft.interval == "1") "" else " × " + draft.interval + " periods")
                        }
                        if (open) {
                            PlanField(if (goal.investment) "Investment (NZD)" else "Cash (NZD)", draft.amount) { draft.amount = it }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Frequency.entries.forEach { f ->
                                    FilterChip(draft.frequency == f, { draft.frequency = f },
                                        { Text(f.name.lowercase()) })
                                }
                            }
                            PlanField("Every N periods", draft.interval, KeyboardType.Number) { draft.interval = it }
                            PlanField("First deposit (optional YYYY-MM-DD)", draft.first, KeyboardType.Text) { draft.first = it }
                            Row {
                                TextButton({ draft.first = aucklandToday().toString() }) { Text("Today") }
                                TextButton({ draft.first = "" }) { Text("No schedule") }
                            }
                            Text("A date enables reminders in Overview. Past dates can create overdue items. Changes apply to unconfirmed dates.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text("Blank means zero. Plans don’t change balances.", style = MaterialTheme.typography.bodySmall)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        save(investments, cash, drafts.mapNotNull { draft -> draft.updated().takeIf { it != draft.goal } })
                        close()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (invalid: IllegalArgumentException) {
                        error = invalid.message?.takeIf { it.startsWith("Enter an interval") || it.startsWith("Check the first date") } ?: "Check amounts and decimal places."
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
