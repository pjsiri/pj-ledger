package com.pj.ledger.ui.goals

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.components.*
import com.pj.ledger.ui.networth.AssetDraft
import com.pj.ledger.ui.networth.AssetEditor
import com.pj.ledger.ui.networth.WorthViewModel
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.*

internal class GoalsViewModel(app: LedgerApplication) : ViewModel() {
    private val repo = app.overviewRepository
    private val dates = flow {
        while (true) {
            emit(aucklandToday())
            kotlinx.coroutines.delay(60_000)
        }
    }.distinctUntilChanged()
    data class State(val goals: List<Goal>, val worth: NetWorth, val receipts: List<GoalDeposit>, val today: LocalDate)
    val records = combine(repo.targets, app.worthRepository.records, repo.receipts, dates) { goals, worth, receipts, today ->
        State(goals, worth.current, receipts, today)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    suspend fun record(item: PendingDeposit, decision: DepositDecision, amount: Long) =
        repo.record(item.goal, item.day.toEpochDay(), decision, amount, item.balance)
    suspend fun save(goal: Goal) = repo.save(goal)
    suspend fun remove(goal: Goal) = repo.remove(goal)
}

@Composable
fun GoalsScreen(summary: Boolean = false, investmentsOnly: Boolean = false, openInvestments: () -> Unit = {}) {
    if (LocalAmountsHidden.current) {
        if (!summary) Text("Show amounts to manage goals.")
        return
    }
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<GoalsViewModel> { GoalsViewModel(app) }
    val state by model.records.collectAsStateWithLifecycle()
    val (goals, worth, receipts, today) = state ?: return
    var pending by remember { mutableStateOf<PendingDeposit?>(null) }
    pending?.let { DepositEditor(it, model) { pending = null } }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var balanceId by remember { mutableStateOf<String?>(null) }
    goals.firstOrNull { it.id == balanceId && it.assetId == null }?.let { goal ->
        key(goal) {
            var value by remember { mutableStateOf(goal.saved.decimalText()) }
            PlanEditor("Current balance · ${goal.name}", { balanceId = null }, save = {
                model.save(goal.copy(saved = value.planUnits()))
            }, remove = null) {
                PlanField("Current balance (NZD)", value) { value = it }
                Text("Updates progress only. Your target and planned contributions stay the same.")
            }
        }
    }
    val balances = viewModel<WorthViewModel> { WorthViewModel(app.worthRepository) }
    if (!investmentsOnly) balances.draft?.let { draft ->
        key(draft) { AssetEditor(draft, worth, balances) }
    }
    val visible = goals.filter { goal ->
        when {
            investmentsOnly -> goal.isPortfolio(worth)
            summary -> !goal.name.trim().equals("Everyday buffer", true) &&
                !goal.name.trim().equals("Everyday account buffer", true)
            else -> true
        }
    }
    if (visible.isEmpty() && (summary || investmentsOnly)) return
    if (investmentsOnly) {
        Text("Investment goals", style = MaterialTheme.typography.titleMedium)
    }
    if (!summary && !investmentsOnly) {
        AddEntryButton("Add goal") { editing = "" }
        if (receipts.isNotEmpty()) DepositHistory(receipts)
    }
    if (visible.isEmpty()) EmptyHint("No goals yet", "Set a target and enter your progress or link an existing balance.")
    if (visible.isNotEmpty()) LedgerCard {
        visible.forEachIndexed { index, goal ->
            val last = receipts.filter { it.goalId == goal.id }.maxOfOrNull { it.dueDay }
            val row = GoalProgress(goal, worth, today, last)
            val due = goal.nextDeposit(last)
            if (index > 0) HorizontalDivider()
            key(goal.id) {
                Disclosure(goal.name, (row.balance?.let(::formatNzd) ?: "Unknown") + " / " + formatNzd(goal.target) +
                    (if (row.asset?.estimated == true) " · estimated" else "") +
                    (if (due != null && due <= today) " · deposit due" else ""),
                    trailing = { row.percent?.let { Text("$it%") } }) {
                    row.remaining?.let { Text(if (it == 0L) "Reached" else formatNzd(it) + " remaining") }
                    if (!summary) goal.targetDay?.let { Text("Target date · " + LocalDate.ofEpochDay(it).displayDate()) }
                    if (row.remaining != 0L) Text("Estimated completion · " + (row.completion?.displayDate() ?: "Unavailable"))
                    if (goal.assetId != null) Text(row.asset?.name ?: "Linked asset outside current net worth")
                    val portfolio = !investmentsOnly && goal.isPortfolio(worth)
                    if (portfolio) TextButton(openInvestments) { Text("View investments ›") }
                    if (!summary || !portfolio) TextButton({ editing = goal.id }) { Text("Edit goal") }
                    if (!portfolio && !investmentsOnly) {
                        if (goal.assetId == null) TextButton({ balanceId = goal.id }) { Text("Edit current balance") }
                        else row.asset?.let { asset ->
                            TextButton({ balances.edit(AssetDraft(asset)) }) { Text("Edit current balance") }
                        }
                    }
                    if (due != null && (!summary || due <= today)) {
                        Text((if (due < today) "Overdue" else "Next deposit") + " · ${due.displayDate()} · " + formatNzd(goal.contribution))
                        if (due <= today) {
                            TextButton({ pending = PendingDeposit(goal, due, row.balance, row.asset?.name) }) { Text("Review deposit") }
                        }
                        if (!summary) {
                            row.projectedThrough(today.plusMonths(12).minusDays(1))?.let {
                                Text("In 12 months · " + formatNzd(it))
                            }
                            Text("From today’s balance, excluding overdue deposits and growth.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                row.percent?.let { pct ->
                    LinearProgressIndicator(progress = { (pct.toFloat()/100).coerceIn(0f,1f) },
                        modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {})
                }
            }
        }
    }
    editing?.let { id ->
        val old = goals.find { it.id == id }
        val used = goals.filterNot { it.id == id }.mapNotNull { it.assetId }
        val assets = worth.currentAssets.filterNot { it.id in used }.associate { it.id to it.name }
        GoalEditor(model, old, assets) { editing = null }
    }
}

private fun Goal.isPortfolio(worth: NetWorth) = investment || name.trim().equals("Investment portfolio", true) ||
    worth.assets.any { it.id == assetId && it.kind == com.pj.ledger.data.local.entity.AssetKind.INVESTMENT }

@Composable
internal fun GoalEditor(model: GoalsViewModel, old: Goal?, assets: Map<String, String>, close: () -> Unit) {
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var target by remember { mutableStateOf(old?.target.decimalText()) }
    var saved by remember { mutableStateOf(old?.saved.decimalText()) }
    var link by remember { mutableStateOf(old?.assetId) }
    var investment by remember { mutableStateOf(old?.investment ?: false) }
    var date by remember { mutableStateOf(old?.targetDay?.let { LocalDate.ofEpochDay(it).toString() }.orEmpty()) }
    PlanEditor(if (old == null) "New goal" else "Edit goal", close, save = {
        require(name.isNotBlank()) { "Enter a goal name." }
        val total = target.planUnits()
        require(total > 0) { "Target must be positive." }
        require(link == null || assets.containsKey(link)) { "Select a current asset or manual progress." }
        model.save(Goal(old?.id ?: UUID.randomUUID().toString(), name.trim(), total,
            saved.takeIf { link == null && it.isNotBlank() }?.planUnits(), old?.contribution ?: 0L,
            old?.frequency ?: Frequency.MONTHLY, old?.interval ?: 1,
            investment, date.takeIf { it.isNotBlank() }?.planDate()?.toEpochDay(), link, old?.firstDepositDay))
    }, remove = if (old == null) null else ({ model.remove(old) })) {
        PlanField("Goal name", name, KeyboardType.Text) { name = it }
        PlanField("Target (NZD)", target) { target = it }
        Text("Progress source · linking replaces manual progress with the full asset balance.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(link == null, { link = null }, { Text("Manual") })
            assets.forEach { (id, label) -> FilterChip(link == id, { link = id }, { Text(label) }) }
        }
        if (link == null) PlanField("Saved (NZD, blank if unknown)", saved) { saved = it }
        PlanField("Target date (optional YYYY-MM-DD)", date, KeyboardType.Text) { date = it }
        Text("Goal type")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!investment, { investment = false }, { Text("Cash") })
            FilterChip(investment, { investment = true }, { Text("Investment") })
        }
    }
}
