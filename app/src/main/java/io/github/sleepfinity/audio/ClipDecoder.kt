package io.github.sleepfinity.audio

import android.content.res.AssetManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.nio.ByteOrder
import java.util.concurrent.Callable
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * A recording ready to play: [clip] is usable now (possibly just the opening stretch),
 * and [full], if not null, completes with the whole recording once it's decoded.
 */
class ClipLoad(val clip: Clip, val full: Future<Clip>?)

/**
 * Decodes bundled recordings (Opus files in assets/sounds) to mono 16-bit PCM at the
 * engine's sample rate.
 *
 * Decoding a several-minute recording can take seconds on some phones, so [open]
 * returns as soon as the first [PARTIAL_SECONDS] are ready and finishes the rest in the
 * background. The most recent full recording is cached so switching back is instant.
 */
class ClipDecoder(private val assets: AssetManager, private val sampleRate: Int) {
    private var cachedAsset: String? = null
    private var cachedClip: Clip? = null
    private var inFlight: Future<Clip>? = null
    private var inFlightAsset: String? = null
    private val background = Executors.newCachedThreadPool { r ->
        Thread(r, "ClipDecoder").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
    }

    fun open(asset: String): ClipLoad {
        val partial = CompletableFuture<Clip>()
        val full: Future<Clip>
        synchronized(this) {
            if (asset == cachedAsset) cachedClip?.let { return ClipLoad(it, null) }
            // A different sound was chosen: stop decoding the previous one.
            if (inFlightAsset != asset) inFlight?.cancel(true)
            full = background.submit(Callable {
                try {
                    val t0 = System.nanoTime()
                    val pcm = decode(asset) { opening -> partial.complete(Clip(opening, sampleRate)) }
                    val clip = Clip(pcm, sampleRate)
                    Log.d(TAG, "$asset: ${pcm.size / sampleRate} s decoded in ${(System.nanoTime() - t0) / 1_000_000} ms")
                    partial.complete(clip) // short recordings never hit the partial point
                    synchronized(this) { cachedAsset = asset; cachedClip = clip }
                    clip
                } catch (t: Throwable) {
                    partial.completeExceptionally(t)
                    throw t
                }
            })
            inFlight = full
            inFlightAsset = asset
        }
        val first = partial.get()
        return ClipLoad(first, if (full.isDone && !full.isCancelled) null else full)
    }

    private fun decode(asset: String, onOpening: (ShortArray) -> Unit): ShortArray {
        val extractor = MediaExtractor()
        assets.openFd(asset).use { fd -> extractor.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
        val track = (0 until extractor.trackCount).first {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        }
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()

        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        // Size the buffer from the stated duration so it never has to grow (and briefly double).
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        val out = ShortBuilder(((durationUs / 1_000_000.0 + 1) * rate).toInt().coerceAtLeast(rate * 10))
        val info = MediaCodec.BufferInfo()
        var scratch = ShortArray(0)
        var inputDone = false
        var outputDone = false
        var openingSent = false
        try {
            while (!outputDone) {
                // Feed every free input buffer without waiting.
                while (!inputDone) {
                    val i = codec.dequeueInputBuffer(0)
                    if (i < 0) break
                    val buf = codec.getInputBuffer(i)!!
                    val n = extractor.readSampleData(buf, 0)
                    if (n < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
                // Drain everything that's ready; wait only briefly when nothing is.
                var o = codec.dequeueOutputBuffer(info, 2_000)
                while (o != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = codec.outputFormat
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    } else if (o >= 0) {
                        val buf = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val count = buf.remaining()
                        if (scratch.size < count) scratch = ShortArray(count)
                        buf.get(scratch, 0, count) // bulk copy
                        out.addDownmixed(scratch, count, channels)
                        if (!openingSent && out.size >= openingFrames(rate)) {
                            openingSent = true
                            val opening = out.toArray()
                            onOpening(if (rate == sampleRate) opening else resample(opening, rate, sampleRate))
                        }
                        if (Thread.currentThread().isInterrupted) throw InterruptedException("cancelled")
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { outputDone = true; break }
                    }
                    o = codec.dequeueOutputBuffer(info, 0)
                }
            }
        } finally {
            codec.stop(); codec.release(); extractor.release()
        }
        val pcm = out.finish()
        return if (rate == sampleRate) pcm else resample(pcm, rate, sampleRate)
    }

    /** Linear resampling; only used if a device decodes at an unexpected rate. */
    private fun resample(src: ShortArray, from: Int, to: Int): ShortArray {
        val n = (src.size.toLong() * to / from).toInt()
        return ShortArray(n) { i ->
            val x = i.toDouble() * from / to
            val j = x.toInt().coerceAtMost(src.size - 2)
            val t = x - j
            (src[j] * (1 - t) + src[j + 1] * t).toInt().toShort()
        }
    }

    private fun openingFrames(rate: Int) = PARTIAL_SECONDS * rate

    private class ShortBuilder(capacity: Int) {
        private var data = ShortArray(capacity)
        var size = 0
            private set
        fun addDownmixed(src: ShortArray, count: Int, channels: Int) {
            val frames = count / channels
            if (size + frames > data.size) data = data.copyOf(maxOf(data.size * 2, size + frames))
            if (channels == 1) {
                System.arraycopy(src, 0, data, size, frames)
            } else {
                var j = 0
                for (f in 0 until frames) {
                    var sum = 0
                    for (c in 0 until channels) sum += src[j++]
                    data[size + f] = (sum / channels).toShort()
                }
            }
            size += frames
        }
        fun toArray(): ShortArray = data.copyOf(size)

        /** The finished buffer, without a copy when it's exactly full-sized. */
        fun finish(): ShortArray = if (size == data.size) data else data.copyOf(size)
    }

    companion object {
        private const val TAG = "ClipDecoder"
        /** How much to decode before playback can start (the player needs at least ~16 s). */
        const val PARTIAL_SECONDS = 25
    }
}
