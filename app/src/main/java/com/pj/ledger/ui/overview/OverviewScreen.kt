package com.pj.ledger.ui.overview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.components.*
import com.pj.ledger.ui.theme.Wine
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun OverviewScreen() {
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<OverviewViewModel> { OverviewViewModel(app.overviewRepository) }
    val result by model.outlook.collectAsStateWithLifecycle()
    val months = result?.getOrNull()
    if (months == null) {
        Text(if (result == null) "Loading overview…" else "Unable to load your plan. Check your records and reopen Overview.")
        return
    }
    Dashboard(months, preview = { com.pj.ledger.ui.scenarios.ScenariosScreen(true, it) }, summary = { com.pj.ledger.ui.networth.NetWorthScreen(summaryOnly = true)
        com.pj.ledger.ui.goals.GoalsScreen(summary = true) },
        save = model::save)
}

private fun AnnualRate?.amount(monthly: Boolean): Long? = try {
    if (monthly) this?.monthlyCents() else this?.yearlyCents()
} catch (_: ArithmeticException) {
    null
}

private fun Long?.annualRate() = this?.let { AnnualRate.of(it, Frequency.YEARLY) }

@Composable
internal fun Dashboard(
    months: List<CashFlow>,
    summary: @Composable () -> Unit = {},
    preview: @Composable (Boolean) -> Unit = {},
    save: suspend (String, String) -> Unit
) {
    val now = months.first()
    val income = now.income
    val hidden = LocalAmountsHidden.current
    var monthly by rememberSaveable { mutableStateOf(true) }
    var editing by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(monthly, { monthly = true }, { Text("Monthly") })
        FilterChip(!monthly, { monthly = false }, { Text("Yearly") })
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Wine, contentColor = Color.White) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Total net income", style = MaterialTheme.typography.titleMedium)
            Amount(income.net.amount(monthly), MaterialTheme.typography.displaySmall)
            Text(if (monthly) "Estimated monthly average · NZD" else "Estimated annual rate · NZD")
            HorizontalDivider(color = Color.White.copy(alpha = 0.25f))
            Value("Confirmed non-taxable", income.confirmed.amount(monthly))
            when {
                income.current == null -> Text("Add a current role in Income to estimate take-home pay.")
                income.rules == null -> Text("Payroll rules unavailable for this date.")
                income.choices == null -> Text("Review payroll assumptions in Income.")
                income.confirmed == null -> Text("A confirmed income amount is missing.")
            }
        }
    }
    Block("Cash flow") {
        Value("Employment take-home", income.pay?.takeHome.annualRate().amount(monthly))
        Value("Total expenses", now.spending.amount(monthly))
        if (now.spending == null) Text("Incomplete · enter missing expense amounts to calculate savings.")
        HorizontalDivider()
        Value("Net savings", now.savings.amount(monthly))
        val rate = now.savingsRate
        val label = when {
            hidden -> "Hidden"
            rate == null -> "—"
            else -> rate.toPlainString() + "%"
        }
        Text("Savings rate  $label", color = when {
            hidden || rate == null -> MaterialTheme.colorScheme.onSurfaceVariant
            rate.signum() < 0 -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.secondary
        }, style = MaterialTheme.typography.titleMedium)
    }
    summary()
    Block("Savings allocations") {
        val plan = now.allocations
        if (plan != null) {
            Value("Investments", now.investments.amount(monthly))
            Value("Cash savings", now.cash.amount(monthly))
            if (now.goals.isNotEmpty()) Text("Each allocation uses the higher of your target and the combined goal contributions.")
        } else Text("Set your monthly contributions to calculate what remains.")
        Value("Unallocated cash", now.unallocated.amount(monthly))
        OutlinedButton({ editing = true }, enabled = !hidden) {
            Text(if (plan == null) "Set contributions" else "Edit contributions")
        }
    }
    if (editing && !hidden) AllocationEditor(now.allocations, save) { editing = false }
    if (hidden) {
        Text("Charts and outlook hidden")
    } else {
        Block("Spending by category") { SpendingRing(now.expenses, monthly) }
        Block("Employment history") {
            val jobs = income.employment.jobs
            if (jobs.isEmpty()) Text("Add employment history in Income.")
            else {
                Text(if (monthly) "Regular gross · monthly average" else "Regular gross · annual rate")
                EmploymentChart(jobs, gross = true, month = income.month, monthly = monthly)
                Value("Current regular gross", income.current?.regularRate().amount(monthly))
            }
        }
        Block("12-month outlook") { Outlook(months) }
    }
    preview(monthly)
    Block("Planning assumptions") {
        Text("Active rates on ${income.today} in Auckland. Monthly averages use annual totals divided by 12. " +
            "Proposed income and projected leave are excluded.")
        income.rules?.let { Text("Main-job tax estimates · ${it.start} to ${it.end}. Actual payslips may vary.") }
        Text("Contributions allocate savings once. They never change actual balances.")
    }
}

@Composable
private fun Block(title: String, body: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            body()
        }
    }
}

@Composable
private fun Value(label: String, cents: Long?) {
    FlowRow(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.padding(end = 10.dp))
        Amount(cents, MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SpendingRing(plan: ExpensePlan, monthly: Boolean) {
    if (plan.byCategory.isEmpty()) {
        Text("No active expenses.")
        return
    }
    if (plan.total.missing > 0) Text("Incomplete · only known costs are charted.")
    val rows = plan.byCategory.entries.sortedByDescending { it.value.known.amount(monthly) }
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(scheme.primary, scheme.secondary, scheme.tertiary,
        Color(0xFFC0698C), Color(0xFF64829F), Color(0xFF998257))
    val shares = rows.map { it.value.known.percentageOf(plan.total.known) }
    if (shares.first() != null) {
        val weights = shares.map { it?.toFloat() ?: 0f }
        val sum = weights.sum()
        if (sum > 0f) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(164.dp).padding(12.dp)) {
                var start = -90f
                weights.forEachIndexed { i, weight ->
                    val angle = 360f * weight / sum
                    drawArc(colors[i % colors.size], start, angle, false, style = Stroke(20.dp.toPx()))
                    start += angle
                }
            }
            Text(if (monthly) "Monthly" else "Yearly", style = MaterialTheme.typography.titleMedium)
        }
    }
    rows.forEachIndexed { i, (category, group) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(12.dp).background(colors[i % colors.size], CircleShape))
            val share = shares[i]?.let { " · $it%" }.orEmpty()
            Value(category + share + if (group.missing > 0) " · incomplete" else "", group.known.amount(monthly))
        }
    }
}

@Composable
private fun Outlook(months: List<CashFlow>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val format = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.forLanguageTag("en-NZ")) }
    Text("Monthly savings estimates using active rates on the same date each month. " +
        "Student balances decrease by estimated payments. Other debt payments follow the expense plan. Future months exclude past leave payouts.")
    for (row in months.take(if (expanded) 12 else 3)) {
        val month = row.income.today.format(format)
        Value(month, row.savings.amount(true))
        if (row.savings == null) {
            Text(when {
                row.income.rules == null -> "Payroll rules unavailable"
                row.income.current == null -> "No active role"
                row.income.choices == null -> "Payroll setup required"
                else -> "Incomplete amounts"
            }, style = MaterialTheme.typography.bodyMedium)
            Value("Confirmed non-taxable", row.income.confirmed.amount(true))
            Value("Expenses", row.spending.amount(true))
        }
    }
    TextButton({ expanded = !expanded }) { Text(if (expanded) "Show fewer months" else "Show all 12 months") }
}
