package com.pj.ledger.ui.income

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.ui.components.*
import java.math.RoundingMode
import java.time.LocalDate

@Composable
fun IncomeScreen() {
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<IncomeViewModel> {
        IncomeViewModel(app.employmentRepository, app.incomeRepository)
    }
    val result by model.state.collectAsStateWithLifecycle()
    val form by model.editor.collectAsStateWithLifecycle()
    val state = result?.getOrNull()
    if (state == null) {
        Text(if (result == null) "Loading income…" else "Income unavailable. Check storage and reopen Income.")
        return
    }
    val hidden = LocalAmountsHidden.current
    if (hidden) Text("Amounts hidden. Use the eye button to edit income.")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Pay", "Employment", "Non-taxable", "Days in lieu").forEachIndexed { i, label ->
            FilterChip(tab == i, { tab = i }, { Text(label) })
        }
    }
    Column(
        Modifier.fillMaxWidth().pointerInput(Unit) {
            val threshold = 56.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var dx = 0f
                var dy = 0f
                var draggedByChild = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val delta = change.position - change.previousPosition
                    dx += delta.x
                    dy += delta.y
                    val moved = abs(dx) > viewConfiguration.touchSlop || abs(dy) > viewConfiguration.touchSlop
                    if (moved && change.pressed && change.isConsumed) draggedByChild = true
                    if (!change.pressed) {
                        if (!draggedByChild && abs(dx) > threshold && abs(dx) > abs(dy) * 1.5f) {
                            val next = if (dx < 0) tab + 1 else tab - 1
                            if (next in 0..3) tab = next
                        }
                        break
                    }
                }
            }
        }
    ) {
        when (tab) {
            0 -> Pay(state, model::open)
            1 -> History(state, model::open)
            2 -> Other(state, model::open)
            3 -> Leave(state, model::open)
        }
    }
    if (!hidden) form?.let { draft ->
        key(draft) { EditorDialog(draft, { model.editor.value = null }) { model.submit(draft, it) } }
    }
}

@Composable
private fun CardBlock(title: String, content: @Composable ColumnScope.() -> Unit) {
    LedgerCard(title = title, content = content)
}

@Composable
private fun Metric(label: String, cents: Long?) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Amount(cents, MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Action(label: String, click: () -> Unit) {
    OutlinedButton(onClick = click, enabled = !LocalAmountsHidden.current) { Text(label) }
}

@Composable
private fun Pay(state: IncomeState, open: (IncomeEditor) -> Unit) {
    val rules = state.rules
    CardBlock("Estimated total net income") {
        Metric("Monthly average · NZD", state.net?.monthlyCents())
        Metric("Annual", state.net?.yearlyCents())
        Metric("Employment take-home · monthly average", state.pay?.let {
            AnnualRate.of(it.takeHome, com.pj.ledger.domain.model.Frequency.YEARLY).monthlyCents()
        })
        Metric("Confirmed non-taxable · monthly average", state.confirmed?.monthlyCents())
        Metric("Confirmed non-taxable included annually", state.confirmed?.yearlyCents())
        if (state.confirmed == null) Text("Incomplete · enter missing confirmed amounts.")
        if (state.current == null) {
            Text("No employment record covers the current month.")
            AddEntryButton("Add employment", enabled = !LocalAmountsHidden.current) { open(IncomeEditor.job()) }
        }
        if (rules == null) Text("Payroll rules unavailable for this tax year.")
        else {
            if (state.choices == null) Text("Review deductions to calculate take-home pay.")
            Action("Payroll assumptions") { open(IncomeEditor.payroll(state.choices ?: PayrollSettings(), rules)) }
        }
    }
    state.pay?.let { pay ->
        CardBlock("Annual pay estimate") {
            Metric(if ((state.current?.allowance ?: 0L) > 0) "Regular gross including on-call" else "Base salary", pay.regular)
            state.current?.overtimeCents()?.let { Metric("Overtime · 1.5×", it) }
            Metric("Other taxable pay", state.current?.extras)
            Metric("Paid leave cash-outs this tax year", pay.cashOut)
            Metric("Total taxable pay", pay.taxable)
            HorizontalDivider()
            Metric("Income tax", pay.tax)
            Metric("ACC earners’ levy", pay.levy)
            Metric("Employee KiwiSaver", pay.employee)
            Metric("Student loan", pay.compulsory)
            Metric("Additional repayments", pay.additional)
            HorizontalDivider()
            Metric("Employment take-home", pay.takeHome)
            Metric("Employer KiwiSaver before ESCT · separate", pay.employer)
            Text("Current annual rates · one NZ main job, ordinary liable pay, no tax credits. " +
                "Uses annual thresholds. Actual payslips may vary. Rules from ${rules?.start} to ${rules?.end}.")
        }
    }
}

@Composable
private fun History(state: IncomeState, open: (IncomeEditor) -> Unit) {
    val jobs = state.employment.jobs
    val current = state.current
    var menu by remember { mutableStateOf(false) }
    Box {
        AddEntryButton("Add employment", enabled = !LocalAmountsHidden.current) {
            if (current == null) open(IncomeEditor.job()) else menu = true
        }
        if (current != null && !LocalAmountsHidden.current) {
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("New role") }, { menu = false; open(IncomeEditor.job()) })
                DropdownMenuItem({ Text("New compensation") }, {
                    menu = false
                    open(IncomeEditor.job(current, true))
                })
            }
        }
    }
    if (jobs.isEmpty()) EmptyHint("No employment history", "Add your current role first. Earlier roles can be added later.")
    else CardBlock("Employment history") {
        var gross by rememberSaveable { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!gross, { gross = false }, { Text("Base") })
            FilterChip(gross, { gross = true }, { Text("Total comp") })
        }
        if (!LocalAmountsHidden.current) EmploymentChart(jobs, gross, state.month, grants = state.employment.grants, today = state.today)
        else Text("Chart hidden")
    }
    if (jobs.isNotEmpty()) Text("Cash-outs come from Days in lieu for each role’s latest tax year. Unpaid days are excluded.",
        style = MaterialTheme.typography.bodySmall)
    for (role in jobs.asReversed()) {
        val status = when {
            role.active(state.month) -> "Current"
            role.start > state.month -> "Upcoming"
            else -> "Past"
        }
        CardBlock(if (role.title.isPlaceholderTitle()) role.employer else role.title + " · " + role.employer) {
            Text("$status · ${role.start} – ${role.end ?: "open"}")
            Metric("Annual base", role.salary)
            if (role.allowance > 0) Metric("Annual on-call", AnnualRate.of(role.allowance, role.frequency, role.interval).yearlyCents())
            Metric("Overtime · 1.5×", role.overtimeCents())
            Metric("Days in lieu · paid cash-out", role.paidLeave(state.employment.grants, state.today))
            if (role.extras > 0) Metric("Other taxable pay", role.extras)
            Metric("Total comp", role.totalCompensation(state.employment.grants, state.today).yearlyCents())
            val grants = state.employment.grants.filter { role.active(it.earned.take(7)) }
            if (!LocalAmountsHidden.current && grants.isNotEmpty()) {
                Text("Days in lieu · " + grants.sumOf { it.remaining().toLong() } + " available")
                grants.forEach { grant ->
                    TextButton({ open(IncomeEditor.grant(grant, role)) }) {
                        Text(grant.reason + " · " + grant.earned + if (grant.approved) " · Edit" else " · Pending")
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("Edit") { open(IncomeEditor.job(role)) }
                if (role.start <= state.month) Action("Add days in lieu") { open(IncomeEditor.grant(role = role)) }
            }
        }
    }
}

@Composable
private fun Other(state: IncomeState, open: (IncomeEditor) -> Unit) {
    AddEntryButton("Add non-taxable income", enabled = !LocalAmountsHidden.current) { open(IncomeEditor.other()) }
    CardBlock("Non-taxable planning assumptions") {
        Metric("Confirmed · annual", state.confirmed?.yearlyCents())
        Metric("Confirmed · monthly average", state.confirmed?.monthlyCents())
        Metric("Including active proposals · annual", state.potential?.yearlyCents())
        Metric("Including active proposals · monthly average", state.potential?.monthlyCents())
        if (state.potential == null) Text("Incomplete · missing payment amount.")
    }
    for (record in state.other) {
        CardBlock(record.name) {
            Text(record.status.name + if (record.isActiveOn(state.today)) "" else " · outside dates")
            Metric("Every ${record.interval} × ${record.frequency.name.lowercase()}", record.cents)
            Action("Edit entry") { open(IncomeEditor.other(record)) }
        }
    }
}

@Composable
private fun Leave(state: IncomeState, open: (IncomeEditor) -> Unit) {
    val settings = state.choices ?: PayrollSettings()
    val grants = state.employment.grants
    val days = grants.sumOf { it.remaining().toLong() }
    CardBlock("Approved balance · $days days") {
        val value = try {
            leaveValue(state.current?.salary, settings.dailyOverride, days)
        } catch (_: ArithmeticException) {
            null
        }
        Metric("Potential gross value · excluded from pay", value)
        if (value == null) Text("Check your current salary, leave balance and daily override.")
        Text("Daily value uses base salary ÷ 260 unless overridden. Cash-out after ${settings.eligibilityMonths} months requires approval.")
        state.rules?.let { rules ->
            Action("Payroll assumptions") { open(IncomeEditor.payroll(settings, rules)) }
        }
        AddEntryButton("Record leave", enabled = !LocalAmountsHidden.current) { open(IncomeEditor.grant()) }
        AddEntryButton("Add projection", enabled = !LocalAmountsHidden.current) { open(IncomeEditor.cadence()) }
    }
    for (grant in grants) {
        val eligible = LocalDate.parse(grant.earned).plusMonths(settings.eligibilityMonths.toLong())
        CardBlock(grant.reason) {
            state.employment.jobs.singleOrNull { it.active(grant.earned.take(7)) }?.let {
                Text(it.employer + " · " + it.title, style = MaterialTheme.typography.bodyMedium)
            }
            Text("${grant.earned} · " + if (grant.approved) "Approved" else "Pending")
            Text("${grant.days} earned · ${grant.taken} taken · ${grant.paidDays} paid · ${grant.remaining()} available")
            if (grant.remaining() > 0) Text("Eligible from $eligible subject to approval")
            grant.paidCents?.let { Metric("Confirmed cash-out · ${grant.paidDate}", it) }
            Action("Edit leave") { open(IncomeEditor.grant(grant)) }
        }
    }
    for (plan in state.employment.cadences) {
        CardBlock(plan.reason + " · projection") {
            val annual = (plan.days.toBigDecimal() * 52.toBigDecimal())
                .divide(plan.weeks.toBigDecimal(), 2, RoundingMode.HALF_EVEN)
            Text("${plan.days} days every ${plan.weeks} weeks · $annual days/year on average")
            Action("Edit projection") { open(IncomeEditor.cadence(plan)) }
        }
    }
}
