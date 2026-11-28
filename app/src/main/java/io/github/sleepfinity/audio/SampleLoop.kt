package io.github.sleepfinity.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A decoded recording: mono 16-bit PCM at the engine's sample rate, plus a loudness
 * map used to pick good places to join.
 */
class Clip(val pcm: ShortArray, val sampleRate: Int) {
    /** Frame size for the loudness map (100 ms). */
    val frame = sampleRate / 10

    /** Short-term loudness (RMS over ~1 s) for each 100 ms frame. */
    val loudness: FloatArray

    /** Whole-clip RMS on a −1..1 scale. */
    val rms: Float

    /** Near-peak level (99.99th percentile of |sample|) on a −1..1 scale, ignoring lone spikes. */
    val peak: Float

    /**
     * Beat period in samples for strongly rhythmic recordings (heartbeat), or 0.
     * Jumps are then made a whole number of beats away so the rhythm never stumbles.
     */
    val period: Int

    init {
        val frames = pcm.size / frame
        val frameEnergy = DoubleArray(frames)
        var total = 0.0
        for (f in 0 until frames) {
            var e = 0.0
            for (i in f * frame until (f + 1) * frame) { val s = pcm[i] / 32768.0; e += s * s }
            frameEnergy[f] = e
            total += e
        }
        rms = sqrt(total / (frames.coerceAtLeast(1) * frame)).toFloat()
        loudness = FloatArray(frames) { f ->
            var e = 0.0; var n = 0
            for (k in (f - 5).coerceAtLeast(0)..(f + 4).coerceAtMost(frames - 1)) { e += frameEnergy[k]; n++ }
            sqrt(e / (n * frame)).toFloat()
        }
        val histogram = IntArray(32769)
        for (v in pcm) histogram[abs(v.toInt()).coerceAtMost(32768)]++
        var remaining = (pcm.size * 0.0001).toLong()
        var level = 32768
        while (level > 0 && remaining > 0) { remaining -= histogram[level]; level-- }
        peak = level / 32768f
        period = detectPeriod()
    }

    private fun autocorr(env: DoubleArray, n: Int, lag: Int): Double {
        var s = 0.0
        for (i in 0 until n - lag) s += env[i] * env[i + lag]
        return s
    }

    /** Autocorrelation of a 10 ms envelope; returns a beat period if one clearly dominates. */
    private fun detectPeriod(): Int {
        val hop = sampleRate / 100
        val n = pcm.size / hop
        if (n < 600) return 0
        val env = DoubleArray(n) { w ->
            var e = 0.0
            for (i in w * hop until (w + 1) * hop) { val s = pcm[i] / 32768.0; e += s * s }
            sqrt(e / hop)
        }
        val mean = env.average()
        for (i in env.indices) env[i] -= mean
        var zero = 0.0
        for (v in env) zero += v * v
        if (zero <= 0) return 0
        val scores = DoubleArray(201)
        var best = 0.0
        for (lag in 40..200) { // 0.4–2 s (30–150 bpm)
            var s = 0.0
            for (i in 0 until n - lag) s += env[i] * env[i + lag]
            scores[lag] = s
            if (s > best) best = s
        }
        // Two or three beats line up as well as one; take the shortest lag that scores
        // nearly as well as the best (and is a local peak), so we find a single beat.
        var bestLag = 0
        for (lag in 41..199) {
            if (scores[lag] >= best * 0.9 && scores[lag] >= scores[lag - 1] && scores[lag] >= scores[lag + 1]) { bestLag = lag; break }
        }
        if (bestLag == 0) return 0
        // A real beat has a clear dip half a beat later; slow swells (waves, gusts) don't.
        var dip = Double.MAX_VALUE
        for (lag in (bestLag / 3).coerceAtLeast(1)..(bestLag * 2 / 3)) dip = minOf(dip, autocorr(env, n, lag))
        if (dip > scores[bestLag] * 0.4) return 0
        // Only treat it as rhythmic if the match is strong (a heartbeat, not rain).
        if (best / zero < 0.5) return 0
        // Refine to the exact sample offset around the best lag.
        val coarse = bestLag * hop
        var fineBest = coarse; var fineScore = Double.NEGATIVE_INFINITY
        val span = hop * 2
        val len = minOf(pcm.size - coarse - span, sampleRate * 20)
        if (len <= 0) return coarse
        for (lag in (coarse - span)..(coarse + span) step 4) {
            var s = 0.0
            for (i in 0 until len step 8) s += pcm[i].toDouble() * pcm[i + lag]
            if (s > fineScore) { fineScore = s; fineBest = lag }
        }
        return fineBest
    }
}

/**
 * Plays a recording without ever looping it end to end: it plays a stretch, then
 * crossfades to a different, randomly chosen point in the same recording. Joins
 * are placed at quiet moments and matched for loudness (and, for rhythmic sounds,
 * kept a whole number of beats apart), so there's no fixed loop length to notice.
 */
class SampleLoop(
    private val clip: Clip,
    seed: Long,
    private val crossfadeSeconds: Float = 3f,
    private val minSegmentSeconds: Float = 20f,
    private val maxSegmentSeconds: Float = 60f,
) : NoiseGenerator {
    private val rng = Rng(seed)
    private val pcm = clip.pcm
    private val sr = clip.sampleRate
    private val xfade = if (clip.period > 0) (sr * 0.25f).toInt() else (sr * crossfadeSeconds).toInt()
    private val margin = xfade + sr // keep away from the very start and end

    private var posA: Int
    private var posB = 0
    private var fadeAt: Int
    private var fading = false
    private var fadePos = 0

    /** Number of joins made so far (for tests). */
    var joins = 0
        private set

    init {
        require(pcm.size > margin * 4) { "clip too short" }
        posA = margin + (rng.unit() * (pcm.size - 3 * margin)).toInt()
        fadeAt = chooseOutPoint(posA)
    }

    private fun Rng.unit() = (nextBipolar() + 1f) / 2f

    override fun next(): Float {
        if (!fading && posA >= fadeAt) {
            posB = chooseInPoint(posA)
            fading = true
            fadePos = 0
        }
        val a = pcm[posA++] / 32768f
        if (!fading) return a
        val b = pcm[posB++] / 32768f
        val x = fadePos.toFloat() / xfade
        val out = a * cos(x * PI.toFloat() / 2) + b * sin(x * PI.toFloat() / 2)
        if (++fadePos >= xfade) {
            fading = false
            posA = posB
            fadeAt = chooseOutPoint(posA)
            joins++
        }
        return out
    }

    /** When to start the next crossfade: a quiet moment 20–60 s from now (but before the end). */
    private fun chooseOutPoint(from: Int): Int {
        val latest = pcm.size - margin
        val min = (from + minSegmentSeconds * sr).toInt()
        val max = (from + maxSegmentSeconds * sr).toInt()
        var target = (min + rng.unit() * (max - min)).toInt().coerceAtMost(latest)
        if (target <= from) target = (from + xfade).coerceAtMost(latest)
        if (clip.period > 0) return target
        // Look ±3 s around the target for the quietest frame (e.g. between ocean waves).
        val f0 = ((target - 3 * sr) / clip.frame).coerceIn(0, clip.loudness.size - 1)
        val f1 = ((target + 3 * sr) / clip.frame).coerceIn(0, clip.loudness.size - 1)
        var best = target / clip.frame
        for (f in f0..f1) {
            val pos = f * clip.frame - xfade / 2
            if (pos <= from || pos >= latest) continue
            if (clip.loudness[f] < clip.loudness[best.coerceIn(0, clip.loudness.size - 1)]) best = f
        }
        return (best * clip.frame - xfade / 2).coerceIn(from + 1, latest)
    }

    /** Where to jump to: somewhere else in the clip with matching loudness. */
    private fun chooseInPoint(out: Int): Int {
        val lo = margin
        val hi = pcm.size - margin - xfade
        val minJump = (pcm.size / 6).coerceAtLeast(xfade * 2)
        if (clip.period > 0) {
            // Whole beats away, so the rhythm continues exactly.
            val p = clip.period
            val beats = (hi - lo) / p
            repeat(32) {
                val k = (rng.unit() * (2 * beats + 1)).toInt() - beats
                val cand = out + k * p
                if (cand in lo..hi && abs(cand - out) >= minJump.coerceAtMost((hi - lo) / 3)) return cand
            }
            // Nothing beat-aligned fits (very short clip): jump anywhere rather than run off the end.
            return lo + (rng.unit() * (hi - lo)).toInt()
        }
        val outLoud = clip.loudness[(out / clip.frame).coerceIn(0, clip.loudness.size - 1)]
        var best = -1; var bestDiff = Float.MAX_VALUE
        repeat(24) {
            val cand = lo + (rng.unit() * (hi - lo)).toInt()
            if (abs(cand - out) < minJump) return@repeat
            val d = abs(clip.loudness[(cand / clip.frame).coerceIn(0, clip.loudness.size - 1)] - outLoud)
            if (d < bestDiff) { bestDiff = d; best = cand }
        }
        return if (best >= 0) best else lo + (rng.unit() * (hi - lo)).toInt()
    }
}

/**
 * Starts playing from the opening of a recording while the rest decodes, then
 * crossfades (over a few seconds, like any other join) to a player on the full recording.
 */
class ProgressiveSource(
    first: NoiseGenerator,
    private var pending: java.util.concurrent.Future<Clip>?,
    private val makePlayer: (Clip) -> NoiseGenerator,
    sampleRate: Int,
) : NoiseGenerator {
    private var current = first
    private var incoming: NoiseGenerator? = null
    private val fadeLength = sampleRate * 3
    private var fadePos = 0
    private var checkIn = 0

    override fun next(): Float {
        // Look for the finished decode a few times a second (cheap), not every sample.
        if (pending != null && --checkIn <= 0) {
            checkIn = 4800
            val p = pending!!
            if (p.isDone) {
                pending = null
                incoming = runCatching { makePlayer(p.get()) }.getOrNull() // keep the opening if decoding failed
                fadePos = 0
            }
        }
        val inc = incoming ?: return current.next()
        val x = fadePos.toFloat() / fadeLength
        val out = current.next() * cos(x * PI.toFloat() / 2) + inc.next() * sin(x * PI.toFloat() / 2)
        if (++fadePos >= fadeLength) { current = inc; incoming = null }
        return out
    }
}
