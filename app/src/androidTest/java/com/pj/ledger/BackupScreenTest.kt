package com.pj.ledger

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.pj.ledger.data.backup.*
import com.pj.ledger.ui.settings.*
import com.pj.ledger.ui.theme.PJsLedgerTheme
import org.junit.Rule
import org.junit.Test

class BackupScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun connectedAccountStillNeedsSetupAndVerification() {
        val model = RecoveryViewModel(compose.activity.application as LedgerApplication)
        var state by mutableStateOf(BackupState(account = "example@example.invalid"))
        compose.setContent {
            PJsLedgerTheme(true) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BackupScreen(model, state, null, BackupPage.Drive, {}, {})
                }
            }
        }
        compose.onNodeWithText("Finish setup").assertExists()
        compose.onNodeWithText("Automatic backup").assertIsNotEnabled()
        compose.onNodeWithText("Restore from Drive").assertExists()
        compose.onNodeWithText("Reconnect").assertDoesNotExist()
        compose.runOnIdle { state = state.copy(ready = true) }
        compose.onNodeWithText("No backup verified on this phone").assertExists()
        compose.onNodeWithText("Back up to Drive").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { state = state.copy(lastDrive = 1000, cloudError = failureMessage(RemoteChanged())) }
        compose.onNodeWithText("Last verified", substring = true).assertExists()
        compose.onNodeWithText("Reconnect").assertDoesNotExist()
        compose.runOnIdle { state = state.copy(cloudError = failureMessage(NeedsConsent())) }
        compose.onNodeWithText("Reconnect").assertExists()
    }
}
