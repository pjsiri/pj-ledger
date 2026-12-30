package com.pj.ledger

import android.app.Application
import kotlinx.coroutines.launch
import com.pj.ledger.data.repository.WorthRepository
import com.pj.ledger.data.repository.DebtRepository
import com.pj.ledger.data.repository.OverviewRepository
import com.pj.ledger.data.repository.ExpenseRepository
import com.pj.ledger.data.repository.EmploymentRepository
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.preferences.DisplayPreferences
import com.pj.ledger.data.repository.IncomeRepository

class LedgerApplication : Application() {
    internal val backups by lazy { com.pj.ledger.data.backup.BackupManager(this) }

    override fun onCreate() {
        super.onCreate()
        // Reconcile unique periodic work after first launch, updates and process restarts.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            backups.schedule()
        }
    }

    val displayPreferences by lazy { DisplayPreferences(this) }
    internal val recovery by lazy { com.pj.ledger.data.backup.RecoveryRepository(database) }
    private val database by lazy { LedgerDatabase.open(this) }
    val overviewRepository by lazy {
        OverviewRepository(employmentRepository, incomeRepository, expenseRepository, database.allocationDao(), database.goalDao())
    }
    val scenarios by lazy { com.pj.ledger.data.repository.ScenarioRepository(database, overviewRepository, worthRepository) }
    val worthRepository by lazy { WorthRepository(database) }
    val debtRepository by lazy { DebtRepository(database.debtDao(), database.expenseDao(), employmentRepository) }
    val expenseRepository by lazy { ExpenseRepository(database.expenseDao(), database.debtDao().observe()) }
    val employmentRepository by lazy { EmploymentRepository(database.employmentDao()) }
    val incomeRepository by lazy { IncomeRepository(database.incomeDao()) }
}
