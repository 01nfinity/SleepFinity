# SleepFinity

A free, open-source night light and sound machine for Android. No ads, no tracking, no in-app purchases.

## Features

**Night light**
- Solid color, slow color cycling (adjustable speed), and animated scenes (moonlight, candle, stars, water)
- Swipe up/down to dim, tap to show controls
- Digital or analog clock overlay

**Sound machine**
- White, pink, brown, green and grey noise and a fan, **synthesized in real time**
- Light rain, heavy rain, thunderstorm, ocean waves, stream, crickets and heartbeat, from public-domain field recordings ([credits](docs/SOUND_CREDITS.md))
- No audible loop: noise never repeats, and recordings are never looped end to end (see below)
- Keeps playing in the background with the screen off

**Sleep timer**
- Gently fades sound and light out instead of cutting off

## No audible loop

Most sound-machine apps play a short recording on repeat, and the ear picks up the repeat.

- **Noise colors** are generated on the fly from a random-number generator and shaped with filters, so they never repeat.
- **Nature sounds** use long recordings (2–6 minutes), but never loop them end to end: the player plays a 20–60 s stretch, then crossfades over 3 s to a random point elsewhere in the recording. Joins happen at quiet moments, match loudness, and stay on the beat for the heartbeat, so there's no fixed loop length to notice.

To listen on a computer, render 90-second WAVs (needs ffmpeg for the recordings) of every sound:

```bash
RENDER_SAMPLES_DIR=/tmp/sleepfinity ./gradlew testDebugUnitTest --tests '*RenderSamples*' --rerun
```

## Building

Requires JDK 17 and the Android SDK (API 35).

```bash
./gradlew assembleDebug
```

Run the unit tests with `./gradlew testDebugUnitTest`.

To try the sleep-timer fade without waiting, debug builds accept a short timer from adb (here 30 s, fading over the last 12 s):

```bash
adb shell am start -n io.github.sleepfinity/.MainActivity --ei debug_timer_sec 30 --ei debug_fade_sec 12
```

## License

[GPL-3.0](LICENSE). You're free to use, study, change and share SleepFinity. Anything you distribute that's based on it must also be GPL-3.0 and include its source.
