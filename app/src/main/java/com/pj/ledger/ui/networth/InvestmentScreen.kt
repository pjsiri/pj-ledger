package com.pj.ledger.ui.networth

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pj.ledger.LedgerApplication
import com.pj.ledger.data.local.entity.AssetKind
import com.pj.ledger.ui.components.*
import com.pj.ledger.ui.goals.GoalsScreen

@Composable
internal fun InvestmentScreen() {
    if (LocalAmountsHidden.current) {
        Text("Show amounts to view investments.")
        return
    }
    val app = LocalContext.current.applicationContext as LedgerApplication
    val model = viewModel<WorthViewModel> { WorthViewModel(app.worthRepository) }
    val result by model.records.collectAsStateWithLifecycle()
    val worth = result?.getOrNull()?.current
    if (worth == null) {
        Text(if (result == null) "Loading portfolio…" else "Portfolio unavailable")
        return
    }
    val accounts = worth.currentAssets.filter { it.kind == AssetKind.INVESTMENT || it.kind == AssetKind.KIWISAVER }
    LedgerCard(
        title = "Portfolio including KiwiSaver",
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        when {
            accounts.isEmpty() -> Text("Add an investment balance to get started.")
            accounts.any { it.cents == null } -> Text("Enter missing balances to see your portfolio total.")
            else -> Amount(accounts.sumOf { requireNotNull(it.cents) }, MaterialTheme.typography.headlineMedium)
        }
        Text("Recorded assets · shared with Net Worth. Goal targets are excluded.")
        if (accounts.size > 1 && accounts.all { it.cents != null }) {
            Disclosure("Asset allocation") {
                AllocationRing(accounts.groupBy { it.kind }.map { (kind, rows) ->
                    kind.label to rows.sumOf { requireNotNull(it.cents) }
                })
            }
        }
    }
    accounts.forEach { asset ->
        LedgerCard(onClick = { model.edit(AssetDraft(asset)) }) {
            LedgerMetric(asset.name, asset.cents)
            Text(asset.kind.label + if (asset.estimated) " · estimated" else "")
            if (asset.cents == null) Text("Enter balance ›")
        }
    }
    AddEntryButton("Add investment") { model.edit(AssetDraft().apply { kind = AssetKind.INVESTMENT }) }
    GoalsScreen(investmentsOnly = true)
    model.draft?.let { draft -> key(draft) { AssetEditor(draft, worth, model) } }
}
