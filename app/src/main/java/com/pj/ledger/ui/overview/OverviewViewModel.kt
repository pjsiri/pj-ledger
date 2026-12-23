package com.pj.ledger.ui.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pj.ledger.data.local.entity.AllocationPlan
import com.pj.ledger.data.repository.OverviewRepository
import com.pj.ledger.domain.calculator.aucklandToday
import com.pj.ledger.domain.calculator.toNzdCents
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class OverviewViewModel(private val repository: OverviewRepository) : ViewModel() {
    private val dates = flow {
        while (true) {
            emit(aucklandToday())
            delay(60_000)
        }
    }.distinctUntilChanged()

    val outlook = combine(repository.inputs, dates) { inputs, date ->
        Result.success(inputs.outlook(date))
    }.flowOn(Dispatchers.Default).catch { emit(Result.failure(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    suspend fun save(investments: String, cash: String) {
        fun cents(text: String): Long {
            require(text.trim().matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?")))
            return text.trim().toBigDecimal().toNzdCents()
        }
        repository.save(AllocationPlan(cents(investments), cents(cash)))
    }
}
