package io.github.sleepfinity.light

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Pure color and clock helpers (no Android dependencies). Colors are ARGB ints. */
object LightMath {
    const val SLOWEST_CYCLE_MS = 120_000.0
    const val FASTEST_CYCLE_MS = 8_000.0

    /** Speed slider (0..1) to milliseconds per full color cycle, on a log scale. */
    fun cyclePeriodMs(speed: Float): Double {
        val s = speed.coerceIn(0f, 1f).toDouble()
        return exp(ln(SLOWEST_CYCLE_MS) + (ln(FASTEST_CYCLE_MS) - ln(SLOWEST_CYCLE_MS)) * s)
    }

    /**
     * Color at a cycle [phase] (0..1 wraps). The phase is accumulated with
     * [advancePhase], so changing speed never makes the color jump.
     */
    fun cycleColor(phase: Double): Int {
        val p = phase - kotlin.math.floor(phase)
        return hsvToArgb((p * 360).toFloat(), 0.85f, 1f)
    }

    /** Advance a 0..1 phase by [deltaMs] at [speed]. */
    fun advancePhase(phase: Double, deltaMs: Double, speed: Float): Double {
        val next = phase + deltaMs / cyclePeriodMs(speed)
        return next - kotlin.math.floor(next)
    }

    fun hsvToArgb(h: Float, s: Float, v: Float): Int {
        val hh = ((h % 360f) + 360f) % 360f
        val c = v * s
        val x = c * (1 - abs((hh / 60f) % 2 - 1))
        val m = v - c
        val (r, g, b) = when {
            hh < 60 -> Triple(c, x, 0f)
            hh < 120 -> Triple(x, c, 0f)
            hh < 180 -> Triple(0f, c, x)
            hh < 240 -> Triple(0f, x, c)
            hh < 300 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return argb(255, ((r + m) * 255).roundToInt(), ((g + m) * 255).roundToInt(), ((b + m) * 255).roundToInt())
    }

    /** Returns floatArrayOf(hue 0..360, saturation 0..1, value 0..1). */
    fun argbToHsv(color: Int): FloatArray {
        val r = red(color) / 255f; val g = green(color) / 255f; val b = blue(color) / 255f
        val max = maxOf(r, g, b); val min = minOf(r, g, b); val d = max - min
        val h = when {
            d == 0f -> 0f
            max == r -> 60f * (((g - b) / d) % 6f)
            max == g -> 60f * (((b - r) / d) + 2f)
            else -> 60f * (((r - g) / d) + 4f)
        }.let { if (it < 0) it + 360f else it }
        val s = if (max == 0f) 0f else d / max
        return floatArrayOf(h, s, max)
    }

    fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun red(c: Int) = (c shr 16) and 0xFF
    fun green(c: Int) = (c shr 8) and 0xFF
    fun blue(c: Int) = c and 0xFF

    /** WCAG relative luminance, 0 (black) to 1 (white). */
    fun luminance(color: Int): Double {
        fun ch(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(red(color)) + 0.7152 * ch(green(color)) + 0.0722 * ch(blue(color))
    }

    /** A soft, readable clock color for a given background. */
    fun clockColorFor(background: Int): Int =
        if (luminance(background) > 0.35) argb(150, 0, 0, 0) else argb(190, 255, 255, 255)

    fun formatHex(color: Int): String = "#%06X".format(color and 0xFFFFFF)

    /** Parses "#RRGGBB", "RRGGBB" or "#RGB". Returns opaque ARGB or null. */
    fun parseHex(text: String): Int? {
        var t = text.trim().removePrefix("#")
        if (t.length == 3) t = t.map { "$it$it" }.joinToString("")
        if (t.length != 6 || !t.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return (0xFF000000.toInt()) or t.toInt(16)
    }

    /** Returns the time text and an optional AM/PM suffix. */
    fun formatTime(hour24: Int, minute: Int, use24h: Boolean): Pair<String, String?> =
        if (use24h) {
            "%02d:%02d".format(hour24, minute) to null
        } else {
            val h = if (hour24 % 12 == 0) 12 else hour24 % 12
            "%d:%02d".format(h, minute) to (if (hour24 < 12) "AM" else "PM")
        }

    /**
     * Screen backlight (0..1, for WindowManager.LayoutParams.screenBrightness) for a light
     * [level] 0..1. Squared so the slider feels even to the eye.
     */
    fun windowBrightness(level: Float): Float {
        val l = level.coerceIn(0f, 1f)
        return 0.01f + 0.99f * l * l
    }

    /**
     * How much to scale the light's color. Even at level 0 the color stays at 20%, so the
     * lowest setting is a faint glow; the sleep-timer [fade] (1 → 0) takes it all the way to black.
     */
    fun colorScale(level: Float, fade: Float = 1f): Float =
        (0.2f + 0.8f * level.coerceIn(0f, 1f)) * fade.coerceIn(0f, 1f)

    fun scaleColor(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0f, 1f)
        return argb(255, (red(color) * f).roundToInt(), (green(color) * f).roundToInt(), (blue(color) * f).roundToInt())
    }

    /** New level after a vertical drag of [dyPx] (negative = up = brighter) on a screen [heightPx] tall. */
    fun dragLevel(level: Float, dyPx: Float, heightPx: Float): Float =
        (level - dyPx / (heightPx * 0.7f)).coerceIn(0f, 1f)

    /**
     * A small, slow position drift (in dp) based on the minute of the day,
     * so a clock shown all night doesn't burn into an OLED screen.
     */
    fun burnInOffsetDp(minuteOfDay: Int, maxDp: Float = 16f): Pair<Float, Float> =
        (maxDp * sin(minuteOfDay * 0.7)).toFloat() to (maxDp * cos(minuteOfDay * 0.53)).toFloat()
}
