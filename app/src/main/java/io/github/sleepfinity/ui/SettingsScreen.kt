package io.github.sleepfinity.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import io.github.sleepfinity.BuildConfig
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.sleepfinity.data.ClockFormat
import io.github.sleepfinity.data.ClockSize
import io.github.sleepfinity.data.ClockStyle
import io.github.sleepfinity.data.Settings
import io.github.sleepfinity.data.ThemeMode

class SettingsActions(
    val onThemeMode: (ThemeMode) -> Unit,
    val onClockEnabled: (Boolean) -> Unit,
    val onClockStyle: (ClockStyle) -> Unit,
    val onClockFormat: (ClockFormat) -> Unit,
    val onClockSize: (ClockSize) -> Unit,
    val onCycleSpeed: (Float) -> Unit,
    val onSleepEnabled: (Boolean) -> Unit,
    val onSleepMinutes: (Int) -> Unit,
    val onSleepFade: (Int) -> Unit,
    val onOpenUrl: (String) -> Unit,
)

private data class Credit(val sound: String, val title: String, val by: String, val url: String)

private val SoundCredits = listOf(
    Credit("Light rain", "Rain Falling On The Greenhouse", "WhiteNoiseSleeper", "https://freesound.org/s/725603/"),
    Credit("Heavy rain", "Rain heavy 1 (rural)", "jmbphilmes", "https://freesound.org/s/200270/"),
    Credit("Thunderstorm", "Rainstorm V3", "esh9419", "https://freesound.org/s/234340/"),
    Credit("Ocean waves", "Big waves hit land", "straget", "https://freesound.org/s/412308/"),
    Credit("Stream", "Stream Wyre forest", "turbostream", "https://freesound.org/s/220528/"),
    Credit("Crickets", "Night Crickets Back Porch", "hdfreema", "https://freesound.org/s/333221/"),
    Credit("Heartbeat", "Heartbeats 61", "patobottos", "https://freesound.org/s/369017/"),
)

private const val SOURCE_URL = "https://github.com/01nfinity/SleepFinity"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: Settings, actions: SettingsActions, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .centeredMaxWidth(640.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("Appearance")
            Label("Theme")
            Choice(ThemeMode.entries, settings.themeMode, { it.label }, actions.onThemeMode)

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Section("Clock")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Show clock on the light", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = settings.clockEnabled, onCheckedChange = actions.onClockEnabled)
            }
            if (settings.clockEnabled) {
                Label("Style")
                Choice(ClockStyle.entries, settings.clockStyle, { it.label }, actions.onClockStyle)
                if (settings.clockStyle == ClockStyle.DIGITAL) {
                    Label("Time format")
                    Choice(ClockFormat.entries, settings.clockFormat, { it.label }, actions.onClockFormat)
                }
                Label("Size")
                Choice(ClockSize.entries, settings.clockSize, { it.label }, actions.onClockSize)
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Section("Sleep timer")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Start automatically", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "When the light or sound turns on. You can also set a timer from the light's controls.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.sleepTimerEnabled, onCheckedChange = actions.onSleepEnabled)
            }
            if (settings.sleepTimerEnabled) {
                Label("Turn off after")
                Choice(
                    Settings.TIMER_PRESETS_MIN, settings.sleepTimerMinutes,
                    { m -> if (m < 60) "${m}m" else "${m / 60}h" }, actions.onSleepMinutes,
                )
            }
            Label("Fade out over the last")
            Choice(Settings.FADE_PRESETS_MIN, settings.sleepFadeMinutes, { m -> "$m min" }, actions.onSleepFade)

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Section("Color cycle")
            Label("Speed")
            // Local state while dragging; saved when released.
            var speed by remember(settings.cycleSpeed) { mutableFloatStateOf(settings.cycleSpeed) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Slow", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = speed,
                    onValueChange = { speed = it },
                    onValueChangeFinished = { actions.onCycleSpeed(speed) },
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Text("Fast", style = MaterialTheme.typography.labelMedium)
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Section("About")
            var showCredits by remember { mutableStateOf(false) }
            Text("SleepFinity ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Free and open source under the GPL-3.0 license. No ads, no tracking, no internet access.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { actions.onOpenUrl(SOURCE_URL) }) { Text("Source code") }
                OutlinedButton(onClick = { showCredits = true }) { Text("Sound credits") }
            }
            if (showCredits) {
                AlertDialog(
                    onDismissRequest = { showCredits = false },
                    confirmButton = { TextButton(onClick = { showCredits = false }) { Text("Close") } },
                    title = { Text("Sound credits") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Nature sounds are public-domain (CC0) recordings from Freesound. Thank you to these recordists:",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            SoundCredits.forEach { c ->
                                Column(Modifier.fillMaxWidth().clickable { actions.onOpenUrl(c.url) }) {
                                    Text(c.sound, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "“${c.title}” by ${c.by}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Section(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, o ->
            SegmentedButton(
                selected = o == selected,
                onClick = { onSelect(o) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                label = { Text(label(o)) },
            )
        }
    }
}
