package com.pj.ledger.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Wine, onPrimary = Color.White,
    secondary = Teal, tertiary = Amber,
    secondaryContainer = Color(0xFFF7DDE5), onSecondaryContainer = Wine,
    background = Color(0xFFFBF8F5), surface = Color.White,
    surfaceContainer = Color.White, surfaceVariant = Color(0xFFF6EEED),
    onSurface = Color(0xFF241E21), onBackground = Color(0xFF241E21),
    onSurfaceVariant = Color(0xFF695A60), outlineVariant = Color(0xFFE9DFDF)
)

private val Dark = darkColorScheme(
    primary = Rose, onPrimary = Color(0xFF460C25),
    secondary = Color(0xFF83D7C9), tertiary = Color(0xFFFFB381),
    secondaryContainer = Color(0xFF592039), onSecondaryContainer = Rose,
    background = Color(0xFF171618), surface = Color(0xFF242225),
    surfaceContainer = Color(0xFF242225), surfaceVariant = Color(0xFF342D31),
    onSurface = Color(0xFFF9F1F3), onBackground = Color(0xFFF9F1F3),
    onSurfaceVariant = Color(0xFFD7C4CB), outlineVariant = Color(0xFF443B40)
)

@Composable
fun PJsLedgerTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) Dark else Light, typography = Typography, content = content)
}
