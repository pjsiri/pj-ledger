package com.pj.ledger.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.displayStore by preferencesDataStore("display")

enum class ThemeMode(val label: String) {
    System("Follow system"), Light("Light"), Dark("Dark")
}

data class DisplaySettings(val theme: ThemeMode, val hidden: Boolean, val lock: Boolean = false,
    val secure: Boolean = false, val lastBackup: String? = null)

class DisplayPreferences(context: Context) {
    private val store = context.applicationContext.displayStore
    private val lockKey = booleanPreferencesKey("lock")
    private val secureKey = booleanPreferencesKey("secure")
    private val backupKey = stringPreferencesKey("lastBackup")
    private val themeKey = stringPreferencesKey("theme")
    private val hiddenKey = booleanPreferencesKey("hidden")

    val settings = store.data.map { prefs ->
        DisplaySettings(
            ThemeMode.entries.find { it.name == prefs[themeKey] } ?: ThemeMode.System,
            prefs[hiddenKey] ?: false, prefs[lockKey] ?: false, prefs[secureKey] ?: false, prefs[backupKey]
        )
    }

    suspend fun setLock(enabled: Boolean) { store.edit { it[lockKey] = enabled } }
    suspend fun setSecure(enabled: Boolean) { store.edit { it[secureKey] = enabled } }
    suspend fun backedUp(timestamp: String) { store.edit { it[backupKey] = timestamp } }

    suspend fun setTheme(mode: ThemeMode) {
        store.edit { it[themeKey] = mode.name }
    }

    suspend fun toggleVisibility() {
        store.edit { it[hiddenKey] = !(it[hiddenKey] ?: false) }
    }
}
