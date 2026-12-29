package com.pj.ledger.ui.debt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.pointerInput
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.pj.ledger.ui.components.AddEntryButton
import com.pj.ledger.ui.components.EmptyHint
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.ui.components.Amount
import com.pj.ledger.ui.components.LocalAmountsHidden
import java.math.BigDecimal
import java.time.LocalDate

@Composable
fun DebtScreen(openIncome: () -> Unit) {
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<DebtViewModel> { DebtViewModel(app.debtRepository) }
    DebtContent(model, openIncome)
}

@Composable
internal fun DebtContent(model: DebtViewModel, openIncome: () -> Unit) {
    val result by model.state.collectAsStateWithLifecycle()
    val state = result?.getOrNull()
    if (state == null) {
        Text(if (result == null) "Loading debts…" else "Unable to read debts. Reopen Debt to retry.")
        return
    }
    val hidden = LocalAmountsHidden.current
    if (hidden) Text("Show amounts to edit debts and see payoff projections.")
    AddEntryButton("Add debt", enabled = !hidden) { model.edit(DebtDraft()) }
    if (!hidden) DebtOutlook(state)
    StudentCard(state, openIncome, model::edit)
    for (debt in state.records.debts) {
        key(debt.id) {
            DebtCard(debt, state.plans[debt.id], state.date) { model.edit(DebtDraft(debt)) }
        }
    }
    if (state.records.debts.isEmpty()) {
        EmptyHint("No other debts", "Add a mortgage, credit card or loan to estimate repayments.")
    } else Text("Estimates assume equal periods and no fees. Update balances and due dates manually.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (!hidden) model.draft?.let { key(it) { DebtEditor(it, state, model) } }
}

@Composable
private fun DebtOutlook(state: DebtState) {
    if (state.outstanding == 0L) return
    Panel("Debt outlook") {
        val points = state.outlook
        if (points == null) {
            Metric("Current debt", state.outstanding)
            Text("Check payroll, repayment amounts and next due dates to see a 12-month estimate.")
            return@Panel
        }
        var month by remember(points) { mutableIntStateOf(12) }
        val date = state.date.plusMonths(month.toLong()).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("en-NZ")))
        Metric("Current debt", points.first())
        Metric(if (month == 0) "Today" else "Estimated · " + date, points[month])
        val colors = MaterialTheme.colorScheme
        val haptics = LocalHapticFeedback.current
        fun select(x: Float, width: Int) {
            if (width > 0) {
                val next = (x * points.size / width).toInt().coerceIn(points.indices)
                if (next != month) {
                    month = next
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().height(115.dp)
            .semantics {
                contentDescription = "Debt projection by month"
                stateDescription = if (month == 0) "Today" else "Month $month"
            }
            .pointerInput(points) { detectTapGestures { select(it.x, size.width) } }
            .pointerInput(points) {
                detectHorizontalDragGestures(onDragStart = { select(it.x, size.width) }) { change, _ ->
                    change.consume()
                    select(change.position.x, size.width)
                }
            }) {
            val slot = size.width / points.size
            val width = slot * 0.72f
            points.forEachIndexed { i, amount ->
                val height = (amount.toDouble() / points.first() * size.height).toFloat()
                val left = i * slot + (slot - width) / 2
                val color = if (month == i) colors.primary else colors.secondary.copy(alpha = 0.55f)
                drawRoundRect(color, Offset(left, size.height - height), Size(width, height), CornerRadius(4.dp.toPx()))
                if (amount == 0L) drawCircle(color, 2.dp.toPx(), Offset(left + width / 2, size.height - 2.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Now")
            Text("6 months")
            Text("12 months")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ month-- }, enabled = month > 0) { Text("Previous month") }
            TextButton({ month++ }, enabled = month < 12) { Text("Next month") }
        }
        Text("Tap or slide across the bars to see each month’s balance. Excludes proposed mortgages.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    com.pj.ledger.ui.components.LedgerCard(title = title, content = content)
}

@Composable
private fun Metric(label: String, cents: Long?) =
    com.pj.ledger.ui.components.LedgerMetric(label, cents)

@Composable
private fun StudentCard(state: DebtState, openIncome: () -> Unit, edit: (DebtDraft) -> Unit) {
    val settings = state.records.jobs.settings
    com.pj.ledger.ui.components.DetailCard("Student loan", when {
        settings == null -> "Set up payroll"
        settings.loanBalance == null -> "No loan configured"
        else -> "Outstanding"
    }, trailing = { com.pj.ledger.ui.components.Amount(settings?.loanBalance, MaterialTheme.typography.titleMedium) }) {
        if (settings == null) {
            Text("Set payroll assumptions in Income to share the balance and repayments.")
            OutlinedButton(openIncome) { Text("Open Income") }
            return@DetailCard
        }
        if (!LocalAmountsHidden.current) {
            val loan = state.student
            when {
                settings.loanBalance == null -> Text("No loan configured")
                settings.loanBalance == 0L -> Text("Repaid")
                loan == null -> Text("A current job and verified payroll rules are needed for an estimate.")
                else -> {
                    Metric("Compulsory · monthly average", loan.compulsory)
                    Metric("Additional · monthly average", loan.voluntary)
                    Metric("Estimated balance in 12 months", loan.after(12))
                    Text(when {
                        loan.paid == 0L -> "No projected repayment"
                        loan.payoff == null -> "Payoff beyond 100 years"
                        else -> "Estimated payoff · ${loan.payoff}"
                    })
                    Metric("Monthly deductions released", loan.paid)
                    Metric("Monthly take-home after payoff", loan.takeHomeAfter)
                    Text("Interest-free estimate at current ordinary pay and deductions. No future tax changes assumed.")
                }
            }
            OutlinedButton({ edit(DebtDraft(student = settings)) }) { Text("Edit student loan") }
        }
    }
}

@Composable
private fun DebtCard(debt: Debt, plan: RepaymentPlan?, today: LocalDate, edit: () -> Unit) {
    var schedule by remember { mutableStateOf(false) }
    val hidden = LocalAmountsHidden.current
    com.pj.ledger.ui.components.DetailCard(debt.name,
        debt.kind.label + if (debt.proposed) " · proposed, excluded from current liabilities" else " · outstanding",
        trailing = { com.pj.ledger.ui.components.Amount(debt.balance, MaterialTheme.typography.titleMedium) }) {
        if (!hidden) {
            debt.original?.let { original ->
                Metric("Original principal", original)
                if (original > 0 && debt.balance <= original && !debt.proposed) {
                    Text("Principal repaid · recorded balance", style = MaterialTheme.typography.labelMedium)
                    com.pj.ledger.ui.components.AllocationBar(listOf(original - debt.balance, debt.balance),
                        listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.tertiary))
                }
            }
            Text("Annual rate ${BigDecimal.valueOf(debt.rateBps.toLong(), 2)}% · ${debt.frequency.name.lowercase()}")
            Metric("Payment including extras", debt.instalment())
            Text(when {
                !debt.inPlan || debt.balance == 0L -> "No planned payment"
                debt.expenseId != null -> "Replaces the linked expense"
                else -> "Separate expense"
            })
            debt.expiry?.let { expiry ->
                val next = debt.nextRateBps?.let { BigDecimal.valueOf(it.toLong(), 2).toPlainString() + "%" }
                Text("Fixed until ${LocalDate.ofEpochDay(expiry)} · then ${next ?: "current rate assumed"}")
            }
            val first = LocalDate.ofEpochDay(debt.firstDue)
            if (first < today && debt.balance > 0)
                Text("Refresh the balance and next payment date. This schedule begins in the past.",
                    color = MaterialTheme.colorScheme.error)
            when {
                debt.balance == 0L -> Text("Repaid")
                plan == null -> Text("Projection exceeds the supported range.")
                plan.stop == ProjectionStop.INSUFFICIENT ->
                    Text("Payment does not reduce principal at payment ${plan.rows.size + 1}. Review the rate and payment.",
                        color = MaterialTheme.colorScheme.error)
                plan.stop == ProjectionStop.LIMIT -> Text("Payoff beyond 100 years")
                else -> {
                    Text("Estimated payoff · ${plan.payoff}")
                    Metric("Remaining interest", plan.totalInterest)
                    debt.termMonths?.let {
                        if (requireNotNull(plan.payoff) > today.plusMonths(it.toLong()))
                            Text("Repayment extends past the remaining term.", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (plan != null && plan.rows.isNotEmpty()) {
                Metric("First principal", plan.rows.first().principal)
                Metric("First interest", plan.rows.first().interest)
                OutlinedButton({ schedule = true }) { Text("Repayment schedule") }
                if (schedule) Schedule(plan) { schedule = false }
            }
            OutlinedButton(edit) { Text("Edit debt") }
        }
    }
}

@Composable
private fun Schedule(plan: RepaymentPlan, close: () -> Unit) {
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(18.dp)) {
                Text("Estimated repayments", style = MaterialTheme.typography.titleLarge)
                if (plan.stop != ProjectionStop.PAID) Text("Partial schedule only")
                LazyColumn(Modifier.weight(1f)) {
                    items(plan.rows) { row ->
                        Column(Modifier.padding(vertical = 12.dp)) {
                            Text(row.date.toString(), style = MaterialTheme.typography.titleMedium)
                            Metric("Payment", row.paid)
                            Metric("Principal", row.principal)
                            Metric("Interest", row.interest)
                            Metric("Remaining", row.remaining)
                        }
                        HorizontalDivider()
                    }
                }
                Button(close, Modifier.fillMaxWidth()) { Text("Close") }
            }
        }
    }
}
