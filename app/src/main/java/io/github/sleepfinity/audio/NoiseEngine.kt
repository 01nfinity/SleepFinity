package io.github.sleepfinity.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Streams synthesized noise to an [AudioTrack] on a dedicated high-priority thread.
 *
 * Every change (start, stop, volume, sound type, sleep fade) is ramped per sample,
 * so nothing ever clicks. Switching sounds does an equal-power crossfade.
 *
 * Public methods are thread-safe; they post requests that the audio thread picks up
 * at the next buffer (~20 ms).
 */
class NoiseEngine(
    private val sampleRate: Int = 48_000,
    /** Opens a bundled recording by asset path (for nature sounds). */
    private val openClip: ((String) -> ClipLoad)? = null,
) {

    private sealed interface Command {
        data class SetType(val generator: NoiseGenerator) : Command
        data class SetVolume(val volume: Float) : Command
        data class FadeOut(val millis: Long, val onDone: () -> Unit) : Command
        data object Stop : Command
        data object Resume : Command
    }

    private val commands = java.util.concurrent.ConcurrentLinkedQueue<Command>()
    private val thread = AtomicReference<Thread?>(null)
    @Volatile private var running = false
    @Volatile private var exiting = false
    private val seed = java.util.concurrent.atomic.AtomicLong(System.nanoTime())

    /** Builds (and level-calibrates) generators off both the UI and audio threads. */
    private val builder = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "NoiseEngine-builder").apply { isDaemon = true }
    }
    private val latestRequest = java.util.concurrent.atomic.AtomicInteger(0)

    val isRunning: Boolean get() = running

    /** Start (or keep) playing [type] at [volume] (0..1). */
    fun play(type: NoiseType, volume: Float) {
        if (exiting) thread.get()?.join(1000)
        if (running) {
            commands += Command.Resume
            commands += Command.SetVolume(volume)
            setType(type)
            return
        }
        commands.clear()
        latestRequest.incrementAndGet()
        exiting = false
        running = true
        val t = Thread({ runLoop(type, volume) }, "NoiseEngine").apply { isDaemon = true }
        thread.set(t)
        t.start()
    }

    /** Crossfade to [type]. The new sound is prepared in the background, then swapped in. */
    fun setType(type: NoiseType) {
        if (!running) return
        val request = latestRequest.incrementAndGet()
        builder.execute {
            val gen = newGenerator(type)
            // Drop it if a newer choice was made meanwhile (e.g. tapping through sounds quickly).
            if (running && request == latestRequest.get()) commands += Command.SetType(gen)
        }
    }

    fun setVolume(volume: Float) {
        if (running) commands += Command.SetVolume(volume)
    }

    /** Gradually fade to silence over [millis], then stop and call [onDone]. */
    fun fadeOutAndStop(millis: Long, onDone: () -> Unit = {}) {
        if (running) commands += Command.FadeOut(millis, onDone) else onDone()
    }

    /** Quick (300 ms) fade, then stop. */
    fun stop() {
        if (running) commands += Command.Stop
    }

    private fun newGenerator(type: NoiseType): NoiseGenerator {
        val s = seed.updateAndGet { it * 6364136223846793005L + 1442695040888963407L }
        val asset = type.asset
        return if (asset != null) {
            val open = requireNotNull(openClip) { "no clip loader" }
            val load = runCatching { open(asset) }.recoverCatching { open(asset) }.getOrElse { e ->
                android.util.Log.e("NoiseEngine", "couldn't load $asset", e)
                return NoiseGenerator { 0f } // silence rather than crash the audio thread
            }
            val first = type.createFromClip(load.clip, s)
            if (load.full == null) first
            else ProgressiveSource(first, load.full, { full -> type.createFromClip(full, s xor 0x5bd1e995) }, sampleRate)
        } else {
            type.createLevelMatched(s, sampleRate)
        }
    }

    /** Perceptual volume curve: slider position -> amplitude. */
    private fun amplitude(volume: Float): Float {
        val v = volume.coerceIn(0f, 1f)
        return v * v
    }

    private fun runLoop(initialType: NoiseType, initialVolume: Float) {
        // Prepare the first sound before the track starts, so calibration can't cause a dropout.
        val initial = newGenerator(initialType)
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val framesPerBuffer = sampleRate / 50 // 20 ms
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT,
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minBytes, framesPerBuffer * 4 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        val buffer = FloatArray(framesPerBuffer)
        val ms = sampleRate / 1000

        var current: NoiseGenerator = initial
        var incoming: NoiseGenerator? = null
        val crossfade = Ramp(1f) // 0 -> 1 while switching to `incoming`
        val volume = Ramp(0f).apply { rampTo(amplitude(initialVolume), 100 * ms) }
        val master = Ramp(0f).apply { rampTo(1f, 600 * ms) } // fade-in on start
        var stopWhenSilent = false
        var onSilent: (() -> Unit)? = null

        try {
            track.play()
            while (true) {
                // Apply pending commands.
                while (true) {
                    when (val c = commands.poll() ?: break) {
                        is Command.SetType -> {
                            if (incoming != null) current = incoming!! // finish previous switch instantly
                            incoming = c.generator
                            crossfade.rampTo(0f, 0); crossfade.rampTo(1f, 1500 * ms)
                        }
                        is Command.SetVolume -> volume.rampTo(amplitude(c.volume), 80 * ms)
                        is Command.FadeOut -> {
                            master.rampTo(0f, (c.millis * ms).toInt().coerceAtLeast(1))
                            stopWhenSilent = true; onSilent = c.onDone
                        }
                        Command.Resume -> if (stopWhenSilent) {
                            stopWhenSilent = false; onSilent = null
                            master.rampTo(1f, 300 * ms)
                        }
                        Command.Stop -> {
                            master.rampTo(0f, 300 * ms)
                            stopWhenSilent = true
                        }
                    }
                }

                for (i in buffer.indices) {
                    var s: Float
                    val inc = incoming
                    if (inc != null) {
                        // Equal-power crossfade.
                        val x = crossfade.next()
                        val a = cos(x * PI / 2).toFloat()
                        val b = sin(x * PI / 2).toFloat()
                        s = current.next() * a + inc.next() * b
                        if (!crossfade.isRamping) { current = inc; incoming = null }
                    } else {
                        s = current.next()
                    }
                    s *= volume.next() * master.next()
                    buffer[i] = softClip(s)
                }
                track.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)

                if (stopWhenSilent && !master.isRamping && master.value == 0f) {
                    exiting = true
                    break
                }
            }
        } finally {
            runCatching { track.pause(); track.flush(); track.stop() }
            track.release()
            running = false
            exiting = false
            thread.compareAndSet(Thread.currentThread(), null)
            onSilent?.invoke()
        }
    }

    private fun softClip(x: Float): Float =
        if (x > -0.8f && x < 0.8f) x else tanh(x.toDouble()).toFloat()
}
