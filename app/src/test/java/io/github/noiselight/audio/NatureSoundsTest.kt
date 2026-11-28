package io.github.noiselight.audio

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class NatureSoundsTest {
    private val sr = 48_000

    // ---- helpers ----

    private fun render(type: NoiseType, seconds: Double, seed: Long = 1): FloatArray {
        val g = type.createLevelMatched(seed, sr)
        return FloatArray((seconds * sr).toInt()) { g.next() }
    }

    /** RMS of consecutive windows of [windowSec] seconds. */
    private fun envelope(x: FloatArray, windowSec: Double): DoubleArray {
        val n = (windowSec * sr).toInt()
        return DoubleArray(x.size / n) { w ->
            var s = 0.0
            for (i in w * n until (w + 1) * n) s += x[i].toDouble() * x[i]
            sqrt(s / n)
        }
    }

    /** Fraction of energy in [lo, hi] Hz, averaged over FFT frames. */
    private fun bandFraction(x: FloatArray, lo: Double, hi: Double): Double {
        val n = 4096
        var inBand = 0.0; var total = 0.0
        var start = 0
        while (start + n <= x.size) {
            val ps = power(x.copyOfRange(start, start + n))
            for (k in 1 until ps.size) {
                val f = k.toDouble() * sr / n
                total += ps[k]
                if (f in lo..hi) inBand += ps[k]
            }
            start += n
        }
        return inBand / total
    }

    private fun power(x: FloatArray): DoubleArray {
        val n = x.size
        val re = DoubleArray(n) { i -> x[i] * (0.5 - 0.5 * cos(2 * PI * i / (n - 1))) }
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
                val h = len / 2
                val vr = re[i + k + h] * wr - im[i + k + h] * wi
                val vi = re[i + k + h] * wi + im[i + k + h] * wr
                re[i + k + h] = re[i + k] - vr; im[i + k + h] = im[i + k] - vi
                re[i + k] += vr; im[i + k] += vi
            }
            len = len shl 1
        }
        return DoubleArray(n / 2) { re[it] * re[it] + im[it] * im[it] }
    }

    private fun correlation(x: FloatArray, lag: Int, window: Int): Double {
        var dot = 0.0; var e1 = 0.0; var e2 = 0.0
        for (i in 0 until window) {
            val a = x[i].toDouble(); val b = x[i + lag].toDouble()
            dot += a * b; e1 += a * a; e2 += b * b
        }
        return dot / sqrt(e1 * e2)
    }

    private val nature = NoiseType.entries.filter { it.category == SoundCategory.NATURE }

    // ---- tests ----

    @Test fun everyNatureSoundIsAudibleAndSafe() {
        for (type in nature) {
            val x = render(type, 20.0)
            val rms = sqrt(x.sumOf { it.toDouble() * it } / x.size)
            val target = NoiseType.TARGET_RMS * type.trim
            assertTrue("$type rms $rms vs $target", rms in target * 0.6..target * 1.6)
            val overs = x.count { abs(it) > 1f }.toDouble() / x.size
            assertTrue("$type clips ${overs * 100}% of samples", overs < 0.002)
            assertTrue("$type NaN", x.none { it.isNaN() })
            val mean = x.average()
            assertTrue("$type DC $mean", abs(mean) < 0.03)
        }
    }

    @Test fun rainIsBrightNotBoomy() {
        for (type in listOf(NoiseType.LIGHT_RAIN, NoiseType.HEAVY_RAIN)) {
            val x = render(type, 10.0)
            val highs = bandFraction(x, 1000.0, 10000.0)
            val lows = bandFraction(x, 20.0, 150.0)
            assertTrue("$type highs $highs lows $lows", highs > lows)
        }
    }

    @Test fun heavyRainIsDenserThanLightRain() {
        // Count sharp drop transients: samples where the signal jumps a lot.
        fun transients(x: FloatArray) = (1 until x.size).count { abs(x[it] - x[it - 1]) > 0.25f }
        val light = transients(render(NoiseType.LIGHT_RAIN, 10.0))
        val heavyEnv = envelope(render(NoiseType.HEAVY_RAIN, 10.0), 0.05)
        val lightEnv = envelope(render(NoiseType.LIGHT_RAIN, 10.0), 0.05)
        // Heavy rain is a steadier roar: its short-term loudness varies less.
        fun cv(e: DoubleArray): Double { val m = e.average(); return sqrt(e.sumOf { (it - m) * (it - m) } / e.size) / m }
        assertTrue("light rain should have audible drops ($light)", light > 50)
        assertTrue("heavy cv ${cv(heavyEnv)} < light cv ${cv(lightEnv)}", cv(heavyEnv) < cv(lightEnv))
    }

    @Test fun thunderRollsInWithinTwoMinutes() {
        val x = render(NoiseType.THUNDERSTORM, 120.0, seed = 3)
        // Low-frequency loudness per second.
        val lowpassed = FloatArray(x.size)
        var y = 0f
        for (i in x.indices) { y += (x[i] - y) * 0.015f; lowpassed[i] = y }
        val env = envelope(lowpassed, 1.0)
        val sorted = env.sorted()
        val median = sorted[sorted.size / 2]
        assertTrue("thunder peak ${sorted.last()} vs median $median", sorted.last() > median * 2.5)
    }

    @Test fun oceanWavesSwellAndRecede() {
        val env = envelope(render(NoiseType.OCEAN, 90.0, seed = 5), 0.5)
        val smooth = DoubleArray(env.size) { i ->
            val from = maxOf(0, i - 2); val to = minOf(env.size - 1, i + 2)
            (from..to).sumOf { env[it] } / (to - from + 1)
        }
        val ratio = smooth.max() / smooth.min()
        assertTrue("swell ratio $ratio", ratio > 1.8)
        // Count rises: roughly one wave every 4–13 s → 6..25 peaks in 90 s.
        var peaks = 0
        for (i in 2 until smooth.size - 2) {
            if (smooth[i] > smooth[i - 1] && smooth[i] >= smooth[i + 1] &&
                smooth[i] > smooth.slice(maxOf(0, i - 6)..minOf(smooth.size - 1, i + 6)).average() * 1.05
            ) peaks++
        }
        assertTrue("wave peaks $peaks", peaks in 5..25)
    }

    @Test fun cricketsAreHighPitched() {
        val x = render(NoiseType.CRICKETS, 10.0)
        val chirpBand = bandFraction(x, 3500.0, 6500.0)
        assertTrue("chirp band $chirpBand", chirpBand > 0.5)
    }

    @Test fun heartbeatIsAboutSixtyBeatsPerMinute() {
        val x = render(NoiseType.HEARTBEAT, 30.0)
        val env = envelope(x, 0.01) // 100 Hz envelope
        val m = env.average()
        val centered = env.map { it - m }
        // Autocorrelation peak between 0.8 s and 1.2 s (50–75 bpm).
        var bestLag = 0; var best = -1.0
        for (lag in 80..120) {
            var s = 0.0
            for (i in 0 until centered.size - lag) s += centered[i] * centered[i + lag]
            if (s > best) { best = s; bestLag = lag }
        }
        val bpm = 6000.0 / bestLag
        assertTrue("bpm $bpm", bpm in 54.0..68.0)
    }

    @Test fun naturalSoundsDoNotRepeat() {
        for (type in listOf(NoiseType.LIGHT_RAIN, NoiseType.HEAVY_RAIN, NoiseType.THUNDERSTORM, NoiseType.OCEAN, NoiseType.STREAM)) {
            val x = render(type, 32.0)
            for (lagSec in listOf(5, 10, 20)) {
                val c = correlation(x, lagSec * sr, sr * 2)
                assertTrue("$type correlation at ${lagSec}s = $c", abs(c) < 0.1)
            }
        }
    }

    @Test fun everySoundRunsFasterThanRealTime() {
        for (type in NoiseType.entries) {
            val g = type.create(9, sr)
            val seconds = 5
            val start = System.nanoTime()
            var sink = 0f
            repeat(sr * seconds) { sink += g.next() }
            val elapsed = (System.nanoTime() - start) / 1e9
            assertTrue("$type took ${elapsed}s for ${seconds}s of audio ($sink)", elapsed < seconds * 0.25)
        }
    }
}
