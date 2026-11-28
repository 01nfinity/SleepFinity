package io.github.sleepfinity.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.sleepfinity.data.LightMode
import io.github.sleepfinity.data.Settings
import io.github.sleepfinity.light.LightMath
import io.github.sleepfinity.service.PlayerState
import kotlin.math.cos
import kotlin.math.sin

private val Rainbow = (0..6).map { Color(LightMath.hsvToArgb(it * 60f, 0.85f, 1f)) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    settings: Settings,
    player: PlayerState,
    onLightMode: (LightMode) -> Unit,
    onPickColor: () -> Unit,
    onTurnOn: () -> Unit,
    onSettings: () -> Unit,
    onSounds: () -> Unit,
    onToggleSound: () -> Unit,
) {
    Scaffold(topBar = { TopAppBar(title = { Text("SleepFinity") }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .centeredMaxWidth(720.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Light", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            val modes = LightMode.entries
            modes.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { mode ->
                        ModeTile(
                            label = mode.label,
                            selected = settings.lightMode == mode,
                            onClick = {
                                onLightMode(mode)
                                if (mode == LightMode.SOLID) onPickColor()
                            },
                            modifier = Modifier.weight(1f),
                        ) { ModeIcon(mode, settings.solidColor) }
                    }
                }
            }

            TurnOnButton(settings, onTurnOn)

            Text("Sound", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(112.dp)) {
                SmallTile(onSounds, Modifier.weight(1f)) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(32.dp))
                    Text(player.type.title, style = MaterialTheme.typography.labelLarge)
                }
                SmallTile(onToggleSound, Modifier.weight(1f), highlighted = player.playing) {
                    Icon(
                        if (player.playing) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = null, modifier = Modifier.size(32.dp),
                    )
                    Text(if (player.playing) "Sound on" else "Sound off", style = MaterialTheme.typography.labelLarge)
                }
                SmallTile(onSettings, Modifier.weight(1f)) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(32.dp))
                    Text("Settings", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ModeTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) c.primaryContainer else c.surfaceContainer,
            contentColor = if (selected) c.onPrimaryContainer else c.onSurface,
        ),
        border = if (selected) BorderStroke(2.dp, c.primary) else null,
        modifier = modifier.height(116.dp).semantics { this.selected = selected },
    ) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            icon()
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SmallTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) c.secondaryContainer else c.surfaceContainer,
            contentColor = if (highlighted) c.onSecondaryContainer else c.onSurface,
        ),
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            Modifier.fillMaxSize().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) { content() }
    }
}

@Composable
private fun TurnOnButton(settings: Settings, onClick: () -> Unit) {
    val brush = when (settings.lightMode) {
        LightMode.CYCLE -> Brush.horizontalGradient(Rainbow)
        LightMode.SOLID -> Brush.linearGradient(listOf(Color(settings.solidColor), Color(settings.solidColor)))
        LightMode.MOON -> Brush.verticalGradient(listOf(Color(0xFF111C44), Color(0xFF2E3A70)))
        LightMode.CANDLE -> Brush.radialGradient(listOf(Color(0xFFB0602A), Color(0xFF3A1C08)))
        LightMode.STARS -> Brush.verticalGradient(listOf(Color(0xFF02030A), Color(0xFF1B2250)))
        LightMode.WATER -> Brush.verticalGradient(listOf(Color(0xFF1A3656), Color(0xFF081928)))
    }
    val iconColor = when (settings.lightMode) {
        LightMode.CYCLE -> Color.White
        LightMode.SOLID -> Color(LightMath.clockColorFor(settings.solidColor)).copy(alpha = 1f)
        else -> Color.White
    }
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().height(136.dp),
    ) {
        Box(Modifier.fillMaxSize().background(brush), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = iconColor, modifier = Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Text("Turn on light", color = iconColor, style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}

@Composable
private fun ModeIcon(mode: LightMode, solidColor: Int) {
    val size = Modifier.size(48.dp)
    when (mode) {
        LightMode.CYCLE -> CycleDots(size)
        LightMode.SOLID -> Box(contentAlignment = Alignment.BottomEnd) {
            Icon(Icons.Filled.Palette, contentDescription = null, modifier = size)
            Box(
                Modifier.size(20.dp).clip(CircleShape).background(Color(solidColor))
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
            )
        }
        LightMode.MOON -> Icon(Icons.Filled.NightsStay, contentDescription = null, modifier = size, tint = Color(0xFFD4A93C))
        LightMode.CANDLE -> Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, modifier = size, tint = Color(0xFFFF9A3C))
        LightMode.STARS -> Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = size, tint = Color(0xFF9FB4FF))
        LightMode.WATER -> Icon(Icons.Filled.Water, contentDescription = null, modifier = size, tint = Color(0xFF5BA4C8))
    }
}

/** Three colored dots on a circle, like a color wheel turning. */
@Composable
private fun CycleDots(modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        val dot = r * 0.32f
        listOf(0xFF29B6F6, 0xFFF06292, 0xFFFFB74D).forEachIndexed { i, argb ->
            val a = Math.toRadians(-90.0 + i * 120.0)
            drawCircle(
                Color(argb), radius = dot,
                center = center + Offset(((r - dot) * cos(a)).toFloat(), ((r - dot) * sin(a)).toFloat()),
            )
        }
    }
}
