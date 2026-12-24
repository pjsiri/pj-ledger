package com.pj.ledger.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pj.ledger.R
import com.pj.ledger.ui.theme.LocalLedgerColors

@Composable
internal fun LedgerMark(size: Dp) {
    val ledgerColors = LocalLedgerColors.current
    val shape = RoundedCornerShape(29)
    Box(Modifier.size(size).background(ledgerColors.hero, shape)
        .border(1.dp, ledgerColors.brandBorder.copy(alpha = 0.32f), shape), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
            modifier = Modifier.fillMaxSize().scale(1.38f))
    }
}

@Composable
internal fun LockedLedger(notice: String?, unlock: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(scheme.secondaryContainer, scheme.background, scheme.background)
    )).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(148.dp).border(1.dp, scheme.primary.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(120.dp).background(scheme.primary.copy(alpha = 0.06f), CircleShape))
                LedgerMark(86.dp)
            }
            Spacer(Modifier.height(16.dp))
            Text("PJ’s Ledger", style = type.headlineLarge, fontWeight = FontWeight.SemiBold,
                color = scheme.onBackground, textAlign = TextAlign.Center)
            Spacer(Modifier.height(36.dp))
            Surface(shape = RoundedCornerShape(26.dp), color = scheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant)) {
                Column(Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Ledger locked", style = type.titleLarge, fontWeight = FontWeight.Medium)
                    Text("Use biometrics or your phone’s screen lock to continue.",
                        style = type.bodyMedium, textAlign = TextAlign.Center, color = scheme.onSurfaceVariant)
                    notice?.let {
                        Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = scheme.error, style = type.bodyMedium, textAlign = TextAlign.Center)
                    }
                    Button(onClick = unlock, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                        shape = RoundedCornerShape(16.dp)) {
                        Text("Unlock", style = type.titleMedium)
                    }
                }
            }
        }
    }
}
