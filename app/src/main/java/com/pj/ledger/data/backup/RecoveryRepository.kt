package com.pj.ledger.data.backup

import androidx.room.withTransaction
import kotlinx.serialization.json.jsonArray
import com.pj.ledger.data.local.LedgerDatabase

internal class RecoveryRepository(private val db: LedgerDatabase) {
    private val dao = db.archiveDao()

    private suspend fun snapshot() = Archive(3,
        dao.jobs(),
        dao.payroll(),
        dao.leave(),
        dao.cadences(),
        dao.income(),
        dao.categories(),
        dao.expenses(),
        dao.allocations(),
        dao.debts(),
        dao.assets(),
        dao.history(),
        dao.goals(),
        dao.scenarios(),
        dao.deposits()
    )

    suspend fun read() = db.withTransaction { snapshot() }

    /** Require the exact reviewed baseline. Child rows go first on delete, parents first on insert. */
    suspend fun replace(reviewed: Archive, proposed: Archive, beforeCommit: suspend () -> Unit = {}) {
        proposed.validated()
        db.withTransaction {
            require(snapshot() == reviewed) { "Records changed during review." }
            dao.clearDeposits()
            dao.clearScenario()
            dao.clearGoal()
            dao.clearWorthSnapshot()
            dao.clearAsset()
            dao.clearDebt()
            dao.clearAllocationPlan()
            dao.clearExpense()
            dao.clearExpenseCategory()
            dao.clearIncomeEntity()
            dao.clearLeaveCadence()
            dao.clearLeaveGrant()
            dao.clearPayrollSettings()
            dao.clearEmployment()
            dao.insertEmployment(proposed.jobs)
            dao.insertPayrollSettings(proposed.payroll)
            dao.insertLeaveGrant(proposed.leave)
            dao.insertLeaveCadence(proposed.cadences)
            dao.insertIncomeEntity(proposed.income)
            dao.insertExpenseCategory(proposed.categories)
            dao.insertExpense(proposed.expenses)
            dao.insertAllocationPlan(proposed.allocations)
            dao.insertDebt(proposed.debts)
            dao.insertAsset(proposed.assets)
            dao.insertWorthSnapshot(proposed.history)
            dao.insertGoal(proposed.goals)
            dao.insertScenario(proposed.scenarios)
            dao.insertDeposits(proposed.deposits)
            val actual = snapshot().document()
            val expected = proposed.document()
            check(primaryKeys.keys.all { table ->
                actual.getValue(table).jsonArray.toSet() == expected.getValue(table).jsonArray.toSet()
            })
            beforeCommit()
        }
    }
}
