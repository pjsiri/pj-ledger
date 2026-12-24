package com.pj.ledger.data.local

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import com.pj.ledger.data.local.dao.WorthDao
import com.pj.ledger.data.local.dao.DebtDao
import com.pj.ledger.data.local.dao.AllocationDao
import androidx.room.Room
import androidx.room.RoomDatabase
import com.pj.ledger.data.local.dao.IncomeDao
import com.pj.ledger.data.local.dao.ExpenseDao
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.local.dao.EmploymentDao

/** Repair only unambiguous legacy labels on upgrade. Preserve IDs, dates and all pay data. */
class RepairRoleTitles : androidx.room.migration.AutoMigrationSpec {
    override fun onPostMigrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        val fixes = mutableListOf<Array<String>>()
        db.query("SELECT id, employer, title FROM employment").use { cursor ->
            while (cursor.moveToNext()) {
                val (company, title) = splitLegacyRole(cursor.getString(1), cursor.getString(2)) ?: continue
                fixes.add(arrayOf(company, title, cursor.getString(0)))
            }
        }
        fixes.forEach { db.execSQL("UPDATE employment SET employer = ?, title = ? WHERE id = ?", it) }
    }
}

@Database(
    entities = [IncomeEntity::class, Employment::class, PayrollSettings::class, LeaveGrant::class, LeaveCadence::class,
        Expense::class, ExpenseCategory::class, AllocationPlan::class, Debt::class,
        Asset::class, WorthSnapshot::class, Goal::class, Scenario::class, GoalDeposit::class],
    version = 12,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12, spec = RepairRoleTitles::class)]
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun archiveDao(): com.pj.ledger.data.local.dao.ArchiveDao
    abstract fun allocationDao(): AllocationDao
    abstract fun debtDao(): DebtDao
    abstract fun scenarioDao(): com.pj.ledger.data.local.dao.ScenarioDao
    abstract fun goalDao(): com.pj.ledger.data.local.dao.GoalDao
    abstract fun worthDao(): WorthDao
    abstract fun incomeDao(): IncomeDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun employmentDao(): EmploymentDao

    companion object {
        fun open(context: Context): LedgerDatabase =
            Room.databaseBuilder(context.applicationContext, LedgerDatabase::class.java, "ledger.db")
                .build()
    }
}
