package com.pj.ledger

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.pj.ledger.data.preferences.AccentTheme
import com.pj.ledger.data.preferences.DisplaySettings
import com.pj.ledger.data.preferences.ThemeMode
import com.pj.ledger.ui.theme.*
import org.junit.Assert.*
import org.junit.Test

class AccentThemeTest {
    private fun contrast(foreground: Color, background: Color): Double {
        val l1 = foreground.luminance().toDouble()
        val l2 = background.luminance().toDouble()
        val bright = maxOf(l1, l2)
        val dark = minOf(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    @Test fun defaultUsesVioletAndOriginalWineRemainsAvailable() {
        val settings = DisplaySettings(ThemeMode.System, hidden = false)
        assertEquals(AccentTheme.Default, settings.accent)

        val light = colorSchemeFor(darkTheme = false, accent = AccentTheme.Default)
        assertEquals(Color(0xFF543780), light.primary)
        assertEquals(Wine, colorSchemeFor(false, AccentTheme.Wine).primary)
        assertEquals(Color.White, light.onPrimary)
        assertEquals(Teal, light.secondary)
        assertEquals(Amber, light.tertiary)

        val dark = colorSchemeFor(darkTheme = true, accent = AccentTheme.Default)
        assertEquals(Color(0xFFCCB6FF), dark.primary)
        assertEquals(Rose, colorSchemeFor(true, AccentTheme.Wine).primary)
        assertEquals(DarkTeal, dark.secondary)
        assertEquals(DarkAmber, dark.tertiary)
    }

    @Test fun allRequiredPresetsExistAndSemanticColorsStayInvariant() {
        val expected = setOf(
            AccentTheme.Default,
            AccentTheme.Emerald,
            AccentTheme.Blue,
            AccentTheme.Lavender,
            AccentTheme.Rose,
            AccentTheme.Amber,
            AccentTheme.Monochrome,
            AccentTheme.Wine
        )
        assertEquals(expected, AccentTheme.entries.toSet())
        for (darkMode in listOf(false, true)) {
            val base = colorSchemeFor(darkMode, AccentTheme.Default)
            val primaries = AccentTheme.entries.map { colorSchemeFor(darkMode, it).primary }
            assertEquals("Each preset should have a distinct primary", AccentTheme.entries.size, primaries.distinct().size)
            for (preset in AccentTheme.entries) {
                val scheme = colorSchemeFor(darkMode, preset)
                assertEquals("${preset.name} should preserve secondary", base.secondary, scheme.secondary)
                assertEquals("${preset.name} should preserve tertiary", base.tertiary, scheme.tertiary)
                assertEquals("${preset.name} should preserve error", base.error, scheme.error)
            }
        }
    }

    @Test fun allPresetsMeetWcagAaContrastInLightAndDarkModes() {
        for (darkMode in listOf(false, true)) {
            val mode = if (darkMode) "dark" else "light"
            for (preset in AccentTheme.entries) {
                val scheme = colorSchemeFor(darkMode, preset)
                val palette = preset.palette()
                val hero = if (darkMode) palette.darkHero else palette.lightHero
                val checks = listOf(
                    "onPrimary/primary" to contrast(scheme.onPrimary, scheme.primary),
                    "primary/surface" to contrast(scheme.primary, scheme.surface),
                    "onPrimaryContainer/primaryContainer" to contrast(scheme.onPrimaryContainer, scheme.primaryContainer),
                    "onSecondaryContainer/secondaryContainer" to contrast(scheme.onSecondaryContainer, scheme.secondaryContainer),
                    "onHero/hero" to contrast(palette.onHero, hero)
                )
                for ((pair, ratio) in checks) {
                    assertTrue(
                        "${preset.name} ($mode) $pair contrast was %.2f (< 4.5)".format(ratio),
                        ratio >= 4.5
                    )
                }
            }
        }
    }
}
