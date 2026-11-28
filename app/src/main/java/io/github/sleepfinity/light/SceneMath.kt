package io.github.sleepfinity.light

import io.github.sleepfinity.data.LightMode
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Pure math behind the animated scenes, kept free of Android/Compose so it can be
 * unit-tested. All scenes are drawn procedurally: no images, no loops to notice.
 */
object SceneMath {

    /** A color that stands in for each scene when choosing the clock color. ARGB. */
    fun representativeColor(mode: LightMode): Int = when (mode) {
        LightMode.MOON -> 0xFF1B2550.toInt()
        LightMode.CANDLE -> 0xFF3A1E0C.toInt()
        LightMode.STARS -> 0xFF0A0E22.toInt()
        LightMode.WATER -> 0xFF0E3A5A.toInt()
        else -> 0xFF000000.toInt()
    }

    // ---- smooth pseudo-random noise ----

    /** Deterministic hash of an integer to [0, 1). */
    fun hash01(n: Int): Float {
        var x = n * 0x27d4eb2d
        x = x xor (x ushr 15)
        x *= 0x165667b1
        x = x xor (x ushr 13)
        return (x ushr 8) * (1f / (1 shl 24))
    }

    /** 1-D value noise in [0, 1], smooth (cosine-interpolated) between integer points. */
    fun noise(t: Double, seed: Int = 0): Float {
        val i = floor(t).toInt()
        val f = (t - i).toFloat()
        val a = hash01(i * 7919 + seed)
        val b = hash01((i + 1) * 7919 + seed)
        val u = (1 - kotlin.math.cos(f * PI.toFloat())) / 2
        return a + (b - a) * u
    }

    // ---- candle ----

    data class Flicker(val height: Float, val sway: Float, val glow: Float)

    /**
     * Candle flame shape at time [t] seconds. Mostly calm, with organic wobble.
     * height ∈ [0.85, 1.15], sway ∈ [-1, 1], glow ∈ [0.8, 1].
     */
    fun candleFlicker(t: Double): Flicker {
        val slow = noise(t * 0.7, 11) - 0.5f
        val fast = noise(t * 6.0, 23) - 0.5f
        val height = 1f + slow * 0.18f + fast * 0.12f
        val sway = ((noise(t * 0.9, 37) - 0.5f) * 1.4f + (noise(t * 4.0, 41) - 0.5f) * 0.6f).coerceIn(-1f, 1f)
        val glow = 0.9f + slow * 0.12f + fast * 0.08f
        return Flicker(height.coerceIn(0.85f, 1.15f), sway, glow.coerceIn(0.8f, 1f))
    }

    // ---- stars ----

    data class Star(
        val x: Float, val y: Float,
        /** Radius in dp. */
        val radius: Float,
        val brightness: Float,
        /** Twinkles per second. */
        val twinkleRate: Float,
        val phase: Float,
        /** 0 = blue-white, 1 = white, 2 = warm. */
        val tint: Int,
    )

    /** A deterministic star field. Positions are fractions of the screen (0..1). */
    fun starField(count: Int, seed: Int): List<Star> = List(count) { i ->
        val h = { k: Int -> hash01(seed * 1_000_003 + i * 131 + k) }
        val big = h(3) > 0.93f
        Star(
            x = h(1),
            y = h(2),
            radius = if (big) 1.6f + h(4) * 1.2f else 0.5f + h(4) * 0.9f,
            brightness = 0.35f + h(5) * 0.65f,
            twinkleRate = 0.15f + h(6) * 0.6f,
            phase = h(7) * 2 * PI.toFloat(),
            tint = (h(8) * 3).toInt().coerceAtMost(2),
        )
    }

    /** Star opacity at time [t], gently pulsing around its base brightness. Stays in (0, 1]. */
    fun twinkle(star: Star, t: Double): Float {
        val s = sin(t * star.twinkleRate * 2 * PI + star.phase).toFloat()
        return (star.brightness * (0.75f + 0.25f * s)).coerceIn(0.05f, 1f)
    }

    data class Meteor(val x0: Float, val y0: Float, val dx: Float, val dy: Float, val progress: Float)

    const val METEOR_PERIOD_S = 27.0
    const val METEOR_DURATION_S = 1.1

    /**
     * An occasional shooting star. In each [METEOR_PERIOD_S]-second window, about half
     * the windows get one, lasting [METEOR_DURATION_S]. Returns null when none is visible.
     */
    fun meteorAt(t: Double): Meteor? {
        val window = floor(t / METEOR_PERIOD_S).toInt()
        if (hash01(window * 17 + 5) < 0.5f) return null
        val start = hash01(window * 17 + 6) * (METEOR_PERIOD_S - METEOR_DURATION_S)
        val local = t - window * METEOR_PERIOD_S - start
        if (local < 0 || local > METEOR_DURATION_S) return null
        val x0 = 0.15f + hash01(window * 17 + 7) * 0.6f
        val y0 = 0.08f + hash01(window * 17 + 8) * 0.35f
        val dir = if (hash01(window * 17 + 9) < 0.5f) -1f else 1f
        return Meteor(x0, y0, dir * 0.35f, 0.18f, (local / METEOR_DURATION_S).toFloat())
    }

    // ---- water ----

    /**
     * Height (fraction of screen) of wave layer [layer] at horizontal position [x] (0..1)
     * and time [t]. Several sines at unrelated frequencies, so the pattern never visibly repeats.
     */
    fun waveY(x: Float, t: Double, layer: Int, baseY: Float, amplitude: Float): Float {
        // Perspective: distant layers (low index) are short, busy ripples;
        // near layers are long, slow swells.
        val speed = 0.04 + layer * 0.02
        val k = 2 * PI * (3.4 - layer * 0.42)
        val a = sin(k * x + t * speed * 2 * PI + layer * 1.7)
        val b = 0.35 * sin(k * 1.93 * x - t * speed * 1.37 * 2 * PI + layer * 0.6)
        val c = 0.15 * sin(k * 3.11 * x + t * speed * 0.71 * 2 * PI)
        return baseY + amplitude * ((a + b + c) / 1.5).toFloat()
    }
}
