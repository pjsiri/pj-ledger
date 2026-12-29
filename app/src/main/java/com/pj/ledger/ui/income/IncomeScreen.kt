package com.pj.ledger.ui.income

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.ui.components.*
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import com.pj.ledger.domain.model.Frequency
import com.pj.ledger.domain.model.IncomeStatus

@Composable
fun IncomeScreen(tab: Int, selectTab: (Int) -> Unit) {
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
    Switcher(listOf("Pay", "Career", "Non-taxable", "DIL"), tab, listOf(1f, 1.2f, 1.8f, 1f), selectTab)
    when (tab) {
        0 -> Pay(state, model::open)
        1 -> History(state, model::open)
        2 -> Other(state, model::open)
        3 -> Leave(state, model::open)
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
    LedgerMetric(label, cents)
}

@Composable
private fun Action(label: String, click: () -> Unit) {
    OutlinedButton(onClick = click, enabled = !LocalAmountsHidden.current) { Text(label) }
}

@Composable
private fun Pay(state: IncomeState, open: (IncomeEditor) -> Unit) {
    val rules = state.rules
    val hidden = LocalAmountsHidden.current
    state.current?.let { role ->
        val total = role.totalCompensation(state.employment.grants, state.today).yearlyCents()
        val allowance = AnnualRate.of(role.allowance, role.frequency, role.interval).yearlyCents()
        Hero {
            Text(if (role.estimated) "Annual compensation · estimated" else "Annual compensation")
            Amount(total, MaterialTheme.typography.displaySmall)
            if (!hidden) state.employment.jobs.filter { it.start < role.start }.maxByOrNull { it.start }?.let { prior ->
                growth(total, prior.totalCompensation(state.employment.grants, state.today).yearlyCents())?.let {
                    Text("$it vs previous role" + if (prior.estimated) " (estimated)" else "")
                }
            }
            HorizontalDivider(color = LocalContentColor.current.copy(alpha = .25f))
            Metric("Base salary", role.salary)
            Metric("On-call allowance", allowance)
            if (!hidden && role.extras > 0) Metric("Other taxable", role.extras)
            role.overtimeCents()?.let { Metric("Overtime", it) }
            role.paidLeave(state.employment.grants, state.today)?.let { Metric("Paid leave · this role", it) }
            AllocationBar(listOf(role.salary, allowance, total - role.salary - allowance))
        }
    }
    CardBlock("Estimated total net income") {
        var period by rememberSaveable { mutableIntStateOf(1) }
        Switcher(listOf("Fortnight", "Month", "Year"), period) { period = it }
        val employment = state.pay?.let { AnnualRate.of(it.takeHome, Frequency.YEARLY) }
        fun AnnualRate.at(index: Int) = when (index) {
            0 -> fortnightlyCents()
            1 -> monthlyCents()
            else -> yearlyCents()
        }
        val periods = listOf("Fortnightly average", "Monthly average", "Annual estimate")
        Stat(periods[period], state.net?.at(period))
        Metric("Employment take-home", employment?.at(period))
        Metric("Confirmed non-taxable", state.confirmed?.at(period))
        Disclosure("Other periods") {
            periods.forEachIndexed { index, label ->
                if (index != period) {
                    Text(label, style = MaterialTheme.typography.titleSmall)
                    Metric("Employment take-home", employment?.at(index))
                    Metric("Confirmed non-taxable", state.confirmed?.at(index))
                    Metric("Net income", state.net?.at(index))
                }
            }
        }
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
        var expanded by rememberSaveable { mutableStateOf(false) }
        DetailCard("Where your pay goes · annual", "Allocation and payroll breakdown") {
            if (!hidden && pay.takeHome >= 0) AllocationRing(listOf("Employment take-home" to pay.takeHome,
                "PAYE income tax" to pay.tax, "ACC" to pay.levy, "KiwiSaver" to pay.employee,
                "Student loan" to pay.compulsory, "Additional repayments" to pay.additional))
            TextButton({ expanded = !expanded }) { Text(if (expanded) "Hide payroll breakdown" else "View payroll breakdown ›") }
        }
        if (expanded || pay.takeHome < 0) CardBlock("Annual pay estimate") {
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
                "Uses annual thresholds. Actual payslips may vary. Rules from ${rules?.start?.displayDate()} to ${rules?.end?.displayDate()}.")
        }
    }
}

@Composable
private fun History(state: IncomeState, open: (IncomeEditor) -> Unit) {
    val jobs = state.employment.jobs
    val current = state.current
    var menu by remember { mutableStateOf(false) }
    if (!LocalAmountsHidden.current && jobs.isNotEmpty()) {
        current?.let {
            Stat(if (it.estimated) "Current annual compensation · estimate" else "Current annual compensation",
                it.totalCompensation(state.employment.grants, state.today).yearlyCents())
        }
        CardBlock("Compensation journey") {
            var gross by rememberSaveable { mutableStateOf(true) }
            var monthly by rememberSaveable { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Switcher(listOf("Year", "Month"), if (monthly) 1 else 0) { monthly = it == 1 } }
                Box(Modifier.weight(1f)) { Switcher(listOf("Base", "Total"), if (gross) 1 else 0) { gross = it == 1 } }
            }
            EmploymentChart(jobs, gross, state.month, monthly, state.employment.grants, state.today)
        }
        CareerStats(state)
    }
    Text("Employment timeline", style = MaterialTheme.typography.titleMedium)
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
    EmploymentTimeline(state, open)
}

@Composable
internal fun EmploymentTimeline(state: IncomeState, open: (IncomeEditor) -> Unit) {
    val jobs = state.employment.jobs
    val current = state.current
    if (jobs.isEmpty()) {
        EmptyHint("No employment history", "Add your current role first. Earlier roles can be added later.")
        return
    }
    val hidden = LocalAmountsHidden.current
    LedgerCard {
        Column {
            for (i in jobs.indices.reversed()) {
                val role = jobs[i]
                val prior = jobs.getOrNull(i - 1)

                val event = when {
                    prior == null -> "First record"
                    prior.employer != role.employer -> "New employer"
                    prior.title != role.title -> "Role change"
                    role.salary > prior.salary -> "Base pay rise"
                    else -> "Pay update"
                }
                val status = when {
                    role.active(state.month) -> "Current"
                    role.start > state.month -> "Upcoming"
                    else -> "Past"
                }
                key(role.id) {
                    var expanded by rememberSaveable { mutableStateOf(false) }
                    val colors = MaterialTheme.colorScheme
                    val marker = if (role == current) colors.secondary else colors.primary
                    val start = YearMonth.parse(role.start)
                    val placeholder = role.title.isPlaceholderTitle()
                    Column(Modifier.fillMaxWidth().drawBehind {
                        val dot = Offset(6.dp.toPx(), 5.dp.toPx() + 9.sp.toPx())
                        val top = if (i == jobs.lastIndex) dot else Offset(dot.x, 0f)
                        val bottom = if (i == 0) dot else Offset(dot.x, size.height)
                        drawLine(colors.outlineVariant, top, bottom, 1.5.dp.toPx())
                        drawCircle(colors.surface, 6.dp.toPx(), dot)
                        drawCircle(marker, 4.dp.toPx(), dot)
                    }.padding(start = 22.dp)) {
                        Column(Modifier.fillMaxWidth().semantics {
                            stateDescription = if (expanded) "Expanded" else "Collapsed"
                        }.clickable { expanded = !expanded }.padding(vertical = 5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(role.start.displayMonth() + if (placeholder) "" else "  /  ${role.employer}",
                                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant)
                                if (status != "Past") Text(status.uppercase(), color = marker,
                                    style = MaterialTheme.typography.labelSmall)
                                Text(if (expanded) " −" else " +", color = colors.onSurfaceVariant)
                            }
                            Text(if (placeholder) role.employer else role.title, style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Amount(role.totalCompensation(state.employment.grants, state.today).yearlyCents(),
                                    MaterialTheme.typography.titleMedium)
                                if (role.estimated && !hidden) Text("Annualised estimate", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (expanded) {
                            Text("$status · ${role.start.displayMonth()} – ${role.end?.displayMonth() ?: "open"}" + if (hidden) "" else " · $event",
                                style = MaterialTheme.typography.bodySmall)
                            if (role.estimated && !hidden) role.weeklyHours?.let { Text("$it hours/week") }
                            Metric("Annual base", role.salary)
                            if (role.allowance > 0) Metric("Annual on-call", AnnualRate.of(role.allowance, role.frequency, role.interval).yearlyCents())
                            Metric("Overtime · 1.5×", role.overtimeCents())
                            Metric("Days in lieu · paid cash-out", role.paidLeave(state.employment.grants, state.today))
                            if (role.extras > 0) Metric("Other taxable pay", role.extras)
                            val grants = state.employment.grants.filter { role.active(it.earned.take(7)) }
                            if (!LocalAmountsHidden.current && grants.isNotEmpty()) {
                                Text("Days in lieu · " + grants.sumOf { it.remaining().toLong() } + " available")
                                grants.forEach { grant ->
                                    TextButton({ open(IncomeEditor.grant(grant, role)) }) {
                                        Text(grant.reason + " · " + LocalDate.parse(grant.earned).displayDate() + if (grant.approved) " · Edit" else " · Pending")
                                    }
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Action("Edit") { open(IncomeEditor.job(role)) }
                                if (role.start <= state.month) Action("Add days in lieu") { open(IncomeEditor.grant(role = role)) }
                            }
                        }
                        val gapStart = prior?.end?.let { YearMonth.parse(it).plusMonths(1) }
                        if (gapStart != null && gapStart < start) {
                            val gapEnd = start.minusMonths(1)
                            val range = if (gapStart == gapEnd) gapStart.displayMonth()
                                else "${gapStart.displayMonth()} – ${gapEnd.displayMonth()}"
                            Text("Employment gap · $range", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        Text("Cash-outs come from Days in lieu for each role’s latest tax year. Unpaid days are excluded.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Other(state: IncomeState, open: (IncomeEditor) -> Unit) {
    AddEntryButton("Add non-taxable income", enabled = !LocalAmountsHidden.current) { open(IncomeEditor.other()) }
    LedgerCard {
        for ((label, rate) in listOf("Confirmed" to state.confirmed, "Including active proposals" to state.potential)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            MetricPair(
                first = { Stat("Monthly average", rate?.monthlyCents(), it) },
                second = { Stat("Annual", rate?.yearlyCents(), it) }
            )
            if (rate == null) Text("Incomplete · missing payment amount.")
            HorizontalDivider()
        }
        Disclosure("Planning assumptions", "Proposals excluded from confirmed take-home pay.") {
            Text("Tax status is a planning assumption. Only entries active today count. Monthly averages use annual amounts divided by 12.")
        }
    }
    if (state.other.isNotEmpty()) LedgerCard {
        state.other.forEachIndexed { index, record ->
            if (index > 0) HorizontalDivider()
            val cadence = if (record.interval == 1) record.frequency.name.lowercase().replaceFirstChar { it.uppercase() }
                else "Every ${record.interval} " + when (record.frequency) {
                    Frequency.WEEKLY -> "weeks"
                    Frequency.FORTNIGHTLY -> "fortnights"
                    Frequency.MONTHLY -> "months"
                    Frequency.QUARTERLY -> "quarters"
                    Frequency.YEARLY -> "years"
                }
            val confirmed = record.status == IncomeStatus.CONFIRMED
            val status = if (confirmed) "Confirmed" else "Proposed"
            key(record.id) {
                Disclosure(record.name, "$status · $cadence" + if (record.isActiveOn(state.today)) "" else " · outside dates",
                    trailing = { Amount(record.cents, MaterialTheme.typography.titleSmall.copy(
                        color = if (confirmed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)) }) {
                    Action("Edit entry") { open(IncomeEditor.other(record)) }
                }
            }
        }
    }
}

@Composable
private fun Leave(state: IncomeState, open: (IncomeEditor) -> Unit) {
    if (LocalAmountsHidden.current) {
        Text("Show amounts to review leave balances and projections.")
        return
    }
    val settings = state.choices ?: PayrollSettings()
    val grants = state.employment.grants
    val days = grants.sumOf { it.remaining().toLong() }
    val eligibleDays = grants.filter { !LocalDate.parse(it.earned).plusMonths(settings.eligibilityMonths.toLong()).isAfter(state.today) }
        .sumOf { it.remaining().toLong() }
    val value = try {
        leaveValue(state.current?.salary, settings.dailyOverride, days)
    } catch (_: ArithmeticException) {
        null
    }
    Hero {
        MetricPair(first = { modifier ->
            Column(modifier) {
                Text("Available days")
                Text(days.toString(), style = MaterialTheme.typography.headlineSmall)
            }
        }, second = { Stat("Potential gross cash-out", value, it) })
        HorizontalDivider(color = LocalContentColor.current.copy(alpha = .25f))
        Row(Modifier.fillMaxWidth()) {
            val counts = listOf(
                "Approved" to grants.filter { it.approved }.sumOf { it.days.toLong() },
                "Taken" to grants.sumOf { it.taken.toLong() },
                "Paid" to grants.sumOf { it.paidDays.toLong() }
            )
            counts.forEach { (label, count) ->
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodySmall)
                    Text(count.toString(), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (value == null) Text("Check your salary and daily override.")
    }
    CardBlock("Cash-out eligibility") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("$eligibleDays eligible", color = MaterialTheme.colorScheme.secondary)
            Text("${days - eligibleDays} pending eligibility")
        }
        grants.filter { it.remaining() > 0 }.map { LocalDate.parse(it.earned).plusMonths(settings.eligibilityMonths.toLong()) }
            .filter { it > state.today }.minOrNull()?.let { Text("Next eligibility · ${it.displayDate()}") }
        Text("Potential cash-out requires approval and is excluded from confirmed pay.", style = MaterialTheme.typography.bodySmall)
        state.rules?.let { rules ->
            Action("Payroll assumptions") { open(IncomeEditor.payroll(settings, rules)) }
        }
    }
    AddEntryButton("Record leave") { open(IncomeEditor.grant()) }
    if (grants.isNotEmpty()) LedgerCard(title = "Leave records") {
        grants.forEachIndexed { index, grant ->
            if (index > 0) HorizontalDivider()
            val earned = LocalDate.parse(grant.earned)
            val eligible = earned.plusMonths(settings.eligibilityMonths.toLong())
            key(grant.id) {
                Disclosure(grant.reason, earned.displayDate() + " · " +
                    if (grant.approved) "${grant.remaining()} available" else "${grant.days} awaiting approval") {
                    state.employment.jobs.singleOrNull { it.active(grant.earned.take(7)) }?.let {
                        Text(it.employer + " · " + it.title)
                    }
                    Text(if (grant.approved) "Approved" else "Pending approval")
                    Text("${grant.days} earned · ${grant.taken} taken · ${grant.paidDays} paid")
                    if (grant.remaining() > 0) Text("Eligible from ${eligible.displayDate()} subject to approval")
                    grant.paidCents?.let { Metric("Confirmed cash-out · ${LocalDate.parse(grant.paidDate).displayDate()}", it) }
                    Action("Edit leave") { open(IncomeEditor.grant(grant)) }
                }
            }
        }
    }
    CardBlock("Projections · hypothetical") {
        Action("Add projection") { open(IncomeEditor.cadence()) }
        for (plan in state.employment.cadences) key(plan.id) {
            HorizontalDivider()
            Disclosure(plan.reason, "${plan.days} days every ${plan.weeks} weeks") {
                val annual = (plan.days.toBigDecimal() * 52.toBigDecimal())
                    .divide(plan.weeks.toBigDecimal(), 2, RoundingMode.HALF_EVEN)
                Text("$annual days/year on average")
                Action("Edit projection") { open(IncomeEditor.cadence(plan)) }
            }
        }
    }
}
