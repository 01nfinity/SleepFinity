# NoiseLight

A free, open-source night light and sound machine for Android. No ads, no tracking, no in-app purchases.

## Features

**Night light**
- Solid color, slow color cycling (adjustable speed), and animated scenes (moonlight, candle, stars, water)
- Swipe up/down to dim, tap to show controls
- Digital or analog clock overlay

**Sound machine**
- White, pink, brown, green and grey noise and a fan
- Light rain, heavy rain, thunderstorm, ocean waves, stream, crickets and heartbeat
- **Every sound is synthesized in real time**, so there's no loop to hear, and no audio files in the app
- Keeps playing in the background with the screen off

**Sleep timer**
- Gently fades sound and light out instead of cutting off

## Why synthesized noise?

Most sound-machine apps play a short recording on repeat, and the ear picks up the repeat. NoiseLight generates every sound on the fly from a random-number generator: noise colors are shaped with filters, and nature sounds are built from randomly timed events (each raindrop, wave, thunder roll, chirp and heartbeat is unique). Nothing ever repeats.

To listen on a computer, render 30-second WAVs of every sound:

```bash
RENDER_SAMPLES_DIR=/tmp/noiselight ./gradlew testDebugUnitTest --tests '*RenderSamples*' --rerun
```

## Building

Requires JDK 17 and the Android SDK (API 35).

```bash
./gradlew assembleDebug
```

Run the unit tests with `./gradlew testDebugUnitTest`.

To try the sleep-timer fade without waiting, debug builds accept a short timer from adb (here 30 s, fading over the last 12 s):

```bash
adb shell am start -n io.github.noiselight/.MainActivity --ei debug_timer_sec 30 --ei debug_fade_sec 12
```

## License

[GPL-3.0](LICENSE). You're free to use, study, change and share NoiseLight. Anything you distribute that's based on it must also be GPL-3.0 and include its source.
