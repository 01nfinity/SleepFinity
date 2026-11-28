package io.github.sleepfinity.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.sleepfinity.audio.NoiseType
import io.github.sleepfinity.audio.SoundCategory
import io.github.sleepfinity.service.PlayerState

private val NoiseType.icon: ImageVector
    get() = when (this) {
        NoiseType.WHITE -> Icons.Filled.GraphicEq
        NoiseType.PINK -> Icons.Filled.Equalizer
        NoiseType.BROWN -> Icons.Filled.Landscape
        NoiseType.GREEN -> Icons.Filled.Park
        NoiseType.GREY -> Icons.Filled.Cloud
        NoiseType.FAN -> Icons.Filled.Air
        NoiseType.LIGHT_RAIN -> Icons.Filled.WaterDrop
        NoiseType.HEAVY_RAIN -> Icons.Filled.Umbrella
        NoiseType.THUNDERSTORM -> Icons.Filled.Thunderstorm
        NoiseType.OCEAN -> Icons.Filled.Waves
        NoiseType.STREAM -> Icons.Filled.Forest
        NoiseType.CRICKETS -> Icons.Filled.Grass
        NoiseType.HEARTBEAT -> Icons.Filled.MonitorHeart
    }

private val NoiseType.swatch: Color
    get() = when (this) {
        NoiseType.WHITE -> Color(0xFFF2F2F2)
        NoiseType.PINK -> Color(0xFFF48FB1)
        NoiseType.BROWN -> Color(0xFF8D6E63)
        NoiseType.GREEN -> Color(0xFF81C784)
        NoiseType.GREY -> Color(0xFF9E9E9E)
        NoiseType.FAN -> Color(0xFF90CAF9)
        NoiseType.LIGHT_RAIN -> Color(0xFF80DEEA)
        NoiseType.HEAVY_RAIN -> Color(0xFF4FC3F7)
        NoiseType.THUNDERSTORM -> Color(0xFF7986CB)
        NoiseType.OCEAN -> Color(0xFF26A69A)
        NoiseType.STREAM -> Color(0xFF4DB6AC)
        NoiseType.CRICKETS -> Color(0xFFAED581)
        NoiseType.HEARTBEAT -> Color(0xFFE57373)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundScreen(
    state: PlayerState,
    onSelect: (NoiseType) -> Unit,
    onToggle: () -> Unit,
    onVolume: (Float) -> Unit,
    onVolumeDone: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sounds") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            LargeFloatingActionButton(onClick = onToggle) {
                Icon(
                    if (state.playing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (state.playing) "Stop" else "Play",
                    modifier = Modifier.size(40.dp),
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).centeredMaxWidth(1000.dp)) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 168.dp), // 2 columns on phones, more on tablets
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                SoundCategory.entries.forEach { category ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = category) {
                        Text(
                            category.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(NoiseType.entries.filter { it.category == category }, key = { it }) { type ->
                        NoiseTile(type, selected = type == state.type, playing = state.playing) { onSelect(type) }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 120.dp, bottom = 40.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = null)
                Slider(
                    value = state.volume,
                    onValueChange = onVolume,
                    onValueChangeFinished = onVolumeDone,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
            }
        }
    }
}

@Composable
private fun NoiseTile(type: NoiseType, selected: Boolean, playing: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) colors.primaryContainer else colors.surfaceContainer,
            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        ),
        border = if (selected && playing) BorderStroke(2.dp, colors.primary) else null,
        modifier = Modifier.height(132.dp).semantics { this.selected = selected },
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(type.icon, contentDescription = null, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(12.dp).background(type.swatch, CircleShape)
                        .border(1.dp, colors.outline.copy(alpha = 0.5f), CircleShape),
                )
            }
            Column {
                Text(type.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(type.description, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            }
        }
    }
}
