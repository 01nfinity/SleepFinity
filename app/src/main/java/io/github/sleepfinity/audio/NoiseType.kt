package io.github.sleepfinity.audio

enum class SoundCategory(val label: String) { NOISE("Noise"), NATURE("Nature") }

/**
 * Every sound SleepFinity can play. Noise colors are synthesized live; nature sounds are
 * public-domain recordings ([asset]) played by [SampleLoop], which never loops end to end.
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
    /** Bundled recording under assets/, for nature sounds. */
    val asset: String? = null,
) {
    WHITE("White", "White noise", "Even hiss across all frequencies", SoundCategory.NOISE),
    PINK("Pink", "Pink noise", "Softer, like steady rain", SoundCategory.NOISE),
    BROWN("Brown", "Brown noise", "Deep rumble, like a waterfall", SoundCategory.NOISE),
    GREEN("Green", "Green noise", "Mid-range, like a distant stream", SoundCategory.NOISE),
    GREY("Grey", "Grey noise", "Sounds equally loud at every pitch", SoundCategory.NOISE),
    FAN("Fan", "Fan", "A box fan on low", SoundCategory.NOISE),

    LIGHT_RAIN("Light rain", "Light rain", "Soft rain on a greenhouse roof", SoundCategory.NATURE, asset = "sounds/light_rain.webm"),
    HEAVY_RAIN("Heavy rain", "Heavy rain", "A steady downpour in the countryside", SoundCategory.NATURE, asset = "sounds/heavy_rain.webm"),
    THUNDERSTORM("Thunderstorm", "Thunderstorm", "Rain with rolling thunder", SoundCategory.NATURE, asset = "sounds/thunderstorm.webm"),
    OCEAN("Ocean", "Ocean waves", "Waves breaking on the shore", SoundCategory.NATURE, asset = "sounds/ocean.webm"),
    STREAM("Stream", "Stream", "A small woodland stream", SoundCategory.NATURE, asset = "sounds/stream.webm"),
    CRICKETS("Crickets", "Crickets", "A summer night by the woods", SoundCategory.NATURE, trim = 0.7f, asset = "sounds/crickets.webm"),
    HEARTBEAT("Heartbeat", "Heartbeat", "A calm heartbeat, about 60 bpm", SoundCategory.NATURE, trim = 0.85f, asset = "sounds/heartbeat.webm");

    fun create(seed: Long, sampleRate: Int): NoiseGenerator = when (this) {
        WHITE -> WhiteNoise(seed)
        PINK -> PinkNoise(seed)
        BROWN -> BrownNoise(seed)
        GREEN -> GreenNoise(seed, sampleRate)
        GREY -> GreyNoise(seed, sampleRate)
        FAN -> FanNoise(seed, sampleRate)
        else -> error("$this is a recording; play it with SampleLoop")
    }

    /**
     * A generator calibrated to the shared loudness level. This measures several seconds
     * of audio, so call it off the audio thread (and off the main thread).
     */
    fun createLevelMatched(seed: Long, sampleRate: Int): NoiseGenerator =
        LevelMatched({ s -> create(s, sampleRate) }, seed, TARGET_RMS * trim, sampleRate * calibrationSeconds)

    /** A recording-based generator at the shared loudness level. */
    fun createFromClip(clip: Clip, seed: Long): NoiseGenerator {
        val loop = SampleLoop(clip, seed)
        // Match loudness to the other sounds, but never push the recording's peaks past full scale.
        val loudnessGain = if (clip.rms > 1e-6f) TARGET_RMS * trim / clip.rms else 1f
        val headroomGain = if (clip.peak > 1e-6f) 0.95f / clip.peak else loudnessGain
        val gain = minOf(loudnessGain, headroomGain)
        return object : NoiseGenerator { override fun next() = loop.next() * gain }
    }

    companion object {
        const val TARGET_RMS = 0.18f
    }
}
