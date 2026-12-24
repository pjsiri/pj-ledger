package com.pj.ledger.ui.scenarios

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.components.*
import java.time.LocalDate

@Composable
fun ScenariosScreen(summary: Boolean = false, monthlyPreview: Boolean = true) {
    if (LocalAmountsHidden.current) {
        if (!summary) Text("Show amounts to compare scenarios.")
        return
    }
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<ScenarioViewModel> { ScenarioViewModel(app.scenarios) }
    val result by model.state.collectAsStateWithLifecycle()
    val state = result ?: return
    var monthly by rememberSaveable { mutableStateOf(true) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    if (summary && state.selected.isEmpty()) return
    if (summary) Text("Scenario comparison", style = MaterialTheme.typography.titleMedium)
    if (!summary) {
        AddEntryButton("Add scenario") { editing = "" }
        if (state.rows.isEmpty()) {
            EmptyHint("No scenarios yet", "Try a change to pay or expenses without changing your records.")
        } else Text("Selections reset on restart. Choosing an alternative replaces the current one.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        for (row in state.rows) {
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(row.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        FilterChip(row in state.selected, { model.repo.select(row, row !in state.selected) },
                            { Text(if (row in state.selected) "Enabled" else "Enable") })
                    }
                    Text(row.change.label + " · " + LocalDate.ofEpochDay(row.effectiveDay))
                    row.value?.let { Text(row.change.field.orEmpty() + " · " + it.decimalText()) }
                    TextButton({ editing = row.id }) { Text("Edit scenario") }
                }
            }
        }
        editing?.let { id -> ScenarioEditor(model, state, state.rows.find { it.id == id }) { editing = null } }
        if (state.rows.isEmpty()) return
        var date by rememberSaveable(state.date) { mutableStateOf(state.date.toString()) }
        PlanField("Compare on (YYYY-MM-DD)", date, KeyboardType.Text) { date = it }
        val parsed = runCatching { date.planDate() }.getOrNull()
        if (parsed == null) Text("Enter a valid date.", color = MaterialTheme.colorScheme.error)
        Row {
            TextButton({ model.repo.date(parsed) }, enabled = parsed != null) { Text("Apply date") }
            TextButton({ model.repo.reset(); date = aucklandToday().toString() }) { Text("Reset all") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(monthly, { monthly = true }, { Text("Monthly") })
            FilterChip(!monthly, { monthly = false }, { Text("Yearly") })
        }
    }
    val comparison = state.comparison ?: return
    val pair = comparison.getOrElse {
        Text(if (it is IllegalArgumentException) it.message ?: "Check your changes." else "Comparison outside supported range.",
            color = MaterialTheme.colorScheme.error)
        return
    }
    Text("${state.date} · ${pair.applied} applied · ${state.selected.size - pair.applied} scheduled")
    if (!summary) {
        Text("Estimates hold balances fixed until the comparison date. Debt includes selected proposals. Payments follow your spending plan. Payoff dates assume unchanged terms thereafter.")
        if (pair.baseline.flow.income.rules == null) Text("No verified payroll rules for this date.")
        Text("— means an estimate is unavailable. Deltas use the displayed amounts.")
    }
    ComparisonCard(pair, if (summary) monthlyPreview else monthly, summary)
}

@Composable
private fun SideBySide(left: String, right: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(left, Modifier.weight(1f))
        Text(right, Modifier.weight(1f))
    }
}

@Composable
private fun ComparisonCard(pair: Comparison, monthly: Boolean, summary: Boolean) {
    val a = pair.baseline
    val b = pair.proposed
    fun AnnualRate?.amount() = runCatching { if (monthly) this?.monthlyCents() else this?.yearlyCents() }.getOrNull()
    fun Long?.annual() = this?.let { AnnualRate.of(it, Frequency.YEARLY) }.amount()
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (monthly) "Monthly average" else "Yearly rate", style = MaterialTheme.typography.titleMedium)
            SideBySide("Baseline", "Proposed")
            if (!summary) {
                Metric("Gross employment", a.flow.income.pay?.taxable.annual(), b.flow.income.pay?.taxable.annual())
                Metric("Take-home", a.flow.income.pay?.takeHome.annual(), b.flow.income.pay?.takeHome.annual())
                Metric("Non-taxable", a.flow.income.confirmed.amount(), b.flow.income.confirmed.amount())
                Metric("Total net income", a.flow.income.net.amount(), b.flow.income.net.amount())
                Metric("Expenses", a.flow.spending.amount(), b.flow.spending.amount(), lower = true)
            }
            Metric("Net savings", a.flow.savings.amount(), b.flow.savings.amount())
            if (!summary) {
                val left = a.flow.savingsRate
                val right = b.flow.savingsRate
                Text("Savings rate", style = MaterialTheme.typography.labelLarge)
                SideBySide(left?.let { "$it%" } ?: "—", right?.let { "$it%" } ?: "—")
                if (left != null && right != null) Text("Δ ${right - left} percentage points")
                Metric("Investments", a.flow.investments.amount(), b.flow.investments.amount())
            }
            Metric("Unallocated cash", a.flow.unallocated.amount(), b.flow.unallocated.amount())
            if (!summary) {
                HorizontalDivider()
                Text("Balances and payoff dates", style = MaterialTheme.typography.titleMedium)
                Metric("Remaining debt", a.remaining, b.remaining, lower = true)
                if (a.kiwi != null || b.kiwi != null) Metric("KiwiSaver balance", a.kiwi, b.kiwi)
                for (id in a.payoff.keys + b.payoff.keys) {
                    Text((a.debts + b.debts).find { it.id == id }?.name ?: "Student loan")
                    SideBySide(a.payoff[id] ?: "—", b.payoff[id] ?: "—")
                }
            }
        }
    }
}

@Composable
private fun Metric(label: String, before: Long?, after: Long?, lower: Boolean = false) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    SideBySide(before?.let(::formatNzd) ?: "—", after?.let(::formatNzd) ?: "—")
    if (before != null && after != null && before != after) {
        val delta = runCatching { Math.subtractExact(after, before) }.getOrNull()
        val direction = if (after > before) "↑ " else "↓ "
        Text(direction + (delta?.let(::formatNzd) ?: "Outside range"),
            color = if ((after < before) == lower) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error)
    }
}
