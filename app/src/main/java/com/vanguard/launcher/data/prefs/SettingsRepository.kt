package com.vanguard.launcher.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vanguard.launcher.data.model.LauncherSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vanguard_settings"
)

class SettingsRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private val keySettingsJson = stringPreferencesKey("settings_json")

    val settings: StateFlow<LauncherSettings> = context.settingsDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            val raw = prefs[keySettingsJson]
            if (raw.isNullOrBlank()) {
                LauncherSettings()
            } else {
                runCatching { json.decodeFromString<LauncherSettings>(raw).sanitized() }
                    .getOrElse { LauncherSettings() }
            }
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = LauncherSettings()
        )

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[keySettingsJson]?.let { raw ->
                runCatching { json.decodeFromString<LauncherSettings>(raw) }.getOrNull()
            } ?: LauncherSettings()
            val updated = transform(current).sanitized()
            prefs[keySettingsJson] = json.encodeToString(updated)
        }
    }

    suspend fun replaceAll(newSettings: LauncherSettings) {
        val clean = newSettings.sanitized()
        context.settingsDataStore.edit { prefs ->
            prefs[keySettingsJson] = json.encodeToString(clean)
        }
    }

    suspend fun resetDefaults() {
        replaceAll(LauncherSettings())
    }
}
