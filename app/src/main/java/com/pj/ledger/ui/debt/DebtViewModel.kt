package com.pj.ledger.ui.debt

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.DebtRecords
import com.pj.ledger.data.repository.DebtRepository
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private fun Long?.decimal() = this?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty()
private fun String.units(): Long? {
    val value = trim().ifEmpty { return null }
    require(value.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?"))) {
        "Enter non-negative values with up to 12 digits and two decimal places."
    }
    return value.toBigDecimal().toNzdCents()
}

private fun String.day() = trim().ifEmpty { null }?.let {
    try {
        val date = LocalDate.parse(it)
        require(date.year in 1..9999) { "Enter a four-digit year." }
        date.toEpochDay()
    } catch (_: DateTimeParseException) {
        throw IllegalArgumentException("Check date format (YYYY-MM-DD).")
    }
}

internal class DebtDraft(val old: Debt? = null, val student: PayrollSettings? = null) {
    private val id = old?.id ?: UUID.randomUUID().toString()
    var name by mutableStateOf(old?.name.orEmpty())
    var kind by mutableStateOf(old?.kind ?: DebtKind.MORTGAGE)
    var balance by mutableStateOf((old?.balance ?: student?.loanBalance).decimal())
    var original by mutableStateOf(old?.original.decimal())
    var rate by mutableStateOf(old?.rateBps?.toLong().decimal())
    var expiry by mutableStateOf(old?.expiry?.let(LocalDate::ofEpochDay)?.toString().orEmpty())
    var reset by mutableStateOf(old?.nextRateBps?.toLong().decimal())
    var term by mutableStateOf(old?.termMonths?.toString().orEmpty())
    var due by mutableStateOf(old?.firstDue?.let(LocalDate::ofEpochDay)?.toString().orEmpty())
    var payment by mutableStateOf(old?.payment.decimal())
    var extra by mutableStateOf((old?.extra ?: student?.voluntary ?: 0L).decimal())
    var frequency by mutableStateOf(old?.frequency ?: Frequency.MONTHLY)
    var proposed by mutableStateOf(old?.proposed ?: false)
    var include by mutableStateOf(old?.inPlan ?: true)
    var linked by mutableStateOf(old?.expenseId)
    var separate by mutableStateOf(old?.let { it.inPlan && it.expenseId == null } ?: false)

    fun debt(): Debt {
        require(name.isNotBlank()) { "Enter a name." }
        val remaining = requireNotNull(balance.units()) { "Enter the outstanding balance." }
        val interest = requireNotNull(rate.units()) { "Enter the annual rate or 0." }
        val change = reset.units()
        require(interest <= 10000 && (change ?: 0) <= 10000) { "Enter rates between 0 and 100%." }
        val fixedEnd = expiry.day()
        require(change == null || fixedEnd != null) { "Enter the expiry date for the new rate." }
        val months = term.trim().ifEmpty { null }?.let {
            requireNotNull(it.toIntOrNull()?.takeIf { n -> n in 1..1200 }) { "Use 1 to 1200 months." }
        }
        require(!include || separate || linked != null) { "Choose an existing expense or a separate payment." }
        return Debt(id, name.trim(), kind, remaining, original.units(), interest.toInt(),
            requireNotNull(payment.units()) { "Enter the regular payment." }, extra.units() ?: 0,
            frequency, requireNotNull(due.day()) { "Enter the next payment date." }, months,
            fixedEnd, change?.toInt(), kind == DebtKind.MORTGAGE && proposed, include,
            linked.takeIf { include })
    }

    suspend fun persist(repo: DebtRepository) {
        if (student == null) repo.save(debt())
        else {
            val left = balance.units()
            val additional = extra.units() ?: 0
            require(left != null || additional == 0L) { "Enter the loan balance before extra payments." }
            repo.updateLoan(left, additional)
        }
    }
}

internal class DebtState(val records: DebtRecords, val date: LocalDate) {
    val student = records.jobs.studentProjection(date)
    val plans = records.debts.associate { debt ->
        debt.id to try { debt.project() } catch (_: ArithmeticException) { null }
    }
    private val actual = records.debts.filter { !it.proposed && it.balance > 0L }
    private val loan = records.jobs.settings?.loanBalance ?: 0L
    val outstanding = try {
        actual.fold(loan) { total, debt -> Math.addExact(total, debt.balance) }
    } catch (_: ArithmeticException) { null }

    // The first point is today's recorded balance. Later points include payments due by each anniversary.
    val outlook: List<Long>? = if (outstanding == null || outstanding == 0L ||
        (loan > 0 && student == null) || actual.any {
            it.firstDue < date.toEpochDay() || plans[it.id] == null || plans[it.id]?.stop == ProjectionStop.INSUFFICIENT
        }) null else List(13) { month ->
        if (month == 0) outstanding else {
            val through = date.plusMonths(month.toLong())
            actual.fold(student?.after(month) ?: 0L) { total, debt ->
                val schedule = requireNotNull(plans[debt.id])
                val remaining = schedule.rows.takeWhile { it.date <= through }.lastOrNull()?.remaining ?: debt.balance
                Math.addExact(total, remaining)
            }
        }
    }
}

internal class DebtViewModel(private val repo: DebtRepository) : ViewModel() {
    private val dates = flow {
        while (true) {
            emit(aucklandToday())
            delay(60_000)
        }
    }.distinctUntilChanged()
    val state = combine(repo.records, dates) { records, date -> Result.success(DebtState(records, date)) }
        .flowOn(Dispatchers.Default).catch { emit(Result.failure(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    var draft by mutableStateOf<DebtDraft?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun edit(value: DebtDraft?) {
        if (!busy) {
            draft = value
            error = null
        }
    }

    fun submit(delete: Boolean) {
        val form = draft ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                if (delete) repo.delete(requireNotNull(form.old)) else form.persist(repo)
                draft = null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (invalid: IllegalArgumentException) {
                error = invalid.message ?: "Check your entries."
            } catch (_: Exception) {
                error = "Could not save. Check storage and expense links."
            } finally {
                busy = false
            }
        }
    }
}
