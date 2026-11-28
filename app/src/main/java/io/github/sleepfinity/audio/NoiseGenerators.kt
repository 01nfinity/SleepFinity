package io.github.sleepfinity.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time noise generators. Each one is driven by a 64-bit pseudo-random generator
 * whose period (2^64 − 1 samples, about 12 million years at 48 kHz) means the output
 * never repeats, so there is no loop seam to hear.
 */
fun interface NoiseGenerator {
    /** Next sample, roughly within [-1, 1]. */
    fun next(): Float
}

/** xorshift64* — fast, high-quality, period 2^64 − 1. */
class Rng(seed: Long) {
    private var state: Long = if (seed == 0L) 0x9E3779B97F4A7C15uL.toLong() else seed

    /** Uniform float in [-1, 1). */
    fun nextBipolar(): Float {
        state = state xor (state ushr 12)
        state = state xor (state shl 25)
        state = state xor (state ushr 27)
        val r = state * 0x2545F4914F6CDD1DL
        // Top 24 bits -> [0, 1), then to [-1, 1).
        return ((r ushr 40).toInt() * (1.0f / (1 shl 24))) * 2f - 1f
    }
}

class WhiteNoise(seed: Long) : NoiseGenerator {
    private val rng = Rng(seed)
    override fun next(): Float = rng.nextBipolar()
}

/** Pink noise (−3 dB/octave) using Paul Kellet's refined filter. */
class PinkNoise(seed: Long) : NoiseGenerator {
    private val rng = Rng(seed)
    private var b0 = 0f; private var b1 = 0f; private var b2 = 0f
    private var b3 = 0f; private var b4 = 0f; private var b5 = 0f; private var b6 = 0f

    override fun next(): Float {
        val w = rng.nextBipolar()
        b0 = 0.99886f * b0 + w * 0.0555179f
        b1 = 0.99332f * b1 + w * 0.0750759f
        b2 = 0.96900f * b2 + w * 0.1538520f
        b3 = 0.86650f * b3 + w * 0.3104856f
        b4 = 0.55000f * b4 + w * 0.5329522f
        b5 = -0.7616f * b5 - w * 0.0168980f
        val out = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362f
        b6 = w * 0.115926f
        return out * 0.11f
    }
}

/** Brown / red noise (−6 dB/octave): a leaky integrator, so it never drifts off. */
class BrownNoise(seed: Long) : NoiseGenerator {
    private val rng = Rng(seed)
    private var last = 0f
    override fun next(): Float {
        last = (last + 0.02f * rng.nextBipolar()) / 1.02f
        return last * 3.5f
    }
}

/** "Green" noise: white noise band-passed around the middle of the audible range. */
class GreenNoise(seed: Long, sampleRate: Int) : NoiseGenerator {
    private val rng = Rng(seed)
    private val bp1 = Biquad.bandPass(sampleRate, 500.0, 0.6)
    private val bp2 = Biquad.bandPass(sampleRate, 500.0, 0.6)
    override fun next(): Float = bp2.process(bp1.process(rng.nextBipolar()))
}

/**
 * Grey noise: white noise shaped by an approximate inverse equal-loudness curve,
 * so it sounds equally loud at all frequencies.
 */
class GreyNoise(seed: Long, sampleRate: Int) : NoiseGenerator {
    private val rng = Rng(seed)
    private val lowBoost = Biquad.lowShelf(sampleRate, 250.0, 12.0)
    private val presenceDip = Biquad.peaking(sampleRate, 3500.0, 1.0, -9.0)
    private val airBoost = Biquad.highShelf(sampleRate, 11000.0, 4.0)
    override fun next(): Float =
        airBoost.process(presenceDip.process(lowBoost.process(rng.nextBipolar())))
}

/** A box fan: soft low-passed noise with a slow, irregular "whoosh". */
class FanNoise(seed: Long, private val sampleRate: Int) : NoiseGenerator {
    private val brown = BrownNoise(seed)
    private val pink = PinkNoise(seed xor 0x5DEECE66DL)
    private val lowPass = Biquad.lowPass(sampleRate, 1800.0, 0.7)
    private val hum = Biquad.bandPass(sampleRate, 120.0, 4.0)
    private var phase1 = 0.0
    private var phase2 = 0.0

    override fun next(): Float {
        phase1 += 2 * PI * 0.31 / sampleRate
        phase2 += 2 * PI * 0.087 / sampleRate
        if (phase1 > 2 * PI) phase1 -= 2 * PI
        if (phase2 > 2 * PI) phase2 -= 2 * PI
        val swell = 0.85f + 0.10f * sin(phase1).toFloat() + 0.05f * sin(phase2).toFloat()
        val air = lowPass.process(pink.next())
        val body = brown.next()
        return (0.6f * body + 0.5f * air + 0.4f * hum.process(body)) * swell
    }
}

/** RBJ cookbook biquad, transposed direct form II. */
class Biquad private constructor(
    private val b0: Float, private val b1: Float, private val b2: Float,
    private val a1: Float, private val a2: Float,
) {
    private var z1 = 0f
    private var z2 = 0f
    private var kind = 'n'
    private var q = 0.707

    /**
     * Same filter type at a new frequency, keeping the internal state so the
     * change is click-free. Used to sweep filters slowly (waves, babbling water).
     */
    fun retuned(sr: Int, f: Double, q: Double = this.q): Biquad {
        val next = when (kind) {
            'l' -> lowPass(sr, f, q)
            'h' -> highPass(sr, f, q)
            'b' -> bandPass(sr, f, q)
            else -> error("retune not supported for this filter")
        }
        next.z1 = z1; next.z2 = z2
        return next
    }

    fun process(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    companion object {
        private fun make(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
            Biquad((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(),
                (a1 / a0).toFloat(), (a2 / a0).toFloat())

        private fun w0(sr: Int, f: Double) = 2 * PI * f / sr

        fun lowPass(sr: Int, f: Double, q: Double): Biquad {
            val w = w0(sr, f); val c = kotlin.math.cos(w); val alpha = sin(w) / (2 * q)
            return make((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha).also { it.kind = 'l'; it.q = q }
        }

        fun highPass(sr: Int, f: Double, q: Double): Biquad {
            val w = w0(sr, f); val c = kotlin.math.cos(w); val alpha = sin(w) / (2 * q)
            return make((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha).also { it.kind = 'h'; it.q = q }
        }

        fun bandPass(sr: Int, f: Double, q: Double): Biquad {
            val w = w0(sr, f); val c = kotlin.math.cos(w); val alpha = sin(w) / (2 * q)
            return make(alpha, 0.0, -alpha, 1 + alpha, -2 * c, 1 - alpha).also { it.kind = 'b'; it.q = q }
        }

        fun peaking(sr: Int, f: Double, q: Double, gainDb: Double): Biquad {
            val a = Math.pow(10.0, gainDb / 40); val w = w0(sr, f)
            val c = kotlin.math.cos(w); val alpha = sin(w) / (2 * q)
            return make(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
        }

        fun lowShelf(sr: Int, f: Double, gainDb: Double): Biquad {
            val a = Math.pow(10.0, gainDb / 40); val w = w0(sr, f)
            val c = kotlin.math.cos(w); val alpha = sin(w) / 2 * sqrt(2.0)
            val sa = 2 * sqrt(a) * alpha
            return make(
                a * ((a + 1) - (a - 1) * c + sa), 2 * a * ((a - 1) - (a + 1) * c),
                a * ((a + 1) - (a - 1) * c - sa),
                (a + 1) + (a - 1) * c + sa, -2 * ((a - 1) + (a + 1) * c),
                (a + 1) + (a - 1) * c - sa,
            )
        }

        fun highShelf(sr: Int, f: Double, gainDb: Double): Biquad {
            val a = Math.pow(10.0, gainDb / 40); val w = w0(sr, f)
            val c = kotlin.math.cos(w); val alpha = sin(w) / 2 * sqrt(2.0)
            val sa = 2 * sqrt(a) * alpha
            return make(
                a * ((a + 1) + (a - 1) * c + sa), -2 * a * ((a - 1) + (a + 1) * c),
                a * ((a + 1) + (a - 1) * c - sa),
                (a + 1) - (a - 1) * c + sa, 2 * ((a - 1) - (a + 1) * c),
                (a + 1) - (a - 1) * c - sa,
            )
        }
    }
}

/**
 * Wraps a generator so every noise color plays at the same loudness (RMS).
 * The scale is measured once from a separate instance, so it never "pumps".
 */
class LevelMatched(factory: (Long) -> NoiseGenerator, seed: Long, targetRms: Float, calibrationSamples: Int) :
    NoiseGenerator {
    private val inner = factory(seed)
    private val scale: Float

    init {
        val probe = factory(seed xor 0x6A09E667F3BCC909L)
        var sumSq = 0.0
        repeat(calibrationSamples / 4) { probe.next() } // let filters settle
        repeat(calibrationSamples) { val s = probe.next(); sumSq += s * s }
        val rms = sqrt(sumSq / calibrationSamples).toFloat()
        scale = if (rms > 1e-6f) targetRms / rms else 1f
    }

    override fun next(): Float = inner.next() * scale
}
