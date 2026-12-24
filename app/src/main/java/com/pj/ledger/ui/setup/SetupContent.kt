package com.pj.ledger.ui.setup

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.local.entity.PayrollSettings
import com.pj.ledger.data.preferences.SetupStep
import com.pj.ledger.ui.components.AddEntryButton
import com.pj.ledger.ui.components.LocalAmountsHidden
import com.pj.ledger.ui.debt.*
import com.pj.ledger.ui.expenses.*
import com.pj.ledger.ui.goals.GoalEditor
import com.pj.ledger.ui.goals.GoalsViewModel
import com.pj.ledger.ui.income.*
import com.pj.ledger.ui.networth.*
import kotlinx.coroutines.flow.*

@Composable
internal fun SetupContent(step: SetupStep, name: String, navigate: (SetupStep) -> Unit) {
    if (LocalAmountsHidden.current) return
    val app = LocalContext.current.applicationContext as LedgerApplication
    when (step) {
        SetupStep.WELCOME -> Unit
        SetupStep.INCOME -> IncomeSetup(app)
        SetupStep.EXPENSES -> ExpenseSetup(app)
        SetupStep.DEBT -> DebtSetup(app) { navigate(SetupStep.INCOME) }
        SetupStep.ASSETS -> BalanceSetup(app)
        SetupStep.GOALS -> GoalSetup(app)
        SetupStep.REVIEW -> ReviewSetup(app, name, navigate)
    }
}

@Composable
private fun SavedRow(label: String, detail: String, edit: () -> Unit) {
    OutlinedCard(onClick = edit, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Edit", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun <T> Result<T>?.loaded(): T? {
    if (this == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else if (isFailure) Text("Unable to load this section. You can return later.",
        color = MaterialTheme.colorScheme.error)
    return this?.getOrNull()
}

@Composable
private fun IncomeSetup(app: LedgerApplication) {
    val model = viewModel<IncomeViewModel> {
        IncomeViewModel(app.employmentRepository, app.incomeRepository)
    }
    val result by model.state.collectAsStateWithLifecycle()
    val state = result.loaded() ?: return
    val draft by model.editor.collectAsStateWithLifecycle()
    Text("Start with your current job. Review payroll deductions to estimate take-home pay.")
    val job = state.current
    if (job == null) AddEntryButton("Add employment") { model.open(IncomeEditor.job()) }
    else SavedRow(job.employer, job.title) { model.open(IncomeEditor.job(job)) }
    val rules = state.rules
    if (rules == null) Text("Payroll estimates are unavailable for this tax year.")
    else OutlinedButton({
        model.open(IncomeEditor.payroll(state.choices ?: PayrollSettings(), rules))
    }) { Text(if (state.choices == null) "Set up payroll" else "Edit payroll") }
    OutlinedButton({ model.open(IncomeEditor.other()) }) { Text("Add non-taxable income") }
    state.other.forEach { row ->
        SavedRow(row.name, row.status.name.lowercase().replaceFirstChar { it.uppercase() }) {
            model.open(IncomeEditor.other(row))
        }
    }
    draft?.let { form ->
        key(form) { EditorDialog(form, { model.editor.value = null }) { model.submit(form, it) } }
    }
}

@Composable
private fun ExpenseSetup(app: LedgerApplication) {
    val model = viewModel<ExpenseViewModel> { ExpenseViewModel(app.expenseRepository) }
    val result by model.state.collectAsStateWithLifecycle()
    val state = result.loaded() ?: return
    Text("Add regular bills. You can leave an unknown amount blank. Add loan payments under Debts.")
    AddEntryButton("Add expense", enabled = !model.busy) { model.edit(ExpenseDraft()) }
    state.records.filterNot { it.id.startsWith("debt:") }.forEach { row ->
        SavedRow(row.name, if (row.cents == null) "Amount missing" else row.category) {
            model.edit(ExpenseDraft(row))
        }
    }
    model.draft?.let { key(it) { ExpenseEditor(it, state.categories, model) } }
}

@Composable
private fun DebtSetup(app: LedgerApplication, payroll: () -> Unit) {
    val model = viewModel<DebtViewModel> { DebtViewModel(app.debtRepository) }
    val result by model.state.collectAsStateWithLifecycle()
    val state = result.loaded() ?: return
    Text("Add outstanding loans and cards. Link any payment already entered as an expense.")
    AddEntryButton("Add debt") { model.edit(DebtDraft()) }
    val settings = state.records.jobs.settings
    OutlinedButton({
        if (settings == null) payroll() else model.edit(DebtDraft(student = settings))
    }) { Text(if (settings == null) "Set up student loan in payroll" else "Student loan") }
    state.records.debts.forEach { row ->
        SavedRow(row.name, if (row.proposed) "Proposed" else row.kind.label) { model.edit(DebtDraft(row)) }
    }
    model.draft?.let { key(it) { DebtEditor(it, state, model) } }
}

@Composable
private fun BalanceSetup(app: LedgerApplication) {
    val model = viewModel<WorthViewModel> { WorthViewModel(app.worthRepository) }
    val result by model.records.collectAsStateWithLifecycle()
    val worth = result.loaded()?.current ?: return
    Text("Enter current account balances, investments and property. Leave unknown values blank.")
    AddEntryButton("Add asset", enabled = !model.busy) { model.edit(AssetDraft()) }
    worth.assets.forEach { row ->
        SavedRow(row.name, if (row.cents == null) "Balance missing" else row.kind.label) { model.edit(AssetDraft(row)) }
    }
    model.draft?.let { key(it) { AssetEditor(it, worth, model) } }
}

@Composable
private fun GoalSetup(app: LedgerApplication) {
    val model = viewModel<GoalsViewModel> { GoalsViewModel(app) }
    val result by model.records.collectAsStateWithLifecycle()
    val state = result ?: return
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Text("Choose a target and link a balance or track progress manually. Plan contributions later in Overview.")
    AddEntryButton("Add goal") { editing = "" }
    state.goals.forEach { row ->
        SavedRow(row.name, if (row.assetId == null) "Manual progress" else "Linked balance") { editing = row.id }
    }
    editing?.let { id ->
        val used = state.goals.filterNot { it.id == id }.mapNotNull { it.assetId }
        val assets = state.worth.currentAssets.filterNot { it.id in used }.associate { it.id to it.name }
        GoalEditor(model, state.goals.find { it.id == id }, assets) { editing = null }
    }
}

internal class SetupReviewModel(app: LedgerApplication) : ViewModel() {
    val review = combine(app.overviewRepository.inputs, app.worthRepository.records) { plan, records ->
        val worth = records.current
        val bills = plan.bills.filterNot { it.id.startsWith("debt:") }
        fun count(size: Int) = if (size == 0) "Nothing added" else "$size saved"
        fun missing(size: Int) = if (size == 0) "" else " · $size missing"
        Result.success(mapOf(
            SetupStep.INCOME to (count(plan.employment.jobs.size + plan.other.size) +
                if (plan.employment.settings == null) " · Payroll unset" else " · Payroll saved"),
            SetupStep.EXPENSES to (count(bills.size) + missing(bills.count { it.cents == null })),
            SetupStep.DEBT to count(worth.debts.size + if (worth.student != null) 1 else 0),
            SetupStep.ASSETS to (count(worth.assets.size) + missing(worth.assets.count { it.cents == null })),
            SetupStep.GOALS to count(plan.goals.size)
        ))
    }.catch { emit(Result.failure(it)) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
private fun ReviewSetup(app: LedgerApplication, name: String, navigate: (SetupStep) -> Unit) {
    val model = viewModel<SetupReviewModel> { SetupReviewModel(app) }
    val result by model.review.collectAsStateWithLifecycle()
    Text("Saved on this device. You can revisit setup in More → Settings.")
    SavedRow("Display name", name.ifBlank { "Not set" }) { navigate(SetupStep.WELCOME) }
    result.loaded()?.forEach { (step, summary) ->
        SavedRow(step.title, summary) { navigate(step) }
    }
}
