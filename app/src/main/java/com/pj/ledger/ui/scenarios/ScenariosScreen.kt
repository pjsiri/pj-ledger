package com.pj.ledger.ui.scenarios

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import com.pj.ledger.data.local.entity.Change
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
        }
        editing?.let { id -> ScenarioEditor(model, state, state.rows.find { it.id == id }) { editing = null } }
        if (state.rows.isEmpty()) return
        var dateOpen by rememberSaveable { mutableStateOf(false) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(monthly, { monthly = true }, { Text("Monthly") })
            FilterChip(!monthly, { monthly = false }, { Text("Yearly") })
            TextButton({ dateOpen = !dateOpen }) { Text(state.date.displayDate() + " ▾") }
        }
        if (dateOpen) {
            var date by rememberSaveable(state.date) { mutableStateOf(state.date.toString()) }
            PlanField("Compare on (YYYY-MM-DD)", date, KeyboardType.Text) { date = it }
            val parsed = runCatching { date.planDate() }.getOrNull()
            Row {
                TextButton({ model.repo.date(parsed); dateOpen = false }, enabled = parsed != null) { Text("Use date") }
                TextButton({ model.repo.date(null); dateOpen = false }) { Text("Today") }
            }
        }
    }
    state.comparison?.fold(onSuccess = { pair ->
        if (summary) Text(state.date.displayDate() + " · " + pair.applied + " in preview")
        val pending = state.selected.size - pair.applied
        if (pending > 0) Text("$pending start after this date. Choose a later date to include them.")
        if (pair.baseline.flow.income.rules == null) Text("No verified payroll rules for this date.")
        ComparisonCard(pair, if (summary) monthlyPreview else monthly, summary)
    }, onFailure = {
        Text(if (it is IllegalArgumentException) it.message ?: "Check your changes." else "Comparison outside supported range.",
            color = MaterialTheme.colorScheme.error)
    })
    if (summary) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Scenarios · " + state.selected.size + " selected", style = MaterialTheme.typography.titleMedium)
        if (state.selected.isNotEmpty()) TextButton({ model.repo.reset() }) { Text("Reset") }
    }
    Text("Select to preview together. Apply saves one change after review.", style = MaterialTheme.typography.bodySmall)
    for (row in state.rows) key(row.id) {
        val selected = row in state.selected
        LedgerCard(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
        ) {
            Row {
                Text(row.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                FilterChip(selected, { model.repo.select(row, !selected) },
                    { Text(if (selected) "Selected" else "Preview") })
            }
            val value = row.value?.let {
                if (row.change in setOf(Change.RATE, Change.RAISE, Change.KIWISAVER)) it.decimalText() + "%"
                else formatNzd(it)
            }
            val source = row.source?.let { state.inputs.sources(row.change)?.get(it) }
            Text(listOfNotNull(row.change.label, value, source, LocalDate.ofEpochDay(row.effectiveDay).displayDate())
                .joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton({ editing = row.id }) { Text("Edit") }
                ApplyScenarioButton(model, row)
            }
        }
    }
}

@Composable
private fun IncomeBars(current: Long?, proposed: Long?, monthly: Boolean) {
    val colors = MaterialTheme.colorScheme
    Text(if (monthly) "Monthly net income" else "Yearly net income", style = MaterialTheme.typography.titleMedium)
    if (current == null || proposed == null) {
        Text("Check employment, payroll and confirmed income for this date.")
        return
    }
    val delta = runCatching { Math.subtractExact(proposed, current) }.getOrNull()
    val label = when {
        delta == null -> "Change outside range"
        delta == 0L -> "No change"
        delta > 0 -> "+" + formatNzd(delta)
        else -> formatNzd(delta)
    }
    Text(label, style = MaterialTheme.typography.headlineSmall,
        color = when {
            proposed > current -> colors.secondary
            proposed < current -> colors.error
            else -> colors.onSurface
        })
    val low = minOf(0L, current, proposed).toDouble()
    val span = (maxOf(0L, current, proposed).toDouble() - low).coerceAtLeast(1.0)
    for ((name, amount) in listOf("Current" to current, "With changes" to proposed)) {
        val color = if (name == "Current") colors.outline else colors.primary
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, style = MaterialTheme.typography.bodyMedium)
            Text(formatNzd(amount), style = MaterialTheme.typography.titleSmall)
        }
        Canvas(Modifier.fillMaxWidth().height(12.dp).padding(horizontal = 6.dp)) {
            fun at(value: Double) = Offset(((value - low) / span).toFloat() * size.width, center.y)
            drawLine(colors.surfaceVariant, Offset(0f, center.y), Offset(size.width, center.y), size.height, StrokeCap.Round)
            if (amount != 0L) drawLine(color, at(0.0), at(amount.toDouble()), size.height, StrokeCap.Round)
        }
    }
}

private fun payoffLabel(value: String?): String = when {
    value == null -> "—"
    value.firstOrNull()?.isDigit() == true -> LocalDate.parse(value).displayDate()
    else -> value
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
    LedgerCard {
        var details by rememberSaveable { mutableStateOf(false) }
        if (!summary) Disclosure("Net income comparison") {
            IncomeBars(a.flow.income.net.amount(), b.flow.income.net.amount(), monthly)
        }
            HorizontalDivider()
            SideBySide("Current", "With changes")
            Metric("Net savings", a.flow.savings.amount(), b.flow.savings.amount())
            val leftRate = a.flow.savingsRate
            val rightRate = b.flow.savingsRate
            Text("Savings rate", style = MaterialTheme.typography.labelLarge)
            SideBySide(leftRate?.let { "$it%" } ?: "—", rightRate?.let { "$it%" } ?: "—")
            if (leftRate != null && rightRate != null && leftRate != rightRate) {
                Text("Δ ${rightRate - leftRate} percentage points")
            }
            Metric("Unallocated cash", a.flow.unallocated.amount(), b.flow.unallocated.amount())
            if (!summary) {
                if (b.flow.spending == null) Text("Complete missing costs in Expenses to see savings.")
                TextButton({ details = !details }) { Text(if (details) "Hide breakdown" else "View breakdown") }
            }
            if (!summary && details) {
                Text("Income & spending", style = MaterialTheme.typography.titleMedium)
                SideBySide("Current", "With changes")
                Metric("Gross employment", a.flow.income.pay?.taxable.annual(), b.flow.income.pay?.taxable.annual())
                Metric("Take-home", a.flow.income.pay?.takeHome.annual(), b.flow.income.pay?.takeHome.annual())
                Metric("Non-taxable", a.flow.income.confirmed.amount(), b.flow.income.confirmed.amount())
                Metric("Expenses", a.flow.spending.amount(), b.flow.spending.amount(), lower = true)
                Metric("Investments", a.flow.investments.amount(), b.flow.investments.amount())
                HorizontalDivider()
                Text("Balances and payoff dates", style = MaterialTheme.typography.titleMedium)
                Metric("Remaining debt", a.remaining, b.remaining, lower = true)
                if (a.kiwi != null || b.kiwi != null) Metric("KiwiSaver balance", a.kiwi, b.kiwi)
                Text("Balances are held fixed to the comparison date. Payoff dates assume unchanged terms.", style = MaterialTheme.typography.bodySmall)
                for (id in a.payoff.keys + b.payoff.keys) {
                    Text((a.debts + b.debts).find { it.id == id }?.name ?: "Student loan")
                    SideBySide(payoffLabel(a.payoff[id]), payoffLabel(b.payoff[id]))
                }
            }
        }
    }

@Composable
private fun Metric(label: String, before: Long?, after: Long?, lower: Boolean = false) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    SideBySide(before?.let(::formatNzd) ?: "—", after?.let(::formatNzd) ?: "—")
    if (before != null && after != null && before != after) {
        if (before >= 0 && after >= 0) {
            val largest = maxOf(before, after)
            for ((index, amount) in listOf(before, after).withIndex()) {
                com.pj.ledger.ui.components.AllocationBar(listOf(amount, largest - amount),
                    listOf(if (index == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        MaterialTheme.colorScheme.surfaceVariant))
            }
        }
        val delta = runCatching { Math.subtractExact(after, before) }.getOrNull()
        val direction = if (after > before) "↑ " else "↓ "
        Text(direction + (delta?.let(::formatNzd) ?: "Outside range"),
            color = if ((after < before) == lower) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error)
    }
}
