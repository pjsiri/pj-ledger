package com.pj.ledger.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.pj.ledger.data.preferences.AccentTheme

@Immutable
data class AccentPalette(
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color,
    val lightHero: Color,
    val darkHero: Color,
    val onHero: Color = Color.White,
    val brandBorder: Color
) {
    fun primary(darkTheme: Boolean): Color = if (darkTheme) darkPrimary else lightPrimary
}

@Immutable
data class LedgerColors(
    val isDark: Boolean,
    val hero: Color,
    val onHero: Color,
    val brandBorder: Color,
    val chartExtras: List<Color>
)

private val WinePalette = AccentPalette(
    lightPrimary = Wine,
    lightOnPrimary = Color.White,
    lightContainer = Color(0xFFF7DDE5),
    lightOnContainer = Wine,
    darkPrimary = Rose,
    darkOnPrimary = Color(0xFF460C25),
    darkContainer = Color(0xFF592039),
    darkOnContainer = Rose,
    lightHero = Wine,
    darkHero = Wine,
    brandBorder = Rose
)

private val EmeraldPalette = AccentPalette(
    lightPrimary = Color(0xFF0E6B4F),
    lightOnPrimary = Color.White,
    lightContainer = Color(0xFFD6F0E6),
    lightOnContainer = Color(0xFF094734),
    darkPrimary = Color(0xFF86DFBF),
    darkOnPrimary = Color(0xFF063829),
    darkContainer = Color(0xFF144B39),
    darkOnContainer = Color(0xFF9EEAD0),
    lightHero = Color(0xFF0E6B4F),
    darkHero = Color(0xFF0D5B43),
    brandBorder = Color(0xFF86DFBF)
)

private val BluePalette = AccentPalette(
    lightPrimary = Color(0xFF1F4E8C),
    lightOnPrimary = Color.White,
    lightContainer = Color(0xFFDCE8F8),
    lightOnContainer = Color(0xFF143563),
    darkPrimary = Color(0xFFA7C8FF),
    darkOnPrimary = Color(0xFF0D2B52),
    darkContainer = Color(0xFF1C3B66),
    darkOnContainer = Color(0xFFBBD5FF),
    lightHero = Color(0xFF1F4E8C),
    darkHero = Color(0xFF1A4276),
    brandBorder = Color(0xFFA7C8FF)
)

private val LavenderPalette = AccentPalette(
    lightPrimary = Color(0xFF5B438A),
    lightOnPrimary = Color.White,
    lightContainer = Color(0xFFEAE2F7),
    lightOnContainer = Color(0xFF39275E),
    darkPrimary = Color(0xFFD4C1FF),
    darkOnPrimary = Color(0xFF311E57),
    darkContainer = Color(0xFF423069),
    darkOnContainer = Color(0xFFDFD1FF),
    lightHero = Color(0xFF5B438A),
    darkHero = Color(0xFF4D3878),
    brandBorder = Color(0xFFD4C1FF)
)

private val RosePalette = AccentPalette(
    lightPrimary = Color(0xFF9E3054),
    lightOnPrimary = Color.White,
    lightContainer = Color(0xFFFBE0E8),
    lightOnContainer = Color(0xFF631731),
    darkPrimary = Color(0xFFFFADC4),
    darkOnPrimary = Color(0xFF59102A),
    darkContainer = Color(0xFF6B223B),
    darkOnContainer = Color(0xFFFFC1D3),
    lightHero = Color(0xFF9E3054),
    darkHero = Color(0xFF882647),
    brandBorder = Color(0xFFFFADC4)
)

private val AmberPalette = AccentPalette(
    lightPrimary = Color(0xFF8A4B08),
    lightOnPrimary = Color.White,
    lightContainer = Color(0xFFF7E5CE),
    lightOnContainer = Color(0xFF522B02),
    darkPrimary = Color(0xFFF6BF7E),
    darkOnPrimary = Color(0xFF472500),
    darkContainer = Color(0xFF5B350B),
    darkOnContainer = Color(0xFFFAD09D),
    lightHero = Color(0xFF824607),
    darkHero = Color(0xFF713D06),
    brandBorder = Color(0xFFF6BF7E)
)

private val MonochromePalette = AccentPalette(
    lightPrimary = Color(0xFF2B2A2E),
    lightOnPrimary = Color.White,
    lightContainer = Color(0xFFE6E4E7),
    lightOnContainer = Color(0xFF1F1E22),
    darkPrimary = Color(0xFFE2E0E5),
    darkOnPrimary = Color(0xFF1F1E22),
    darkContainer = Color(0xFF3E3C42),
    darkOnContainer = Color(0xFFEFECEF),
    lightHero = Color(0xFF2B2A2E),
    darkHero = Color(0xFF343238),
    brandBorder = Color(0xFFD6D3D9)
)

private val DefaultPalette = LavenderPalette.copy(
    lightPrimary = Color(0xFF543780),
    darkPrimary = Color(0xFFCCB6FF),
    darkHero = Color(0xFF49366F)
)

fun AccentTheme.palette(): AccentPalette = when (this) {
    AccentTheme.Default -> DefaultPalette
    AccentTheme.Wine -> WinePalette
    AccentTheme.Emerald -> EmeraldPalette
    AccentTheme.Blue -> BluePalette
    AccentTheme.Lavender -> LavenderPalette
    AccentTheme.Rose -> RosePalette
    AccentTheme.Amber -> AmberPalette
    AccentTheme.Monochrome -> MonochromePalette
}

private val DefaultLedgerColors = LedgerColors(
    isDark = false,
    hero = Wine,
    onHero = Color.White,
    brandBorder = Rose,
    chartExtras = ChartCategoryExtras
)

val LocalLedgerColors = staticCompositionLocalOf { DefaultLedgerColors }

internal fun colorSchemeFor(darkTheme: Boolean, accent: AccentTheme): ColorScheme {
    val palette = accent.palette()
    return if (darkTheme) {
        darkColorScheme(
            primary = palette.darkPrimary,
            onPrimary = palette.darkOnPrimary,
            primaryContainer = palette.darkContainer,
            onPrimaryContainer = palette.darkOnContainer,
            // Preserve semantic income/positive (secondary) and expense/warning (tertiary) hues.
            secondary = DarkTeal,
            tertiary = DarkAmber,
            // Active navigation, chip and segmented-button containers follow the chosen accent.
            secondaryContainer = palette.darkContainer,
            onSecondaryContainer = palette.darkOnContainer,
            background = DarkBackground,
            surface = DarkSurface,
            surfaceContainer = DarkSurface,
            surfaceContainerLow = DarkSurfaceContainerLow,
            surfaceVariant = DarkSurfaceVariant,
            onSurface = DarkOnSurface,
            onBackground = DarkOnSurface,
            onSurfaceVariant = DarkOnSurfaceVariant,
            outlineVariant = DarkOutlineVariant
        )
    } else {
        lightColorScheme(
            primary = palette.lightPrimary,
            onPrimary = palette.lightOnPrimary,
            primaryContainer = palette.lightContainer,
            onPrimaryContainer = palette.lightOnContainer,
            secondary = Teal,
            tertiary = Amber,
            secondaryContainer = palette.lightContainer,
            onSecondaryContainer = palette.lightOnContainer,
            background = LightBackground,
            surface = LightSurface,
            surfaceContainer = LightSurface,
            surfaceContainerLow = LightSurfaceContainerLow,
            surfaceVariant = LightSurfaceVariant,
            onSurface = LightOnSurface,
            onBackground = LightOnSurface,
            onSurfaceVariant = LightOnSurfaceVariant,
            outlineVariant = LightOutlineVariant
        )
    }
}

@Composable
fun PJsLedgerTheme(
    darkTheme: Boolean,
    accent: AccentTheme = AccentTheme.Default,
    content: @Composable () -> Unit
) {
    val palette = accent.palette()
    val scheme = remember(darkTheme, accent) { colorSchemeFor(darkTheme, accent) }
    val extras = remember(darkTheme, accent) {
        LedgerColors(
            isDark = darkTheme,
            hero = if (darkTheme) palette.darkHero else palette.lightHero,
            onHero = palette.onHero,
            brandBorder = palette.brandBorder,
            chartExtras = ChartCategoryExtras
        )
    }
    CompositionLocalProvider(LocalLedgerColors provides extras) {
        MaterialTheme(colorScheme = scheme, typography = Typography, content = content)
    }
}
