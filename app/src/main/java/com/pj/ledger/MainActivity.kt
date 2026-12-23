package com.pj.ledger

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pj.ledger.data.preferences.ThemeMode
import com.pj.ledger.ui.LedgerViewModel
import com.pj.ledger.ui.settings.*
import com.pj.ledger.ui.navigation.LedgerApp
import com.pj.ledger.ui.theme.PJsLedgerTheme

class MainActivity : FragmentActivity() {
    private val recovery by viewModels<RecoveryViewModel> {
        viewModelFactory { initializer { RecoveryViewModel(application as LedgerApplication) } }
    }
    private val handler = Handler(Looper.getMainLooper())
    private val authenticators = Authenticators.DEVICE_CREDENTIAL or
        if (android.os.Build.VERSION.SDK_INT >= 30) Authenticators.BIOMETRIC_STRONG else Authenticators.BIOMETRIC_WEAK
    private var unlocked by mutableStateOf(false)
    private var notice by mutableStateOf<String?>(null)
    private var enabling = false
    private lateinit var prompt: BiometricPrompt
    private val expire = Runnable { unlocked = false }

    private fun restartTimer() {
        handler.removeCallbacks(expire)
        if (unlocked) handler.postDelayed(expire, 300_000)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        restartTimer()
    }

    override fun onStop() {
        unlocked = false
        handler.removeCallbacks(expire)
        super.onStop()
    }

    private fun authenticate(enable: Boolean) {
        if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            notice = "Check your phone screen lock and biometric settings, then try again."
            return
        }
        enabling = enable
        notice = null
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle(if (enable) "Enable ledger lock" else "Unlock PJ’s Ledger")
            .setAllowedAuthenticators(authenticators).build())
    }

    private val model by viewModels<LedgerViewModel> {
        val app = application as LedgerApplication
        viewModelFactory { initializer { LedgerViewModel(app.displayPreferences) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(FLAG_SECURE)
        prompt = BiometricPrompt(this, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                unlocked = true
                restartTimer()
                if (enabling) model.setLock(true)
                enabling = false
                notice = null
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                enabling = false
                notice = "Authentication cancelled or unavailable. Try again."
            }
        })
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
                if (settings.secure || settings.lock) window.addFlags(FLAG_SECURE)
                else window.clearFlags(FLAG_SECURE)
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            PJsLedgerTheme(dark) {
                RecoveryHost(recovery, !settings.hidden && (!settings.lock || unlocked))
                if (settings.lock && !unlocked) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("PJ’s Ledger is locked", style = MaterialTheme.typography.titleLarge)
                            notice?.let { Text(it) }
                            Button({ authenticate(false) }) { Text("Unlock") }
                        }
                    }
                } else LedgerApp(settings, error, model::toggleVisibility, model::setTheme) {
                    Text("Security", style = MaterialTheme.typography.titleMedium)
                    Text("Lock on leaving the app or after five minutes idle. Unlock with biometrics or your device credential.")
                    if (settings.lock) {
                        Button({ unlocked = false }) { Text("Lock now") }
                        OutlinedButton({ unlocked = false; model.setLock(false) }) { Text("Disable lock") }
                    } else OutlinedButton({ authenticate(true) }) { Text("Enable app lock") }
                    notice?.let { Text(it) }
                    Text("Block screenshots and recents previews. Always on with app lock.")
                    FilterChip(settings.secure || settings.lock, { model.setSecure(!settings.secure) },
                        { Text("Protect screen") }, enabled = !settings.lock)
                    RecoverySettings(recovery, settings.lastBackup, settings.hidden)
                }
            }
        }
    }
}
