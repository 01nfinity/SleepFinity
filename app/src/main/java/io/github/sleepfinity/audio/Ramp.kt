package io.github.sleepfinity.audio

/**
 * A per-sample linear ramp used for click-free volume, crossfade and fade-out changes.
 * Only touched from the audio thread.
 */
class Ramp(initial: Float) {
    var value: Float = initial
        private set
    var target: Float = initial
        private set
    private var step = 0f
    private var remaining = 0

    val isRamping: Boolean get() = remaining > 0

    fun rampTo(newTarget: Float, samples: Int) {
        target = newTarget
        if (samples <= 0) {
            value = newTarget; remaining = 0; step = 0f
        } else {
            remaining = samples
            step = (newTarget - value) / samples
        }
    }

    fun next(): Float {
        if (remaining > 0) {
            value += step
            remaining--
            if (remaining == 0) value = target
        }
        return value
    }
}
