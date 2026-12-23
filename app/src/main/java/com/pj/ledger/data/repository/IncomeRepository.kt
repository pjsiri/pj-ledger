package com.pj.ledger.data.repository

import com.pj.ledger.data.local.dao.IncomeDao
import com.pj.ledger.data.local.entity.IncomeEntity
import com.pj.ledger.domain.model.RecurringIncome
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class IncomeRepository(private val dao: IncomeDao) {
    val records: Flow<List<RecurringIncome>> = dao.observeAll().map { rows ->
        rows.map { row ->
            RecurringIncome(
                row.id, row.name, row.cents, row.frequency, row.status, row.interval,
                row.startDay?.let(LocalDate::ofEpochDay), row.endDay?.let(LocalDate::ofEpochDay),
                row.notes
            )
        }
    }

    suspend fun save(record: RecurringIncome) {
        dao.save(
            IncomeEntity(
                record.id, record.name, record.cents, record.frequency, record.status,
                record.interval, record.start?.toEpochDay(), record.end?.toEpochDay(), record.notes
            )
        )
    }

    suspend fun delete(id: String) = dao.delete(id)
}
