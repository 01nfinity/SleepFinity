package io.github.noiselight.audio

enum class SoundCategory(val label: String) { NOISE("Noise"), NATURE("Nature") }

/**
 * Every sound NoiseLight can play. All are synthesized live and never loop.
 *
 * @param title full name for notifications and the home screen.
 * @param calibrationSeconds how much audio to measure when level-matching; longer for
 *   sounds with slow events (waves, thunder) so their average loudness is representative.
 * @param trim loudness adjustment after level-matching, for sounds that feel louder or
 *   quieter than their RMS suggests (e.g. high-pitched crickets, punchy heartbeat).
 */
enum class NoiseType(
    val label: String,
    val title: String,
    val description: String,
    val category: SoundCategory,
    val calibrationSeconds: Int = 3,
    val trim: Float = 1f,
) {
    WHITE("White", "White noise", "Even hiss across all frequencies", SoundCategory.NOISE),
    PINK("Pink", "Pink noise", "Softer, like steady rain", SoundCategory.NOISE),
    BROWN("Brown", "Brown noise", "Deep rumble, like a waterfall", SoundCategory.NOISE),
    GREEN("Green", "Green noise", "Mid-range, like a distant stream", SoundCategory.NOISE),
    GREY("Grey", "Grey noise", "Sounds equally loud at every pitch", SoundCategory.NOISE),
    FAN("Fan", "Fan", "A box fan on low", SoundCategory.NOISE),

    LIGHT_RAIN("Light rain", "Light rain", "Gentle drops and soft patter", SoundCategory.NATURE, 6),
    HEAVY_RAIN("Heavy rain", "Heavy rain", "A steady downpour", SoundCategory.NATURE, 6),
    THUNDERSTORM("Thunderstorm", "Thunderstorm", "Rain with distant rolling thunder", SoundCategory.NATURE, 8),
    OCEAN("Ocean", "Ocean waves", "Waves rolling in and washing out", SoundCategory.NATURE, 20),
    STREAM("Stream", "Stream", "A babbling brook", SoundCategory.NATURE, 6),
    CRICKETS("Crickets", "Crickets", "A quiet summer night", SoundCategory.NATURE, 8, trim = 0.6f),
    HEARTBEAT("Heartbeat", "Heartbeat", "A calm, slow heartbeat", SoundCategory.NATURE, 8, trim = 0.85f);

    fun create(seed: Long, sampleRate: Int): NoiseGenerator = when (this) {
        WHITE -> WhiteNoise(seed)
        PINK -> PinkNoise(seed)
        BROWN -> BrownNoise(seed)
        GREEN -> GreenNoise(seed, sampleRate)
        GREY -> GreyNoise(seed, sampleRate)
        FAN -> FanNoise(seed, sampleRate)
        LIGHT_RAIN -> Rain(seed, sampleRate, heavy = false)
        HEAVY_RAIN -> Rain(seed, sampleRate, heavy = true)
        THUNDERSTORM -> Thunderstorm(seed, sampleRate)
        OCEAN -> Ocean(seed, sampleRate)
        STREAM -> Stream(seed, sampleRate)
        CRICKETS -> Crickets(seed, sampleRate)
        HEARTBEAT -> Heartbeat(seed, sampleRate)
    }

    /**
     * A generator calibrated to the shared loudness level. This measures several seconds
     * of audio, so call it off the audio thread (and off the main thread).
     */
    fun createLevelMatched(seed: Long, sampleRate: Int): NoiseGenerator =
        LevelMatched({ s -> create(s, sampleRate) }, seed, TARGET_RMS * trim, sampleRate * calibrationSeconds)

    companion object {
        const val TARGET_RMS = 0.18f
    }
}
