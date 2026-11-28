package io.github.sleepfinity.audio

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes a 90-second WAV of every sound, for listening on a computer.
 * Skipped unless RENDER_SAMPLES_DIR is set:
 *   RENDER_SAMPLES_DIR=/tmp/sleepfinity ./gradlew testDebugUnitTest --tests '*RenderSamples*'
 */
class RenderSamples {
    @Test fun render() {
        val dir = System.getenv("RENDER_SAMPLES_DIR")
        assumeTrue(dir != null)
        File(dir!!).mkdirs()
        val sr = 48_000
        for (type in NoiseType.entries) {
            val asset = type.asset
            val g = if (asset != null) {
                assumeTrue("ffmpeg needed to decode recordings", DesktopClips.ffmpeg != null)
                type.createFromClip(DesktopClips.load(asset), System.nanoTime())
            } else {
                type.createLevelMatched(System.nanoTime(), sr)
            }
            val n = sr * 90
            val pcm = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until n) {
                // Same perceptual volume curve as the app at 70%, with 1 s fades at the ends.
                val fade = minOf(1f, i / sr.toFloat(), (n - i) / sr.toFloat())
                val s = kotlin.math.tanh((g.next() * 0.49f * fade).toDouble()).toFloat()
                pcm.putShort((s * 32767).toInt().toShort())
            }
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()); putInt(36 + n * 2); put("WAVE".toByteArray())
                put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
                putInt(sr); putInt(sr * 2); putShort(2); putShort(16)
                put("data".toByteArray()); putInt(n * 2)
            }
            File(dir, "${type.name.lowercase()}.wav").writeBytes(header.array() + pcm.array())
        }
    }
}
