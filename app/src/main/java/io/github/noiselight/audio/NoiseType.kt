package io.github.noiselight.audio

/** Sounds that are synthesized live and never loop. */
enum class NoiseType(val label: String, val description: String) {
    WHITE("White", "Even hiss across all frequencies"),
    PINK("Pink", "Softer, like steady rain"),
    BROWN("Brown", "Deep rumble, like a waterfall"),
    GREEN("Green", "Mid-range, like a distant stream"),
    GREY("Grey", "Sounds equally loud at every pitch"),
    FAN("Fan", "A box fan on low");

    fun create(seed: Long, sampleRate: Int): NoiseGenerator = when (this) {
        WHITE -> WhiteNoise(seed)
        PINK -> PinkNoise(seed)
        BROWN -> BrownNoise(seed)
        GREEN -> GreenNoise(seed, sampleRate)
        GREY -> GreyNoise(seed, sampleRate)
        FAN -> FanNoise(seed, sampleRate)
    }

    /** A generator calibrated to the shared loudness level. */
    fun createLevelMatched(seed: Long, sampleRate: Int): NoiseGenerator =
        LevelMatched({ s -> create(s, sampleRate) }, seed, TARGET_RMS, sampleRate * 3)

    companion object {
        const val TARGET_RMS = 0.18f
    }
}
