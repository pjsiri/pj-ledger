package com.pj.ledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pj.ledger.data.preferences.DisplayPreferences
import com.pj.ledger.data.preferences.ThemeMode
import com.pj.ledger.ui.LedgerViewModel
import com.pj.ledger.ui.navigation.LedgerApp
import com.pj.ledger.ui.theme.PJsLedgerTheme

class MainActivity : ComponentActivity() {
    private val model by viewModels<LedgerViewModel> {
        viewModelFactory { initializer { LedgerViewModel(DisplayPreferences(applicationContext)) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by model.settings.collectAsStateWithLifecycle()
            val error by model.storageError.collectAsStateWithLifecycle()
            // Wait for the persisted privacy choice before composing financial content.
            val settings = state ?: return@setContent
            val dark = when (settings.theme) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            PJsLedgerTheme(dark) {
                LedgerApp(settings, error, model::toggleVisibility, model::setTheme)
            }
        }
    }
}
