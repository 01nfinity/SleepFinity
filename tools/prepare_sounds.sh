#!/bin/bash
# Rebuilds app/src/main/assets/sounds/*.webm from the original Freesound downloads.
# Usage: tools/prepare_sounds.sh <folder with light_rain.ogg, heavy_rain.ogg, ...>
# Sources and licenses: docs/SOUND_CREDITS.md (all CC0).
set -euo pipefail
IN="$1"
OUT="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets/sounds"
mkdir -p "$OUT"

# name  start(s)  length(s, 0 = to the end minus 3 s)
while read -r name start length; do
  src="$IN/$name.ogg"
  total=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$src")
  if [ "$length" = 0 ]; then length=$(python3 -c "print(max(10, $total - $start - 3))"); fi
  ffmpeg -nostdin -hide_banner -loglevel error -y -ss "$start" -t "$length" -i "$src" \
    -af "highpass=f=30" -ac 1 -ar 48000 \
    -c:a libopus -b:a 64k -application audio -frame_duration 60 "$OUT/$name.webm"
  echo "$name: $(ffprobe -v error -show_entries format=duration -of csv=p=0 "$OUT/$name.webm")s, $(stat -f%z "$OUT/$name.webm" 2>/dev/null || stat -c%s "$OUT/$name.webm") bytes"
done <<'LIST'
light_rain   3   0
heavy_rain   5   270
thunderstorm 5   360
ocean        3   0
crickets     2   0
stream       5   270
heartbeat    1   0
LIST
