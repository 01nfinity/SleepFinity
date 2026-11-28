package io.github.sleepfinity.service

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A running timer. Times are [SystemClock.elapsedRealtime] milliseconds. */
data class SleepTimerState(val startedAt: Long, val endsAt: Long, val fadeMs: Long) {
    val fadeStartsAt: Long get() = endsAt - fadeMs
}

/** Where a timer is at a given moment. Pure, so it can be unit-tested. */
sealed interface TimerPhase {
    data class Running(val remainingMs: Long) : TimerPhase
    /** [level] goes from 1 (fade just started) down to 0 (silent and dark). */
    data class Fading(val remainingMs: Long, val level: Float) : TimerPhase
    data object Done : TimerPhase

    companion object {
        fun at(now: Long, s: SleepTimerState): TimerPhase {
            val remaining = s.endsAt - now
            return when {
                remaining <= 0 -> Done
                now < s.fadeStartsAt -> Running(remaining)
                else -> Fading(remaining, (remaining.toFloat() / s.fadeMs).coerceIn(0f, 1f))
            }
        }

        /** "1h 05m", "45m", or "0:42" under a minute. Minutes round up. */
        fun formatRemaining(ms: Long): String {
            val totalSec = ((ms + 999) / 1000).coerceAtLeast(0)
            if (totalSec < 60) return "0:%02d".format(totalSec)
            val minutes = (totalSec + 59) / 60
            return if (minutes >= 60) "%dh %02dm".format(minutes / 60, minutes % 60) else "${minutes}m"
        }
    }
}

/**
 * App-wide sleep timer. When the fade begins, sound fades out over the fade length;
 * the light watches [state] to dim in step, and closes when [finished] fires.
 */
class SleepTimer(
    private val scope: CoroutineScope,
    private val player: PlayerController,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val _state = MutableStateFlow<SleepTimerState?>(null)
    val state: StateFlow<SleepTimerState?> = _state.asStateFlow()

    private val _finished = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val finished: SharedFlow<Unit> = _finished.asSharedFlow()

    private var job: Job? = null
    private var soundFading = false

    val isRunning: Boolean get() = _state.value != null

    fun start(durationMs: Long, fadeMs: Long) {
        cancel()
        val now = clock()
        val fade = fadeMs.coerceIn(0, durationMs)
        val s = SleepTimerState(now, now + durationMs, fade)
        _state.value = s
        job = scope.launch {
            delay((s.fadeStartsAt - clock()).coerceAtLeast(0))
            if (player.state.value.playing) {
                soundFading = true
                player.fadeOutAndStop(fade)
            }
            delay((s.endsAt - clock()).coerceAtLeast(0))
            soundFading = false
            _state.value = null
            _finished.tryEmit(Unit)
        }
    }

    /** Cancel. If the sound had already started fading, bring it back. */
    fun cancel() {
        job?.cancel()
        job = null
        if (soundFading) {
            soundFading = false
            player.play()
        }
        _state.value = null
    }
}
