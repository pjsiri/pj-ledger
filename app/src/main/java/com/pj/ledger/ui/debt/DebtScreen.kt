package com.pj.ledger.ui.debt

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.pj.ledger.ui.components.AddEntryButton
import com.pj.ledger.ui.components.EmptyHint
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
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
private fun StudentCard(state: DebtState, openIncome: () -> Unit, edit: (DebtDraft) -> Unit) {
    val settings = state.records.jobs.settings
    Panel("Student loan") {
        if (settings == null) {
            Text("Set payroll assumptions in Income to share the balance and repayments.")
            OutlinedButton(openIncome) { Text("Open Income") }
            return@Panel
        }
        Metric("Outstanding", settings.loanBalance)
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
    Panel(debt.name) {
        Text(debt.kind.label + if (debt.proposed) " · proposed, excluded from current liabilities" else "")
        Metric("Outstanding", debt.balance)
        if (!hidden) {
            debt.original?.let { Metric("Original principal", it) }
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
