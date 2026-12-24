package com.pj.ledger.ui.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pj.ledger.data.local.entity.AllocationPlan
import com.pj.ledger.data.local.entity.Goal
import com.pj.ledger.data.repository.OverviewRepository
import com.pj.ledger.data.repository.WorthRepository
import com.pj.ledger.data.repository.WorthRecords
import com.pj.ledger.data.local.entity.GoalDeposit
import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.domain.calculator.UpcomingBill
import com.pj.ledger.domain.calculator.upcomingBills
import com.pj.ledger.domain.calculator.aucklandToday
import com.pj.ledger.domain.calculator.toNzdCents
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal data class ReviewState(
    val worth: WorthRecords, val receipts: List<GoalDeposit>,
    val bills: List<UpcomingBill>, val undated: List<Expense>
)

class OverviewViewModel(private val repository: OverviewRepository, worth: WorthRepository) : ViewModel() {
    private val dates = flow {
        while (true) {
            emit(aucklandToday())
            delay(60_000)
        }
    }.distinctUntilChanged()

    internal val review = combine(worth.records, repository.receipts, repository.plannedBills, dates) { values, history, bills, today ->
        ReviewState(values, history, upcomingBills(bills, values.current.debts, today),
            bills.filter { it.startDay == null && !it.id.startsWith("debt:") && !it.paused &&
                (it.endDay ?: Long.MAX_VALUE) >= today.toEpochDay() })
    }.flowOn(Dispatchers.Default).map { Result.success(it) }.catch { emit(Result.failure(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val outlook = combine(repository.inputs, dates) { inputs, date ->
        Result.success(inputs.outlook(date))
    }.flowOn(Dispatchers.Default).catch { emit(Result.failure(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    suspend fun save(investments: String, cash: String, changed: List<Goal>) {
        fun cents(text: String): Long {
            if (text.isBlank()) return 0L
            require(text.trim().matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?")))
            return text.trim().toBigDecimal().toNzdCents()
        }
        repository.saveContributions(AllocationPlan(cents(investments), cents(cash)), changed)
    }
}
