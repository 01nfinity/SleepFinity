package io.github.sleepfinity

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.sleepfinity.data.Settings
import io.github.sleepfinity.light.LightActivity
import io.github.sleepfinity.ui.ColorPickerDialog
import io.github.sleepfinity.ui.HomeScreen
import io.github.sleepfinity.ui.SettingsActions
import io.github.sleepfinity.ui.SettingsScreen
import io.github.sleepfinity.ui.SoundScreen
import io.github.sleepfinity.ui.theme.SleepFinityTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class Screen { HOME, SOUNDS, SETTINGS }

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SleepFinityApp
        val repo = app.settings
        val player = app.player

        lifecycleScope.launch {
            val saved = repo.settings.first()
            player.restore(saved.noiseType, saved.volume)
        }

        // Debug builds only: start a short timer from adb to test the fade, e.g.
        // adb shell am start -n io.github.sleepfinity/.MainActivity --ei debug_timer_sec 20 --ei debug_fade_sec 10
        handleDebugIntent(intent)

        setContent {
            val settings by repo.settings.collectAsStateWithLifecycle(Settings())
            val state by player.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
            var pickingColor by rememberSaveable { mutableStateOf(false) }

            BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }

            val toggleSound = {
                if (!state.playing) askForNotifications()
                app.toggleSound()
            }

            SleepFinityTheme(settings.themeMode) {
                when (screen) {
                    Screen.HOME -> HomeScreen(
                        settings = settings,
                        player = state,
                        onLightMode = { m -> scope.launch { repo.setLightMode(m) } },
                        onPickColor = { pickingColor = true },
                        onTurnOn = { startActivity(Intent(this, LightActivity::class.java)) },
                        onSettings = { screen = Screen.SETTINGS },
                        onSounds = { screen = Screen.SOUNDS },
                        onToggleSound = toggleSound,
                    )
                    Screen.SOUNDS -> SoundScreen(
                        state = state,
                        onSelect = { type ->
                            player.selectType(type)
                            scope.launch { repo.setNoiseType(type) }
                        },
                        onToggle = toggleSound,
                        onVolume = player::setVolume,
                        onVolumeDone = { scope.launch { repo.setVolume(player.state.value.volume) } },
                        onBack = { screen = Screen.HOME },
                    )
                    Screen.SETTINGS -> SettingsScreen(
                        settings = settings,
                        actions = SettingsActions(
                            onThemeMode = { v -> scope.launch { repo.setThemeMode(v) } },
                            onClockEnabled = { v -> scope.launch { repo.setClockEnabled(v) } },
                            onClockStyle = { v -> scope.launch { repo.setClockStyle(v) } },
                            onClockFormat = { v -> scope.launch { repo.setClockFormat(v) } },
                            onClockSize = { v -> scope.launch { repo.setClockSize(v) } },
                            onCycleSpeed = { v -> scope.launch { repo.setCycleSpeed(v) } },
                            onSleepEnabled = { v -> scope.launch { repo.setSleepTimerEnabled(v) } },
                            onSleepMinutes = { v -> scope.launch { repo.setSleepTimerMinutes(v) } },
                            onSleepFade = { v -> scope.launch { repo.setSleepFadeMinutes(v) } },
                            onOpenUrl = { url ->
                                runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                            },
                        ),
                        onBack = { screen = Screen.HOME },
                    )
                }

                if (pickingColor) {
                    ColorPickerDialog(
                        initial = settings.solidColor,
                        onDismiss = { pickingColor = false },
                        onPick = { c ->
                            pickingColor = false
                            scope.launch { repo.setSolidColor(c) }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDebugIntent(intent)
    }

    private fun handleDebugIntent(intent: Intent) {
        if (!BuildConfig.DEBUG || !intent.hasExtra("debug_timer_sec")) return
        val sec = intent.getIntExtra("debug_timer_sec", 20)
        val fade = intent.getIntExtra("debug_fade_sec", 10)
        (application as SleepFinityApp).sleepTimer.start(sec * 1000L, fade * 1000L)
        startActivity(Intent(this, LightActivity::class.java))
    }

    /** Android 13+: needed for the "playing" notification with its Stop button. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
