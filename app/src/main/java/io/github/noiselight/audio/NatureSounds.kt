package io.github.noiselight.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/*
 * Nature sounds synthesized in real time. Like the noise colors, they are driven by
 * a non-repeating random generator, and every event (raindrop, wave, thunder roll,
 * chirp, heartbeat) has randomized timing and character, so nothing ever loops.
 */

/** Smoothly wandering value in [0, 1] (low-passed random walk), for slow natural variation. */
private class Drift(seed: Long, sampleRate: Int, secondsPerChange: Double) {
    private val rng = Rng(seed)
    private val coef = (1.0 / (secondsPerChange * sampleRate)).toFloat()
    private var target = 0.5f
    private var value = 0.5f
    private var counter = 0
    private val holdSamples = (secondsPerChange * sampleRate).toInt().coerceAtLeast(1)

    fun next(): Float {
        if (--counter <= 0) {
            target = (rng.nextBipolar() + 1f) / 2f
            counter = holdSamples
        }
        value += (target - value) * coef
        return value
    }
}

/** Uniform [0, 1). */
private fun Rng.unit(): Float = (nextBipolar() + 1f) / 2f

/** Exponentially distributed random wait with the given mean (in samples). */
private fun Rng.exponential(mean: Double): Int = (-ln(1.0 - unit().coerceAtMost(0.9999f)) * mean).toInt() + 1

// ------------------------------------------------------------------ rain

/**
 * Rain = a bed of filtered hiss (distant drops) + individual nearby drops,
 * each a tiny damped "plink" mixed with a splash of noise.
 */
class Rain(seed: Long, private val sr: Int, private val heavy: Boolean) : NoiseGenerator {
    private val rng = Rng(seed)
    private val hiss = PinkNoise(seed xor 0x1234)
    private val rumble = BrownNoise(seed xor 0x5678)
    private val hp = Biquad.highPass(sr, if (heavy) 250.0 else 500.0, 0.7)
    private val lp = Biquad.lowPass(sr, if (heavy) 7000.0 else 9000.0, 0.7)
    private val intensity = Drift(seed xor 0x9abc, sr, if (heavy) 6.0 else 9.0)

    private val maxVoices = 48
    private val freq = FloatArray(maxVoices)
    private val phase = FloatArray(maxVoices)
    private val amp = FloatArray(maxVoices)
    private val decay = FloatArray(maxVoices)
    private var untilNextDrop = 0
    private val meanGap = sr / (if (heavy) 550.0 else 70.0)

    override fun next(): Float {
        val drive = 0.7f + 0.6f * intensity.next()
        if (--untilNextDrop <= 0) {
            spawnDrop(drive)
            untilNextDrop = rng.exponential(meanGap / drive)
        }
        var drops = 0f
        for (v in 0 until maxVoices) {
            val a = amp[v]
            if (a < 1e-4f) continue
            phase[v] += freq[v]
            if (phase[v] > 2 * PI.toFloat()) phase[v] -= 2 * PI.toFloat()
            drops += a * (0.55f * sin(phase[v]) + 0.45f * rng.nextBipolar())
            amp[v] = a * decay[v]
        }
        val bed = lp.process(hp.process(hiss.next())) * (if (heavy) 0.9f else 0.45f) * drive
        val low = if (heavy) rumble.next() * 0.18f * drive else 0f
        return bed + drops * (if (heavy) 0.35f else 0.5f) + low
    }

    private fun spawnDrop(drive: Float) {
        var slot = 0
        var quietest = Float.MAX_VALUE
        for (v in 0 until maxVoices) if (amp[v] < quietest) { quietest = amp[v]; slot = v }
        val hz = 1800f + rng.unit() * 5200f
        freq[slot] = (2 * PI * hz / sr).toFloat()
        phase[slot] = 0f
        // Most drops are soft; a few land close by.
        val u = rng.unit()
        amp[slot] = (0.05f + 0.6f * u * u * u) * drive
        val ms = 3f + rng.unit() * 14f
        decay[slot] = exp(-1.0 / (ms / 1000.0 * sr)).toFloat()
    }
}

// ------------------------------------------------------------------ thunderstorm

/** Steady rain plus thunder: occasional rolling rumbles, sometimes with a close crack. */
class Thunderstorm(seed: Long, private val sr: Int) : NoiseGenerator {
    private val rng = Rng(seed)
    private val rain = Rain(seed xor 0x7777, sr, heavy = true)
    private val rumbleSrc = BrownNoise(seed xor 0x3333)
    private val crackSrc = WhiteNoise(seed xor 0x4444)
    private val rumbleLp = Biquad.lowPass(sr, 140.0, 0.8)
    private val rumbleLp2 = Biquad.lowPass(sr, 220.0, 0.6)
    private val crackLp = Biquad.lowPass(sr, 3000.0, 0.7)
    private val roll = Drift(seed xor 0x5555, sr, 0.35)

    private var untilNext = (sr * (4 + rng.unit() * 10)).toInt()
    private var pos = 0
    private var length = 0
    private var loudness = 0f
    private var crack = 0f
    private var crackDecay = 0f

    override fun next(): Float {
        if (length == 0 && --untilNext <= 0) startThunder()
        var thunder = 0f
        if (length > 0) {
            val p = pos.toFloat() / length
            // Quick swell, long uneven decay, with "rolls" from the drift.
            val env = (if (p < 0.08f) p / 0.08f else exp(-3.2f * (p - 0.08f))) * (0.45f + 0.9f * roll.next())
            thunder = rumbleLp2.process(rumbleLp.process(rumbleSrc.next())) * env * loudness * 2.3f
            if (crack > 1e-4f) {
                thunder += crackLp.process(crackSrc.next()) * crack
                crack *= crackDecay
            }
            if (++pos >= length) { length = 0; untilNext = (sr * (15 + rng.unit() * 45)).toInt() }
        }
        return rain.next() * 0.8f + thunder
    }

    private fun startThunder() {
        pos = 0
        length = (sr * (5 + rng.unit() * 7)).toInt()
        loudness = 0.4f + rng.unit() * 0.6f
        val close = rng.unit() < 0.3f
        crack = if (close) 0.22f * loudness else 0f
        crackDecay = exp(-1.0 / (0.25 * sr)).toFloat()
    }
}

// ------------------------------------------------------------------ ocean

/** Waves rolling in and washing out: noise whose level and brightness follow each wave. */
class Ocean(seed: Long, private val sr: Int) : NoiseGenerator {
    private val rng = Rng(seed)
    private val body = BrownNoise(seed xor 0x1111)
    private val foam = PinkNoise(seed xor 0x2222)
    private val foamLp = Biquad.lowPass(sr, 4500.0, 0.6)
    private var cutoffLp = Biquad.lowPass(sr, 800.0, 0.7)
    private var lpUpdate = 0

    // Two overlapping waves so there is never dead air between them.
    private val wavePos = IntArray(2)
    private val waveLen = IntArray(2)
    private val waveSize = FloatArray(2)

    init {
        for (i in 0..1) newWave(i)
        wavePos[1] = waveLen[1] / 2
    }

    private fun newWave(i: Int) {
        wavePos[i] = 0
        waveLen[i] = (sr * (7 + rng.unit() * 6)).toInt()
        waveSize[i] = 0.55f + rng.unit() * 0.45f
    }

    /** Wave envelope over its life p ∈ [0, 1): slow build, break, long wash. */
    private fun envelope(p: Float): Float =
        if (p < 0.4f) { val x = p / 0.4f; x * x * (3 - 2 * x) } else exp(-4.5f * (p - 0.4f))

    override fun next(): Float {
        var e = 0f
        for (i in 0..1) {
            e += envelope(wavePos[i].toFloat() / waveLen[i]) * waveSize[i]
            if (++wavePos[i] >= waveLen[i]) newWave(i)
        }
        e = 0.18f + 0.82f * (e / 1.5f).coerceIn(0f, 1f)
        // Brighter as the wave breaks.
        if (--lpUpdate <= 0) {
            cutoffLp = cutoffLp.retuned(sr, 350.0 + 1900.0 * e * e)
            lpUpdate = sr / 100
        }
        val rumble = cutoffLp.process(body.next())
        val fizz = foamLp.process(foam.next()) * e * e
        return (rumble * 1.2f + fizz * 0.7f) * e
    }
}

// ------------------------------------------------------------------ stream

/** A babbling brook: wandering resonances over water hiss, plus little bubbles. */
class Stream(seed: Long, private val sr: Int) : NoiseGenerator {
    private val rng = Rng(seed)
    private val src = WhiteNoise(seed xor 0x6666)
    private val hissSrc = PinkNoise(seed xor 0x6667)
    private val hissHp = Biquad.highPass(sr, 1200.0, 0.7)
    private val centers = doubleArrayOf(420.0, 780.0, 1300.0)
    private val drifts = Array(3) { Drift(seed + 31L * it, sr, 0.25 + it * 0.1) }
    private val bands = Array(3) { Biquad.bandPass(sr, centers[it], 4.0) }
    private var retune = 0

    private val maxBubbles = 12
    private val bFreq = FloatArray(maxBubbles)
    private val bRise = FloatArray(maxBubbles)
    private val bPhase = FloatArray(maxBubbles)
    private val bAmp = FloatArray(maxBubbles)
    private val bDecay = FloatArray(maxBubbles)
    private var untilBubble = 0

    override fun next(): Float {
        val n = src.next()
        if (--retune <= 0) {
            for (i in 0..2) bands[i] = bands[i].retuned(sr, centers[i] * (0.7 + 0.6 * drifts[i].next()), 4.0)
            retune = sr / 200
        } else {
            for (i in 0..2) drifts[i].next()
        }
        var water = 0f
        for (b in bands) water += b.process(n)

        if (--untilBubble <= 0) {
            spawnBubble()
            untilBubble = rng.exponential(sr / 22.0)
        }
        var bubbles = 0f
        for (i in 0 until maxBubbles) {
            if (bAmp[i] < 1e-4f) continue
            bFreq[i] *= bRise[i]
            bPhase[i] += bFreq[i]
            bubbles += sin(bPhase[i]) * bAmp[i]
            bAmp[i] *= bDecay[i]
        }
        return water * 0.9f + hissHp.process(hissSrc.next()) * 0.25f + bubbles * 0.3f
    }

    private fun spawnBubble() {
        var slot = 0
        var q = Float.MAX_VALUE
        for (i in 0 until maxBubbles) if (bAmp[i] < q) { q = bAmp[i]; slot = i }
        val hz = 350.0 + rng.unit() * 1100.0
        bFreq[slot] = (2 * PI * hz / sr).toFloat()
        bRise[slot] = (1.0 + (0.4 + rng.unit()) * 8.0 / sr).toFloat() // pitch rises as the bubble closes
        bPhase[slot] = 0f
        bAmp[slot] = 0.1f + rng.unit() * rng.unit() * 0.6f
        bDecay[slot] = exp(-1.0 / ((0.012 + rng.unit() * 0.03) * sr)).toFloat()
    }
}

// ------------------------------------------------------------------ crickets

/** A few crickets at different pitches and tempos, over a quiet night ambience. */
class Crickets(seed: Long, private val sr: Int) : NoiseGenerator {
    private val rng = Rng(seed)
    private val night = BrownNoise(seed xor 0x8888)
    private val count = 4
    private val pitch = FloatArray(count) { (2 * PI * (4100 + rng.unit() * 1100) / sr).toFloat() }
    private val level = FloatArray(count) { 0.25f + rng.unit() * 0.75f }
    private val period = IntArray(count) { (sr * (0.45 + rng.unit() * 0.4)).toInt() }
    private val pulses = IntArray(count) { 2 + (rng.unit() * 3).toInt() }
    private val phase = FloatArray(count)
    private val clock = IntArray(count) { (rng.unit() * sr).toInt() }
    private val nextChirp = IntArray(count) { (rng.unit() * sr).toInt() }
    private val pulseLen = (0.014 * sr).toInt()
    private val pulseGap = (0.030 * sr).toInt()
    private val chorus = Drift(seed xor 0x9999, sr, 4.0)

    override fun next(): Float {
        var out = 0f
        val swell = 0.6f + 0.4f * chorus.next()
        for (c in 0 until count) {
            clock[c]++
            val t = clock[c] - nextChirp[c]
            if (t >= 0) {
                val pulse = t / pulseGap
                val within = t % pulseGap
                if (pulse < pulses[c] && within < pulseLen) {
                    val x = within.toFloat() / pulseLen
                    val env = sin(PI.toFloat() * x)
                    phase[c] += pitch[c]
                    if (phase[c] > 2 * PI.toFloat()) phase[c] -= 2 * PI.toFloat()
                    out += (sin(phase[c]) + 0.25f * sin(2 * phase[c])) * env * level[c]
                } else if (pulse >= pulses[c]) {
                    // Schedule the next chirp with a little natural irregularity; sometimes pause.
                    val rest = if (rng.unit() < 0.04f) sr * (1 + rng.unit() * 3) else 0f
                    nextChirp[c] = clock[c] + (period[c] * (0.85f + rng.unit() * 0.3f) + rest).toInt()
                }
            }
        }
        return out * 0.35f * swell + night.next() * 0.08f
    }
}

// ------------------------------------------------------------------ heartbeat

/** A calm resting heartbeat ("lub-dub") with a soft whoosh, like a baby hears in the womb. */
class Heartbeat(seed: Long, private val sr: Int) : NoiseGenerator {
    private val rng = Rng(seed)
    private val whooshSrc = BrownNoise(seed xor 0xAAAA)
    private val whooshLp = Biquad.lowPass(sr, 260.0, 0.7)
    private val thumpNoise = BrownNoise(seed xor 0xBBBB)
    private val thumpLp = Biquad.lowPass(sr, 120.0, 0.9)
    private val tempo = Drift(seed xor 0xCCCC, sr, 20.0)

    private var sampleInBeat = 0
    private var beatLen = sr
    private val dubAt get() = (beatLen * 0.30f).toInt()

    private var lubPhase = 0f
    private var dubPhase = 0f
    private var lubEnv = 0f
    private var dubEnv = 0f
    private var lubFreq = 0f
    private var dubFreq = 0f
    private val thumpDecay = exp(-1.0 / (0.075 * sr)).toFloat()
    private val pitchDrop = exp(-1.0 / (0.05 * sr)).toFloat()
    private var lubAmp = 1f
    private var dubAmp = 0.7f

    override fun next(): Float {
        tempo.next()
        if (sampleInBeat == 0) {
            lubEnv = 1f; lubPhase = 0f; lubFreq = (2 * PI * 62 / sr).toFloat()
            lubAmp = 0.85f + rng.unit() * 0.15f
        }
        if (sampleInBeat == dubAt) {
            dubEnv = 1f; dubPhase = 0f; dubFreq = (2 * PI * 78 / sr).toFloat()
            dubAmp = 0.55f + rng.unit() * 0.15f
        }
        if (++sampleInBeat >= beatLen) {
            sampleInBeat = 0
            // 56–66 beats per minute, wandering slowly, with tiny beat-to-beat variation.
            val bpm = 56f + 10f * tempo.next() + (rng.unit() - 0.5f) * 1.5f
            beatLen = (sr * 60f / bpm).toInt()
        }

        lubPhase += lubFreq; lubFreq = lubFreq * pitchDrop + (2 * PI * 38 / sr).toFloat() * (1 - pitchDrop)
        dubPhase += dubFreq; dubFreq = dubFreq * pitchDrop + (2 * PI * 45 / sr).toFloat() * (1 - pitchDrop)
        val thump = thumpLp.process(thumpNoise.next())
        val lub = (sin(lubPhase) + thump * 0.6f) * lubEnv * lubAmp
        val dub = (sin(dubPhase) + thump * 0.5f) * dubEnv * dubAmp
        lubEnv *= thumpDecay
        dubEnv *= thumpDecay

        val pulse = (lubEnv + dubEnv * 0.6f).coerceAtMost(1f)
        val whoosh = whooshLp.process(whooshSrc.next()) * (0.25f + 0.75f * pulse)
        return lub + dub + whoosh * 0.6f
    }
}
