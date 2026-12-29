package com.pj.ledger

import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.pj.ledger.ui.navigation.LedgerApp
import com.pj.ledger.ui.settings.RecoveryViewModel
import com.pj.ledger.ui.settings.SettingsSections
import com.pj.ledger.ui.theme.PJsLedgerTheme
import com.pj.ledger.data.preferences.DisplaySettings
import com.pj.ledger.data.preferences.ThemeMode
import com.pj.ledger.ui.settings.screenshotsAllowed
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CapturePolicyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun securityDestinationSurvivesCredentialHandoffAndLockPreferenceChange() {
        val activity = compose.activity
        val recovery = RecoveryViewModel(activity.application as LedgerApplication)
        var settings by mutableStateOf(DisplaySettings(ThemeMode.System, false, lock = true, secure = true))
        var stopped by mutableStateOf(false)
        compose.setContent {
            val destinations = rememberSaveableStateHolder()
            PJsLedgerTheme(false) {
                if (!stopped) destinations.SaveableStateProvider(0) {
                    LedgerApp(settings, false, {}, {}) {
                        SettingsSections(settings, false, null, recovery, {}, {}, {},
                            disable = { stopped = true }, admin = {})
                    }
                }
            }
        }
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.onNodeWithText("Security").performScrollTo().performClick()
        compose.onNodeWithText("Disable lock").performScrollTo().performClick()
        compose.onNodeWithText("Security").assertDoesNotExist()
        // Simulate the credential activity returning, then DataStore delivering the write.
        compose.runOnIdle { stopped = false }
        compose.onNodeWithText("Disable lock").assertExists()
        compose.runOnIdle { settings = settings.copy(lock = false) }
        compose.onNodeWithText("Enable app lock").assertExists()
        compose.onNodeWithText("Super Admin").assertExists()
        compose.onNodeWithText("Screenshots blocked", substring = true).assertExists()
    }

    @Test fun closingAdminAloneUpdatesTheWindowAndSessionApprovalNeverOverridesLock() {
        val activity = compose.activity
        var settings by mutableStateOf(DisplaySettings(ThemeMode.System, false, secure = true))
        var admin by mutableStateOf(false)
        var approved by mutableStateOf(false)
        var unlocked by mutableStateOf(false)
        compose.setContent {
            activity.CapturePolicy(settings.screenshotsAllowed(unlocked, approved), settings.lock, admin)
        }

        fun expectProtected(expected: Boolean) {
            compose.runOnIdle {
                assertEquals(expected, activity.window.attributes.flags and FLAG_SECURE != 0)
            }
        }
        expectProtected(true)
        repeat(2) {
            admin = true
            settings = settings.copy(secure = false)
            expectProtected(true)
            admin = false
            expectProtected(false)
            admin = true
            expectProtected(true)
            settings = settings.copy(secure = true)
            admin = false
            expectProtected(true)
        }
        for (saved in listOf(false, true)) {
            settings = settings.copy(lock = true, secure = saved)
            for (access in listOf(false, true)) {
                unlocked = access
                for (approval in listOf(false, true)) {
                    approved = approval
                    expectProtected(!(access && approval))
                    admin = true
                    expectProtected(true)
                    admin = false
                    expectProtected(!(access && approval))
                }
            }
            unlocked = false
            approved = false
            expectProtected(true)
            unlocked = true
            expectProtected(true)
        }
        settings = settings.copy(lock = false, secure = false, setupActive = true)
        expectProtected(true)
        settings = settings.copy(setupActive = false)
        expectProtected(false)
    }
}
