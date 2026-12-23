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
import com.pj.ledger.data.local.entity.Goal
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.ui.components.*
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.*

internal class GoalsViewModel(app: LedgerApplication) : ViewModel() {
    private val repo = app.overviewRepository
    val records = combine(repo.targets, app.worthRepository.records) { goals, worth -> goals to worth.current }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    suspend fun save(goal: Goal) = repo.save(goal)
    suspend fun remove(goal: Goal) = repo.remove(goal)
}

@Composable
fun GoalsScreen(summary: Boolean = false) {
    if (LocalAmountsHidden.current) {
        Text("Savings goals hidden")
        return
    }
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<GoalsViewModel> { GoalsViewModel(app) }
    val state by model.records.collectAsStateWithLifecycle()
    val (goals, worth) = state ?: return
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Text("Savings goals", style = MaterialTheme.typography.titleMedium)
    if (!summary) {
        Text("Contributions start one interval from today for estimates. They stay in the plan until edited and never change balances.")
        Button({ editing = "" }) { Text("Add goal") }
    }
    if (goals.isEmpty()) Text("Set a target in More → Goals.")
    for (goal in if (summary) goals.take(3) else goals) {
        val row = GoalProgress(goal, worth, aucklandToday())
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(goal.name, style = MaterialTheme.typography.titleMedium)
                Text((row.balance?.let(::formatNzd) ?: "Unknown") + " of " + formatNzd(goal.target))
                row.percent?.let { pct ->
                    LinearProgressIndicator(progress = { (pct.toFloat() / 100).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text("$pct% · " + if (row.remaining == 0L) "Reached" else formatNzd(requireNotNull(row.remaining)) + " left")
                }
                if (goal.assetId != null) Text(row.asset?.let { it.name + if (it.estimated) " · estimated" else "" }
                    ?: "Linked asset outside current net worth")
                if (!summary) {
                    Text((if (goal.investment) "Investment" else "Cash") + " · " + formatNzd(goal.contribution) +
                        " · " + if (goal.interval == 1) goal.frequency.name.lowercase() else
                            "every " + goal.interval + " " + goal.frequency.name.lowercase() + " periods")
                    goal.targetDay?.let { Text("Target date · " + LocalDate.ofEpochDay(it)) }
                    if (row.remaining != 0L) Text("Estimated completion · " + (row.completion ?: "Unavailable"))
                    TextButton({ editing = goal.id }) { Text("Edit goal") }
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

@Composable
private fun GoalEditor(model: GoalsViewModel, old: Goal?, assets: Map<String, String>, close: () -> Unit) {
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var target by remember { mutableStateOf(old?.target.decimalText()) }
    var saved by remember { mutableStateOf(old?.saved.decimalText()) }
    var link by remember { mutableStateOf(old?.assetId) }
    var amount by remember { mutableStateOf((old?.contribution ?: 0L).decimalText()) }
    var frequency by remember { mutableStateOf(old?.frequency ?: Frequency.MONTHLY) }
    var interval by remember { mutableStateOf((old?.interval ?: 1).toString()) }
    var investment by remember { mutableStateOf(old?.investment ?: false) }
    var date by remember { mutableStateOf(old?.targetDay?.let { LocalDate.ofEpochDay(it).toString() }.orEmpty()) }
    PlanEditor(if (old == null) "New goal" else "Edit goal", close, save = {
        require(name.isNotBlank()) { "Enter a goal name." }
        val total = target.planUnits()
        require(total > 0) { "Target must be positive." }
        val step = requireNotNull(interval.toIntOrNull()?.takeIf { it in 1..1200 }) { "Use an interval of 1 to 1200." }
        require(link == null || assets.containsKey(link)) { "Select a current asset or manual progress." }
        model.save(Goal(old?.id ?: UUID.randomUUID().toString(), name.trim(), total,
            saved.takeIf { link == null && it.isNotBlank() }?.planUnits(), amount.planUnits(), frequency, step,
            investment, date.takeIf { it.isNotBlank() }?.planDate()?.toEpochDay(), link))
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
        Text("Contributions count toward your Overview target. Higher goal totals raise the allocation.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!investment, { investment = false }, { Text("Cash") })
            FilterChip(investment, { investment = true }, { Text("Investment") })
        }
        PlanField("Contribution (NZD)", amount) { amount = it }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Frequency.entries.forEach { f -> FilterChip(f == frequency, { frequency = f }, { Text(f.name.lowercase()) }) }
        }
        PlanField("Every N periods", interval, KeyboardType.Number) { interval = it }
    }
}
