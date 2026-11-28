package io.github.sleepfinity.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class NoiseGeneratorsTest {
    private val sr = 48_000

    // ---- helpers ----

    private fun samples(gen: NoiseGenerator, n: Int, warmup: Int = sr): FloatArray {
        repeat(warmup) { gen.next() }
        return FloatArray(n) { gen.next() }
    }

    private fun rms(x: FloatArray) = sqrt(x.sumOf { it.toDouble() * it } / x.size)

    /** In-place radix-2 FFT; returns power spectrum (first half). */
    private fun powerSpectrum(x: FloatArray): DoubleArray {
        val n = x.size
        val re = DoubleArray(n) { i -> x[i] * (0.5 - 0.5 * cos(2 * PI * i / (n - 1))) } // Hann
        val im = DoubleArray(n)
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            for (i in 0 until n step len) for (k in 0 until len / 2) {
                val wr = cos(ang * k); val wi = sin(ang * k)
                val ur = re[i + k]; val ui = im[i + k]
                val vr = re[i + k + len / 2] * wr - im[i + k + len / 2] * wi
                val vi = re[i + k + len / 2] * wi + im[i + k + len / 2] * wr
                re[i + k] = ur + vr; im[i + k] = ui + vi
                re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
            }
            len = len shl 1
        }
        return DoubleArray(n / 2) { re[it] * re[it] + im[it] * im[it] }
    }

    /** Average power (dB) in the octave band centered on [f], averaged over many FFT frames. */
    private fun bandDb(gen: NoiseGenerator, vararg centers: Double): DoubleArray {
        val n = 8192; val frames = 40
        val acc = DoubleArray(n / 2)
        repeat(sr) { gen.next() }
        repeat(frames) {
            val ps = powerSpectrum(FloatArray(n) { gen.next() })
            for (i in acc.indices) acc[i] += ps[i]
        }
        return DoubleArray(centers.size) { c ->
            val lo = (centers[c] / sqrt(2.0) * n / sr).toInt()
            val hi = (centers[c] * sqrt(2.0) * n / sr).toInt()
            // Power per Hz (mean over bins), so a flat spectrum gives equal values.
            10 * log10((lo until hi).sumOf { acc[it] } / (hi - lo))
        }
    }

    /** Slope in dB per octave between two octave bands. */
    private fun slope(gen: NoiseGenerator, f1: Double, f2: Double): Double {
        val (a, b) = bandDb(gen, f1, f2)
        return (b - a) / (log10(f2 / f1) / log10(2.0))
    }

    // ---- tests ----

    @Test fun whiteIsFlat() {
        val s = slope(WhiteNoise(1), 250.0, 4000.0)
        assertEquals("white slope $s", 0.0, s, 1.0)
    }

    @Test fun pinkFallsThreeDbPerOctave() {
        val s = slope(PinkNoise(2), 250.0, 4000.0)
        assertEquals("pink slope $s", -3.0, s, 1.0)
    }

    @Test fun brownFallsSixDbPerOctave() {
        val s = slope(BrownNoise(3), 250.0, 4000.0)
        assertEquals("brown slope $s", -6.0, s, 1.0)
    }

    @Test fun greenPeaksInTheMiddle() {
        val (low, mid, high) = bandDb(GreenNoise(4, sr), 62.5, 500.0, 4000.0)
        assertTrue("mid $mid > low $low", mid > low + 10)
        assertTrue("mid $mid > high $high", mid > high + 10)
    }

    @Test fun allTypesAreLevelMatchedAndBounded() {
        for (type in NoiseType.entries.filter { it.category == SoundCategory.NOISE }) {
            val x = samples(type.createLevelMatched(42, sr), sr * 5, warmup = 0)
            val r = rms(x)
            assertEquals("$type rms $r", NoiseType.TARGET_RMS.toDouble(), r, 0.03)
            assertTrue("$type peak", x.all { abs(it) < 1.5f })
            val mean = x.average()
            assertTrue("$type DC offset $mean", abs(mean) < 0.03)
        }
    }

    @Test fun outputNeverRepeatsLikeALoop() {
        // A 10 s looped sample would correlate perfectly with itself 10 s later.
        // Synthesized noise must not correlate with itself at any of these lags.
        val gen = WhiteNoise(7)
        val x = FloatArray(sr * 32) { gen.next() }
        val window = sr
        for (lagSec in listOf(1, 2, 5, 10, 15, 30)) {
            val lag = lagSec * sr
            var dot = 0.0; var e1 = 0.0; var e2 = 0.0
            for (i in 0 until window) {
                val a = x[i].toDouble(); val b = x[i + lag].toDouble()
                dot += a * b; e1 += a * a; e2 += b * b
            }
            val corr = dot / sqrt(e1 * e2)
            assertTrue("correlation at ${lagSec}s = $corr", abs(corr) < 0.02)
        }
    }

    @Test fun differentSeedsGiveDifferentStreams() {
        val a = samples(WhiteNoise(1), 1000, 0)
        val b = samples(WhiteNoise(2), 1000, 0)
        assertTrue(!a.contentEquals(b))
    }

    @Test fun rampReachesTargetExactly() {
        val r = Ramp(0f)
        r.rampTo(1f, 480)
        var last = 0f
        repeat(480) {
            val v = r.next()
            assertTrue("monotonic", v >= last)
            last = v
        }
        assertEquals(1f, r.value, 0f)
        assertTrue(!r.isRamping)
    }
}
