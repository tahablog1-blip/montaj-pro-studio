#!/usr/bin/env bash
# Generates the tiny, licence-free media used by the instrumented tests (needs ffmpeg).
# Each clip has its own solid colour and tone so the exported file can be verified.
set -euo pipefail
out="$(cd "$(dirname "$0")/.." && pwd)/app/src/androidTest/assets/media"
mkdir -p "$out"

video() { # name colour frequency
  ffmpeg -y -loglevel error \
    -f lavfi -i "color=c=$2:s=360x640:r=30:d=3" \
    -f lavfi -i "sine=frequency=$3:sample_rate=48000:duration=3" \
    -c:v libx264 -profile:v baseline -pix_fmt yuv420p -g 30 -b:v 200k \
    -c:a aac -b:a 64k -ac 2 -shortest -movflags +faststart -map_metadata -1 "$out/$1.mp4"
}

video montaj_a red 440
video montaj_b 0x00c000 660
video montaj_c blue 880

# A still photograph, to change between a film and a picture.
ffmpeg -y -loglevel error -f lavfi -i "color=c=0xffdc00:s=360x640" -frames:v 1 -map_metadata -1 "$out/montaj_photo.png"

ffmpeg -y -loglevel error -f lavfi -i "sine=frequency=220:sample_rate=44100:duration=12" \
  -c:a aac -b:a 64k -ac 2 -map_metadata -1 "$out/montaj_music.m4a"
ls -l "$out"
