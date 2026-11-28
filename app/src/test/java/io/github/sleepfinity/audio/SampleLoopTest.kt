package io.github.sleepfinity.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

class SampleLoopTest {
    private val sr = 48_000

    /** Brown-ish noise with slow loudness swells (like waves), as 16-bit PCM. */
    private fun noiseClip(seconds: Int, seed: Long = 1): Clip {
        val g = BrownNoise(seed)
        return Clip(ShortArray(seconds * sr) { i ->
            val swell = 0.55 + 0.45 * sin(2 * PI * i / (sr * 9.0))
            (g.next() * 0.3 * swell * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }, sr)
    }

    /** A "heartbeat": short low thumps every [periodSamples], silence between. */
    private fun beatClip(seconds: Int, periodSamples: Int): Clip = Clip(ShortArray(seconds * sr) { i ->
        val t = (i % periodSamples).toDouble() / sr
        (sin(2 * PI * 55 * t) * exp(-t * 25) * 20000).toInt().toShort()
    }, sr)

    @Test fun playsForHoursWithoutRunningOffTheEnd() {
        val clip = noiseClip(120)
        val loop = SampleLoop(clip, seed = 3)
        repeat(sr * 60 * 30) { loop.next() } // 30 minutes from a 2-minute clip
        assertTrue("should have joined many times (${loop.joins})", loop.joins >= 25)
    }

    @Test fun joinsAreSmooth() {
        // A pure tone makes any discontinuity obvious: sample-to-sample steps stay tiny.
        val tone = Clip(ShortArray(90 * sr) { (sin(2 * PI * 220 * it / sr) * 16000).toInt().toShort() }, sr)
        val loop = SampleLoop(tone, seed = 5)
        val maxNaturalStep = 2 * PI * 220 / sr * 16000 / 32768 * 1.05
        var prev = loop.next()
        var worst = 0.0
        repeat(sr * 60 * 5) {
            val s = loop.next()
            worst = maxOf(worst, abs((s - prev).toDouble()))
            prev = s
        }
        assertTrue("worst step $worst vs natural $maxNaturalStep", worst <= maxNaturalStep * 1.5)
    }

    @Test fun neverRepeatsAtTheClipLength() {
        // A naive loop of a 60 s clip correlates perfectly with itself 60 s later.
        val clip = noiseClip(60, seed = 9)
        val loop = SampleLoop(clip, seed = 11)
        val x = FloatArray(sr * 200) { loop.next() }
        val lag = clip.pcm.size
        var dot = 0.0; var e1 = 0.0; var e2 = 0.0
        for (i in 0 until sr * 120) {
            val a = x[i].toDouble(); val b = x[i + lag].toDouble()
            dot += a * b; e1 += a * a; e2 += b * b
        }
        val corr = dot / sqrt(e1 * e2)
        assertTrue("correlation at clip length = $corr", abs(corr) < 0.2)
    }

    @Test fun loudnessStaysSteadyAcrossJoins() {
        val clip = noiseClip(120, seed = 21)
        val loop = SampleLoop(clip, seed = 23)
        val windows = 600 // 10 minutes of 1 s windows
        val rms = DoubleArray(windows) {
            var e = 0.0
            repeat(sr) { val s = loop.next(); e += s * s }
            sqrt(e / sr)
        }
        // Output loudness should stay within the clip's own natural range (no sudden level jumps).
        val clipMax = clip.loudness.max() * 1.25
        assertTrue("peak window ${rms.max()} vs clip max $clipMax", rms.max() <= clipMax)
    }

    @Test fun detectsHeartbeatTempo() {
        val period = (sr * 60.0 / 61).toInt() // 61 bpm
        val clip = beatClip(120, period)
        assertTrue("period ${clip.period} vs $period", abs(clip.period - period) <= sr / 200)
        assertEquals(0, noiseClip(60).period)
    }

    @Test fun heartbeatRhythmNeverStumbles() {
        val period = (sr * 60.0 / 61).toInt()
        val loop = SampleLoop(beatClip(120, period), seed = 31)
        // Find beat onsets in 20 minutes of output and check every interval.
        var last = -1L
        var armed = true
        var worst = 0.0
        var count = 0
        for (i in 0L until sr * 60L * 20) {
            val s = abs(loop.next())
            if (armed && s > 0.3f) {
                if (last >= 0) { worst = maxOf(worst, abs((i - last) - period) / period.toDouble()); count++ }
                last = i; armed = false
            } else if (!armed && i - last > period / 2) armed = true
        }
        assertTrue("beats counted $count", count > 1100)
        assertTrue("rhythm drift ${worst * 100}%", worst < 0.01)
        assertTrue("joins ${loop.joins}", loop.joins > 10)
    }

    @Test fun progressiveStartHandsOverSmoothly() {
        val full = noiseClip(120, seed = 41)
        val opening = Clip(full.pcm.copyOf(25 * sr), sr)
        val pending = java.util.concurrent.CompletableFuture<Clip>()
        val src = ProgressiveSource(SampleLoop(opening, 1), pending, { SampleLoop(it, 2) }, sr)
        repeat(sr * 5) { src.next() }
        pending.complete(full)
        // The handover is a 3 s equal-power crossfade: no jumps bigger than the clip's own.
        var prev = src.next(); var worst = 0f
        repeat(sr * 10) { val s = src.next(); worst = maxOf(worst, abs(s - prev)); prev = s }
        var natural = 0f
        for (i in 1 until full.pcm.size) natural = maxOf(natural, abs(full.pcm[i] - full.pcm[i - 1]) / 32768f)
        assertTrue("worst step $worst vs natural $natural", worst <= natural * 1.5f)
        repeat(sr * 60 * 5) { src.next() } // keeps playing well past the opening's length
    }

    @Test fun progressiveStartSurvivesAFailedDecode() {
        val opening = noiseClip(25, seed = 43)
        val pending = java.util.concurrent.CompletableFuture<Clip>()
        val src = ProgressiveSource(SampleLoop(opening, 1), pending, { SampleLoop(it, 2) }, sr)
        pending.completeExceptionally(RuntimeException("decode failed"))
        repeat(sr * 60 * 3) { src.next() } // carries on with the opening alone
    }
}
