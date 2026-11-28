package io.github.noiselight.light

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import io.github.noiselight.data.ClockFormat
import io.github.noiselight.data.ClockStyle
import io.github.noiselight.data.LightMode
import io.github.noiselight.data.Settings
import kotlinx.coroutines.delay

@Composable
fun LightScreen(
    settings: Settings,
    soundPlaying: Boolean,
    onToggleSound: () -> Unit,
    onClose: () -> Unit,
) {
    val background = lightColor(settings)
    val clockColor by animateColorAsState(
        Color(LightMath.clockColorFor(background.toArgbInt())), tween(1500), label = "clock",
    )

    var controlsVisible by remember { mutableStateOf(false) }
    var tapCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(tapCount) {
        if (controlsVisible) { delay(4000); controlsVisible = false }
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
                detectTapGestures { controlsVisible = !controlsVisible; tapCount++ }
            },
    ) {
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
            visible = controlsVisible,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                OverlayButton(clockColor, { onToggleSound(); tapCount++ }) {
                    Icon(
                        if (soundPlaying) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = if (soundPlaying) "Stop sound" else "Play sound",
                        tint = clockColor, modifier = Modifier.size(36.dp),
                    )
                }
                OverlayButton(clockColor, onClose) {
                    Icon(
                        Icons.Filled.Close, contentDescription = "Turn off light",
                        tint = clockColor, modifier = Modifier.size(36.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayButton(color: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(80.dp).border(3.dp, color, CircleShape),
        content = content,
    )
}

/** The current light color: a fixed color, or a smoothly cycling hue. */
@Composable
private fun lightColor(settings: Settings): Color = when (settings.lightMode) {
    LightMode.SOLID -> animateColorAsState(Color(settings.solidColor), tween(800), label = "solid").value
    LightMode.CYCLE -> {
        val speed by rememberUpdatedState(settings.cycleSpeed)
        var phase by remember { mutableDoubleStateOf(0.0) }
        LaunchedEffect(Unit) {
            var last = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    phase = LightMath.advancePhase(phase, (now - last) / 1e6, speed)
                    last = now
                }
            }
        }
        Color(LightMath.cycleColor(phase))
    }
}

private fun Color.toArgbInt(): Int = LightMath.argb(
    (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt(),
)
