package com.pj.ledger.ui.overview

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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
    openIncome: () -> Unit, openDebt: () -> Unit, openGoals: () -> Unit, openCareer: () -> Unit = openIncome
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
    val reviewResult by model.review.collectAsStateWithLifecycle()
    var outlookOpen by rememberSaveable { mutableStateOf(false) }
    val hidden = LocalAmountsHidden.current
    Dashboard(months, fix = fix, openIncome = openIncome, openCareer = openCareer, review = {
        reviewResult?.fold(
            onSuccess = { ReviewPanel(months.first(), it, fix, openIncome, openWorth, openGoals) },
            onFailure = { Text("Unable to load reminders. Check your records.") }
        )
    }, preview = { com.pj.ledger.ui.scenarios.ScenariosScreen(true, it) }, summary = {
        val worth = reviewResult?.getOrNull()?.worth?.current
        val projection = months.projectSavings().last()
        MetricPair(first = { modifier ->
            LedgerCard(modifier = modifier, onClick = openWorth) {
                Stat("Net worth ›", worth?.knownNet?.takeIf { worth.hasRecords })
                Text(when {
                    worth == null || !worth.hasRecords -> "Add balances"
                    worth.missing > 0 -> "Incomplete"
                    worth.estimated -> "Includes estimates"
                    else -> "Current"
                }, style = MaterialTheme.typography.labelMedium)
            }
        }, second = { modifier ->
            LedgerCard(modifier = modifier, onClick = if (hidden) null else ({ outlookOpen = !outlookOpen })) {
                Stat("12-month savings" + if (hidden) "" else if (outlookOpen) " −" else " ›", projection.saved.amount(true))
                Text(when {
                    projection.saved == null -> "Review income"
                    projection.provisional -> "Excludes missing costs"
                    else -> "Projected"
                }, style = MaterialTheme.typography.labelMedium)
            }
        })
        if (outlookOpen && !hidden) LedgerCard(title = "12-month outlook") { Outlook(months, fix, openIncome) }
        if (months.first().goals.isNotEmpty() && !LocalAmountsHidden.current) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Savings goals", style = MaterialTheme.typography.titleMedium)
                TextButton(openGoals) { Text("View all ›") }
            }
        }
        com.pj.ledger.ui.goals.GoalsScreen(summary = true, openInvestments = openInvestments)
    },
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
    openCareer: () -> Unit = openIncome,
    save: suspend (String, String, List<Goal>) -> Unit
) {
    val now = months.first()
    val income = now.income
    val hidden = LocalAmountsHidden.current
    var monthly by rememberSaveable { mutableStateOf(true) }
    var editing by remember { mutableStateOf(false) }

    val partial = now.beforeMissingCosts != null
    val available = now.savings ?: now.beforeMissingCosts
    val rate = now.savingsRate ?: now.indicativeRate
    Hero {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Net income",
                    style = MaterialTheme.typography.bodyMedium)
                if (income.net == null && !hidden) Text("Income setup incomplete", style = MaterialTheme.typography.titleLarge)
                else Amount(income.net.amount(monthly), MaterialTheme.typography.displaySmall)
            }
            PeriodMenu(monthly, monthlyLabel = "Monthly avg.") { monthly = it }
        }
        HorizontalDivider(color = LocalContentColor.current.copy(alpha = .25f))
        MetricPair(first = { modifier ->
            Stat(if (now.spending == null) "Known expenses" else "Expenses",
                now.expenses.total.known.amount(monthly), modifier)
        }, second = { modifier ->
            Stat(if (partial) "Savings before missing costs" else "Savings",
                available.amount(monthly), modifier,
                when {
                    hidden || available == null -> LocalContentColor.current
                    (AnnualRate.ZERO - available).isPositive() -> androidx.compose.ui.graphics.Color(0xFFFFC2AA)
                    else -> androidx.compose.ui.graphics.Color(0xFF99F1D9)
                })
        })
        if (!hidden && rate != null && rate.signum() >= 0 && rate <= 100.toBigDecimal()) {
            AllocationBar(listOf((100.toBigDecimal()-rate).movePointRight(1).longValueExact(), rate.movePointRight(1).longValueExact()))
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (!hidden && rate != null) Text("${100.toBigDecimal()-rate}% spent")
            Text(when {
                hidden -> "Rate hidden"
                rate == null -> "Savings rate unavailable"
                partial -> "$rate% saved · provisional"
                else -> "$rate% saved"
            })
        }
        when {
            income.current == null -> Text("Add a current role in Income to estimate take-home pay.")
            income.rules == null -> Text("Payroll rules unavailable for this date.")
            income.choices == null -> Text("Payroll settings are missing. Select payroll in the profile review or set up payroll in Income.")
            income.confirmed == null -> Text("A confirmed income amount is missing.")
        }
        if (!hidden && income.net == null) TextButton(openIncome, colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) { Text("Review income ›") }
    }
    summary()
    if (!hidden) {
        LedgerCard(onClick = openCareer) {
            val jobs = income.employment.jobs.sortedBy { it.start }.filter { it.start <= income.month }
            val series = jobs.map { it.totalCompensation(income.employment.grants, income.today).amount(false) }
            val current = income.current
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Career ›", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (current == null) Text("Add employment history in Income.")
                    else {
                        val i = jobs.indexOf(current)
                        Text(current.title + if (current.estimated) " · annual estimate" else " · annual",
                            style = MaterialTheme.typography.bodySmall)
                        Amount(series.getOrNull(i), MaterialTheme.typography.headlineSmall)
                        series.getOrNull(i)?.let { value ->
                            series.getOrNull(i-1)?.let { growth(value, it) }?.let {
                                Text("$it vs previous role" + if (jobs[i-1].estimated) " (estimated)" else "",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                if (series.size > 1 && series.none { it == null }) Box(Modifier.fillMaxWidth(.29f)) {
                    Series(jobs.map { it.start }, series.filterNotNull(),
                        jobs.map { java.time.YearMonth.parse(it.start).getLong(java.time.temporal.ChronoField.PROLEPTIC_MONTH) }, true)
                }
            }
        }
    }
    LedgerCard {
        Disclosure("Cash flow", if (partial) "Unallocated cash · before missing costs" else "Unallocated cash",
            icon = Glyph.Paths, trailing = { Amount(available?.minus(now.investments + now.cash).amount(monthly), MaterialTheme.typography.titleMedium) }) {
            Value("Employment take-home", income.pay?.takeHome.annualRate().amount(monthly))
            Value("Confirmed non-taxable", income.confirmed.amount(monthly))
            if (now.spending == null && !hidden) {
                TextButton({ fix(now.expenses.missingRows) }) {
                    Text("Enter missing amounts (${now.expenses.total.missing}) ›")
                }
            }
            HorizontalDivider()
            val plan = now.allocations
            if (partial) Text("Before missing costs", style = MaterialTheme.typography.labelMedium)
            if (!hidden && (now.investments.isPositive() || now.cash.isPositive())) {
                Value("Investments", now.investments.amount(monthly))
                Value("Cash savings", now.cash.amount(monthly))
            }

            OutlinedButton({ editing = true }, enabled = !hidden) {
                Text(if (plan == null) "Set contributions" else "Edit contributions")
            }
        }
        if (!hidden) review()
        if (!hidden) {
            HorizontalDivider()
            val groups = now.expenses.byCategory
            val largest = groups.maxByOrNull { it.value.known.chartShare(now.expenses.total.known) }
            Disclosure("Spending by category", when {
                groups.isEmpty() -> "No active expenses"
                now.expenses.total.missing > 0 -> "${groups.size} categories · missing costs excluded"
                largest == null || !now.expenses.total.known.isPositive() -> "${groups.size} categories"
                else -> "${largest.key} · ${largest.value.known.percentageOf(now.expenses.total.known)}% of costs"
            }, icon = Glyph.Bars) { SpendingRing(now.expenses, monthly, fix) }
        }
        HorizontalDivider()
        Disclosure("Planning assumptions", icon = Glyph.Settings) {
            Text("Active rates on ${income.today.displayDate()} in Auckland. Monthly averages use annual totals divided by 12. " +
                "Proposed income and projected leave are excluded.")
            income.rules?.let { Text("Main-job tax estimates · ${it.start.displayDate()} to ${it.end.displayDate()}. Actual payslips may vary.") }
            Text("Contributions allocate savings once. They never change actual balances.")
        }
    }
    if (editing && !hidden) AllocationEditor(now.allocations, now.goals, save) { editing = false }
    if (hidden) Text("Charts and outlook hidden")
    preview(monthly)
}

@Composable
internal fun Block(title: String, body: @Composable ColumnScope.() -> Unit) {
    LedgerCard(
        title = title,
        accentTitle = true,
        showDivider = true,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        content = body
    )
}

@Composable
private fun Value(label: String, cents: Long?) = LedgerMetric(label, cents)

@Composable
private fun SpendingRing(plan: ExpensePlan, monthly: Boolean, fix: (List<Expense>) -> Unit) {
    if (plan.byCategory.isEmpty()) {
        Text("No active expenses.")
        return
    }
    val period = if (monthly) "monthly" else "yearly"
    Value("Known costs · $period", plan.total.known.amount(monthly))
    if (plan.total.missing > 0) Text("Missing amounts excluded", style = MaterialTheme.typography.bodySmall)
    val rows = plan.byCategory.entries.sortedByDescending { it.value.known.chartShare(plan.total.known) }
    val colors = spendingPalette()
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
        val haptics = LocalHapticFeedback.current
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(162.dp).semantics {
                contentDescription = "Spending breakdown. Tap or drag around the ring to inspect categories."
                stateDescription = if (active == null) "${rows.size} categories"
                else "${rows[active].key}, ${shares[active]}%"
            }.pointerInput(rows, angles) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val initial = sliceAt(down.position, size.width, size.height, 0.24f, 0.54f)
                    if (initial != null) {
                        var current: Int = initial
                        if (selected != rows[current].key) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        selected = rows[current].key
                        down.consume()
                        while (true) {
                            val change = awaitPointerEvent().changes.singleOrNull() ?: break
                            if (change.id != down.id || change.isConsumed) break
                            val hit = sliceAt(change.position, size.width, size.height, 0.15f, Float.POSITIVE_INFINITY)
                            if (hit != null && hit != current) {
                                current = hit
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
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
    val points = totals.map { it.saved.amount(true) }.takeWhile { it != null }.filterNotNull()
    Series(months.take(points.size).map { it.income.today.format(format) }, points)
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
