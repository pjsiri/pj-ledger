package com.pj.ledger.ui.overview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.atan2
import androidx.compose.foundation.clickable
import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.data.local.entity.Goal
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.components.*
import com.pj.ledger.ui.theme.LocalLedgerColors
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun OverviewScreen(
    openInvestments: () -> Unit, openWorth: () -> Unit,
    openIncome: () -> Unit, openDebt: () -> Unit, openGoals: () -> Unit
) {
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<OverviewViewModel> { OverviewViewModel(app.overviewRepository, app.worthRepository) }
    val result by model.outlook.collectAsStateWithLifecycle()
    val months = result?.getOrNull()
    if (months == null) {
        Text(if (result == null) "Loading overview…" else "Unable to load your plan. Check your records and reopen Overview.")
        return
    }
    val fix: (List<Expense>) -> Unit = if (LocalAmountsHidden.current) ({ _ -> }) else
        com.pj.ledger.ui.expenses.dashboardExpenseAction(openDebt)
    Dashboard(months, fix = fix, openIncome = openIncome, review = {
        val review by model.review.collectAsStateWithLifecycle()
        review?.fold(
            onSuccess = { ReviewPanel(months.first(), it, fix, openIncome, openWorth, openGoals) },
            onFailure = { Text("Unable to load reminders. Check your records.") }
        )
    }, preview = { com.pj.ledger.ui.scenarios.ScenariosScreen(true, it) }, summary = { com.pj.ledger.ui.networth.NetWorthScreen(summaryOnly = true, openWorth = openWorth)
        com.pj.ledger.ui.goals.GoalsScreen(summary = true, openInvestments = openInvestments) },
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
    review: @Composable () -> Unit = {},
    preview: @Composable (Boolean) -> Unit = {},
    fix: (List<Expense>) -> Unit = {},
    openIncome: () -> Unit = {},
    save: suspend (String, String, List<Goal>) -> Unit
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
    val ledgerColors = LocalLedgerColors.current
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = ledgerColors.hero, contentColor = ledgerColors.onHero) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Total net income", style = MaterialTheme.typography.titleMedium)
            if (income.net == null && !hidden) Text("Income setup incomplete", style = MaterialTheme.typography.headlineSmall)
            else Amount(income.net.amount(monthly), MaterialTheme.typography.displaySmall)
            Text(if (monthly) "Estimated monthly average · NZD" else "Estimated annual rate · NZD")
            HorizontalDivider(color = ledgerColors.onHero.copy(alpha = 0.25f))
            Value("Confirmed non-taxable", income.confirmed.amount(monthly))
            when {
                income.current == null -> Text("Add a current role in Income to estimate take-home pay.")
                income.rules == null -> Text("Payroll rules unavailable for this date.")
                income.choices == null -> Text("Payroll settings are missing. Select payroll in the profile review or set up payroll in Income.")
                income.confirmed == null -> Text("A confirmed income amount is missing.")
            }
        }
    }
    Block("Cash flow") {
        Value("Employment take-home", income.pay?.takeHome.annualRate().amount(monthly))
        if (now.spending != null) Value("Total expenses", now.spending.amount(monthly))
        if (now.spending == null && !hidden) {
            Value("Known expenses", now.expenses.total.known.amount(monthly))
            TextButton({ fix(now.expenses.missingRows) }) {
                Text("Enter missing amounts (${now.expenses.total.missing}) ›")
            }
        }
        HorizontalDivider()
        val partial = now.beforeMissingCosts != null
        Value(if (partial) "Savings before missing costs" else "Net savings",
            (now.savings ?: now.beforeMissingCosts).amount(monthly))
        val rate = now.savingsRate ?: now.indicativeRate
        val label = when {
            hidden -> "Hidden"
            rate == null -> "—"
            partial -> rate.toPlainString() + "% · provisional"
            else -> rate.toPlainString() + "%"
        }
        Text("Savings rate  $label", color = when {
            hidden || rate == null -> MaterialTheme.colorScheme.onSurfaceVariant
            rate.signum() < 0 -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.secondary
        }, style = MaterialTheme.typography.titleMedium)
        HorizontalDivider()
        val plan = now.allocations
        val available = now.savings ?: now.beforeMissingCosts
        if (partial) Text("Before missing costs", style = MaterialTheme.typography.labelMedium)
        if (now.investments.isPositive() || now.cash.isPositive()) {
            Value("Investments", now.investments.amount(monthly))
            Value("Cash savings", now.cash.amount(monthly))
        }
        Value("Unallocated cash", available?.minus(now.investments + now.cash).amount(monthly))
        OutlinedButton({ editing = true }, enabled = !hidden) {
            Text(if (plan == null) "Set contributions" else "Edit contributions")
        }
    }
    if (!hidden) review()
    summary()
    if (editing && !hidden) AllocationEditor(now.allocations, now.goals, save) { editing = false }
    if (hidden) {
        Text("Charts and outlook hidden")
    } else {
        Block("Spending by category") { SpendingRing(now.expenses, monthly, fix) }
        Block("Employment history") {
            val jobs = income.employment.jobs
            if (jobs.isEmpty()) Text("Add employment history in Income.")
            else {
                Text(if (monthly) "Total comp · monthly average" else "Total comp · annual rate")
                EmploymentChart(jobs, gross = true, month = income.month, monthly = monthly,
                    grants = income.employment.grants, today = income.today)
                Value("Current total comp", income.current?.totalCompensation(income.employment.grants, income.today).amount(monthly))
            }
        }
        Block("12-month outlook") { Outlook(months, fix, openIncome) }
    }
    preview(monthly)
    var details by rememberSaveable { mutableStateOf(false) }
    TextButton({ details = !details }) { Text(if (details) "Hide assumptions" else "Planning assumptions ›") }
    if (details) Block("Planning assumptions") {
        Text("Active rates on ${income.today} in Auckland. Monthly averages use annual totals divided by 12. " +
            "Proposed income and projected leave are excluded.")
        income.rules?.let { Text("Main-job tax estimates · ${it.start} to ${it.end}. Actual payslips may vary.") }
        Text("Contributions allocate savings once. They never change actual balances.")
    }
}

@Composable
internal fun Block(title: String, body: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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
private fun SpendingRing(plan: ExpensePlan, monthly: Boolean, fix: (List<Expense>) -> Unit) {
    if (plan.byCategory.isEmpty()) {
        Text("No active expenses.")
        return
    }
    val period = if (monthly) "monthly" else "yearly"
    Value("Known costs · $period", plan.total.known.amount(monthly))
    if (plan.total.missing > 0) Text("Missing amounts excluded", style = MaterialTheme.typography.bodySmall)
    val rows = plan.byCategory.entries.sortedByDescending { it.value.known.amount(monthly) }
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(scheme.primary, scheme.secondary, scheme.tertiary) + LocalLedgerColors.current.chartExtras
    val shares = rows.map { it.value.known.percentageOf(plan.total.known) }
    val angles = rows.map { 360f * it.value.known.chartShare(plan.total.known) }
    val edges = angles.runningFold(0f, Float::plus)
    var selected by rememberChartSelection()
    val active = rows.indexOfFirst { it.key == selected }.takeIf { it >= 0 && angles[it] > 0f }
    fun edit(category: String) {
        fix(plan.activeRows.filter { it.category == category }.sortedBy { it.cents != null })
    }
    if (angles.any { it > 0f }) {
        fun sliceAt(position: Offset, width: Int, height: Int, minFraction: Float, maxFraction: Float): Int? {
            val delta = position - Offset(width / 2f, height / 2f)
            val radius = delta.getDistance()
            if (radius < width * minFraction || radius > width * maxFraction) return null
            val angle = (Math.toDegrees(atan2(delta.y, delta.x).toDouble()) + 450.0) % 360.0
            return angles.indices.firstOrNull { angles[it] > 0f && angle < edges[it + 1] }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(188.dp).semantics {
                contentDescription = "Spending breakdown. Tap or drag around the ring to inspect categories."
                stateDescription = if (active == null) "${rows.size} categories"
                else "${rows[active].key}, ${shares[active]}%"
            }.pointerInput(rows, angles) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val initial = sliceAt(down.position, size.width, size.height, 0.24f, 0.54f)
                    if (initial != null) {
                        var current: Int = initial
                        selected = rows[current].key
                        down.consume()
                        while (true) {
                            val change = awaitPointerEvent().changes.singleOrNull() ?: break
                            if (change.id != down.id || change.isConsumed) break
                            val hit = sliceAt(change.position, size.width, size.height, 0.15f, Float.POSITIVE_INFINITY)
                            if (hit != null) current = hit
                            selected = rows[current].key
                            change.consume()
                            if (!change.pressed) break
                        }
                    } else {
                        while (true) {
                            val change = awaitPointerEvent().changes.singleOrNull() ?: break
                            if (change.id != down.id || change.isConsumed) break
                            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                            if (!change.pressed) {
                                selected = null
                                break
                            }
                        }
                    }
                }
            }) {
                val inset = 18.dp.toPx()
                angles.forEachIndexed { i, angle ->
                    val gap = if (angle >= 360f) 0f else minOf(2f, angle * 0.12f)
                    if (angle > 0f) drawArc(
                        colors[i % colors.size].copy(alpha = if (active == null || active == i) 1f else 0.45f),
                        edges[i] - 90f + gap / 2, angle - gap, false,
                        topLeft = Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                        style = Stroke(if (active == i) 32.dp.toPx() else 23.dp.toPx())
                    )
                }
            }
            Column(
                Modifier.widthIn(max = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(if (active == null) rows.size.toString() else "${shares[active]}%",
                    style = MaterialTheme.typography.titleLarge)
                Text(
                    if (active == null) (if (rows.size == 1) "category" else "categories")
                    else rows[active].key,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (active != null) {
            TextButton({ edit(rows[active].key) }) {
                Text("Edit ${rows[active].key} ›")
            }
        }
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val visible = rows.indices.filter { expanded || it < 4 || it == active || rows[it].value.missing > 0 }
    for (i in visible) {
        val (category, group) = rows[i]
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit $category") { edit(category) }
            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(12.dp).background(colors[i % colors.size], CircleShape))
            val share = shares[i]?.let { " · $it%" }.orEmpty()
            Value(category + share + if (group.missing > 0) " · ${group.missing} missing ›" else " ›", group.known.amount(monthly))
        }
    }
    if (expanded || visible.size < rows.size) TextButton({ expanded = !expanded }) {
        Text(if (expanded) "Show fewer categories" else "All categories (${rows.size})")
    }
}

@Composable
private fun Outlook(months: List<CashFlow>, fix: (List<Expense>) -> Unit, openIncome: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val format = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.forLanguageTag("en-NZ")) }
    val totals = remember(months) { months.projectSavings() }
    val missing = months.flatMap { it.expenses.missingRows }.distinctBy { it.id }
    Text("Cumulative estimates from zero · planned contributions, no investment returns.",
        style = MaterialTheme.typography.bodySmall)
    if (missing.isNotEmpty()) {
        Text("Provisional · missing costs excluded", color = MaterialTheme.colorScheme.error)
        TextButton({ fix(missing) }) { Text("Enter missing amounts (${missing.size}) ›") }
    }
    months.firstOrNull { it.income.net == null }?.let { row ->
        val date = row.income.today.format(format)
        Text("Savings unavailable from $date. " + when {
            row.income.rules == null -> "Payroll rules unavailable for this tax year."
            row.income.current == null -> "No active role."
            row.income.choices == null -> "Payroll settings missing."
            else -> "Confirmed income incomplete."
        })
        if (row.income.rules != null) TextButton(openIncome) { Text("Review income ›") }
    }
    for (i in months.indices) {
        if (!expanded && i != months.lastIndex) continue
        val total = totals[i]
        Text("Through " + months[i].income.today.format(format), style = MaterialTheme.typography.titleSmall)
        Value(if (total.provisional) "Savings before missing costs" else "Total savings", total.saved.amount(true))
        Value("Planned investments", total.investments.amount(true))
        Value("Planned cash savings", total.cash.amount(true))
        Value("Unallocated", total.free.amount(true))
        HorizontalDivider()
    }
    if (totals.any { it.free?.let { free -> (AnnualRate.ZERO - free).isPositive() } == true }) {
        Text("A negative remainder means the plan exceeds available savings.", color = MaterialTheme.colorScheme.error)
    }
    TextButton({ expanded = !expanded }) { Text(if (expanded) "Show summary" else "Show all 12 months") }
}
