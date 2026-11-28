package io.github.noiselight.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.noiselight.audio.NoiseType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val noiseType: NoiseType = NoiseType.BROWN,
    val volume: Float = 0.6f,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val noise = stringPreferencesKey("noise_type")
        val volume = floatPreferencesKey("volume")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            noiseType = p[Keys.noise]?.let { runCatching { NoiseType.valueOf(it) }.getOrNull() } ?: NoiseType.BROWN,
            volume = p[Keys.volume] ?: 0.6f,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.theme] = mode.name }
    suspend fun setNoiseType(type: NoiseType) = context.dataStore.edit { it[Keys.noise] = type.name }
    suspend fun setVolume(volume: Float) = context.dataStore.edit { it[Keys.volume] = volume }
}
