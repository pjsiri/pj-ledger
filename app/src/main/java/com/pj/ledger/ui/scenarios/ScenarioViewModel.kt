package com.pj.ledger.ui.scenarios

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pj.ledger.data.local.entity.Scenario
import com.pj.ledger.data.repository.ScenarioRepository
import com.pj.ledger.domain.calculator.*
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*

internal class ScenarioState(val inputs: ScenarioInputs, val rows: List<Scenario>,
    val selected: List<Scenario>, val date: LocalDate) {
    val comparison = if (rows.isEmpty()) null else runCatching { inputs.compare(date, selected) }
}

internal class ScenarioViewModel(val repo: ScenarioRepository) : ViewModel() {
    private val today = flow {
        while (true) {
            emit(aucklandToday())
            delay(60_000)
        }
    }.distinctUntilChanged()

    val state = combine(repo.inputs, repo.changes, repo.selection, today) { inputs, rows, selection, now ->
        ScenarioState(inputs, rows, rows.filter { selection.slots[it.slot] == it.id }, selection.date ?: now)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}
