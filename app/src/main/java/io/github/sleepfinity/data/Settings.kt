package io.github.sleepfinity.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.sleepfinity.audio.NoiseType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class LightMode(val label: String, val isScene: Boolean = false) {
    CYCLE("Color cycle"),
    SOLID("Single color"),
    MOON("Moon", isScene = true),
    CANDLE("Candle", isScene = true),
    STARS("Stars", isScene = true),
    WATER("Water", isScene = true),
}

enum class ClockStyle(val label: String) { DIGITAL("Digital"), ANALOG("Analog") }

enum class ClockFormat(val label: String) { SYSTEM("System"), H12("12-hour"), H24("24-hour") }

enum class ClockSize(val label: String, val scale: Float) {
    SMALL("Small", 0.7f), MEDIUM("Medium", 1f), LARGE("Large", 1.5f)
}

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val noiseType: NoiseType = NoiseType.BROWN,
    val volume: Float = 0.6f,
    val lightMode: LightMode = LightMode.SOLID,
    /** ARGB. Default: a warm amber that's gentle at night. */
    val solidColor: Int = DEFAULT_COLOR,
    /** 0 = slowest (2 min per cycle), 1 = fastest (8 s per cycle). */
    val cycleSpeed: Float = 0.4f,
    val clockEnabled: Boolean = true,
    val clockStyle: ClockStyle = ClockStyle.DIGITAL,
    val clockFormat: ClockFormat = ClockFormat.SYSTEM,
    val clockSize: ClockSize = ClockSize.MEDIUM,
    /** Light level 0..1, set by swiping up/down on the light. */
    val lightBrightness: Float = 0.6f,
    /** Start the sleep timer automatically when the light or sound is turned on. */
    val sleepTimerEnabled: Boolean = false,
    val sleepTimerMinutes: Int = 60,
    val sleepFadeMinutes: Int = 2,
) {
    companion object {
        const val DEFAULT_COLOR = 0xFFFF9A3C.toInt()
        val TIMER_PRESETS_MIN = listOf(15, 30, 60, 120, 240, 480)
        val FADE_PRESETS_MIN = listOf(1, 2, 5, 10)
    }
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    this?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme_mode")
        val noise = stringPreferencesKey("noise_type")
        val volume = floatPreferencesKey("volume")
        val lightMode = stringPreferencesKey("light_mode")
        val solidColor = intPreferencesKey("solid_color")
        val cycleSpeed = floatPreferencesKey("cycle_speed")
        val clockEnabled = booleanPreferencesKey("clock_enabled")
        val clockStyle = stringPreferencesKey("clock_style")
        val clockFormat = stringPreferencesKey("clock_format")
        val clockSize = stringPreferencesKey("clock_size")
        val lightBrightness = floatPreferencesKey("light_brightness")
        val sleepEnabled = booleanPreferencesKey("sleep_enabled")
        val sleepMinutes = intPreferencesKey("sleep_minutes")
        val sleepFade = intPreferencesKey("sleep_fade_minutes")
    }

    private val d = Settings()

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            themeMode = p[Keys.theme].toEnum(d.themeMode),
            noiseType = p[Keys.noise].toEnum(d.noiseType),
            volume = p[Keys.volume] ?: d.volume,
            lightMode = p[Keys.lightMode].toEnum(d.lightMode),
            solidColor = p[Keys.solidColor] ?: d.solidColor,
            cycleSpeed = p[Keys.cycleSpeed] ?: d.cycleSpeed,
            clockEnabled = p[Keys.clockEnabled] ?: d.clockEnabled,
            clockStyle = p[Keys.clockStyle].toEnum(d.clockStyle),
            clockFormat = p[Keys.clockFormat].toEnum(d.clockFormat),
            clockSize = p[Keys.clockSize].toEnum(d.clockSize),
            lightBrightness = p[Keys.lightBrightness] ?: d.lightBrightness,
            sleepTimerEnabled = p[Keys.sleepEnabled] ?: d.sleepTimerEnabled,
            sleepTimerMinutes = p[Keys.sleepMinutes] ?: d.sleepTimerMinutes,
            sleepFadeMinutes = p[Keys.sleepFade] ?: d.sleepFadeMinutes,
        )
    }

    suspend fun setThemeMode(v: ThemeMode) = context.dataStore.edit { it[Keys.theme] = v.name }
    suspend fun setNoiseType(v: NoiseType) = context.dataStore.edit { it[Keys.noise] = v.name }
    suspend fun setVolume(v: Float) = context.dataStore.edit { it[Keys.volume] = v }
    suspend fun setLightMode(v: LightMode) = context.dataStore.edit { it[Keys.lightMode] = v.name }
    suspend fun setSolidColor(v: Int) = context.dataStore.edit { it[Keys.solidColor] = v }
    suspend fun setCycleSpeed(v: Float) = context.dataStore.edit { it[Keys.cycleSpeed] = v }
    suspend fun setClockEnabled(v: Boolean) = context.dataStore.edit { it[Keys.clockEnabled] = v }
    suspend fun setClockStyle(v: ClockStyle) = context.dataStore.edit { it[Keys.clockStyle] = v.name }
    suspend fun setClockFormat(v: ClockFormat) = context.dataStore.edit { it[Keys.clockFormat] = v.name }
    suspend fun setClockSize(v: ClockSize) = context.dataStore.edit { it[Keys.clockSize] = v.name }
    suspend fun setLightBrightness(v: Float) = context.dataStore.edit { it[Keys.lightBrightness] = v }
    suspend fun setSleepTimerEnabled(v: Boolean) = context.dataStore.edit { it[Keys.sleepEnabled] = v }
    suspend fun setSleepTimerMinutes(v: Int) = context.dataStore.edit { it[Keys.sleepMinutes] = v }
    suspend fun setSleepFadeMinutes(v: Int) = context.dataStore.edit { it[Keys.sleepFade] = v }
}
