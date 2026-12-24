package com.pj.ledger.data.repository

import androidx.room.withTransaction
import com.pj.ledger.data.backup.Archive
import com.pj.ledger.data.backup.RecoveryRepository
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.IncomeStatus
import com.pj.ledger.domain.model.RecurringIncome
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** A single, dated decision. Read the same consistent Room snapshot for the preview and stale check. */
internal class ScenarioReview(
    val row: Scenario, val before: Archive, val comparison: Comparison, val today: LocalDate
) {
    val flow = comparison.proposed.flow
    val job = flow.income.current
    val month = YearMonth.from(today).toString()
    val debt = before.debts.find { it.id == row.source }
    val asset = before.assets.find { it.id == row.kiwiAsset }
    val grant = before.leave.find { it.id == row.source }
}

internal suspend fun ScenarioRepository.review(row: Scenario): ScenarioReview {
    val today = aucklandToday()
    require(row.effectiveDay <= today.toEpochDay()) { "Future changes are preview only until their effective date." }
    val data = RecoveryRepository(db).read()
    require(row in data.scenarios) { "Scenario changed. Reopen it." }
    val jobs = EmploymentRecords(data.jobs.map { it.withRoleFields() }, data.payroll.singleOrNull(), data.leave, data.cadences)
    val other = data.income.map {
        RecurringIncome(it.id, it.name, it.cents, it.frequency, it.status, it.interval,
            it.startDay?.let(LocalDate::ofEpochDay), it.endDay?.let(LocalDate::ofEpochDay), it.notes)
    }
    val plan = OverviewInputs(jobs, other, plannedExpenses(data.expenses, data.debts),
        data.allocations.singleOrNull(), data.goals)
    val inputs = ScenarioInputs(plan, data.expenses, NetWorth(data.assets, data.debts, jobs.settings?.loanBalance))
    val review = ScenarioReview(row, data, inputs.compare(today, listOf(row)), today)
    when (row.change) {
        Change.PURCHASE, Change.WITHDRAW -> require(data.debts.none {
            it.proposed && it.inPlan && it.id != row.source
        }) { "Remove the other proposed mortgage from your plan first." }
        Change.LEAVE -> require(review.grant?.paidDays == 0) {
            "This grant already has a payout. Review it in Income to preserve its payment history."
        }
        Change.INCOME -> require(data.income.single { it.id == row.source }.cents != null) {
            "Enter the income amount before confirming it."
        }
        Change.RAISE, Change.SALARY -> require(review.job?.active(YearMonth.from(LocalDate.ofEpochDay(row.effectiveDay)).toString()) == true) {
            "The effective date belongs to another role. Edit the scenario date first."
        }
        else -> Unit
    }
    return review
}

/** Only update the reviewed fields. Consume the definition atomically so a raise cannot run twice. */
internal suspend fun ScenarioRepository.confirm(review: ScenarioReview) {
    val row = review.row
    val snapshot = RecoveryRepository(db)
    db.withTransaction {
        require(aucklandToday() == review.today && snapshot.read() == review.before) {
            "Records or date changed. Review the scenario again."
        }
        val jobs = db.employmentDao()
        val flow = review.flow
        val data = review.before
        when (row.change) {
            Change.RAISE, Change.SALARY -> {
                val role = requireNotNull(review.job)
                if (role.start == review.month) jobs.save(role)
                else jobs.save(role.copy(id = UUID.randomUUID().toString(), start = review.month), role.id)
            }
            Change.STUDENT, Change.KIWISAVER -> jobs.save(requireNotNull(flow.income.choices))
            Change.INCOME -> db.incomeDao().save(data.income.single { it.id == row.source }
                .copy(status = IncomeStatus.CONFIRMED))
            Change.LEAVE -> {
                val grant = requireNotNull(review.grant)
                val payout = flow.income.employment.grants.last()
                jobs.save(grant.copy(paidDays = payout.paidDays, paidDate = payout.paidDate, paidCents = payout.paidCents))
            }
            Change.COST -> db.expenseDao().save(data.expenses.single { it.id == row.source }
                .copy(cents = requireNotNull(row.value)), custom = false)
            Change.INVEST -> db.allocationDao().save(requireNotNull(flow.allocations))
            Change.PAYMENT, Change.RATE, Change.PURCHASE, Change.WITHDRAW -> {
                val debt = requireNotNull(review.debt)
                // Projections roll firstDue forward. Preserve the original schedule in the ledger.
                val proposed = review.comparison.proposed
                val changed = proposed.debts.single { it.id == debt.id }
                db.debtDao().save(changed.copy(firstDue = debt.firstDue))
                if (row.change == Change.WITHDRAW) {
                    db.worthDao().save(proposed.assets.single { it.id == row.kiwiAsset })
                }
            }
        }
        db.scenarioDao().remove(row)
        snapshot.read().validated()
    }
    deselect(row.id)
}
