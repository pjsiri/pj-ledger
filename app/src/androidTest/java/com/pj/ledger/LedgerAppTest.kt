package com.pj.ledger

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.material3.MaterialTheme
import com.pj.ledger.data.preferences.*
import com.pj.ledger.ui.components.*
import com.pj.ledger.ui.navigation.LedgerApp
import com.pj.ledger.ui.theme.PJsLedgerTheme
import org.junit.Rule
import org.junit.Test

class LedgerAppTest {
    @get:Rule val compose = createComposeRule()

    @Test fun lockedScreenOffersRetryWithoutFinancialDetails() {
        var requests = 0
        compose.setContent {
            PJsLedgerTheme(true) {
                LockedLedger("Please try again.") { requests++ }
            }
        }
        compose.onNodeWithText("Ledger locked").assertExists()
        compose.onNodeWithText("Please try again.").assertExists()
        compose.onAllNodes(hasContentDescription("NZD", substring = true)).assertCountEquals(0)
        compose.onNodeWithText("Unlock").performScrollTo().performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(1, requests) }
    }

    @Test fun planningScreensRespectPrivacy() {
        compose.setContent {
            var settings by remember { mutableStateOf(DisplaySettings(ThemeMode.Light, false)) }
            PJsLedgerTheme(false) {
                LedgerApp(settings, false, { settings = settings.copy(hidden = !settings.hidden) }, {})
            }
        }
        compose.onNodeWithText("More").performClick()
        compose.onAllNodesWithText("More").assertCountEquals(1)
        for ((page, button) in listOf("Goals" to "Add goal", "Scenarios" to "Add scenario")) {
            compose.onNodeWithText(page).performScrollTo().performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText(button).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(button).performScrollTo().performClick()
            compose.onNodeWithText("Save").performClick()
            compose.onNodeWithText("Cancel").performClick()
            compose.onNodeWithContentDescription("Hide amounts").performClick()
            compose.onNodeWithText(button).assertDoesNotExist()
            compose.onNodeWithContentDescription("Show amounts").performClick()
            compose.onNodeWithContentDescription("Back to More").performClick()
        }
    }

    @Test fun investmentsRespectPrivacy() {
        compose.setContent {
            var settings by remember { mutableStateOf(DisplaySettings(ThemeMode.Light, false)) }
            PJsLedgerTheme(false) {
                LedgerApp(settings, false, { settings = settings.copy(hidden = !settings.hidden) }, {})
            }
        }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Investments").performScrollTo().performClick()
        compose.waitUntil(10000) {
            compose.onAllNodesWithText("Portfolio including KiwiSaver").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Hide amounts").performClick()
        compose.onNodeWithText("Show amounts to view investments.").assertExists()
        compose.onNodeWithText("Portfolio including KiwiSaver").assertDoesNotExist()
        compose.onNodeWithText("Add investment").assertDoesNotExist()
    }

    @Test fun navigationAndVisibility() {
        compose.setContent {
            var settings by remember { mutableStateOf(DisplaySettings(ThemeMode.Light, false)) }
            PJsLedgerTheme(settings.theme == ThemeMode.Dark) {
                LedgerApp(settings, false, { settings = settings.copy(hidden = !settings.hidden) },
                    { settings = settings.copy(theme = it) })
            }
        }
        compose.onNodeWithContentDescription("Hide amounts").performClick()
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithContentDescription("Show amounts").assertDoesNotExist()
        compose.onNodeWithContentDescription("Hide amounts").assertDoesNotExist()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Show amounts").assertExists()
        compose.onNodeWithText("Dark").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Back to More").performClick()
        compose.onNode(hasText("Overview") or hasContentDescription("Overview")).performClick()
        compose.waitUntil(10000) {
            compose.onAllNodesWithText("Charts and outlook hidden").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Cash flow").performScrollTo().performClick()
        for (label in listOf("Confirmed non-taxable", "Employment take-home", "Total expenses",
            "Net savings", "Unallocated cash")) {
            compose.onNode(hasText(label) and hasContentDescription("Amount hidden")).assertExists()
        }
        compose.onAllNodes(hasContentDescription(" NZD", substring = true), useUnmergedTree = true)
            .assertCountEquals(0)
        compose.onNodeWithText("Employment history").assertDoesNotExist()
    }

    @Test fun accentPickerUpdatesSelectionAndResetsToDefault() {
        compose.setContent {
            var settings by remember { mutableStateOf(DisplaySettings(ThemeMode.Light, false)) }
            PJsLedgerTheme(settings.theme == ThemeMode.Dark, settings.accent) {
                LedgerApp(
                    settings = settings,
                    storageError = false,
                    toggleVisibility = { settings = settings.copy(hidden = !settings.hidden) },
                    setTheme = { settings = settings.copy(theme = it) },
                    setAccent = { settings = settings.copy(accent = it) }
                )
            }
        }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Default accent").assertIsSelected()
        compose.onNodeWithContentDescription("Reset accent colour to default").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Emerald accent").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Reset accent colour to default").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Default accent").assertIsSelected()
    }

    @Test fun enlargedNavigationRetainsFullDestinationNames() {
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(density.density, fontScale = 1.5f)
            ) {
                PJsLedgerTheme(false) {
                    LedgerApp(DisplaySettings(ThemeMode.Light, false), false, {}, {})
                }
            }
        }
        compose.onNode(
            isSelectable() and (hasText("Expenses") or hasContentDescription("Expenses"))
        ).performClick()
        compose.onNode(
            isSelected() and (hasText("Expenses") or hasContentDescription("Expenses"))
        ).assertExists()
    }

    @Test fun incomePrivacyAndDraftValidation() {
        compose.setContent {
            var settings by remember { mutableStateOf(DisplaySettings(ThemeMode.Light, false)) }
            PJsLedgerTheme(false) {
                LedgerApp(settings, false, { settings = settings.copy(hidden = !settings.hidden) }, {})
            }
        }
        compose.onNodeWithText("PJ’s Ledger").assertIsDisplayed()
        compose.onNode(isSelectable() and hasText("Income")).performClick()
        compose.waitUntil(10000) {
            compose.onAllNodesWithText("Career").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("PJ’s Ledger").assertDoesNotExist()
        compose.onNode(hasText("Income") and hasNoClickAction()).assertIsDisplayed()
        compose.onNodeWithText("Week").assertDoesNotExist()
        compose.onNodeWithText("Month").assertIsSelected()
        compose.onNodeWithText("Fortnight").performClick().assertIsSelected()
        compose.onNodeWithText("Year").performClick().assertIsSelected()
        compose.onNodeWithText("Non-taxable").performClick()
        compose.onNodeWithText("Add non-taxable income").assertExists()
        compose.onNodeWithText("Career").performClick()
        compose.onNodeWithContentDescription("Hide amounts").performClick()
        compose.onNodeWithText("Add employment").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Show amounts").performClick()
        compose.onNodeWithText("Add employment").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("Check the amounts", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Add employment").assertIsEnabled()
    }

    @Test fun maskedAmountHasNoValueInSemantics() {
        compose.setContent {
            CompositionLocalProvider(LocalAmountsHidden provides true) {
                Amount(12345, MaterialTheme.typography.bodyLarge)
            }
        }
        compose.onNodeWithContentDescription("Amount hidden").assertExists()
        compose.onNodeWithText("$123.45", useUnmergedTree = true).assertDoesNotExist()
    }
}
