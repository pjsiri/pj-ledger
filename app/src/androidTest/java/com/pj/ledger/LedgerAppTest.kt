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
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.onNodeWithText("Dark").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Back to More").performClick()
        compose.onNodeWithText("Overview").performClick()
        compose.onAllNodesWithContentDescription("Amount hidden").assertCountEquals(3)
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
