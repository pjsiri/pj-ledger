package com.pj.ledger.domain.calculator

import com.pj.ledger.data.local.entity.*
import java.time.YearMonth

/** Only outstanding principal is a liability. Equity is never added to assets. */
class NetWorth(val assets: List<Asset>, val debts: List<Debt>, val student: Long?) {
    val currentDebts = debts.filterNot { it.proposed }
    private val mortgages = currentDebts.filter { it.kind == DebtKind.MORTGAGE }.associateBy { it.id }

    fun included(asset: Asset) = asset.kind != AssetKind.PROPERTY || asset.ownedOutright ||
        asset.mortgageId in mortgages

    fun equity(asset: Asset): Long? {
        if (asset.kind != AssetKind.PROPERTY || !included(asset)) return null
        return asset.cents?.let { Math.subtractExact(it, mortgages[asset.mortgageId]?.balance ?: 0L) }
    }

    val currentAssets = assets.filter(::included)
    val missing = currentAssets.count { it.cents == null }
    val estimated = currentAssets.any { it.estimated && it.cents != null }
    val hasRecords = currentAssets.isNotEmpty() || currentDebts.isNotEmpty() || student != null
    val assetGroups = currentAssets.groupBy { it.kind }.mapValues { (_, group) ->
        if (group.any { it.cents == null }) null else group.fold(0L) { sum, row ->
            Math.addExact(sum, requireNotNull(row.cents))
        }
    }
    val liabilityGroups = buildMap<String, Long> {
        for (debt in currentDebts) {
            val key = debt.kind.label
            put(key, Math.addExact(get(key) ?: 0L, debt.balance))
        }
        if (student != null) put("Student loan", student)
    }
    val knownAssets = currentAssets.mapNotNull { it.cents }.fold(0L, Math::addExact)
    val totalAssets = knownAssets.takeIf { missing == 0 }
    val totalLiabilities = liabilityGroups.values.fold(0L, Math::addExact)
    // Display only. Unknown balances never enter snapshots or change comparisons.
    val knownNet = if (hasRecords) Math.subtractExact(knownAssets, totalLiabilities) else null
    val net = knownNet.takeIf { missing == 0 }
    private val properties = currentAssets.filter { it.kind == AssetKind.PROPERTY }
    val propertyEquity = if (properties.isEmpty() || properties.any { it.cents == null }) null
        else properties.fold(0L) { sum, property -> Math.addExact(sum, requireNotNull(equity(property))) }

    fun snapshot(month: YearMonth): WorthSnapshot {
        require(net != null) { "Enter all current balances before saving a snapshot." }
        return WorthSnapshot(month.toString(), requireNotNull(totalAssets), totalLiabilities, propertyEquity, estimated)
    }
}
