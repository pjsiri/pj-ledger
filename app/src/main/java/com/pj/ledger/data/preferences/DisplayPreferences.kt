package com.pj.ledger.data.preferences

import android.content.Context
import com.pj.ledger.data.backup.PortableSettings
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Context.displayStore by preferencesDataStore("display")

enum class ThemeMode(val label: String) {
    System("Follow system"), Light("Light"), Dark("Dark")
}

enum class AccentTheme(val label: String) {
    Default("Default"),
    Emerald("Emerald"),
    Blue("Blue"),
    Lavender("Lavender"),
    Rose("Rose"),
    Amber("Amber"),
    Monochrome("Monochrome"), Wine("Wine")
}

enum class SetupStep(val title: String) {
    WELCOME("Welcome"), INCOME("Income & payroll"), EXPENSES("Regular expenses"),
    DEBT("Debts"), ASSETS("Balances"), GOALS("Savings goals"), REVIEW("Review")
}

internal fun shouldStartSetup(hasLedger: Boolean, hasPreferences: Boolean, upgraded: Boolean) =
    !hasLedger && !hasPreferences && !upgraded

data class DisplaySettings(val theme: ThemeMode, val hidden: Boolean, val lock: Boolean = false,
    val secure: Boolean = false, val lastBackup: String? = null,
    val setupActive: Boolean = false, val setupStep: SetupStep = SetupStep.WELCOME, val displayName: String = "",
    val photo: String? = null, val accent: AccentTheme = AccentTheme.Default)

class DisplayPreferences(context: Context) {
    private val app = context.applicationContext
    private val store = app.displayStore
    private val activeKey = booleanPreferencesKey("setup_active")
    private val stepKey = stringPreferencesKey("setup_step")
    private val photoKey = stringPreferencesKey("profile_thumbnail")
    private val nameKey = stringPreferencesKey("display_name")
    private val lockKey = booleanPreferencesKey("lock")
    private val secureKey = booleanPreferencesKey("secure")
    private val backupKey = stringPreferencesKey("lastBackup")
    private val themeKey = stringPreferencesKey("theme")
    private val accentKey = stringPreferencesKey("accent")
    private val hiddenKey = booleanPreferencesKey("hidden")

    // Decide before constructing any financial UI. A legacy install can have an empty database.
    @Suppress("DEPRECATION")
    private suspend fun initialiseSetup() = withContext(Dispatchers.IO) {
        store.edit { prefs ->
            if (activeKey !in prefs) {
                val info = app.packageManager.getPackageInfo(app.packageName, 0)
                prefs[activeKey] = shouldStartSetup(app.getDatabasePath("ledger.db").exists(),
                    prefs.asMap().isNotEmpty(), info.lastUpdateTime > info.firstInstallTime)
            }
        }
    }

    suspend fun setup(active: Boolean, step: SetupStep, name: String?) {
        store.edit { prefs ->
            prefs[activeKey] = active
            prefs[stepKey] = step.name
            if (name != null) prefs[nameKey] = name.trim().take(50)
        }
    }

    // Local presentation targets in cents. Missing uses defaults, empty disables them.
    private val targets = stringPreferencesKey("career_targets")
    val milestones = store.data.map { prefs ->
        prefs[targets]?.split(',')?.mapNotNull { it.toLongOrNull() }
            ?: (50_000L..200_000L step 25_000L).map { it * 100 }
    }

    suspend fun saveMilestones(values: List<Long>) {
        require(values.all { it > 0 })
        store.edit { it[targets] = values.distinct().sorted().joinToString(",") }
    }

    val settings = store.data.onStart { initialiseSetup() }.map { prefs ->
        DisplaySettings(
            ThemeMode.entries.find { it.name == prefs[themeKey] } ?: ThemeMode.System,
            prefs[hiddenKey] ?: false, prefs[lockKey] ?: false, prefs[secureKey] ?: false, prefs[backupKey],
            prefs[activeKey] == true, SetupStep.entries.find { it.name == prefs[stepKey] } ?: SetupStep.WELCOME,
            prefs[nameKey].orEmpty(), prefs[photoKey],
            AccentTheme.entries.find { it.name == prefs[accentKey] } ?: AccentTheme.Default
        )
    }

    internal suspend fun portable(): PortableSettings {
        val prefs = store.data.first()
        return PortableSettings(
            ThemeMode.entries.find { it.name == prefs[themeKey] } ?: ThemeMode.System,
            AccentTheme.entries.find { it.name == prefs[accentKey] } ?: AccentTheme.Default,
            prefs[targets]?.split(',')?.filter(String::isNotBlank)?.map(String::toLong)
        )
    }

    internal suspend fun applyPortable(value: PortableSettings) {
        store.edit {
            it[themeKey] = value.theme.name
            it[accentKey] = value.accent.name
            if (value.milestones == null) it.remove(targets)
            else it[targets] = value.milestones.joinToString(",")
        }
    }

    suspend fun photo(thumbnail: String?) {
        store.edit { if (thumbnail == null) it.remove(photoKey) else it[photoKey] = thumbnail }
    }

    suspend fun setLock(enabled: Boolean) {
        store.edit {
            // Turning off the lock must not silently enable screenshots.
            if (enabled || it[lockKey] == true) it[secureKey] = true
            it[lockKey] = enabled
        }
    }
    suspend fun setSecure(enabled: Boolean) { store.edit { it[secureKey] = enabled } }
    suspend fun backedUp(timestamp: String) { store.edit { it[backupKey] = timestamp } }

    suspend fun setTheme(mode: ThemeMode) {
        store.edit { it[themeKey] = mode.name }
    }

    suspend fun setAccent(accent: AccentTheme) {
        store.edit { it[accentKey] = accent.name }
    }

    suspend fun toggleVisibility() {
        store.edit { it[hiddenKey] = !(it[hiddenKey] ?: false) }
    }
}
