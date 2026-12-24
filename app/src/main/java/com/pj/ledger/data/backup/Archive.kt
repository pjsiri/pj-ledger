package com.pj.ledger.data.backup

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.RecurringIncome
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

internal val archiveJson = Json { encodeDefaults = true }
internal val primaryKeys = mapOf(
    "jobs" to "id",
    "payroll" to "id",
    "leave" to "id",
    "cadences" to "id",
    "income" to "id",
    "categories" to "name",
    "expenses" to "id",
    "allocations" to "id",
    "debts" to "id",
    "assets" to "id",
    "history" to "month",
    "goals" to "id",
    "scenarios" to "id",
    "deposits" to "id"
)

/** Schema of a complete snapshot. All collections required, even when empty. */
@Serializable
internal data class Archive(
    val version: Int,
    val jobs: List<Employment>,
    val payroll: List<PayrollSettings>,
    val leave: List<LeaveGrant>,
    val cadences: List<LeaveCadence>,
    val income: List<IncomeEntity>,
    val categories: List<ExpenseCategory>,
    val expenses: List<Expense>,
    val allocations: List<AllocationPlan>,
    val debts: List<Debt>,
    val assets: List<Asset>,
    val history: List<WorthSnapshot>,
    val goals: List<Goal>,
    val scenarios: List<Scenario>,
    val deposits: List<GoalDeposit> = emptyList()
) {
    fun document() = archiveJson.encodeToJsonElement(this).jsonObject
    fun bytes() = archiveJson.encodeToString(serializer(), this).encodeToByteArray()

    fun validated(): Archive {
        require(version == 3)
        val doc = document()
        for ((table, key) in primaryKeys) {
            val rows = doc.getValue(table).jsonArray
            val keys = rows.map { it.jsonObject.getValue(key).jsonPrimitive.content }
            require(keys.all { it.isNotBlank() } && keys.distinct().size == rows.size)
        }
        jobs.forEach { it.totalCompensation(leave, aucklandToday()).yearlyCents() }
        require(categories.all { it.name.isNotBlank() })
        require(payroll.size <= 1 && allocations.size <= 1)
        require(jobs.sortedBy { it.start }.zipWithNext().all { (a, b) -> a.end != null && a.end < b.start })
        val today = aucklandToday()
        require(leave.all { LocalDate.parse(it.earned) <= today && (it.paidDate == null || LocalDate.parse(it.paidDate) <= today) })
        fun day(value: Long) = LocalDate.ofEpochDay(value).also { require(it.year in 1..9999) }
        val other = income.map { row ->
            RecurringIncome(row.id, row.name, row.cents, row.frequency, row.status, row.interval,
                row.startDay?.let(::day), row.endDay?.let(::day), row.notes)
        }
        expenses.forEach { it.startDay?.let(::day); it.endDay?.let(::day) }
        debts.forEach { day(it.firstDue); it.expiry?.let(::day) }
        goals.forEach { it.targetDay?.let(::day); it.firstDepositDay?.let(::day) }
        deposits.forEach {
            day(it.dueDay)
            require(day(it.recordedDay) <= today)
        }
        fun links(ids: List<String>, valid: List<String>) {
            require(ids.distinct().size == ids.size && valid.toSet().containsAll(ids))
        }
        links(debts.mapNotNull { it.expenseId }, expenses.map { it.id })
        links(assets.mapNotNull { it.mortgageId }, debts.filter { it.kind == DebtKind.MORTGAGE }.map { it.id })
        links(goals.mapNotNull { it.assetId }, assets.map { it.id })
        history.forEach {
            require(YearMonth.parse(it.month).year in 1..9999 && it.assets >= 0 && it.liabilities >= 0)
            it.net()
        }
        scenarios.forEach {
            day(it.effectiveDay)
            require(it.name.isNotBlank() && (it.value == null) == (it.change.field == null))
            require((it.value ?: 0) in 0..99_999_999_999_999L)
            if (it.change == Change.RATE || it.change == Change.KIWISAVER) require(requireNotNull(it.value) <= 10000)
        }
        val settings = payroll.singleOrNull()
        PayrollRules.on(today)?.let { if (settings != null) require(settings.employeeBps in it.employeeRates) }
        NetWorth(assets, debts, settings?.loanBalance)
        val records = EmploymentRecords(jobs, settings, leave, cadences)
        OverviewInputs(records, other, plannedExpenses(expenses, debts), allocations.singleOrNull(), goals)
            .outlook(today).first().unallocated?.yearlyCents()
        return this
    }

    companion object {
        fun empty() = Archive(
            version = 3, jobs = emptyList(), payroll = emptyList(), leave = emptyList(),
            cadences = emptyList(), income = emptyList(), categories = emptyList(),
            expenses = emptyList(), allocations = emptyList(), debts = emptyList(),
            assets = emptyList(), history = emptyList(), goals = emptyList(), scenarios = emptyList()
        )

        fun decode(bytes: ByteArray): Archive {
            val doc = archiveJson.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)).jsonObject
            val snapshot = archiveJson.decodeFromJsonElement(serializer(), doc)
            if (snapshot.version == 1) {
                require("deposits" !in doc && snapshot.goals.none { it.firstDepositDay != null })
            } else require("deposits" in doc)
            if (snapshot.version in 1..2) return snapshot.copy(version = 3).validated()
            return snapshot.validated()
        }
    }
}
