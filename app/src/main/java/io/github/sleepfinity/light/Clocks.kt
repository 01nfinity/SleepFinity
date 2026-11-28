package io.github.sleepfinity.light

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Current local time, updated at the start of every second. */
@Composable
fun rememberTime(): State<LocalTime> = produceState(LocalTime.now()) {
    while (true) {
        value = LocalTime.now()
        delay(1000L - (System.currentTimeMillis() % 1000L) + 5)
    }
}

@Composable
fun DigitalClock(time: LocalTime, use24h: Boolean, color: Color, scale: Float, modifier: Modifier = Modifier) {
    val (text, suffix) = LightMath.formatTime(time.hour, time.minute, use24h)
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = modifier.semantics { contentDescription = text + (suffix?.let { " $it" } ?: "") },
    ) {
        Text(
            text,
            color = color,
            fontSize = (76 * scale).sp,
            fontWeight = FontWeight.Light,
            letterSpacing = (-1).sp,
        )
        if (suffix != null) {
            Text(
                suffix,
                color = color,
                fontSize = (22 * scale).sp,
                fontWeight = FontWeight.Normal,
                modifier = Modifier.padding(start = (6 * scale).dp, bottom = (14 * scale).dp),
            )
        }
    }
}

@Composable
fun AnalogClock(time: LocalTime, color: Color, scale: Float, modifier: Modifier = Modifier) {
    val desc = LightMath.formatTime(time.hour, time.minute, use24h = false).let { "${it.first} ${it.second}" }
    Canvas(modifier.size((200 * scale).dp).semantics { contentDescription = desc }) {
        val r = min(size.width, size.height) / 2f
        val c = center
        // Hour marks: longer at 12/3/6/9.
        for (i in 0 until 12) {
            val a = i * PI / 6
            val major = i % 3 == 0
            val inner = r * if (major) 0.80f else 0.88f
            drawLine(
                color, c + polar(a, inner), c + polar(a, r * 0.96f),
                strokeWidth = r * if (major) 0.045f else 0.025f, cap = StrokeCap.Round,
            )
        }
        val minutes = time.minute + time.second / 60f
        val hours = (time.hour % 12) + minutes / 60f
        hand(c, hours / 12f, r * 0.50f, r * 0.07f, color)
        hand(c, minutes / 60f, r * 0.74f, r * 0.045f, color)
        drawCircle(color, radius = r * 0.06f, center = c)
    }
}

private fun polar(angleFromTop: Double, length: Float) =
    Offset((length * sin(angleFromTop)).toFloat(), (-length * cos(angleFromTop)).toFloat())

private fun DrawScope.hand(c: Offset, fraction: Float, length: Float, width: Float, color: Color) {
    val a = fraction * 2 * PI
    drawLine(color, c - polar(a, length * 0.12f), c + polar(a, length), strokeWidth = width, cap = StrokeCap.Round)
}
