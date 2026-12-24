package com.pj.ledger.data.repository

import com.pj.ledger.data.local.LedgerDatabase
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.*
import java.time.LocalDate
import kotlinx.coroutines.flow.*

data class Selection(val slots: Map<String, String> = emptyMap(), val date: LocalDate? = null)

class ScenarioRepository(internal val db: LedgerDatabase, overview: OverviewRepository, worth: WorthRepository) {
    private val dao = db.scenarioDao()
    val inputs = combine(overview.inputs, db.expenseDao().expenses(), worth.records) { plan, manual, records ->
        ScenarioInputs(plan, manual, records.current)
    }
    val changes = dao.observe()
    private val current = MutableStateFlow(Selection())
    val selection = current.asStateFlow()

    fun select(row: Scenario, enabled: Boolean) = current.update {
        it.copy(slots = if (enabled) it.slots + (row.slot to row.id) else it.slots - row.slot)
    }
    fun date(date: LocalDate?) = current.update { it.copy(date = date) }
    fun reset() { current.value = Selection() }

    suspend fun save(row: Scenario) {
        dao.save(row)
        deselect(row.id)
    }

    suspend fun remove(row: Scenario) {
        dao.remove(row)
        deselect(row.id)
    }

    internal fun deselect(id: String) = current.update { state ->
        state.copy(slots = state.slots.filterValues { it != id })
    }
}
