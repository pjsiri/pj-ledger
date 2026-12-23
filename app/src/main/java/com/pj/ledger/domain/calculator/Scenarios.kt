package com.pj.ledger.domain.calculator

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.domain.model.IncomeStatus
import java.math.RoundingMode.HALF_EVEN
import java.time.LocalDate
import java.time.YearMonth

data class Comparison(val baseline: Projection, val proposed: Projection, val applied: Int)

class Projection(
    val flow: CashFlow,
    val debts: List<Debt>,
    val assets: List<Asset>
) {
    private val jobs = flow.income.employment
    private val student = jobs.settings?.loanBalance
    val remaining = debts.fold(student ?: 0L) { sum, debt -> Math.addExact(sum, debt.balance) }
    val kiwi = assets.filter { it.kind == AssetKind.KIWISAVER }.let { rows ->
        if (rows.isEmpty() || rows.any { it.cents == null }) null
        else rows.fold(0L) { sum, row -> Math.addExact(sum, requireNotNull(row.cents)) }
    }
    val payoff = buildMap {
        val date = flow.income.today
        if (student != null) put("student", if (student == 0L) "Cleared" else
            jobs.studentProjection(date)?.payoff?.toString() ?: "Unavailable")
        debts.forEach { debt ->
            val plan = debt.project()
            put(debt.id, when {
                debt.balance == 0L -> "Cleared"
                plan.stop == ProjectionStop.INSUFFICIENT -> "Payment too low"
                else -> plan.payoff?.toString() ?: "Beyond horizon"
            })
        }
    }
}

/** Compare run rates on the same Auckland date. Hold recorded principal constant.
 * The next instalment uses the original cadence, skipping earlier due dates.
 */
private fun Debt.atDate(date: LocalDate): Debt {
    val first = LocalDate.ofEpochDay(firstDue)
    if (first >= date) return this
    val months = when (frequency) {
        com.pj.ledger.domain.model.Frequency.MONTHLY -> 1L
        com.pj.ledger.domain.model.Frequency.QUARTERLY -> 3L
        com.pj.ledger.domain.model.Frequency.YEARLY -> 12L
        else -> 0L
    }
    val day = if (months == 0L) {
        val days = if (frequency == com.pj.ledger.domain.model.Frequency.WEEKLY) 7 else 14
        first.plusDays((date.toEpochDay() - firstDue + days - 1) / days * days)
    } else {
        val count = java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(first), YearMonth.from(date)) / months
        first.plusMonths((if (first.plusMonths(count * months) < date) count + 1 else count) * months)
    }
    return copy(firstDue = day.toEpochDay())
}

class ScenarioInputs(val plan: OverviewInputs, val manual: List<Expense>, val worth: NetWorth) {
    fun compare(date: LocalDate, selected: List<Scenario>): Comparison {
        val active = selected.filter { it.effectiveDay <= date.toEpochDay() }.distinct()
        require(active.distinctBy { it.slot }.size == active.size) { "Choose one alternative per change." }
        val baseline = project(date, emptyList())
        return Comparison(baseline, if (active.isEmpty()) baseline else project(date, active), active.size)
    }

    private fun project(date: LocalDate, changes: List<Scenario>): Projection {
        fun one(kind: Change) = changes.singleOrNull { it.change == kind }
        val purchase = one(Change.PURCHASE)?.source
        val deposit = one(Change.WITHDRAW)
        val mortgage = purchase ?: deposit?.source
        val amount = deposit?.value ?: 0L
        if (mortgage != null) {
            require(worth.debts.any { it.id == mortgage && it.proposed && amount in 0..it.balance }) {
                "Choose a proposed mortgage with enough principal."
            }
            require(deposit == null || deposit.source == mortgage) { "Select the same property for both changes." }
        }
        val assets = worth.assets.map { asset ->
            if (deposit == null || asset.id != deposit.kiwiAsset) asset
            else asset.copy(cents = requireNotNull(asset.cents) - amount)
        }
        if (deposit != null) require(worth.assets.any {
                it.id == deposit.kiwiAsset && it.kind == AssetKind.KIWISAVER && (it.cents ?: 0) >= amount && amount > 0
            }) { "Check available KiwiSaver funds." }
        val debts = worth.debts.map { debt ->
            val selected = debt.id == mortgage
            val include = if (debt.proposed && mortgage != null) selected else debt.inPlan
            val mods = changes.filter { it.source == debt.id }
            val rate = mods.find { it.change == Change.RATE }?.value?.toInt()
            debt.copy(balance = if (selected) debt.balance - amount else debt.balance,
                payment = mods.find { it.change == Change.PAYMENT }?.value ?: debt.payment,
                rateBps = rate ?: debt.rateBps, nextRateBps = if (rate == null) debt.nextRateBps else null,
                inPlan = include, expenseId = debt.expenseId.takeIf { include })
        }
        val costs = plannedExpenses(manual, debts)
        val other = plan.other.map { row ->
            if (changes.any { it.change == Change.INCOME && it.source == row.id })
                row.copy(status = IncomeStatus.CONFIRMED) else row
        }
        for (change in changes) {
            val valid = when (change.change) {
                Change.COST -> costs.any { it.id == change.source && it.statusOn(date) == ExpenseStatus.ACTIVE && !it.id.startsWith("debt:") }
                Change.INCOME -> plan.other.any { it.id == change.source && it.status == IncomeStatus.PROPOSED && it.isActiveOn(date) }
                Change.PAYMENT, Change.RATE -> debts.any { it.id == change.source && (!it.proposed || it.inPlan) }
                else -> true
            }
            require(valid) { "Review the linked record or effective date for " + change.name + "." }
        }
        val bills = costs.map { row ->
            val value = changes.find { it.change == Change.COST && it.source == row.id }?.value
            if (value == null) row else row.copy(cents = value)
        }
        val allocation = one(Change.INVEST)?.let {
            requireNotNull(plan.allocations) { "Set contributions in Overview first." }.copy(investments = requireNotNull(it.value))
        } ?: plan.allocations
        val jobs = plan.employment.simulate(date, changes)
        val flow = CashFlow(IncomeState(jobs, other, date), bills.expensePlanOn(date), allocation, plan.goals)
        return Projection(flow, debts.filter { !it.proposed || it.inPlan }.map { it.atDate(date) }, assets)
    }
}

private fun EmploymentRecords.simulate(date: LocalDate, changes: List<Scenario>): EmploymentRecords {
    val salary = changes.find { it.change == Change.RAISE || it.change == Change.SALARY }
    val kiwi = changes.find { it.change == Change.KIWISAVER }?.value?.toInt()
    val clear = changes.any { it.change == Change.STUDENT }
    val leave = changes.filter { it.change == Change.LEAVE }
    if (salary == null && kiwi == null && !clear && leave.isEmpty()) return this
    var choices = requireNotNull(settings) { "Set payroll assumptions in Income first." }
    if (clear) {
        require(choices.loanBalance != null) { "Enter your student balance first." }
        choices = choices.copy(loanBalance = 0, voluntary = 0)
    }
    if (kiwi != null) {
        require(kiwi in PayrollRules.on(date)?.employeeRates.orEmpty()) { "Choose a supported KiwiSaver rate and tax year." }
        choices = choices.copy(employeeBps = kiwi)
    }
    val job = jobs.singleOrNull { it.active(YearMonth.from(date).toString()) }
    if (salary != null || leave.isNotEmpty()) requireNotNull(job) { "No active job on that date." }
    val updated = jobs.map { row ->
        if (row != job || salary == null) row else {
            val value = requireNotNull(salary.value)
            val base = if (salary.change == Change.SALARY) value else
                (row.salary.toBigDecimal() * (10000L + value).toBigDecimal()).movePointLeft(4)
                    .setScale(0, HALF_EVEN).longValueExact()
            row.copy(salary = base)
        }
    }
    val payouts = leave.map { change ->
        val grant = requireNotNull(grants.find { it.id == change.source }) { "Review the selected leave." }
        val day = LocalDate.ofEpochDay(change.effectiveDay)
        val days = grant.remaining()
        require(days > 0 && day >= LocalDate.parse(grant.earned).plusMonths(choices.eligibilityMonths.toLong())) {
            "Select approved leave and an eligible cash-out date."
        }
        val role = updated.singleOrNull { it.active(YearMonth.from(day).toString()) }
        val base = if (salary != null && salary.effectiveDay > change.effectiveDay) job?.salary else role?.salary
        val cents = leaveValue(base, choices.dailyOverride, days.toLong())
        require(cents != null && cents > 0) { "Check daily value on the cash-out date." }
        LeaveGrant(change.id, "Simulation", grant.earned, days, true, paidDays = days,
            paidDate = day.toString(), paidCents = cents)
    }
    return copy(jobs = updated, settings = choices, grants = grants + payouts)
}
