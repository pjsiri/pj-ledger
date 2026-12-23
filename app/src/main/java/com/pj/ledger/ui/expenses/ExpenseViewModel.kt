package com.pj.ledger.ui.expenses

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pj.ledger.data.local.entity.Expense
import com.pj.ledger.data.repository.ExpenseRepository
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal data class ExpenseState(
    val records: List<Expense>,
    val categories: List<String>,
    val today: LocalDate
) {
    val plan = records.expensePlanOn(today)
}

// Keep unfinished financial input in memory across rotations, out of saved instance state.
internal class ExpenseDraft(val original: Expense? = null) {
    private val id = original?.id ?: UUID.randomUUID().toString()
    var name by mutableStateOf(original?.name.orEmpty())
    var category by mutableStateOf(original?.category ?: "Other")
    var amount by mutableStateOf(original?.cents?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty())
    var frequency by mutableStateOf(original?.frequency ?: Frequency.MONTHLY)
    var interval by mutableStateOf((original?.interval ?: 1).toString())
    var paused by mutableStateOf(original?.paused ?: false)
    var start by mutableStateOf(original?.startDay?.let(LocalDate::ofEpochDay)?.toString().orEmpty())
    var end by mutableStateOf(original?.endDay?.let(LocalDate::ofEpochDay)?.toString().orEmpty())
    var notes by mutableStateOf(original?.notes.orEmpty())

    fun record(): Expense {
        require(name.isNotBlank()) { "Enter an expense name." }
        require(category.isNotBlank()) { "Select or enter a category." }
        val price = amount.trim()
        require(price.isEmpty() || price.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?"))) {
            "Use a non-negative NZD amount with up to 12 digits and two decimal places."
        }
        val count = interval.toIntOrNull()
        require(count != null && count > 0) { "Enter a whole interval of at least 1." }
        fun day(input: String): Long? = try {
            input.trim().takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it).toEpochDay() }
        } catch (_: DateTimeParseException) {
            throw IllegalArgumentException("Use valid dates in YYYY-MM-DD format.")
        }
        val from = day(start)
        val until = day(end)
        require(from == null || until == null || from <= until) { "End date precedes start date." }
        return Expense(id, name.trim(), category.trim(), price.takeIf { it.isNotEmpty() }
            ?.toBigDecimal()?.toNzdCents(), frequency, count, paused, from, until,
            notes.trim().ifEmpty { null })
    }
}

internal class ExpenseViewModel(private val repository: ExpenseRepository) : ViewModel() {
    private val dates = flow {
        while (true) {
            emit(aucklandToday())
            delay(60_000)
        }
    }.distinctUntilChanged()

    val state = combine(repository.records, repository.categories, dates, ::ExpenseState)
        .map { Result.success(it) }
        .catch { emit(Result.failure(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    var draft by mutableStateOf<ExpenseDraft?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    fun edit(value: ExpenseDraft?) {
        if (busy) return
        error = null
        draft = value
    }

    fun save() {
        val record = try {
            draft?.record() ?: return
        } catch (e: IllegalArgumentException) {
            error = e.message
            return
        }
        write { repository.save(record) }
    }

    fun delete(record: Expense) = write { repository.delete(record.id) }

    fun toggle(record: Expense) = write { repository.setPaused(record.id, !record.paused) }

    private fun write(operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                operation()
                draft = null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                error = "Unable to save changes. Check storage and try again."
            } finally {
                busy = false
            }
        }
    }
}
