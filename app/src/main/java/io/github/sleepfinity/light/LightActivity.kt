package io.github.sleepfinity.light

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.sleepfinity.SleepFinityApp
import io.github.sleepfinity.data.ThemeMode
import io.github.sleepfinity.ui.theme.SleepFinityTheme
import kotlinx.coroutines.launch

/** The full-screen night light. Keeps the screen on, hides the system bars, and owns the backlight. */
class LightActivity : ComponentActivity() {
    private val app get() = application as SleepFinityApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()

        app.lightOn = true
        app.maybeAutoStartTimer()

        // When the sleep timer finishes, the light turns itself off.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                app.sleepTimer.finished.collect { finish() }
            }
        }

        setContent {
            val settings by app.settings.settings.collectAsStateWithLifecycle(null)
            val player by app.player.state.collectAsStateWithLifecycle()
            val timer by app.sleepTimer.state.collectAsStateWithLifecycle()
            SleepFinityTheme(ThemeMode.DARK) {
                settings?.let {
                    LightScreen(
                        settings = it,
                        soundPlaying = player.playing,
                        timer = timer,
                        onToggleSound = app::toggleSound,
                        volume = player.volume,
                        onVolume = app.player::setVolume,
                        onVolumeDone = { lifecycleScope.launch { app.settings.setVolume(app.player.state.value.volume) } },
                        onClose = ::finish,
                        onWindowBrightness = ::setBacklight,
                        onLevelChosen = { level -> lifecycleScope.launch { app.settings.setLightBrightness(level) } },
                        onTimer = { minutes -> if (minutes == null) app.sleepTimer.cancel() else app.startTimer(minutes) },
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            app.lightOn = false
            app.cancelTimerIfIdle()
        }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun setBacklight(value: Float) {
        val attrs = window.attributes
        if (attrs.screenBrightness != value) {
            attrs.screenBrightness = value
            window.attributes = attrs
        }
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
