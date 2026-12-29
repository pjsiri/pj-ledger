package com.pj.ledger.ui.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.ui.components.*
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun ReviewPanel(
    now: CashFlow, state: ReviewState, edit: (List<Expense>) -> Unit,
    income: () -> Unit, worth: () -> Unit, goals: () -> Unit
) {
    if (LocalAmountsHidden.current) return
    val today = now.income.today
    val month = YearMonth.from(today).toString()
    val current = state.worth.current
    val due = now.goals.count { goal ->
        val last = state.receipts.filter { it.goalId == goal.id }.maxOfOrNull { it.dueDay }
        goal.nextDeposit(last)?.let { it <= today } == true
    }
    val missingGoals = now.goals.count { GoalProgress(it, current, today).balance == null }
    val missing = now.expenses.missingRows
    val snapshot = current.net != null && state.worth.history.none { it.month == month }
    val issues = buildList<Pair<String, () -> Unit>> {
        if (due > 0) add("Review due deposits ($due)" to goals)
        if (now.income.net == null) add("Review income and payroll" to income)
        if (missing.isNotEmpty()) add("Missing expense amounts (${missing.size})" to { edit(missing) })
        if (current.missing > 0) add("Missing asset balances (${current.missing})" to worth)
        if (missingGoals > 0) add("Check goal balances ($missingGoals)" to goals)
        if (snapshot) add("Monthly snapshot · Net Worth → History" to worth)
    }
    if (issues.isNotEmpty()) HorizontalDivider()
    if (issues.isNotEmpty()) Disclosure("Needs attention · ${issues.size}", issues.first().first, icon = Glyph.Flag) {
        for ((label, action) in issues) {
            TextButton(action, modifier = Modifier.fillMaxWidth()) {
                Text(label, Modifier.weight(1f))
                Text("›")
            }
        }
    }
    if (state.bills.isEmpty() && state.undated.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val format = remember { DateTimeFormatter.ofPattern("EEE d MMM", Locale.forLanguageTag("en-NZ")) }
    val next = state.bills.firstOrNull()
    val summary = if (next == null) "No dated bills · ${state.undated.size} excluded"
        else "${next.due.format(format)} · ${next.expense.name}" + if (next.proposed) " · proposed" else ""
    HorizontalDivider()
    val warning = when {
        next == null || state.undated.isEmpty() -> ""
        state.undated.size == 1 -> " · 1 undated bill excluded"
        else -> " · ${state.undated.size} undated bills excluded"
    }
    Disclosure("Next 30 days", summary + warning, icon = Glyph.Card, trailing = {
        if (next != null) Amount(next.expense.cents, MaterialTheme.typography.titleSmall)
    }) {
        Text("Estimated from bill start dates and debt due dates.", style = MaterialTheme.typography.bodySmall)
        for (row in state.bills.take(if (expanded) Int.MAX_VALUE else 3)) {
            val bill = row.expense
            Row(Modifier.fillMaxWidth().clickable { edit(listOf(bill)) }.heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(bill.name, style = MaterialTheme.typography.titleSmall)
                    Text((if (row.due == today) "Today" else row.due.format(format)) +
                        if (row.proposed) " · proposed" else "", style = MaterialTheme.typography.bodySmall)
                }
                if (bill.cents == null) Text("Enter amount ›") else Amount(bill.cents, MaterialTheme.typography.titleMedium)
            }
        }
        if (state.bills.size > 3) TextButton({ expanded = !expanded }) {
            Text(if (expanded) "Show fewer" else "All payments (${state.bills.size})")
        }
        if (state.undated.isNotEmpty()) TextButton({ edit(state.undated) }) {
            Text("Set bill start dates (${state.undated.size} excluded) ›")
        }
    }
}
