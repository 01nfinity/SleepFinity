package io.github.noiselight

import android.app.Application
import io.github.noiselight.data.SettingsRepository
import io.github.noiselight.service.PlayerController

class NoiseLightApp : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var player: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        player = PlayerController(this)
    }
}
