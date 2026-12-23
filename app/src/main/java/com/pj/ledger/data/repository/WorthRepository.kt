package com.pj.ledger.data.repository

import androidx.room.withTransaction
import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.NetWorth
import com.pj.ledger.domain.calculator.aucklandToday
import java.time.YearMonth
import kotlinx.coroutines.flow.map

data class WorthRecords(val current: NetWorth, val history: List<WorthSnapshot>)

class WorthRepository(private val db: LedgerDatabase) {
    private val dao = db.worthDao()
    private suspend fun current() = NetWorth(dao.assets(), dao.debts(), dao.studentBalance())

    val records = db.invalidationTracker.createFlow("assets", "debts", "payroll_settings", "worth_snapshots")
        .map { db.withTransaction { WorthRecords(current(), dao.history()) } }

    suspend fun save(asset: Asset) = db.withTransaction {
        asset.mortgageId?.let { id ->
            require(dao.debts().any { it.id == id && it.kind == DebtKind.MORTGAGE }) {
                "Select a mortgage that still exists."
            }
            require(dao.assets().none { it.id != asset.id && it.mortgageId == id }) {
                "This mortgage already belongs to another property."
            }
        }
        dao.save(asset)
        current() // Roll back totals that exceed the supported cent range.
        Unit
    }

    suspend fun remove(asset: Asset) = db.withTransaction {
        require(!db.goalDao().linked(asset.id)) { "Unlink this asset in Goals before deleting it." }
        dao.remove(asset)
    }

    suspend fun capture() = db.withTransaction {
        val snapshot = current().snapshot(YearMonth.from(aucklandToday()))
        require(dao.insert(snapshot) != -1L) { "This month already has a snapshot." }
    }
}
