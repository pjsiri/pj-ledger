package com.pj.ledger.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

@Composable
internal fun AddEntryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.heightIn(min = 48.dp), enabled = enabled,
        shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)) {
        val tint = LocalContentColor.current
        Canvas(Modifier.size(16.dp)) {
            val dx = Offset(size.width * 0.4f, 0f)
            val dy = Offset(0f, size.height * 0.4f)
            drawLine(tint, center - dx, center + dx, 2.dp.toPx(), StrokeCap.Round)
            drawLine(tint, center - dy, center + dy, 2.dp.toPx(), StrokeCap.Round)
        }
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
internal fun EmptyHint(title: String, message: String) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.38f)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
