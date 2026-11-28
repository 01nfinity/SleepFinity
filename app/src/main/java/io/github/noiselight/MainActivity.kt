package io.github.noiselight

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.noiselight.data.Settings
import io.github.noiselight.ui.SoundScreen
import io.github.noiselight.ui.theme.NoiseLightTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as NoiseLightApp

        lifecycleScope.launch {
            val saved = app.settings.settings.first()
            app.player.restore(saved.noiseType, saved.volume)
        }

        setContent {
            val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
            val state by app.player.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            NoiseLightTheme(settings.themeMode) {
                SoundScreen(
                    state = state,
                    themeMode = settings.themeMode,
                    onSelect = { type ->
                        app.player.selectType(type)
                        scope.launch { app.settings.setNoiseType(type) }
                    },
                    onToggle = {
                        if (!state.playing) askForNotifications()
                        app.player.toggle()
                    },
                    onVolume = app.player::setVolume,
                    onVolumeDone = { scope.launch { app.settings.setVolume(app.player.state.value.volume) } },
                    onThemeMode = { mode -> scope.launch { app.settings.setThemeMode(mode) } },
                )
            }
        }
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
