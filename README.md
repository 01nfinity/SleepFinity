<p align="center"><img src="docs/icon.png" width="160" alt="SleepFinity icon"></p>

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

## Install

Download the latest `SleepFinity-x.y.z.apk` from [Releases](https://github.com/01nfinity/SleepFinity/releases) and open it on your Android phone or tablet (Android 8.0 or newer). You may need to allow installing apps from your browser or file manager.

Release APKs are signed with this certificate (SHA-256), so you can check a download is genuine:

```
AA:23:1A:49:00:14:EC:71:14:17:76:68:CE:D0:EA:12:FC:DF:FD:4D:42:97:14:79:DD:36:C5:53:D8:E8:88:66
```

## Building

Requires JDK 17 and the Android SDK (API 35).

```bash
./gradlew assembleDebug
```

Signed release builds read their key from `~/.android-keys/sleepfinity.properties` (never committed). Without it, `./gradlew assembleRelease` produces an unsigned APK.

Run the unit tests with `./gradlew testDebugUnitTest`.

To try the sleep-timer fade without waiting, debug builds accept a short timer from adb (here 30 s, fading over the last 12 s):

```bash
adb shell am start -n io.github.sleepfinity/.MainActivity --ei debug_timer_sec 30 --ei debug_fade_sec 12
```

## License

[GPL-3.0](LICENSE). You're free to use, study, change and share SleepFinity. Anything you distribute that's based on it must also be GPL-3.0 and include its source.
