package io.github.noiselight.ui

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
import androidx.compose.material3.ExperimentalMaterial3Api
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
import io.github.noiselight.data.ClockFormat
import io.github.noiselight.data.ClockSize
import io.github.noiselight.data.ClockStyle
import io.github.noiselight.data.Settings
import io.github.noiselight.data.ThemeMode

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
)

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
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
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
