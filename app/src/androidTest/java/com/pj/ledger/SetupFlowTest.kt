package com.pj.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.pj.ledger.data.preferences.*
import com.pj.ledger.ui.setup.*
import com.pj.ledger.ui.theme.PJsLedgerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SetupFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tapGetStartedWithNameEntered() {
        var target: SetupStep? = null
        compose.setContent {
            PJsLedgerTheme(false) {
                LedgerSetup(DisplaySettings(ThemeMode.Light, false, setupActive = true),
                    false, { _, step, _ -> target = step }, {}) { _, _ -> }
            }
        }
        compose.onNodeWithText("Display name (optional)").performScrollTo().performTextInput("Example")
        // Let the IME animation settle before injecting a screen-coordinate tap.
        compose.waitForIdle()
        val button = compose.onNodeWithText("Get started")
        var bounds = button.fetchSemanticsNode().boundsInRoot
        var since = android.os.SystemClock.uptimeMillis()
        compose.waitUntil(5000) {
            val current = button.fetchSemanticsNode().boundsInRoot
            if (current != bounds) {
                bounds = current
                since = android.os.SystemClock.uptimeMillis()
            }
            android.os.SystemClock.uptimeMillis() - since >= 500
        }
        compose.onNodeWithText("Get started").performClick()
        compose.runOnIdle { assertEquals(SetupStep.INCOME, target) }
    }

    @Test fun setupCanBeSkippedResumedAndReviewed() {
        var state by mutableStateOf(DisplaySettings(ThemeMode.Light, false, setupActive = true))
        var restore = false
        compose.setContent {
            PJsLedgerTheme(false) {
                if (state.setupActive) {
                    LedgerSetup(state, false, { active, step, name ->
                        state = state.copy(setupActive = active, setupStep = step, displayName = name ?: state.displayName)
                    }, { restore = true }) { step, navigate ->
                        SetupContent(step, state.displayName, navigate)
                    }
                } else Column {
                    // Match the Settings screen so Resume and Edit have distinct touch targets.
                    SetupSettings(state) { state = state.copy(setupActive = true, setupStep = it) }
                }
            }
        }
        fun click(label: String) = compose.onNodeWithText(label).performClick()
        compose.onNodeWithText("Restore an encrypted backup").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(restore) }
        click("Skip setup")
        click("Edit name and setup")
        compose.onNodeWithText("Display name (optional)").performScrollTo().performTextInput("Example")
        // Invoke the accessible action while the keyboard is animating the footer.
        compose.onNodeWithText("Get started").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(SetupStep.INCOME, state.setupStep) }
        click("Skip step")
        click("Finish later")
        click("Resume · Regular expenses")
        compose.runOnIdle { assertEquals(SetupStep.EXPENSES, state.setupStep) }
        repeat(4) { click("Skip step") }
        compose.onNodeWithText("Example").assertExists()
        compose.onNodeWithText("Display name").performScrollTo().performClick()
        click("Return to review")
        click("Open my ledger")
        compose.runOnIdle {
            assertFalse(state.setupActive)
            assertEquals("Example", state.displayName)
        }
        compose.runOnIdle { state = state.copy(hidden = true) }
        compose.onNodeWithText("Example").assertDoesNotExist()
    }
}
