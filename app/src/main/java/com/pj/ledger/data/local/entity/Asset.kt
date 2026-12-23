package com.pj.ledger.data.local.entity

import androidx.room.*

enum class AssetKind(val label: String) {
    CASH("Everyday cash"), SAVINGS("Savings"), EMERGENCY("Emergency savings"),
    INVESTMENT("Investments"), KIWISAVER("KiwiSaver"), PROPERTY("Property"),
    VEHICLE("Vehicles"), OTHER("Other assets")
}

@Entity(
    tableName = "assets",
    indices = [Index(value = ["mortgageId"], unique = true)],
    foreignKeys = [ForeignKey(entity = Debt::class, parentColumns = ["id"],
        childColumns = ["mortgageId"], onDelete = ForeignKey.RESTRICT)]
)
@kotlinx.serialization.Serializable
data class Asset(
    @PrimaryKey val id: String,
    val name: String,
    val kind: AssetKind,
    val cents: Long?,
    val estimated: Boolean,
    val mortgageId: String? = null,
    val ownedOutright: Boolean = false
) {
    init {
        require(id.isNotBlank() && name.isNotBlank())
        require(cents == null || cents >= 0)
        require(kind == AssetKind.PROPERTY || (mortgageId == null && !ownedOutright))
        require(!ownedOutright || mortgageId == null)
    }
}

@Entity(tableName = "worth_snapshots")
@kotlinx.serialization.Serializable
data class WorthSnapshot(
    @PrimaryKey val month: String,
    val assets: Long,
    val liabilities: Long,
    val equity: Long?,
    val estimated: Boolean
) {
    fun net() = Math.subtractExact(assets, liabilities)
}
