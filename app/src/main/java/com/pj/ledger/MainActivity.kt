package com.pj.ledger

import android.os.Bundle
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import android.os.Handler
import android.os.Looper
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.*
import androidx.compose.material3.*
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
import com.pj.ledger.ui.setup.LedgerSetup
import com.pj.ledger.ui.setup.SetupContent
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
    private enum class Request { UNLOCK, ENABLE, ADMIN }
    private var request: Request? = null
    private var admin by mutableStateOf(false)
    private var sessionCapture by mutableStateOf(false)
    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) lifecycleScope.launch {
            try {
                (application as LedgerApplication).displayPreferences.photo(profileThumbnail(contentResolver, uri))
                notice = null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                notice = "Couldn’t save this photo. Choose another image."
            }
        }
    }

    private fun authenticated() {
        val action = request ?: return
        request = null
        unlocked = true
        admin = action == Request.ADMIN
        if (action == Request.ENABLE) model.setLock(true)
        restartTimer()
        notice = null
    }

    private fun cancelled() {
        request = null
        notice = "Authentication cancelled or unavailable. Try again."
    }

    private fun editPhoto(remove: Boolean) {
        if (remove) lifecycleScope.launch {
            try {
                (application as LedgerApplication).displayPreferences.photo(null)
                notice = null
            } catch (_: java.io.IOException) {
                notice = "Couldn’t remove this photo. Check device storage."
            }
        } else photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    private lateinit var prompt: BiometricPrompt
    private fun lockSession() {
        if (sessionCapture || model.settings.value?.lock == true) window.addFlags(FLAG_SECURE)
        sessionCapture = false
        admin = false
        unlocked = false
        handler.removeCallbacks(expire)
    }

    private val expire: Runnable = Runnable { lockSession() }

    private fun restartTimer() {
        handler.removeCallbacks(expire)
        if (unlocked) handler.postDelayed(expire, 300_000)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        restartTimer()
    }

    override fun onStop() {
        lockSession()
        super.onStop()
    }

    private fun authenticate(action: Request) {
        if (request != null) return
        val title = when (action) {
            Request.ADMIN -> "Super Admin"
            Request.ENABLE -> "Enable ledger lock"
            Request.UNLOCK -> "Unlock PJ’s Ledger"
        }
        notice = null
        if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            notice = "Check your phone screen lock and try again."
            return
        }
        request = action
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle(title).setAllowedAuthenticators(authenticators).build())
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
                authenticated()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                cancelled()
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
            val allowed = settings.screenshotsAllowed(unlocked, sessionCapture)
            SideEffect {
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    setRecentsScreenshotEnabled(!settings.lock && allowed && !admin)
                }
                if (!allowed || admin) window.addFlags(FLAG_SECURE)
                else window.clearFlags(FLAG_SECURE)
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            PJsLedgerTheme(dark, settings.accent) {
                RecoveryHost(recovery, !settings.hidden && (!settings.lock || unlocked))
                if (settings.lock && !unlocked) {
                    com.pj.ledger.ui.components.LockedLedger(notice) { authenticate(Request.UNLOCK) }
                } else if (settings.setupActive && !settings.hidden) {
                    LedgerSetup(settings, error, model::setup, { recovery.begin(Task.OPEN) }) { step, navigate ->
                        SetupContent(step, settings.displayName, navigate)
                    }
                } else key(recovery.generation) {
                    if (admin) SuperAdmin(settings, allowed, { enable ->
                        if (admin && unlocked) {
                            if (settings.lock) sessionCapture = enable else model.setSecure(!enable)
                        }
                    }) { admin = false }
                    LedgerApp(settings, error, model::toggleVisibility, model::setTheme, model::setAccent) {
                        SettingsSections(settings, allowed, notice, recovery,
                            setup = { model.setup(true, it) },
                            photo = ::editPhoto,
                            enable = { authenticate(Request.ENABLE) },
                            disable = { lockSession(); model.setLock(false) },
                            lock = ::lockSession,
                            admin = { authenticate(Request.ADMIN) }
                        )
                    }
                }
            }
        }
    }
}
