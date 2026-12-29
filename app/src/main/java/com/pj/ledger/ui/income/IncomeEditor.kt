package com.pj.ledger.ui.income

import androidx.compose.runtime.*
import androidx.compose.ui.text.input.KeyboardType
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.*
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

internal val validationMessages = setOf(
    "Choose an earned date within this employment period.",
    "Enter annual overtime hours with up to two decimal places.",
    "Enter a positive hourly rate or salary and contracted weekly hours for overtime.",
    "Enter a non-negative NZD amount with up to 12 digits and two decimal places.",
    "Employment months overlap another record.", "Choose a later month within the previous role.",
    "Earned and paid dates cannot be in the future.", "Check dates, days taken and cash-out details.",
    "The end date must be on or after the start.", "Enter a loan balance for extra repayments."
)

private typealias Change = suspend (EmploymentRepository, IncomeRepository) -> Unit
private fun Long?.money() = this?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty()
private fun id() = UUID.randomUUID().toString()

class Input(
    val label: String,
    initial: String,
    val keyboard: KeyboardType,
    val options: List<String> = emptyList()
) {
    var text by mutableStateOf(initial)
    fun value() = text.trim().ifEmpty { null }
    fun cents() = value()?.let {
        require(it.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?"))) {
            "Enter a non-negative NZD amount with up to 12 digits and two decimal places."
        }
        it.toBigDecimal().toNzdCents()
    }
    fun count() = text.trim().toInt()
}

class IncomeEditor(val title: String, val help: String = "") {
    val fields = mutableListOf<Input>()
    lateinit var save: Change
    var remove: Change? = null
    var saving by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    private fun field(label: String, initial: String = "", keyboard: KeyboardType = KeyboardType.Text) =
        Input(label, initial, keyboard).also(fields::add)
    private fun money(label: String, amount: Long?) = field(label, amount.money(), KeyboardType.Decimal)
    private fun number(label: String, initial: Int) = field(label, initial.toString(), KeyboardType.Number)
    private fun choice(label: String, options: List<String>, selected: String) =
        Input(label, selected, KeyboardType.Text, options).also(fields::add)
    private fun frequency(value: Frequency?) = choice("Frequency", Frequency.entries.map { it.name },
        (value ?: Frequency.WEEKLY).name)

    companion object {
        fun job(old: Employment? = null, change: Boolean = false) = IncomeEditor(
            if (change) "New compensation" else if (old == null) "Add employment" else "Edit employment",
            if (change) "The previous record will end the month before this change. Enter a later start month."
            else "Months are inclusive. Use Add employment → New compensation for raises. Overtime uses hourly pay or annual salary ÷ 52 ÷ contracted weekly hours. Record paid cash-outs in Days in lieu."
        ).apply {
            val normalized = old?.withRoleFields()
            val employer = field("Employer", normalized?.employer.orEmpty())
            val role = field("Job title", normalized?.title?.takeUnless { it.isPlaceholderTitle() }.orEmpty())
            val start = field("Start month (YYYY-MM)", if (change) "" else old?.start.orEmpty())
            val end = field("End month (optional YYYY-MM)", old?.end.orEmpty())
            val salary = money("Annual base salary", old?.salary)
            val precision = choice("Salary basis", listOf("Recorded", "Estimated"),
                if (old?.estimated == true && !change) "Estimated" else "Recorded")
            val hourly = money("Hourly rate (optional)", old?.hourly)
            val hours = field("Contracted weekly hours (optional)", old?.weeklyHours.orEmpty(), KeyboardType.Decimal)
            val overtime = field("Annual overtime hours · 1.5× (optional)",
                if (change) "" else old?.overtimeHours.orEmpty(), KeyboardType.Decimal)
            val onCall = money("On-call per payment", old?.allowance ?: 0)
            val unit = frequency(old?.frequency)
            val interval = number("Every N periods", old?.interval ?: 1)
            val extras = money("Other annual taxable pay (exclude leave and overtime)", old?.extras ?: 0)
            save = { jobs, _ ->
                val record = Employment(
                    if (old == null || change) id() else old.id, employer.text.trim(), role.text.trim(),
                    start.text.trim(), end.value(), requireNotNull(salary.cents()), hourly.cents(),
                    hours.value()?.also { require(it.matches(Regex("[0-9]{1,3}([.][0-9]+)?"))) },
                    requireNotNull(onCall.cents()), Frequency.valueOf(unit.text),
                    interval.count(), requireNotNull(extras.cents()), precision.text == "Estimated", overtime.value()
                )
                record.totalCompensation(emptyList(), aucklandToday()).yearlyCents()
                jobs.save(record, if (change) old?.id else null)
            }
            if (old != null && !change) remove = { jobs, _ -> jobs.delete(old) }
        }

        fun other(old: RecurringIncome? = null) = IncomeEditor("Non-taxable income",
            "Planning assumption only. Leave the amount blank if unknown. Dates use YYYY-MM-DD.").apply {
            val name = field("Name", old?.name.orEmpty())
            val amount = money("Amount per payment", old?.cents)
            val unit = frequency(old?.frequency)
            val interval = number("Every N periods", old?.interval ?: 1)
            val status = choice("Status", IncomeStatus.entries.map { it.name },
                (old?.status ?: IncomeStatus.PROPOSED).name)
            val start = field("Start date (optional)", old?.start?.toString().orEmpty())
            val end = field("End date (optional)", old?.end?.toString().orEmpty())
            val notes = field("Notes (optional)", old?.notes.orEmpty())
            save = { _, income ->
                val from = start.value()?.let(LocalDate::parse)
                val to = end.value()?.let(LocalDate::parse)
                require(from == null || to == null || from <= to) { "The end date must be on or after the start." }
                income.save(RecurringIncome(old?.id ?: id(), name.text.trim(), amount.cents(),
                    Frequency.valueOf(unit.text), IncomeStatus.valueOf(status.text),
                    interval.count(), from, to, notes.value()))
            }
            if (old != null) remove = { _, income -> income.delete(old.id) }
        }

        fun payroll(old: PayrollSettings, rules: PayrollRules) = IncomeEditor("Payroll assumptions",
            "0% means no KiwiSaver deduction. Use 3% only for a temporary reduction. Leave loan balance blank for no loan. Employer contributions are gross before ESCT. " +
                "Leave uses base salary ÷ 260 per day unless overridden. Eligibility starts after the selected number of months from each earned date. Cash-out requires approval.").apply {
            fun percent(rate: Int) = BigDecimal.valueOf(rate.toLong(), 2).stripTrailingZeros().toPlainString() + "%"
            val ks = choice("Employee KiwiSaver", rules.employeeRates.map(::percent), percent(old.employeeBps))
            val employer = field("Employer % (optional)", old.employerBps?.toLong().money(), KeyboardType.Decimal)
            val loan = money("Student loan balance (optional)", old.loanBalance)
            val voluntary = money("Additional annual repayments", old.voluntary)
            val months = number("Months to leave eligibility", old.eligibilityMonths)
            val daily = money("Daily override (optional)", old.dailyOverride)
            save = { jobs, _ ->
                val extra = requireNotNull(voluntary.cents())
                require(loan.cents() != null || extra == 0L) { "Enter a loan balance for extra repayments." }
                val employerRate = employer.cents()?.let { Math.toIntExact(it) }
                jobs.save(PayrollSettings(employeeBps = rules.employeeRates[ks.options.indexOf(ks.text)],
                    employerBps = employerRate, loanBalance = loan.cents(), voluntary = extra,
                    eligibilityMonths = months.count(), dailyOverride = daily.cents()))
            }
        }

        fun grant(old: LeaveGrant? = null, role: Employment? = null) = IncomeEditor("Days in lieu",
            (role?.let { it.employer + " · " + it.title + " (" + it.start + " – " + (it.end ?: "present") + "). " } ?: "") +
            "Enter whole days. Only record approved, paid cash-outs. For separate payments split the original days across entries without duplicating them.").apply {
            val reason = field("Source or reason", old?.reason.orEmpty())
            val earned = field("Earned (YYYY-MM-DD)", old?.earned ?: aucklandToday().takeIf { role?.active(it.toString().take(7)) == true }?.toString().orEmpty())
            val days = number("Days earned", old?.days ?: 1)
            val status = choice("Status", listOf("Pending","Approved"), if (old?.approved == true) "Approved" else "Pending")
            val taken = number("Days taken", old?.taken ?: 0)
            val paid = number("Days cashed out", old?.paidDays ?: 0)
            val date = field("Paid date (YYYY-MM-DD, if paid)", old?.paidDate.orEmpty())
            val amount = money("Total gross cash-out (if paid)", old?.paidCents)
            save = { jobs, _ ->
                val entry = try {
                    LeaveGrant(old?.id ?: id(), reason.text.trim(), earned.text.trim(), days.count(),
                        status.text == "Approved", taken.count(), paid.count(), date.value(), amount.cents())
                } catch (_: IllegalArgumentException) {
                    throw IllegalArgumentException("Check dates, days taken and cash-out details.")
                }
                jobs.save(entry, role?.id)
            }
            if (old != null) remove = { jobs, _ -> jobs.delete(old) }
        }

        fun cadence(old: LeaveCadence? = null) = IncomeEditor("Projected leave",
            "Forecast only. This never adds earned days or cash.").apply {
            val reason = field("Source", old?.reason.orEmpty())
            val days = number("Days each time", old?.days ?: 1)
            val weeks = number("Every N weeks", old?.weeks ?: 1)
            save = { jobs, _ -> jobs.save(LeaveCadence(old?.id ?: id(), reason.text.trim(), days.count(), weeks.count())) }
            if (old != null) remove = { jobs, _ -> jobs.delete(old) }
        }
    }
}
