package com.pj.ledger.ui.income

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pj.ledger.data.repository.*
import com.pj.ledger.domain.calculator.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class IncomeViewModel(
    private val jobs: EmploymentRepository,
    private val income: IncomeRepository
) : ViewModel() {
    private val dates = flow {
        while (true) {
            emit(aucklandToday())
            delay(60_000)
        }
    }.distinctUntilChanged()

    val state = combine(jobs.records, income.records, dates, ::IncomeState)
        .map { Result.success(it) }
        .catch { emit(Result.failure(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val editor = MutableStateFlow<IncomeEditor?>(null)
    fun open(draft: IncomeEditor) { editor.value = draft }

    fun submit(form: IncomeEditor, delete: Boolean) {
        if (form.saving) return
        form.saving = true
        viewModelScope.launch {
            try {
                if (delete) requireNotNull(form.remove).invoke(jobs, income)
                else form.save(jobs, income)
                editor.value = null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                form.error = when (error) {
                    is java.time.DateTimeException -> "Use a valid date in the format shown."
                    is IllegalArgumentException -> error.message?.takeIf { it in validationMessages }
                        ?: "Check the amounts, dates and required fields."
                    is ArithmeticException -> "Check the amount and use at most two decimal places."
                    else -> "Unable to save. Check device storage and try again."
                }
            } finally {
                form.saving = false
            }
        }
    }
}
