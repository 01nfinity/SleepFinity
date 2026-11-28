package io.github.sleepfinity

import android.app.Application
import io.github.sleepfinity.data.SettingsRepository
import io.github.sleepfinity.service.PlayerController
import io.github.sleepfinity.service.SleepTimer
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SleepFinityApp : Application() {
    private val scope = MainScope()

    lateinit var settings: SettingsRepository
        private set
    lateinit var player: PlayerController
        private set
    lateinit var sleepTimer: SleepTimer
        private set

    /** True while the full-screen light is open. */
    var lightOn = false

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        player = PlayerController(this)
        sleepTimer = SleepTimer(scope, player)
    }

    /** Called when the light opens or sound starts: start the timer if the user enabled auto-start. */
    fun maybeAutoStartTimer() {
        if (sleepTimer.isRunning) return
        scope.launch {
            val s = settings.settings.first()
            if (s.sleepTimerEnabled && !sleepTimer.isRunning) {
                sleepTimer.start(s.sleepTimerMinutes * 60_000L, s.sleepFadeMinutes * 60_000L)
            }
        }
    }

    /** Start a timer now with the user's chosen fade length. */
    fun startTimer(minutes: Int) {
        scope.launch {
            val fade = settings.settings.first().sleepFadeMinutes
            sleepTimer.start(minutes * 60_000L, fade * 60_000L)
        }
    }

    /** When neither light nor sound is on, there's nothing left for a timer to do. */
    fun cancelTimerIfIdle() {
        if (!lightOn && !player.state.value.playing) sleepTimer.cancel()
    }

    /** Play/stop from the UI, keeping the sleep timer in sync. */
    fun toggleSound() {
        if (player.state.value.playing) {
            player.stop()
            cancelTimerIfIdle()
        } else {
            player.play()
            maybeAutoStartTimer()
        }
    }
}
