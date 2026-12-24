package com.pj.ledger.ui.scenarios

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.*
import com.pj.ledger.ui.components.*
import kotlinx.coroutines.*

@Composable
internal fun ApplyScenarioButton(model: ScenarioViewModel, row: Scenario) {
    val scope = rememberCoroutineScope()
    var review by remember(row) { mutableStateOf<ScenarioReview?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    fun submit(decision: ScenarioReview?) {
        busy = true
        scope.launch {
            try {
                review = withContext(Dispatchers.Default) {
                    if (decision == null) model.repo.review(row)
                    else {
                        model.repo.confirm(decision)
                        null
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                review = null
                message = (error as? IllegalArgumentException)?.message?.takeUnless { it == "Failed requirement." }
                    ?: "Check the linked records and try again. No changes saved."
            } finally {
                busy = false
            }
        }
    }
    TextButton({ submit(null) }, enabled = !busy) { Text("Apply") }
    message?.let {
        AlertDialog(onDismissRequest = { message = null }, title = { Text("Can’t apply yet") },
            text = { Text(it) }, confirmButton = { TextButton({ message = null }) { Text("Close") } })
    }
    review?.let { decision ->
        AlertDialog(onDismissRequest = { if (!busy) review = null },
            title = { Text("Apply “" + row.name + "”?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(decision.description(), style = MaterialTheme.typography.titleMedium)
                    Text("Updates your ledger now and removes this scenario. Other selections stay hypothetical.")
                    Text("This only updates records on this device. No money moves.")
                }
            },
            dismissButton = { TextButton({ review = null }, enabled = !busy) { Text("Cancel") } },
            confirmButton = { Button({ submit(decision) }, enabled = !busy) { Text("Confirm change") } })
    }
}

private fun ScenarioReview.description(): String {
    fun money(amount: Long?) = amount?.let(::formatNzd) ?: "Unset"
    fun change(old: Long?, new: Long?) = money(old) + " → " + money(new)
    val payroll = before.payroll.singleOrNull()
    return when (row.change) {
        Change.SALARY, Change.RAISE -> {
            val role = requireNotNull(job)
            val old = comparison.baseline.flow.income.current
            role.employer + " · Annual base\n" + change(old?.salary, role.salary) +
                if (role.start == month) "\nUpdates this month’s record." else "\nStarts a new pay record in " + month + "."
        }
        Change.INCOME -> before.income.single { it.id == row.source }.let {
            "Confirm " + it.name + " · " + money(it.cents) + " every " + it.interval + " × " + it.frequency.name.lowercase()
        }
        Change.COST -> before.expenses.single { it.id == row.source }.let {
            it.name + " · every " + it.interval + " × " + it.frequency.name.lowercase() + "\n" + change(it.cents, row.value)
        }
        Change.STUDENT -> "Student balance " + change(payroll?.loanBalance, 0) + ". Clear voluntary repayments too."
        Change.KIWISAVER -> "Employee KiwiSaver " + payroll?.employeeBps?.toLong().decimalText() + "% → " + row.value.decimalText() + "%"
        Change.INVEST -> "Monthly investment target\n" + change(before.allocations.singleOrNull()?.investments, row.value) + "\nGoal minimums still apply."
        Change.LEAVE -> flow.income.employment.grants.last().let {
            "Record actual payout for " + grant?.reason + " on " + it.paidDate + " · " + it.paidDays + " days at " + money(it.paidCents) + " total. Confirm only if paid."
        }
        Change.PAYMENT -> debt?.name + " · Regular payment\n" + change(debt?.payment, row.value)
        Change.RATE -> debt?.name + " · " + debt?.rateBps?.toLong().decimalText() + "% → " + row.value.decimalText() + "%. Removes the planned rate reset."
        Change.PURCHASE -> "Include " + debt?.name + " in planned expenses. Ownership stays proposed."
        Change.WITHDRAW -> {
            val amount = requireNotNull(row.value)
            val balance = requireNotNull(asset?.cents)
            val principal = requireNotNull(debt).balance
            "Record an actual KiwiSaver withdrawal from " + asset?.name + "\n" + change(balance, balance - amount) +
                "\nInclude proposed " + debt?.name + " in expenses and reduce borrowing\n" + change(principal, principal - amount)
        }
    }
}
