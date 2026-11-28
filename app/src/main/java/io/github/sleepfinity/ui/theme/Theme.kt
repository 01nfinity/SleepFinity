package io.github.sleepfinity.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.sleepfinity.data.ThemeMode

// Fallback palette (used before Android 12, which has no dynamic color).
private val Indigo = Color(0xFF3F4AA8)
private val Amber = Color(0xFFF2B33D)
private val Night = Color(0xFF0B0F24)
private val NightSurface = Color(0xFF151A36)

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    secondary = Color(0xFF8A5A00),
    background = Color(0xFFF7F7FC),
    surface = Color(0xFFF7F7FC),
    surfaceContainer = Color(0xFFE9EAF5),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB9C0FF),
    onPrimary = Color(0xFF1A2278),
    secondary = Amber,
    background = Night,
    surface = Night,
    surfaceContainer = NightSurface,
)

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun SleepFinityTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = isDark(mode)
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val ctx = LocalContext.current
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        if (dark) DarkColors else LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
