# SleepFinity — Feature Spec (v1)

SleepFinity is a free, ad-free night light and sound machine for Android. This spec is based on a hands-on review of an existing night-light app, plus improvements. Nothing (art, sounds, names) is copied from that app. All assets are original or CC0.

## 1. Original app: what was observed (2026-11-28)

| Area | Behavior in the original | SleepFinity |
|---|---|---|
| Light modes | 6 tiles: color cycle, single color, moon, candle, stars, water | Same 6, with original art |
| Single color | Color picker: saturation/value square, hue slider, RGB/HEX entry | Same, plus saved favorites |
| Color cycle | Animates through colors; speed slider (turtle ↔ rabbit) | Same |
| Scenes | Full-screen looping photo/video (e.g. moonlit lake) | Procedural/shader animations (no photo loop seams, tiny APK) |
| Clock | Toggle; analog or digital; AM/PM or 24h; shown near top of light | Same, plus size and opacity options, and slow position drift to avoid OLED burn-in |
| Sleep timer | Toggle; 30 min / 1 h / 2 h / 4 h / 8 h | Same presets + custom; **fades out** sound and light over the last minutes |
| Sounds | White, brown, light rain, heavy rain, thunderstorm, heartbeat; ocean and forest stream are $0.99 each | All free; noise synthesized, nature sounds from CC0 recordings that never loop end to end; see §3 |
| Sound on/off | Speaker button on the home screen | Same, plus a volume slider |
| On-light controls | Tap shows only a close (X) button; swipe does nothing | Swipe up/down = brightness, tap = control overlay (sound, timer, close) |
| App theme | Dark only | System / Light / Dark setting |
| Monetization | Full-screen ads, "Remove Ads" IAP, paid sounds | None. GPL-3.0, no ads, no tracking, no network permission |
| Looping | Recorded white noise has an audible loop seam | Colored noise synthesized live; never loops |

## 2. Screens

1. **Home**: grid of light-mode tiles; a large "Turn on" button tinted with the current color; bottom row with Settings, Sound picker, and Sound on/off.
2. **Light (full-screen, immersive)**: keeps the screen awake; shows the scene/color, an optional clock, and gesture controls. A tap shows the overlay, which auto-hides after 4 s.
3. **Sound picker**: grid of sounds; the selected sound is highlighted; volume slider.
4. **Settings**: theme (System / Light / Dark), clock (on/off, analog/digital, 12/24h, size), sleep timer (on/off, duration, fade length), color-cycle speed, default brightness, keep playing with screen off.

## 3. Sounds

**Synthesized in real time (never repeat):**
- White noise
- Pink noise (−3 dB/oct; Paul Kellet / Voss-McCartney filter)
- Brown noise (−6 dB/oct; leaky integrator)
- Green noise (band-passed around ~500 Hz)
- Grey noise (white shaped by an inverse equal-loudness curve)
- Fan (brown noise + slow low-frequency modulation)

**Nature sounds — public-domain (CC0) field recordings** (first tried synthesized on 2026-11-28; replaced because they didn't sound real enough):
- Light rain, heavy rain, thunderstorm, ocean waves, stream, crickets, heartbeat
- Sources and credits: [SOUND_CREDITS.md](SOUND_CREDITS.md). Bundled as mono Opus (~14 MB total).
- Played by `SampleLoop`: 20–60 s stretches joined by 3 s equal-power crossfades to random,
  loudness-matched points in the same recording (beat-aligned for the heartbeat), so there is no
  fixed loop length. Playback starts after the first 25 s are decoded; the rest decodes in the background.

Engine requirements:
- Generator runs on a dedicated audio thread (`AudioTrack`, float PCM, 48 kHz) inside a foreground `MediaSessionService`, so playback survives screen-off and Doze.
- New sounds are built and loudness-calibrated on a background thread, then crossfaded in, so slow-to-calibrate sounds (ocean) never cause dropouts.
- Sound changes and start/stop always ramp (≥250 ms) and never click.
- Sleep-timer fade: sound and brightness fade together (default 2 min, configurable), then playback stops and the light closes.

## 4. Non-functional requirements

- minSdk 26, targetSdk 35. Kotlin, Jetpack Compose, Material 3.
- **Light and dark mode** for the app UI (home, sound picker, settings): a Theme setting with *System* (default), *Light*, *Dark*. Material You dynamic color on Android 12+, with a fixed SleepFinity palette as fallback. The full-screen light itself is unaffected (it always shows the chosen color/scene).
- No `INTERNET` permission.
- Settings persisted with DataStore.
- Battery: light screen at low brightness; no wake locks beyond the screen-on flag and the media service.
- Accessibility: content descriptions on all tiles; overlay buttons ≥ 48 dp.

## 5. Milestones

1. ✅ **Audio engine**: synthesized noise + foreground service + volume/fade, with a basic sound screen and light/dark theme. *(Highest priority: the seamless-loop goal.)*
2. ✅ Home + light screen with solid color, color cycle, digital/analog clock.
3. ✅ Gestures (swipe-to-dim, tap overlay) + sleep timer with fade.
4. ✅ Scenes (moon, candle, stars, water) as animations.
5. ✅ Nature sounds (rain, thunder, ocean, stream, crickets, heartbeat) from CC0 recordings, never looped end to end.
6. ✅ Settings polish, light-screen volume, SleepFinity rename and icon, tablet/foldable layouts, signed v1.0.0 on GitHub Releases. (F-Droid: later.)
