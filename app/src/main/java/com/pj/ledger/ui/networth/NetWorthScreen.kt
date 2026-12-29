package com.pj.ledger.ui.networth

import androidx.compose.foundation.layout.*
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
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.WorthRecords
import com.pj.ledger.ui.components.*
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
    if (summaryOnly) {
        LedgerCard(onClick = openWorth) {
            Stat(if (worth.missing > 0) "Incomplete net worth" else "Current net worth", worth.knownNet.takeIf { worth.hasRecords })
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("Current net worth", Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (worth.hasRecords) Amount(worth.knownNet, MaterialTheme.typography.displaySmall)
        when {
            !worth.hasRecords -> Text("Add an asset or a current liability to begin.")
            worth.missing > 0 -> Text("Incomplete · ${worth.missing} missing " + if (worth.missing == 1) "balance excluded" else "balances excluded")
            worth.estimated -> Text("Includes estimated values")
        }
        if (!hidden) worth.net?.let { current ->
            history.lastOrNull()?.let { last ->
                val delta = change(current, last.net())
                if (delta != null) {
                    val pct = growth(current, last.net())?.let { " ($it)" }.orEmpty()
                    Text((if (delta > 0) "+" else "") + formatNzd(delta) + pct + " since " + last.month.displayMonth(),
                        color = if (delta < 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }
    if (worth.hasRecords) {
        MetricPair(first = { modifier ->
            LedgerCard(modifier = modifier) {
                Stat(if (worth.missing > 0) "Known assets" else "Total assets", worth.knownAssets, color = MaterialTheme.colorScheme.secondary)
            }
        }, second = { modifier ->
            LedgerCard(modifier = modifier) {
                Stat("Total liabilities", worth.totalLiabilities, color = MaterialTheme.colorScheme.tertiary)
            }
        })
        if (worth.propertyEquity != null) Metric("Property equity", worth.propertyEquity)
    }
    if (hidden) Text("Show amounts to edit balances and view history.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AddEntryButton("Add asset", enabled = !hidden && !model.busy) { model.edit(AssetDraft()) }
        OutlinedButton(openDebt) { Text("Manage debts") }
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Switcher(listOf("Assets", "Liabilities", "History"), tab) { tab = it }
    if (model.draft == null) model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    when (tab) {
        0 -> {
            if (worth.currentAssets.isNotEmpty()) {
                Breakdown("Asset allocation", worth.assetGroups.mapKeys { it.key.label }, worth.totalAssets)
            }
            if (worth.assets.isNotEmpty()) LedgerCard {
                worth.assets.forEachIndexed { index, asset ->
                    if (index > 0) HorizontalDivider()
                    key(asset.id) {
                        val status = when {
                            !worth.included(asset) -> "Ownership pending · excluded"
                            asset.cents == null -> "Value missing"
                            asset.estimated -> "Estimated"
                            else -> "Confirmed"
                        }
                        Disclosure(asset.name, asset.kind.label + " · " + status,
                            trailing = { Amount(asset.cents, MaterialTheme.typography.titleSmall) }) {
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
private fun Metric(label: String, cents: Long?) = LedgerMetric(label, cents)

@Composable
private fun Panel(title: String, body: @Composable ColumnScope.() -> Unit) {
    LedgerCard(title = title, content = body)
}

@Composable
private fun Breakdown(title: String, groups: Map<String, Long?>, total: Long?) {
    val hidden = LocalAmountsHidden.current
    DetailCard(title, "${groups.size} categories") {
        if (!hidden && total != null && total > 0 && groups.values.all { it != null }) {
            AllocationRing(groups.map { it.key to requireNotNull(it.value) })
            groups.filterValues { it == 0L }.forEach { (name,amount) -> Metric(name, amount) }
        } else groups.forEach { (name,amount) -> Metric(name, amount) }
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
            Text(if (saved) "Saved · ${month.displayMonth()}" else "Save snapshot · ${month.displayMonth()}")
        }
        if (history.isNotEmpty()) Trend(history)
    }
    for (i in history.indices.reversed()) {
        val row = history[i]
        DetailCard(row.month.displayMonth() + if (row.estimated) " · includes estimates" else "", "Net worth",
            trailing = { Amount(row.net(), MaterialTheme.typography.titleSmall) }) {
            if (i > 0) Metric("Change from previous", change(row.net(), history[i - 1].net()))
            Metric("Assets", row.assets)
            Metric("Liabilities", row.liabilities)
            row.equity?.let { Metric("Property equity", it) }
        }
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text("Save ${month.displayMonth()} snapshot?") },
        text = { Text("This month's snapshot cannot be replaced. Review current balances before saving.") },
        confirmButton = { TextButton({ confirming = false; model.capture() }) { Text("Save") } },
        dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } }
    )
}

@Composable
private fun Trend(rows: List<WorthSnapshot>) {
    var range by rememberSaveable { mutableIntStateOf(4) }
    var measure by rememberSaveable { mutableIntStateOf(0) }
    Text("Recorded snapshots · ending ${rows.last().month.displayMonth()}", style = MaterialTheme.typography.titleSmall)
    Switcher(listOf("1M", "3M", "6M", "1Y", "All"), range) { range = it }
    Switcher(listOf("Net worth", "Assets", "Liabilities"), measure) { measure = it }
    val end = YearMonth.parse(rows.last().month)
    val limit = listOf(1,3,6,12,Int.MAX_VALUE)[range]
    val data = rows.filter { ChronoUnit.MONTHS.between(YearMonth.parse(it.month), end) <= limit }
    val values = data.map { when (measure) {
        1 -> it.assets
        2 -> it.liabilities
        else -> it.net()
    } }
    val description = data.indices.joinToString { data[it].month.displayMonth() + " " + formatNzd(values[it]) }
    Column(Modifier.semantics { contentDescription = description }) {
        Series(data.map { it.month.displayMonth() + if (it.estimated) " · estimated" else "" }, values,
            data.map { ChronoUnit.MONTHS.between(end, YearMonth.parse(it.month)) })
    }
    if (data.size == 1) Text("One snapshot in this range.", style = MaterialTheme.typography.bodySmall)
}
