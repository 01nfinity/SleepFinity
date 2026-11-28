package io.github.sleepfinity.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.sleepfinity.audio.ClipDecoder
import io.github.sleepfinity.audio.NoiseEngine
import io.github.sleepfinity.audio.NoiseType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlayerState(
    val playing: Boolean = false,
    val type: NoiseType = NoiseType.BROWN,
    val volume: Float = 0.6f,
)

/**
 * App-wide owner of the [NoiseEngine]. The UI calls into this; [PlaybackService]
 * keeps the process in the foreground while [PlayerState.playing] is true.
 */
class PlayerController(private val appContext: Context) {
    private val engine = NoiseEngine(48_000, ClipDecoder(appContext.assets, 48_000)::open)
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** Restore saved choices without starting playback. */
    fun restore(type: NoiseType, volume: Float) {
        if (!_state.value.playing) _state.update { it.copy(type = type, volume = volume) }
    }

    fun play(type: NoiseType = _state.value.type) {
        val s = _state.value
        engine.play(type, s.volume)
        _state.update { it.copy(playing = true, type = type) }
        ContextCompat.startForegroundService(appContext, Intent(appContext, PlaybackService::class.java))
    }

    fun selectType(type: NoiseType) {
        if (_state.value.playing) engine.setType(type)
        _state.update { it.copy(type = type) }
    }

    fun setVolume(volume: Float) {
        engine.setVolume(volume)
        _state.update { it.copy(volume = volume) }
    }

    fun stop() {
        engine.stop()
        _state.update { it.copy(playing = false) }
    }

    /** Used by the sleep timer: fade out slowly, then stop. */
    fun fadeOutAndStop(millis: Long) {
        engine.fadeOutAndStop(millis) { _state.update { it.copy(playing = false) } }
    }

    fun toggle() = if (_state.value.playing) stop() else play()

    /** Temporarily silence (e.g. a phone call) without changing the user's volume. */
    internal fun duck(ducked: Boolean) {
        engine.setVolume(if (ducked) 0f else _state.value.volume)
    }
}
