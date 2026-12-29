package com.pj.ledger.ui.goals

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.ui.components.*
import java.time.LocalDate

internal data class PendingDeposit(val goal: Goal, val day: LocalDate, val balance: Long?, val asset: String?)

@Composable
internal fun DepositEditor(item: PendingDeposit, model: GoalsViewModel, close: () -> Unit) {
    var choice by remember { mutableStateOf<DepositDecision?>(null) }
    var amount by remember { mutableStateOf(item.goal.contribution.decimalText()) }
    PlanEditor("Review deposit", close, save = {
        val action = requireNotNull(choice) { "Choose how to record this deposit." }
        model.record(item, action, if (action == DepositDecision.SKIP) 0L else amount.planUnits())
    }, remove = null) {
        Text(item.goal.name, style = MaterialTheme.typography.titleLarge)
        Text("Due ${item.day.displayDate()} · " + (item.asset ?: "Manual progress"))
        if (item.balance == null) {
            Text("Enter the current balance first, or skip this date.")
        } else {
            Text("Current balance · " + formatNzd(item.balance))
            if (choice != DepositDecision.SKIP) PlanField("Actual deposit (NZD)", amount) { amount = it }
            FilterChip(choice == DepositDecision.ADD, { choice = DepositDecision.ADD }, { Text("Add to balance") })
            FilterChip(choice == DepositDecision.INCLUDED, { choice = DepositDecision.INCLUDED }, { Text("Already in balance") })
        }
        FilterChip(choice == DepositDecision.SKIP, { choice = DepositDecision.SKIP }, { Text("Skip this date") })
        when (choice) {
            DepositDecision.ADD -> {
                val next = runCatching { Math.addExact(requireNotNull(item.balance), amount.planUnits()) }.getOrNull()
                next?.let { Text("New balance · " + formatNzd(it)) }
                if (item.asset != null) Text("Updates this asset only. If you transferred from another tracked account, update that account separately.")
            }
            DepositDecision.INCLUDED -> Text("Record the deposit without adding it again.")
            DepositDecision.SKIP -> Text("Leave the balance unchanged and move to the next date.")
            null -> Unit
        }
        Text("Saving closes this date. It won’t transfer money or change your recurring plan.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun DepositHistory(rows: List<GoalDeposit>) {
    var limit by rememberSaveable { mutableIntStateOf(0) }
    TextButton({ limit = if (limit == 0) 10 else 0 }) {
        Text(if (limit == 0) "Deposit history (${rows.size})" else "Hide deposit history")
    }
    if (limit == 0) return
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.take(limit).forEachIndexed { i, receipt ->
                if (i > 0) HorizontalDivider()
                Text(receipt.goalName, style = MaterialTheme.typography.titleMedium)
                Text(when (receipt.decision) {
                    DepositDecision.ADD -> "Added · " + formatNzd(receipt.cents)
                    DepositDecision.INCLUDED -> "Already included · " + formatNzd(receipt.cents)
                    DepositDecision.SKIP -> "Skipped"
                })
                Text("Due ${LocalDate.ofEpochDay(receipt.dueDay).displayDate()} · Recorded ${LocalDate.ofEpochDay(receipt.recordedDay).displayDate()}",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (rows.size > limit) TextButton({ limit += 10 }) { Text("Show more") }
        }
    }
}
