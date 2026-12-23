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

data class DisplaySettings(val theme: ThemeMode, val hidden: Boolean)

class DisplayPreferences(context: Context) {
    private val store = context.applicationContext.displayStore
    private val themeKey = stringPreferencesKey("theme")
    private val hiddenKey = booleanPreferencesKey("hidden")

    val settings = store.data.map { prefs ->
        DisplaySettings(
            ThemeMode.entries.find { it.name == prefs[themeKey] } ?: ThemeMode.System,
            prefs[hiddenKey] ?: false
        )
    }

    suspend fun setTheme(mode: ThemeMode) {
        store.edit { it[themeKey] = mode.name }
    }

    suspend fun toggleVisibility() {
        store.edit { it[hiddenKey] = !(it[hiddenKey] ?: false) }
    }
}
