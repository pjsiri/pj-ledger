package com.pj.ledger.ui.networth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.WorthRecords
import com.pj.ledger.ui.components.*
import com.pj.ledger.ui.theme.LocalLedgerColors
import java.time.YearMonth
import java.time.temporal.ChronoUnit

@Composable
fun NetWorthScreen(summaryOnly: Boolean = false, openWorth: () -> Unit = {}, openDebt: () -> Unit = {}) {
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<WorthViewModel> { WorthViewModel(app.worthRepository) }
    val result by model.records.collectAsStateWithLifecycle()
    val records = result?.getOrNull()
    if (records == null) {
        Text(if (result == null) "Loading net worth…" else "Net worth unavailable. Check balances and storage.")
        return
    }
    WorthContent(records, model, summaryOnly, openWorth, openDebt)
}

@Composable
internal fun WorthContent(records: WorthRecords, model: WorthViewModel, summaryOnly: Boolean, openWorth: () -> Unit = {}, openDebt: () -> Unit) {
    val worth = records.current
    val hidden = LocalAmountsHidden.current
    val history = records.history
    val card = if (summaryOnly) Modifier.clickable(onClickLabel = "Open Net Worth", onClick = openWorth) else Modifier
    val ledgerColors = LocalLedgerColors.current
    Surface(card.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = ledgerColors.hero, contentColor = ledgerColors.onHero) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Current net worth", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (worth.hasRecords) Amount(worth.knownNet, MaterialTheme.typography.displaySmall)
            when {
                !worth.hasRecords -> Text("Add an asset or a current liability to begin.")
                worth.missing > 0 -> Text("Incomplete · ${worth.missing} missing " + if (worth.missing == 1) "balance excluded" else "balances excluded")
                worth.estimated -> Text("Includes estimated values")
            }
            if (summaryOnly) Text(if (worth.missing > 0) "Complete balances ›" else "View net worth ›")
            if (!summaryOnly && worth.hasRecords) {
                HorizontalDivider(color = ledgerColors.onHero.copy(alpha = 0.25f))
                Metric(if (worth.missing > 0) "Known assets" else "Total assets", worth.knownAssets)
                Metric("Total liabilities", worth.totalLiabilities)
                if (worth.propertyEquity != null) Metric("Property equity", worth.propertyEquity)
                if (worth.net != null) history.lastOrNull()?.let { last ->
                    Metric("Change since ${last.month}", worth.net?.let { change(it, last.net()) })
                }
            }
        }
    }
    if (summaryOnly) return
    if (hidden) Text("Show amounts to edit balances and view history.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AddEntryButton("Add asset", enabled = !hidden && !model.busy) { model.edit(AssetDraft()) }
        OutlinedButton(openDebt) { Text("Manage debts") }
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Assets", "Liabilities", "History").forEachIndexed { index, name ->
            FilterChip(tab == index, { tab = index }, { Text(name) })
        }
    }
    if (model.draft == null) model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    when (tab) {
        0 -> {
            if (worth.currentAssets.isNotEmpty()) {
                Breakdown("Asset allocation", worth.assetGroups.mapKeys { it.key.label }, worth.totalAssets)
            }
            for (asset in worth.assets) {
                Panel(asset.name) {
                    Text(asset.kind.label + " · " + when {
                        !worth.included(asset) -> "Ownership pending · excluded"
                        asset.cents == null -> "Value missing"
                        asset.estimated -> "Estimated"
                        else -> "Confirmed"
                    })
                    Metric("Current value", asset.cents)
                    asset.mortgageId?.let { id ->
                        Text("Mortgage · " + worth.debts.first { it.id == id }.name)
                    }
                    worth.equity(asset)?.let { Metric("Equity", it) }
                    OutlinedButton({ model.edit(AssetDraft(asset)) }, enabled = !hidden && !model.busy) {
                        Text("Edit asset")
                    }
                }
            }
        }
        1 -> {
            if (worth.liabilityGroups.isEmpty()) Text("No current liabilities recorded.")
            else {
                Breakdown("Liability breakdown", worth.liabilityGroups, worth.totalLiabilities)
                Panel("Outstanding balances") {
                    worth.student?.let { Metric("Student loan", it) }
                    for (debt in worth.currentDebts) Metric(debt.name, debt.balance)
                }
            }
            Text("Balances come from Debt and payroll. Proposed mortgages are excluded.")
        }
        else -> if (!hidden) History(records, model)
    }
    if (!hidden) model.draft?.let { key(it) { AssetEditor(it, worth, model) } }
}

private fun change(current: Long, previous: Long): Long? = try {
    Math.subtractExact(current, previous)
} catch (_: ArithmeticException) {
    null
}

@Composable
private fun Metric(label: String, cents: Long?) {
    FlowRow(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.padding(end = 8.dp))
        Amount(cents, MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Panel(title: String, body: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            body()
        }
    }
}

@Composable
private fun Breakdown(title: String, groups: Map<String, Long?>, total: Long?) {
    val hidden = LocalAmountsHidden.current
    Panel(title) {
        for ((name, amount) in groups) {
            Metric(name, amount)
            if (!hidden && amount != null && total != null && total > 0L) {
                LinearProgressIndicator(progress = { (amount.toDouble() / total).toFloat() },
                    modifier = Modifier.fillMaxWidth().height(7.dp), color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
private fun History(records: WorthRecords, model: WorthViewModel) {
    val history = records.history
    val month by model.month.collectAsStateWithLifecycle()
    val saved = history.any { it.month == month }
    var confirming by remember(month) { mutableStateOf(false) }
    Panel("Monthly snapshots") {
        Text("One manual snapshot per Auckland calendar month. Later edits leave saved totals unchanged.")
        Button({ confirming = true }, enabled = !model.busy && !saved && records.current.net != null) {
            Text(if (saved) "Saved · $month" else "Save snapshot · $month")
        }
        if (history.size >= 2) Trend(history)
    }
    for (i in history.indices.reversed()) {
        val row = history[i]
        Panel(row.month + if (row.estimated) " · includes estimates" else "") {
            Metric("Net worth", row.net())
            if (i > 0) Metric("Change from previous", change(row.net(), history[i - 1].net()))
            Metric("Assets", row.assets)
            Metric("Liabilities", row.liabilities)
            row.equity?.let { Metric("Property equity", it) }
        }
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text("Save $month snapshot?") },
        text = { Text("This month's snapshot cannot be replaced. Review current balances before saving.") },
        confirmButton = { TextButton({ confirming = false; model.capture() }) { Text("Save") } },
        dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } }
    )
}

@Composable
private fun Trend(rows: List<WorthSnapshot>) {
    val color = MaterialTheme.colorScheme.secondary
    val axis = MaterialTheme.colorScheme.outlineVariant
    val first = YearMonth.parse(rows.first().month)
    val months = rows.map { ChronoUnit.MONTHS.between(first, YearMonth.parse(it.month)) }
    val low = rows.minOf { it.net() }.toBigInteger()
    val range = rows.maxOf { it.net() }.toBigInteger() - low
    val description = rows.joinToString { it.month + " " + formatNzd(it.net()) }
    Canvas(Modifier.fillMaxWidth().height(148.dp).padding(8.dp).semantics { contentDescription = description }) {
        val points = rows.mapIndexed { i, row ->
            val part = if (range.signum() == 0) 0.5f else
                ((row.net().toBigInteger() - low).toDouble() / range.toDouble()).toFloat()
            Offset(size.width * months[i] / months.last(), size.height * (1f - part))
        }
        drawLine(axis, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        points.zipWithNext().forEach { (a, b) -> drawLine(color, a, b, 3.dp.toPx()) }
        points.forEach { drawCircle(color, 4.dp.toPx(), it) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(rows.first().month)
        Text(rows.last().month)
    }
}
