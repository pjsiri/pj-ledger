package com.pj.ledger.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pj.ledger.domain.model.Frequency

enum class DebtKind(val label: String) {
    MORTGAGE("Mortgage"), CARD("Credit card"), PERSONAL("Personal loan"), OTHER("Other debt")
}

@Entity(tableName = "debts", indices = [Index(value = ["expenseId"], unique = true)])
@kotlinx.serialization.Serializable
data class Debt(
    @PrimaryKey val id: String,
    val name: String,
    val kind: DebtKind,
    val balance: Long,
    val original: Long?,
    val rateBps: Int,
    val payment: Long,
    val extra: Long,
    val frequency: Frequency,
    val firstDue: Long,
    val termMonths: Int?,
    val expiry: Long?,
    val nextRateBps: Int?,
    val proposed: Boolean,
    val inPlan: Boolean,
    val expenseId: String?
) {
    init {
        require(name.isNotBlank() && id.isNotBlank())
        require(balance >= 0 && payment >= 0 && extra >= 0 && (original ?: 0) >= 0)
        require(rateBps in 0..10000 && (nextRateBps ?: 0) in 0..10000)
        require(nextRateBps == null || expiry != null)
        require(termMonths == null || termMonths > 0)
        require(!proposed || kind == DebtKind.MORTGAGE)
        require(expenseId == null || inPlan)
        Math.addExact(payment, extra)
    }

    fun instalment() = Math.addExact(payment, extra)
}

/** A linked manual row is shadowed, never overwritten. Removing the link restores it. */
fun plannedExpenses(manual: List<Expense>, debts: List<Debt>): List<Expense> {
    val planned = debts.filter { it.inPlan }
    val linked = planned.mapNotNull { it.expenseId }.toSet()
    return manual.filterNot { it.id in linked } + planned.filter { it.balance > 0 }.map { debt ->
        Expense(
            id = "debt:" + debt.id, name = debt.name,
            category = if (debt.kind == DebtKind.MORTGAGE) "Mortgage" else "Debt",
            cents = debt.instalment(), frequency = debt.frequency,
            startDay = if (debt.proposed) debt.firstDue else null
        )
    }
}
