package com.pj.ledger.ui.networth

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Portfolio including KiwiSaver", style = MaterialTheme.typography.titleMedium)
            when {
                accounts.isEmpty() -> Text("Add an investment balance to get started.")
                accounts.any { it.cents == null } -> Text("Enter missing balances to see your portfolio total.")
                else -> Amount(accounts.sumOf { requireNotNull(it.cents) }, MaterialTheme.typography.headlineMedium)
            }
            Text("These accounts share their balances with Net Worth. Goal targets are excluded.")
        }
    }
    accounts.forEach { asset ->
        OutlinedCard(onClick = { model.edit(AssetDraft(asset)) }, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(asset.name, style = MaterialTheme.typography.titleMedium)
                Text(asset.kind.label + if (asset.estimated) " · estimated" else "")
                if (asset.cents == null) Text("Enter balance ›") else Amount(asset.cents, MaterialTheme.typography.titleLarge)
            }
        }
    }
    AddEntryButton("Add investment") { model.edit(AssetDraft().apply { kind = AssetKind.INVESTMENT }) }
    GoalsScreen(investmentsOnly = true)
    model.draft?.let { draft -> key(draft) { AssetEditor(draft, worth, model) } }
}
