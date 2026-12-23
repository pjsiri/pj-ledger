package com.pj.ledger.ui.networth

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.WorthRepository
import com.pj.ledger.domain.calculator.aucklandToday
import com.pj.ledger.domain.calculator.toNzdCents
import java.math.BigDecimal
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal class AssetDraft(val original: Asset? = null) {
    private val id = original?.id ?: UUID.randomUUID().toString()
    var name by mutableStateOf(original?.name.orEmpty())
    var amount by mutableStateOf(original?.cents?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty())
    var kind by mutableStateOf(original?.kind ?: AssetKind.CASH)
    var estimated by mutableStateOf(original?.estimated ?: false)
    var mortgage by mutableStateOf(original?.mortgageId)
    var outright by mutableStateOf(original?.ownedOutright ?: false)

    fun record(): Asset {
        require(name.isNotBlank()) { "Enter an asset name." }
        val value = amount.trim().takeIf { it.isNotEmpty() }
        require(value == null || value.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?"))) {
            "Enter a non-negative NZD amount with up to 12 digits and two decimal places."
        }
        val property = kind == AssetKind.PROPERTY
        return Asset(id, name.trim(), kind, value?.toBigDecimal()?.toNzdCents(), estimated,
            mortgage.takeIf { property }, property && outright)
    }
}

internal class WorthViewModel(private val repo: WorthRepository) : ViewModel() {
    val records = repo.records.map { Result.success(it) }.catch { emit(Result.failure(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val month = flow {
        while (true) {
            emit(YearMonth.from(aucklandToday()).toString())
            delay(60_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), YearMonth.from(aucklandToday()).toString())

    var draft by mutableStateOf<AssetDraft?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    fun edit(form: AssetDraft?) {
        if (!busy) {
            error = null
            draft = form
        }
    }

    fun save(form: AssetDraft) = write { repo.save(form.record()) }
    fun delete(asset: Asset) = write { repo.remove(asset) }
    fun capture() = write { repo.capture() }

    private fun write(change: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                change()
                draft = null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (invalid: IllegalArgumentException) {
                error = invalid.message
            } catch (_: ArithmeticException) {
                error = "Total exceeds the supported range."
            } catch (_: Exception) {
                error = "Unable to save. Check storage and try again."
            } finally {
                busy = false
            }
        }
    }
}
