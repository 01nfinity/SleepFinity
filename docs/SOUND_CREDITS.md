# Sound credits

SleepFinity's nature sounds are field recordings dedicated to the public domain under
[Creative Commons 0 (CC0 1.0)](https://creativecommons.org/publicdomain/zero/1.0/).
CC0 doesn't require attribution, but these recordists deserve it. Thank you!

| Sound | Recording | Recordist | Source |
|---|---|---|---|
| Light rain | Rain Falling On The Greenhouse | WhiteNoiseSleeper | https://freesound.org/s/725603/ |
| Heavy rain | Rain heavy 1 (rural) | jmbphilmes | https://freesound.org/s/200270/ |
| Thunderstorm | Rainstorm V3 | esh9419 | https://freesound.org/s/234340/ |
| Ocean waves | Big waves hit land | straget | https://freesound.org/s/412308/ |
| Stream | Stream Wyre forest 8.1.14 | turbostream | https://freesound.org/s/220528/ |
| Crickets | Night Crickets Back Porch | hdfreema | https://freesound.org/s/333221/ |
| Heartbeat | Heartbeats 61 | patobottos | https://freesound.org/s/369017/ |

## How the bundled files were made

The Freesound high-quality previews were trimmed, high-passed at 30 Hz, mixed to mono at
48 kHz and encoded as Opus (64 kbps, 60 ms frames) by `tools/prepare_sounds.sh`:

```bash
tools/prepare_sounds.sh <folder containing light_rain.ogg, heavy_rain.ogg, ...>
```

Trim points are listed in that script. To swap a recording, replace its source file,
rerun the script, and update this table.

## How they play without looping

`SampleLoop` never plays a recording end to end on repeat. It plays a stretch of 20–60 s,
then crossfades (3 s, equal-power) to a randomly chosen point elsewhere in the same
recording. Joins happen at quiet moments and land on a point of matching loudness, and
for the heartbeat they land a whole number of beats away, so there is no fixed loop
length for the ear to catch.
