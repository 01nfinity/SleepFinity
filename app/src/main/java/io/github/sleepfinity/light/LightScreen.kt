package io.github.sleepfinity.light

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.sleepfinity.data.ClockFormat
import io.github.sleepfinity.data.ClockStyle
import io.github.sleepfinity.data.LightMode
import io.github.sleepfinity.data.Settings
import io.github.sleepfinity.service.SleepTimerState
import io.github.sleepfinity.service.TimerPhase
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun LightScreen(
    settings: Settings,
    soundPlaying: Boolean,
    timer: SleepTimerState?,
    onToggleSound: () -> Unit,
    volume: Float,
    /** Live volume changes while dragging; [onVolumeDone] saves it. */
    onVolume: (Float) -> Unit,
    onVolumeDone: () -> Unit,
    onClose: () -> Unit,
    /** Live screen backlight to apply to the window, 0..1. */
    onWindowBrightness: (Float) -> Unit,
    /** Save the chosen light level when a swipe ends. */
    onLevelChosen: (Float) -> Unit,
    /** Start a timer for this many minutes, or cancel it with null. */
    onTimer: (Int?) -> Unit,
) {
    // ---- light level (swipe up/down) ----
    var level by remember { mutableFloatStateOf(settings.lightBrightness) }
    var dragging by remember { mutableStateOf(false) }
    var showLevel by remember { mutableStateOf(false) }
    LaunchedEffect(dragging) {
        if (dragging) showLevel = true else { delay(1200); showLevel = false }
    }

    // ---- sleep timer phase ----
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(timer) {
        while (timer != null) {
            now = SystemClock.elapsedRealtime()
            // Smooth updates while fading, once a second otherwise.
            if (now >= timer.fadeStartsAt) withFrameNanos { } else delay(1000)
        }
    }
    val phase = timer?.let { TimerPhase.at(now, it) }
    // Once a fade has (almost) reached black, stay dark while the light closes,
    // so clearing the timer doesn't flash the screen bright for a frame.
    var fadedOut by remember { mutableStateOf(false) }
    if (timer != null) fadedOut = phase == TimerPhase.Done || (phase as? TimerPhase.Fading)?.level?.let { it < 0.03f } == true
    val fade = when {
        phase is TimerPhase.Fading -> phase.level
        phase == TimerPhase.Done || (timer == null && fadedOut) -> 0f
        else -> 1f
    }

    LaunchedEffect(level, fade) { onWindowBrightness(LightMath.windowBrightness(level * fade)) }

    // ---- colors ----
    val base = baseLightColor(settings)
    val background = Color(LightMath.scaleColor(base, LightMath.colorScale(level, fade)))
    val clockTarget = Color(LightMath.clockColorFor(background.toArgbInt()))
    val clockColor by animateColorAsState(clockTarget.copy(alpha = clockTarget.alpha * fade), tween(1500), label = "clock")

    // ---- overlay controls ----
    var controlsVisible by remember { mutableStateOf(false) }
    var pickingTimer by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    LaunchedEffect(interaction, pickingTimer) {
        if (controlsVisible && !pickingTimer) { delay(4000); controlsVisible = false }
    }

    val time by rememberTime()
    val context = LocalContext.current
    val use24h = when (settings.clockFormat) {
        ClockFormat.SYSTEM -> DateFormat.is24HourFormat(context)
        ClockFormat.H12 -> false
        ClockFormat.H24 -> true
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(background)
            .pointerInput(Unit) {
                detectTapGestures { controlsVisible = !controlsVisible; interaction++ }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false; onLevelChosen(level) },
                    onDragCancel = { dragging = false; onLevelChosen(level) },
                ) { change, dy ->
                    change.consume()
                    level = LightMath.dragLevel(level, dy, size.height.toFloat())
                }
            }
            .semantics { contentDescription = "Night light. Swipe up or down to change brightness. Tap for controls." },
    ) {
        if (settings.lightMode.isScene) {
            val sceneTime by rememberSceneTime()
            Scene(settings.lightMode, sceneTime, Modifier.fillMaxSize())
            // Dimming (swipe level and sleep-timer fade) as a black veil over the scene.
            Box(
                Modifier.fillMaxSize().background(
                    Color.Black.copy(alpha = 1f - LightMath.colorScale(level, fade)),
                ),
            )
        }
        if (settings.clockEnabled) {
            val (dx, dy) = LightMath.burnInOffsetDp(time.hour * 60 + time.minute)
            val scale = settings.clockSize.scale
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = maxHeight * 0.16f)
                    .offset(dx.dp, dy.dp),
            ) {
                when (settings.clockStyle) {
                    ClockStyle.DIGITAL -> DigitalClock(time, use24h, clockColor, scale)
                    ClockStyle.ANALOG -> AnalogClock(time, clockColor, scale)
                }
            }
        }

        AnimatedVisibility(
            visible = showLevel,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            LevelIndicator(level, clockTarget)
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    OverlayButton(
                        color = clockTarget,
                        label = if (soundPlaying) "Sound on" else "Sound off",
                        onClick = { onToggleSound(); interaction++ },
                    ) {
                        Icon(
                            if (soundPlaying) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (soundPlaying) "Stop sound" else "Play sound",
                            tint = clockTarget, modifier = Modifier.size(32.dp),
                        )
                    }
                    OverlayButton(
                        color = clockTarget,
                        label = when (phase) {
                            is TimerPhase.Running -> TimerPhase.formatRemaining(phase.remainingMs)
                            is TimerPhase.Fading -> "Fading…"
                            else -> "Timer"
                        },
                        onClick = { pickingTimer = true; interaction++ },
                    ) {
                        Icon(Icons.Filled.Bedtime, contentDescription = "Sleep timer", tint = clockTarget, modifier = Modifier.size(32.dp))
                    }
                    OverlayButton(color = clockTarget, label = "Close", onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Turn off light", tint = clockTarget, modifier = Modifier.size(32.dp))
                    }
                }
                if (soundPlaying) {
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(300.dp)) {
                        Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = null, tint = clockTarget)
                        Slider(
                            value = volume,
                            onValueChange = { onVolume(it); interaction++ },
                            onValueChangeFinished = onVolumeDone,
                            colors = SliderDefaults.colors(
                                thumbColor = clockTarget,
                                activeTrackColor = clockTarget,
                                inactiveTrackColor = clockTarget.copy(alpha = 0.3f),
                            ),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                .semantics { contentDescription = "Volume" },
                        )
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = clockTarget)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text("Swipe up or down to dim", color = clockTarget, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (pickingTimer) {
        TimerDialog(
            running = timer != null,
            onPick = { minutes -> pickingTimer = false; interaction++; onTimer(minutes) },
            onDismiss = { pickingTimer = false; interaction++ },
        )
    }
}

@Composable
private fun OverlayButton(color: Color, label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(72.dp).border(3.dp, color, CircleShape),
            content = icon,
        )
        Spacer(Modifier.height(8.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun LevelIndicator(level: Float, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(color.copy(alpha = 0.18f), RoundedCornerShape(32.dp))
            .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
        Icon(Icons.Filled.WbSunny, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Text("${(level * 100).roundToInt()}%", color = color, style = MaterialTheme.typography.headlineSmall)
    }
}

private val TimerChoices = listOf(15, 30, 60, 120, 240, 480)

private fun minutesLabel(m: Int) = if (m < 60) "$m minutes" else if (m == 60) "1 hour" else "${m / 60} hours"

@Composable
private fun TimerDialog(running: Boolean, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sleep timer") },
        text = {
            Column {
                Text(
                    "Sound and light fade out gently at the end.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                if (running) TimerRow("Turn timer off", selected = false) { onPick(null) }
                TimerChoices.forEach { m -> TimerRow(minutesLabel(m), selected = false) { onPick(m) } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TimerRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** The undimmed light color: fixed, or a smoothly cycling hue. ARGB. */
@Composable
private fun baseLightColor(settings: Settings): Int = when (settings.lightMode) {
    LightMode.SOLID -> animateColorAsState(Color(settings.solidColor), tween(800), label = "solid").value.toArgbInt()
    LightMode.CYCLE -> {
        val speed by rememberUpdatedState(settings.cycleSpeed)
        var phase by remember { mutableDoubleStateOf(0.0) }
        LaunchedEffect(Unit) {
            var last = withFrameNanos { it }
            while (true) {
                withFrameNanos { t ->
                    phase = LightMath.advancePhase(phase, (t - last) / 1e6, speed)
                    last = t
                }
            }
        }
        LightMath.cycleColor(phase)
    }
    else -> SceneMath.representativeColor(settings.lightMode)
}

private fun Color.toArgbInt(): Int = LightMath.argb(
    (alpha * 255).roundToInt(), (red * 255).roundToInt(), (green * 255).roundToInt(), (blue * 255).roundToInt(),
)
