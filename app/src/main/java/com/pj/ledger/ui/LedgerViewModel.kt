package com.pj.ledger.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pj.ledger.data.preferences.*
import java.io.IOException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class LedgerViewModel(private val preferences: DisplayPreferences) : ViewModel() {
    private val failed = MutableStateFlow(false)
    val storageError = failed.asStateFlow()
    val settings = preferences.settings.catch { error ->
        if (error !is IOException) throw error
        failed.value = true
        emit(DisplaySettings(ThemeMode.System, hidden = true, lock = true, secure = true))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setup(active: Boolean, step: SetupStep, name: String? = null) =
        save { preferences.setup(active, step, name) }

    fun setLock(enabled: Boolean) = save { preferences.setLock(enabled) }
    fun setSecure(enabled: Boolean) = save { preferences.setSecure(enabled) }
    fun toggleVisibility() = save { preferences.toggleVisibility() }
    fun setTheme(mode: ThemeMode) = save { preferences.setTheme(mode) }
    fun setAccent(accent: AccentTheme) = save { preferences.setAccent(accent) }

    private fun save(update: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                update()
                failed.value = false
            } catch (_: IOException) {
                failed.value = true
            }
        }
    }
}
