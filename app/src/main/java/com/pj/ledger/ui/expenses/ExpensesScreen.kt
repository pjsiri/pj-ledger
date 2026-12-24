package com.pj.ledger.ui.expenses

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.pj.ledger.ui.components.AddEntryButton
import com.pj.ledger.ui.components.EmptyHint
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.ui.components.Amount
import com.pj.ledger.ui.components.formatNzd
import com.pj.ledger.ui.components.LocalAmountsHidden
import com.pj.ledger.ui.theme.LocalLedgerColors
import java.time.LocalDate

@Composable
fun ExpensesScreen() {
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<ExpenseViewModel> { ExpenseViewModel(app.expenseRepository) }
    ExpenseContent(model)
}

@Composable
internal fun ExpenseContent(model: ExpenseViewModel) {
    val result by model.state.collectAsStateWithLifecycle()
    val state = result?.getOrNull()
    if (state == null) {
        Text(if (result == null) "Loading expenses…" else "Expenses unavailable. Check storage and reopen Expenses.")
        return
    }
    val hidden = LocalAmountsHidden.current
    var monthly by rememberSaveable { mutableStateOf(true) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(monthly, { monthly = true }, { Text("Monthly") })
        FilterChip(!monthly, { monthly = false }, { Text("Yearly") })
    }
    val plan = state.plan
    val ledgerColors = LocalLedgerColors.current
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = ledgerColors.hero,
        contentColor = ledgerColors.onHero) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (plan.total.missing == 0) "Active expenses" else "Known subtotal · incomplete")
            val amount = plan.total.known.displayCents(monthly)
            Amount(amount, MaterialTheme.typography.displaySmall)
            if (amount == null) Text("Total exceeds the supported range.")
            Text(if (monthly) "Monthly average · NZD" else "Annual plan · NZD")
            if (plan.total.missing > 0) Text("Missing amounts: ${plan.total.missing}")
        }
    }
    if (hidden) Text("Use the eye button to show the chart and edit expenses.")
    AddEntryButton("Add expense", enabled = !hidden && !model.busy) { model.edit(ExpenseDraft()) }
    if (model.draft == null) model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (state.records.isEmpty()) {
        EmptyHint("No recurring expenses", "Add a bill to see monthly and yearly costs by category.")
    } else {
        if (plan.byCategory.isNotEmpty() && !hidden) Breakdown(plan, monthly, missingExpenseAction(model))
        Text("Recurring expenses", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        state.records.forEach { record ->
            key(record.id) { ExpenseCard(record, state.today, model) }
        }
    }
    if (!hidden) model.draft?.let { draft ->
        key(draft) { ExpenseEditor(draft, state.categories, model) }
    }
}

@Composable
internal fun missingExpenseAction(model: ExpenseViewModel, openDebt: () -> Unit = {}): (List<Expense>) -> Unit {
    var choices by remember { mutableStateOf(emptyList<Expense>()) }
    fun edit(row: Expense) {
        choices = emptyList()
        if (row.id.startsWith("debt:")) openDebt() else model.edit(ExpenseDraft(row))
    }
    if (choices.isNotEmpty()) AlertDialog(
        onDismissRequest = { choices = emptyList() },
        title = { Text(if (choices.all { it.cents == null }) "Choose missing expense" else "Choose expense") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                choices.forEach { row ->
                    TextButton({ edit(row) }) { Text(row.name + " · " + row.frequency.name.lowercase() + if (row.cents == null) " · missing" else " · " + formatNzd(row.cents)) }
                }
            }
        },
        confirmButton = { TextButton({ choices = emptyList() }) { Text("Cancel") } }
    )
    return { rows ->
        if (rows.size == 1) edit(rows.single()) else choices = rows
    }
}

@Composable
internal fun dashboardExpenseAction(openDebt: () -> Unit): (List<Expense>) -> Unit {
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<ExpenseViewModel> { ExpenseViewModel(app.expenseRepository) }
    val result by model.state.collectAsStateWithLifecycle()
    val state = result?.getOrNull()
    if (state != null) model.draft?.let { draft ->
        key(draft) { ExpenseEditor(draft, state.categories, model) }
    }
    return missingExpenseAction(model, openDebt)
}

private fun AnnualRate.displayCents(monthly: Boolean): Long? = try {
    if (monthly) monthlyCents() else yearlyCents()
} catch (_: ArithmeticException) {
    null
}

@Composable
private fun Breakdown(plan: ExpensePlan, monthly: Boolean, fix: (List<Expense>) -> Unit) {
    val total = plan.total.known.displayCents(monthly)
    val colors = MaterialTheme.colorScheme
    val accents = listOf(colors.primary, colors.secondary, colors.tertiary)
    ExpensePanel {
        Text("Spending by category", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        if (plan.total.missing > 0) Text("Bars show the share of known costs only.")
        plan.byCategory.entries.sortedByDescending { it.value.known.displayCents(monthly) }
            .forEachIndexed { index, (category, group) ->
                val amount = group.known.displayCents(monthly)
                Column(Modifier.fillMaxWidth().then(if (group.missing > 0) Modifier.clickable(
                    onClickLabel = "Enter missing amount for $category"
                ) { fix(plan.missingRows.filter { it.category == category }) } else Modifier)
                    .semantics(mergeDescendants = true) {}) {
                    Text(category)
                    Amount(amount, MaterialTheme.typography.titleMedium)
                    if (group.missing > 0) Text("${group.missing} missing · Enter amount ›", color = colors.primary)
                    if (total != null && total > 0 && amount != null) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (amount.toDouble() / total).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = accents[index % accents.size]
                        )
                    }
                }
            }
    }
}

@Composable
private fun ExpensePanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun ExpenseCard(record: Expense, today: LocalDate, model: ExpenseViewModel) {
    val editable = !model.busy && !LocalAmountsHidden.current
    val rate = record.rate()
    ExpensePanel {
        Text(record.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text("${record.category} · ${record.statusOn(today).name.lowercase()}")
        Text(if (record.interval > 1) "Every ${record.interval} ${record.frequency.periodName()}"
            else record.frequency.name.lowercase().replaceFirstChar { it.uppercase() })
        record.startDay?.let { Text("From ${LocalDate.ofEpochDay(it)}") }
        record.endDay?.let { Text("Through ${LocalDate.ofEpochDay(it)}") }
        if (record.cents == null) Text("Payment amount missing")
        else Amount(record.cents, MaterialTheme.typography.titleLarge)
        if (rate != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                for (monthly in listOf(true, false)) {
                    Column(Modifier.semantics(mergeDescendants = true) {}) {
                        Text(if (monthly) "Monthly average" else "Yearly", style = MaterialTheme.typography.bodySmall)
                        Amount(rate.displayCents(monthly), MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        if (record.id.startsWith("debt:")) {
            Text("Managed in Debt", color = MaterialTheme.colorScheme.primary)
        } else FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ model.edit(ExpenseDraft(record)) }, enabled = editable) { Text("Edit") }
            TextButton({ model.toggle(record) }, enabled = editable) {
                Text(if (record.paused) "Resume" else "Pause")
            }
        }
    }
}
