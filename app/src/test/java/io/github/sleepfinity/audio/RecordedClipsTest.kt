package io.github.sleepfinity.audio

import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.Assert.assertTrue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/** Decodes a bundled recording with ffmpeg (desktop only), as the app would with MediaCodec. */
internal object DesktopClips {
    private const val SR = 48_000
    val ffmpeg: String? = listOf("/opt/homebrew/bin/ffmpeg", "/usr/local/bin/ffmpeg", "/usr/bin/ffmpeg").firstOrNull { File(it).canExecute() }

    fun load(asset: String): Clip {
        val file = File("src/main/assets/$asset").takeIf { it.exists() } ?: File("app/src/main/assets/$asset")
        val p = ProcessBuilder(ffmpeg, "-nostdin", "-v", "error", "-i", file.path, "-ac", "1", "-ar", "$SR", "-f", "s16le", "-")
            .redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val bytes = p.inputStream.readBytes()
        p.waitFor()
        val shorts = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return Clip(shorts, SR)
    }
}

class RecordedClipsTest {
    private val sr = 48_000
    private val recorded = NoiseType.entries.filter { it.asset != null }

    @Test fun everyRecordingLoadsAndPlaysCleanly() {
        assumeTrue("ffmpeg not installed", DesktopClips.ffmpeg != null)
        for (type in recorded) {
            val clip = DesktopClips.load(type.asset!!)
            assertTrue("$type too short (${clip.pcm.size / sr}s)", clip.pcm.size > sr * 100)
            val g = type.createFromClip(clip, 7)
            val n = sr * 120
            var e = 0.0; var overs = 0
            repeat(n) {
                val s = g.next()
                e += s * s
                if (abs(s) > 1f) overs++
            }
            val rms = sqrt(e / n)
            val target = NoiseType.TARGET_RMS * type.trim
            // Recordings with sharp transients may be a little quieter to keep their peaks clean.
            assertTrue("$type rms $rms vs $target", rms in target * 0.5..target * 1.4)
            assertTrue("$type clipped $overs samples", overs.toDouble() / n < 0.001)
        }
    }

    @Test fun onlyTheHeartbeatIsTreatedAsRhythmic() {
        assumeTrue("ffmpeg not installed", DesktopClips.ffmpeg != null)
        for (type in recorded) {
            val clip = DesktopClips.load(type.asset!!)
            if (type == NoiseType.HEARTBEAT) {
                val bpm = 60.0 * sr / clip.period
                assertTrue("heartbeat bpm $bpm", bpm in 50.0..75.0)
            } else {
                assertTrue("$type wrongly rhythmic (period ${clip.period})", clip.period == 0)
            }
        }
    }
}
