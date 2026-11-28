package io.github.sleepfinity.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.sleepfinity.light.LightMath

/** Night-friendly presets: warm tones first, since blue light is harsher at night. */
private val Presets = listOf(
    0xFFFF9A3C, 0xFFFF6B3D, 0xFFE53935, 0xFFFFD54F, 0xFFF48FB1,
    0xFFAB47BC, 0xFF5C6BC0, 0xFF29B6F6, 0xFF26A69A, 0xFF9CCC65,
).map { it.toInt() }

@Composable
fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val hsv0 = remember { LightMath.argbToHsv(initial) }
    var hue by remember { mutableFloatStateOf(hsv0[0]) }
    var sat by remember { mutableFloatStateOf(hsv0[1]) }
    var value by remember { mutableFloatStateOf(hsv0[2]) }
    val color = LightMath.hsvToArgb(hue, sat, value)
    var hexText by remember { mutableStateOf(LightMath.formatHex(initial)) }
    var hexFocused by remember { mutableStateOf(false) }
    if (!hexFocused) hexText = LightMath.formatHex(color)

    fun setColor(c: Int) {
        val hsv = LightMath.argbToHsv(c)
        if (hsv[1] > 0f) hue = hsv[0]
        sat = hsv[1]; value = hsv[2]
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(color) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Light color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SatValSquare(hue, sat, value) { s, v -> sat = s; value = v }
                HueBar(hue) { hue = it }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(Color(color))
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
                    Spacer(Modifier.width(16.dp))
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { t ->
                            hexText = t.uppercase().take(7)
                            LightMath.parseHex(hexText)?.let(::setColor)
                        },
                        label = { Text("Hex") },
                        singleLine = true,
                        isError = LightMath.parseHex(hexText) == null,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            keyboardType = KeyboardType.Ascii,
                        ),
                        modifier = Modifier.weight(1f).onFocusChanged { hexFocused = it.isFocused },
                    )
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Presets.forEach { p ->
                        Box(
                            Modifier.size(24.dp).clip(CircleShape).background(Color(p))
                                .border(
                                    if (p == color) 2.dp else 0.dp,
                                    MaterialTheme.colorScheme.onSurface, CircleShape,
                                )
                                .clickable { setColor(p) }
                                .semantics { contentDescription = "Preset ${LightMath.formatHex(p)}" },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun SatValSquare(hue: Float, sat: Float, value: Float, onChange: (Float, Float) -> Unit) {
    val pure = Color(LightMath.hsvToArgb(hue, 1f, 1f))
    fun update(pos: Offset, w: Float, h: Float) =
        onChange((pos.x / w).coerceIn(0f, 1f), 1f - (pos.y / h).coerceIn(0f, 1f))

    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.4f)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectTapGestures { update(it, size.width.toFloat(), size.height.toFloat()) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    update(change.position, size.width.toFloat(), size.height.toFloat())
                }
            }
            .semantics { contentDescription = "Saturation and brightness" },
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val c = Offset(sat * size.width, (1 - value) * size.height)
        drawCircle(Color.White, radius = 11.dp.toPx(), center = c, style = Stroke(3.dp.toPx()))
        drawCircle(Color.Black, radius = 13.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))
    }
}

@Composable
private fun HueBar(hue: Float, onChange: (Float) -> Unit) {
    val rainbow = remember { (0..6).map { Color(LightMath.hsvToArgb(it * 60f, 1f, 1f)) } }
    fun update(x: Float, w: Float) = onChange((x / w).coerceIn(0f, 0.9999f) * 360f)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) { detectTapGestures { update(it.x, size.width.toFloat()) } }
            .pointerInput(Unit) {
                detectDragGestures { change, _ -> update(change.position.x, size.width.toFloat()) }
            }
            .semantics { contentDescription = "Hue" },
    ) {
        drawRect(Brush.horizontalGradient(rainbow))
        val x = hue / 360f * size.width
        drawCircle(Color.White, radius = size.height / 2 - 2.dp.toPx(), center = Offset(x, size.height / 2), style = Stroke(3.dp.toPx()))
    }
}
