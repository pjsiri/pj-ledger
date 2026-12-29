package com.pj.ledger.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val LedgerCardShape = RoundedCornerShape(17.dp)

@Composable
internal fun LedgerCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    accentTitle: Boolean = false,
    showDivider: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (title != null) {
                Text(
                    title,
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (accentTitle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                if (showDivider) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
            }
            content()
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = LedgerCardShape,
            color = containerColor,
            border = border,
            content = body
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = LedgerCardShape,
            color = containerColor,
            border = border,
            content = body
        )
    }
}

@Composable
internal fun LedgerMetric(label: String, cents: Long?) {
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, Modifier.padding(end = 10.dp), style = MaterialTheme.typography.bodyMedium)
        Amount(cents, MaterialTheme.typography.titleMedium)
    }
}
