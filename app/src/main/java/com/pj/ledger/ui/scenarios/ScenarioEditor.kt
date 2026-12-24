package com.pj.ledger.ui.scenarios

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.IncomeStatus
import com.pj.ledger.ui.components.*
import java.time.LocalDate
import java.util.UUID

internal fun ScenarioInputs.sources(kind: Change): Map<String, String>? = when (kind) {
    Change.COST -> manual.filterNot { row -> worth.debts.any { it.expenseId == row.id } }
        .associate { it.id to (it.name + " · every " + it.interval + " " + it.frequency.name.lowercase() + " period(s)") }
    Change.INCOME -> plan.other.filter { it.status == IncomeStatus.PROPOSED }.associate { it.id to it.name }
    Change.LEAVE -> plan.employment.grants.filter { it.remaining() > 0 }.associate { it.id to (it.reason + " · " + it.earned) }
    Change.RATE, Change.PAYMENT -> worth.debts.associate { it.id to it.name }
    Change.WITHDRAW, Change.PURCHASE -> worth.debts.filter { it.proposed }.associate { it.id to it.name }
    else -> null
}

@Composable
internal fun ScenarioEditor(model: ScenarioViewModel, state: ScenarioState, old: Scenario?, close: () -> Unit) {
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var kind by remember { mutableStateOf(old?.change ?: Change.RAISE) }
    var day by remember { mutableStateOf(old?.let { LocalDate.ofEpochDay(it.effectiveDay).toString() } ?: state.date.toString()) }
    var amount by remember { mutableStateOf(old?.value.decimalText()) }
    var source by remember { mutableStateOf(old?.source) }
    var asset by remember { mutableStateOf(old?.kiwiAsset) }
    val options = state.inputs.sources(kind)
    val kiwi = state.inputs.worth.currentAssets.filter { it.kind == AssetKind.KIWISAVER }
    PlanEditor(if (old == null) "New scenario" else "Edit scenario", close, save = {
        require(name.isNotBlank()) { "Enter a scenario name." }
        val date = day.planDate()
        val value = kind.field?.let { amount.planUnits() }
        if (kind == Change.RATE) require(requireNotNull(value) <= 10000L) { "Use a rate from 0 to 100%." }
        if (kind == Change.KIWISAVER) require(PayrollRules.on(date)?.employeeRates?.any { it.toLong() == value } == true) {
            "Choose a supported employee rate within the verified tax year."
        }
        require(options == null || options.containsKey(source)) { "Choose a linked record." }
        if (kind == Change.WITHDRAW) {
            val funds = kiwi.find { it.id == asset }?.cents ?: 0
            val borrowing = state.inputs.worth.debts.find { it.id == source }?.balance ?: 0
            require(requireNotNull(value) in 1..minOf(funds, borrowing)) { "Check your KiwiSaver asset and borrowing." }
        }
        model.repo.save(Scenario(old?.id ?: UUID.randomUUID().toString(), name.trim(), kind,
            date.toEpochDay(), value, source, asset))
    }, remove = if (old == null) null else ({ model.repo.remove(old) })) {
        PlanField("Scenario name", name, KeyboardType.Text) { name = it }
        PlanField("Effective date (YYYY-MM-DD)", day, KeyboardType.Text) { day = it }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Change.entries.forEach { option ->
                FilterChip(option == kind, {
                    if (option != kind) {
                        kind = option
                        amount = ""
                        source = null
                        asset = null
                    }
                }, { Text(option.label) })
            }
        }
        if (options != null) {
            Text(if (options.isEmpty()) "No eligible records. Add the source entry first." else "Linked record")
            options.forEach { (id, label) -> FilterChip(source == id, { source = id }, { Text(label) }) }
        }
        when (kind) {
            Change.WITHDRAW -> {
                Text("Includes the proposed mortgage. Reduces KiwiSaver and borrowing equally, keeping the regular payment.")
                if (kiwi.isEmpty()) Text("Add a KiwiSaver asset in Net Worth first.")
                kiwi.forEach { row -> FilterChip(asset == row.id, { asset = row.id }, { Text(row.name) }) }
            }
            Change.RATE -> Text("Replaces the current rate and any future reset.")
            Change.KIWISAVER -> Text("Available employee rates (%) · " +
                (runCatching { PayrollRules.on(day.planDate()) }.getOrNull()?.employeeRates
                    ?.joinToString { it.toLong().decimalText() } ?: "No verified rules"))
            Change.LEAVE -> Text("Assumes approval on the effective date and uses unpaid eligible days only.")
            Change.INVEST -> Text("Goal contributions set the minimum. Unset monthly targets start at zero.")
            Change.STUDENT -> Text("Assumes the balance is cleared independently of this budget.")
            else -> Unit
        }
        kind.field?.let { PlanField(it, amount) { input -> amount = input } }
    }
}
