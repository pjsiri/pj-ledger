package com.pj.ledger.ui.expenses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.local.entity.ExpenseStatus
import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.ui.components.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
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

    val plan = state.plan
    com.pj.ledger.ui.components.Hero {
        val amount = plan.total.known.displayCents(monthly)
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (plan.total.missing == 0) "Active expenses" else "Known subtotal · incomplete")
                Amount(amount, MaterialTheme.typography.displaySmall)
            }
            PeriodMenu(monthly) { monthly = it }
        }
        if (amount == null) Text("Total exceeds the supported range.")
        Text((if (monthly) "Monthly average" else "Annual plan") + " · ${plan.activeRows.size} active commitments",
            style = MaterialTheme.typography.bodySmall)
            if (plan.total.missing > 0) Text("Missing amounts: ${plan.total.missing}")
        }

    if (hidden) Text("Use the eye button to show the chart and edit expenses.")

    if (model.draft == null) model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (state.records.isEmpty()) {
        EmptyHint("No recurring expenses", "Add a bill to see monthly and yearly costs by category.")
    } else {
        if (!hidden) {
            val due = upcomingBills(state.records.filterNot { it.id.startsWith("debt:") }, emptyList(), state.today)
            if (due.isNotEmpty()) {
                DetailCard("Next 30 days · scheduled bills", "${due.size} planned · next ${due.first().due.displayDate()}") {
                    due.take(3).forEach { bill ->
                        com.pj.ledger.ui.components.LedgerMetric("${bill.due.displayDate()} · ${bill.expense.name}", bill.expense.cents)
                    }
                    Text("First scheduled payments from dated bills. See Debt for repayments.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (plan.byCategory.isNotEmpty() && !hidden) Breakdown(plan, monthly, missingExpenseAction(model))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text("Recurring expenses", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        TextButton({ model.edit(ExpenseDraft()) }, enabled = !hidden && !model.busy) { Text("Add expense") }
    }
    if (state.records.isNotEmpty()) LedgerCard {
        state.records.forEachIndexed { index, record ->
            if (index > 0) HorizontalDivider()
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
    val accents = spendingPalette()
    val rows = plan.byCategory.entries.sortedByDescending { it.value.known.chartShare(plan.total.known) }
    var all by rememberSaveable { mutableStateOf(false) }
    LedgerCard(title = "Spending by category") {
        if (plan.total.missing > 0) Text("Shares exclude missing amounts.")
        if (plan.total.known.isPositive()) {
            Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
                rows.forEachIndexed { i, (_, group) ->
                    val share = group.known.chartShare(plan.total.known)
                    if (share > 0f) Spacer(Modifier.weight(share).fillMaxHeight().background(accents[i % accents.size]))
                }
            }
        }
        rows.forEachIndexed { index, (category, group) ->
            if (index >= 4 && !all && group.missing == 0) return@forEachIndexed
            val amount = group.known.displayCents(monthly)
            val action = if (group.missing == 0) Modifier else Modifier.heightIn(min = 48.dp).clickable(
                onClickLabel = "Enter missing amount for $category"
            ) { fix(plan.missingRows.filter { it.category == category }) }
            Row(Modifier.fillMaxWidth().then(action).semantics(mergeDescendants = true) {},
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Spacer(Modifier.size(9.dp).background(accents[index % accents.size], RoundedCornerShape(5.dp)))
                Column(Modifier.weight(1f)) {
                    Text(category, style = MaterialTheme.typography.bodyMedium)
                    if (group.missing > 0) Text("${group.missing} missing · Enter amount ›", color = MaterialTheme.colorScheme.primary)
                }
                group.known.percentageOf(plan.total.known)?.let { Text("$it%", style = MaterialTheme.typography.labelLarge) }
                Amount(amount, MaterialTheme.typography.titleSmall)
            }
        }
        if (rows.size > 4) TextButton({ all = !all }) {
            Text(if (all) "Show fewer" else "All categories (${rows.size})")
        }
    }
}


@Composable
private fun ExpenseCard(record: Expense, today: LocalDate, model: ExpenseViewModel) {
    val editable = !model.busy && !LocalAmountsHidden.current
    val rate = record.rate()
    val cadence = if (record.interval > 1) "Every ${record.interval} ${record.frequency.periodName()}"
        else record.frequency.name.lowercase()
    val status = when (record.statusOn(today)) {
        ExpenseStatus.ACTIVE -> ""
        ExpenseStatus.PAUSED -> "Paused · excluded · "
        ExpenseStatus.UPCOMING -> "Upcoming · excluded · "
        ExpenseStatus.ENDED -> "Ended · excluded · "
    }
    Disclosure(record.name, "$status${record.category} · $cadence",
        trailing = {
            if (record.cents == null) Text("Payment amount missing", style = MaterialTheme.typography.labelMedium)
            else Amount(record.cents, MaterialTheme.typography.titleSmall)
        }) {
        record.startDay?.let { Text("From ${LocalDate.ofEpochDay(it).displayDate()}") }
        record.endDay?.let { Text("Through ${LocalDate.ofEpochDay(it).displayDate()}") }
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
