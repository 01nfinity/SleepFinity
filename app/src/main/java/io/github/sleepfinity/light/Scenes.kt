package io.github.sleepfinity.light

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import io.github.sleepfinity.data.LightMode
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.sin

/** Seconds since the scene started, updated ~30 times a second (smooth, but easy on the battery). */
@Composable
fun rememberSceneTime(): State<Double> = produceState(0.0) {
    val start = System.nanoTime()
    while (true) {
        value = (System.nanoTime() - start) / 1e9
        delay(33)
    }
}

/** Draws an animated scene filling [modifier]. */
@Composable
fun Scene(mode: LightMode, time: Double, modifier: Modifier = Modifier) {
    val stars = remember(mode) {
        when (mode) {
            LightMode.STARS -> SceneMath.starField(240, seed = 7)
            LightMode.MOON -> SceneMath.starField(60, seed = 3).filter { it.y < 0.6f }
            LightMode.WATER -> SceneMath.starField(40, seed = 5).filter { it.y < 0.4f }
            else -> emptyList()
        }
    }
    val path = remember { Path() }
    Canvas(modifier) {
        when (mode) {
            LightMode.MOON -> moon(time, stars, path)
            LightMode.CANDLE -> candle(time, path)
            LightMode.STARS -> starrySky(time, stars, path)
            LightMode.WATER -> water(time, stars, path)
            else -> Unit
        }
    }
}

// ---------------------------------------------------------------- shared

private val StarTints = listOf(Color(0xFFCFDBFF), Color(0xFFFFFFFF), Color(0xFFFFE6C2))

private fun DrawScope.drawStars(stars: List<SceneMath.Star>, t: Double, maxY: Float, glow: Boolean) {
    for (s in stars) {
        if (s.y > maxY) continue
        val a = SceneMath.twinkle(s, t)
        val c = StarTints[s.tint]
        val p = Offset(s.x * size.width, s.y * size.height)
        val r = s.radius * density
        if (glow && s.radius > 1.5f) drawCircle(c.copy(alpha = a * 0.18f), radius = r * 3.5f, center = p)
        drawCircle(c.copy(alpha = a), radius = r, center = p)
    }
}

// ---------------------------------------------------------------- moon over a lake

private fun DrawScope.moon(t: Double, stars: List<SceneMath.Star>, path: Path) {
    val w = size.width; val h = size.height
    val horizon = h * 0.64f

    // Sky
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF050918), 0.55f to Color(0xFF111C44), 1f to Color(0xFF26315F),
            startY = 0f, endY = horizon,
        ),
        size = Size(w, horizon),
    )
    drawStars(stars, t, maxY = 0.6f, glow = false)

    // Moon with a slowly breathing halo
    val mc = Offset(w * 0.70f, h * 0.33f)
    val mr = min(w, h) * 0.085f
    val breathe = 1f + 0.04f * sin(t * 0.25).toFloat()
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0x40F6EBCB), Color(0x14F6EBCB), Color.Transparent),
            center = mc, radius = mr * 4.5f * breathe,
        ),
        radius = mr * 4.5f * breathe, center = mc,
    )
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFFFFAEB), Color(0xFFEDE3C9)),
            center = mc + Offset(-mr * 0.3f, -mr * 0.3f), radius = mr * 1.4f,
        ),
        radius = mr, center = mc,
    )
    // Soft "seas" on the moon's face
    val sea = Color(0xFFD9CDAF).copy(alpha = 0.55f)
    drawCircle(sea, radius = mr * 0.28f, center = mc + Offset(-mr * 0.25f, -mr * 0.15f))
    drawCircle(sea, radius = mr * 0.18f, center = mc + Offset(mr * 0.30f, mr * 0.25f))
    drawCircle(sea, radius = mr * 0.12f, center = mc + Offset(mr * 0.05f, mr * 0.45f))

    // Thin clouds drifting past
    for (i in 0 until 2) {
        val speed = 0.006 + i * 0.004
        val x = (((t * speed + i * 0.55) % 1.4) - 0.2).toFloat() * w * 1.2f
        val y = h * (0.22f + i * 0.16f)
        val cw = w * (0.45f + i * 0.15f)
        val col = Color(0xFF8FA0D0).copy(alpha = 0.07f)
        drawOval(col, topLeft = Offset(x - cw / 2, y - h * 0.012f), size = Size(cw, h * 0.024f))
        drawOval(col, topLeft = Offset(x - cw * 0.3f, y - h * 0.024f), size = Size(cw * 0.6f, h * 0.03f))
    }

    // Far shore
    path.reset()
    path.moveTo(0f, horizon)
    val steps = 40
    for (i in 0..steps) {
        val x = i / steps.toFloat()
        val bump = (SceneMath.noise(x * 9.0, 99) * 0.018f + SceneMath.noise(x * 31.0, 98) * 0.006f) * h
        path.lineTo(x * w, horizon - bump)
    }
    path.lineTo(w, horizon + 2); path.lineTo(0f, horizon + 2); path.close()
    drawPath(path, Color(0xFF060914))

    // Lake
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF0D1838), Color(0xFF04060F)), startY = horizon, endY = h),
        topLeft = Offset(0f, horizon), size = Size(w, h - horizon),
    )
    // Moonlight shimmering on the water: streaks that widen toward the viewer.
    val rows = 34
    for (r in 0 until rows) {
        val f = r / rows.toFloat()
        val y = horizon + (h - horizon) * (0.02f + f * 0.95f)
        val wobble = sin(t * 0.9 + r * 1.7).toFloat()
        val len = mr * (0.4f + f * 2.4f) * (0.65f + 0.35f * wobble)
        val off = sin(t * 0.5 + r * 2.3).toFloat() * mr * 0.5f * f
        val a = (0.38f - f * 0.3f) * (0.6f + 0.4f * sin(t * 1.3 + r).toFloat())
        drawLine(
            Color(0xFFF3E6C4).copy(alpha = a.coerceIn(0f, 1f)),
            Offset(mc.x - len / 2 + off, y), Offset(mc.x + len / 2 + off, y),
            strokeWidth = (1.5f + f * 3f) * density, cap = StrokeCap.Round,
        )
    }
}

// ---------------------------------------------------------------- candle

private fun DrawScope.candle(t: Double, path: Path) {
    val w = size.width; val h = size.height
    val f = SceneMath.candleFlicker(t)
    val cx = w / 2
    val top = h * 0.62f
    val bodyW = w * 0.22f

    // Warm room glow, breathing with the flame
    val flameCenter = Offset(cx, top - h * 0.06f)
    drawRect(Color(0xFF0E0603))
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFF6B3711).copy(alpha = f.glow),
            0.45f to Color(0xFF3A1C08).copy(alpha = 0.8f * f.glow),
            1f to Color.Transparent,
            center = flameCenter, radius = h * 0.75f * f.glow,
        ),
        radius = h * 0.75f * f.glow, center = flameCenter,
    )

    // Candle body
    drawRect(
        Brush.horizontalGradient(
            listOf(Color(0xFFA8957A), Color(0xFFEFE3CF), Color(0xFFF7EEDD), Color(0xFFD9CBB2), Color(0xFF9C8A70)),
            startX = cx - bodyW / 2, endX = cx + bodyW / 2,
        ),
        topLeft = Offset(cx - bodyW / 2, top), size = Size(bodyW, h - top),
    )
    // Light from the flame on the upper wax
    drawRect(
        Brush.verticalGradient(
            listOf(Color(0x66FFB45A).copy(alpha = 0.45f * f.glow), Color.Transparent),
            startY = top, endY = top + h * 0.12f,
        ),
        topLeft = Offset(cx - bodyW / 2, top), size = Size(bodyW, h * 0.12f),
    )
    // Melted pool on top
    drawOval(
        Color(0xFFFFF2DC), topLeft = Offset(cx - bodyW / 2, top - h * 0.012f), size = Size(bodyW, h * 0.024f),
    )
    drawOval(
        Color(0xFFF2DFC0), topLeft = Offset(cx - bodyW * 0.38f, top - h * 0.007f), size = Size(bodyW * 0.76f, h * 0.014f),
    )
    // A wax drip
    drawRoundRect(
        Color(0xFFF4E8D3), topLeft = Offset(cx + bodyW * 0.28f, top), size = Size(bodyW * 0.09f, h * 0.06f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(bodyW * 0.05f),
    )

    // Wick
    val wickTop = top - h * 0.022f
    drawLine(Color(0xFF2A1A10), Offset(cx, top - h * 0.004f), Offset(cx + f.sway * 2 * density, wickTop), strokeWidth = 2.5f * density, cap = StrokeCap.Round)

    // Flame
    val base = wickTop + h * 0.004f
    val fh = h * 0.11f * f.height
    val fw = w * 0.036f
    flamePath(path, cx, base, fw, fh, f.sway * fw * 0.7f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0x55FFD27A), Color.Transparent), center = Offset(cx, base - fh * 0.5f), radius = fh * 1.3f),
        radius = fh * 1.3f, center = Offset(cx, base - fh * 0.5f),
    )
    drawPath(
        path,
        Brush.verticalGradient(
            0f to Color(0xFFFFF1B8), 0.45f to Color(0xFFFFB347), 0.85f to Color(0xFFFF7A1A), 1f to Color(0xFFB34A12),
            startY = base - fh, endY = base,
        ),
    )
    flamePath(path, cx, base - fh * 0.04f, fw * 0.5f, fh * 0.6f, f.sway * fw * 0.4f)
    drawPath(path, Color(0xFFFFFBEA))
    // Blue at the root of the flame
    drawOval(
        Color(0xFF5577FF).copy(alpha = 0.45f),
        topLeft = Offset(cx - fw * 0.35f, base - fh * 0.16f), size = Size(fw * 0.7f, fh * 0.18f),
    )
}

private fun flamePath(path: Path, cx: Float, base: Float, w: Float, h: Float, tipOffset: Float) {
    path.reset()
    path.moveTo(cx, base)
    path.cubicTo(cx - w, base - h * 0.12f, cx - w * 0.55f + tipOffset * 0.3f, base - h * 0.7f, cx + tipOffset, base - h)
    path.cubicTo(cx + w * 0.55f + tipOffset * 0.3f, base - h * 0.7f, cx + w, base - h * 0.12f, cx, base)
    path.close()
}

// ---------------------------------------------------------------- starry sky

private fun DrawScope.starrySky(t: Double, stars: List<SceneMath.Star>, path: Path) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF02030A), Color(0xFF090F2C), Color(0xFF151C44))))

    // A faint band of the Milky Way
    rotate(-28f, pivot = Offset(w / 2, h * 0.42f)) {
        for (i in 0 until 7) {
            val cx = w * (-0.2f + i * 0.24f)
            val bw = w * (0.55f + SceneMath.hash01(i + 40) * 0.3f)
            val bh = h * (0.07f + SceneMath.hash01(i + 50) * 0.05f)
            drawOval(
                Color(0xFF9AA4D8).copy(alpha = 0.035f),
                topLeft = Offset(cx - bw / 2, h * 0.42f - bh / 2), size = Size(bw, bh),
            )
        }
    }

    drawStars(stars, t, maxY = 1f, glow = true)

    SceneMath.meteorAt(t)?.let { m ->
        val head = Offset((m.x0 + m.dx * m.progress) * w, (m.y0 + m.dy * m.progress) * h)
        val tail = Offset(head.x - m.dx * w * 0.25f, head.y - m.dy * h * 0.25f)
        val fade = sin(m.progress * Math.PI).toFloat()
        drawLine(
            Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * fade)), start = tail, end = head),
            tail, head, strokeWidth = 2f * density, cap = StrokeCap.Round,
        )
    }

    // Rolling hills in silhouette
    path.reset()
    path.moveTo(0f, h)
    val steps = 48
    for (i in 0..steps) {
        val x = i / steps.toFloat()
        val y = h * (0.88f - SceneMath.noise(x * 3.0, 77) * 0.06f - SceneMath.noise(x * 11.0, 78) * 0.012f)
        path.lineTo(x * w, y)
    }
    path.lineTo(w, h); path.close()
    drawPath(path, Color(0xFF010207))
}

// ---------------------------------------------------------------- night ocean

private val WaveColors = listOf(
    Color(0xFF2B5878), Color(0xFF214A68), Color(0xFF1A3D59), Color(0xFF13304A), Color(0xFF0D2439), Color(0xFF081928),
)

private fun DrawScope.water(t: Double, stars: List<SceneMath.Star>, path: Path) {
    val w = size.width; val h = size.height
    val horizon = h * 0.46f
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF07142A), 0.7f to Color(0xFF1A3656), 1f to Color(0xFF3E6684),
            startY = 0f, endY = horizon,
        ),
        size = Size(w, horizon + 4),
    )
    drawStars(stars, t, maxY = 0.4f, glow = false)
    // Soft glow along the horizon
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Color(0x337FA8C4), Color.Transparent), startY = horizon - h * 0.05f, endY = horizon + h * 0.03f),
        topLeft = Offset(0f, horizon - h * 0.05f), size = Size(w, h * 0.08f),
    )

    val steps = 60
    val ys = FloatArray(steps + 1)
    WaveColors.forEachIndexed { layer, color ->
        val baseY = (horizon + (h - horizon) * (layer / WaveColors.size.toFloat()) * 0.92f) / h
        val amp = 0.004f + layer * 0.006f
        for (i in 0..steps) ys[i] = SceneMath.waveY(i / steps.toFloat(), t, layer, baseY, amp) * h
        path.reset()
        path.moveTo(0f, h)
        for (i in 0..steps) path.lineTo(i * w / steps, ys[i])
        path.lineTo(w, h); path.close()
        drawPath(path, color)
        // Crest highlight
        path.reset()
        path.moveTo(0f, ys[0])
        for (i in 1..steps) path.lineTo(i * w / steps, ys[i])
        drawPath(path, Color(0xFF9CC3DA).copy(alpha = 0.10f + layer * 0.02f), style = Stroke(width = (1f + layer * 0.4f) * density))
    }
}
