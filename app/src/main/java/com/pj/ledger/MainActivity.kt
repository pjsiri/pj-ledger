package com.pj.ledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
    private enum class Request { UNLOCK, ENABLE, DISABLE, ADMIN }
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
        if (action == Request.ENABLE || action == Request.DISABLE) {
            // Keep the authenticated destination composed until DataStore publishes the atomic
            // lock + protection change. A failed write must leave the original policy intact.
            sessionCapture = false
            if (action == Request.DISABLE) window.addFlags(FLAG_SECURE)
            model.setLock(action == Request.ENABLE)
        }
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
            Request.DISABLE -> "Disable ledger lock"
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
            CapturePolicy(allowed, settings.lock, admin)
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            // A device-credential prompt may stop this Activity. Preserve navigation state
            // across the lock gate, never the authentication or session approval.
            val destinations = key(recovery.generation) { rememberSaveableStateHolder() }
            PJsLedgerTheme(dark, settings.accent) {
                RecoveryHost(recovery, !settings.hidden && (!settings.lock || unlocked))
                if (settings.lock && !unlocked) {
                    com.pj.ledger.ui.components.LockedLedger(notice) { authenticate(Request.UNLOCK) }
                } else if (settings.setupActive && !settings.hidden) {
                    LedgerSetup(settings, error, model::setup, { recovery.begin(Task.OPEN) }) { step, navigate ->
                        SetupContent(step, settings.displayName, navigate)
                    }
                } else destinations.SaveableStateProvider(recovery.generation) {
                    if (admin) SuperAdmin(settings, allowed, { enable ->
                        if (admin && unlocked) {
                            if (settings.lock) sessionCapture = enable else model.setSecure(!enable)
                        }
                    }) { admin = false }
                    LedgerApp(settings, error, model::toggleVisibility, model::setTheme, model::setAccent, recovery) { openBackups ->
                        SettingsSections(settings, allowed, notice, recovery,
                            openBackups = openBackups,
                            setup = { model.setup(true, it) },
                            photo = ::editPhoto,
                            enable = { authenticate(Request.ENABLE) },
                            disable = { authenticate(Request.DISABLE) },
                            admin = { authenticate(Request.ADMIN) }
                        )
                    }
                }
            }
        }
    }
}

// Read all inputs during composition. Reading admin only inside SideEffect would miss
// dismissal when only the nested dialog recomposes.
@Composable
internal fun ComponentActivity.CapturePolicy(allowed: Boolean, locked: Boolean, admin: Boolean) {
    val capture = allowed && !admin
    SideEffect {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            setRecentsScreenshotEnabled(capture && !locked)
        }
        if (capture) window.clearFlags(FLAG_SECURE) else window.addFlags(FLAG_SECURE)
    }
}
