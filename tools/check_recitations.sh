#!/usr/bin/env bash
# Asks the recitation server which of the app's reciters it serves, at which bitrates, and measures
# a few first ayat to learn whether a reciter's first-ayah file already holds the basmala.
# The ayah numbers are global (1..6236): 1 = al-Fatiha 1, 6177 = al-Asr 1, 6205 = al-Kawthar 1.
set -u
base=https://cdn.islamic.network/quran/audio
ids="ar.alafasy ar.husary ar.minshawi ar.abdulbasitmurattal ar.abdurrahmaansudais ar.saoodshuraym
ar.mahermuaiqly ar.ahmedajamy ar.hudhaify ar.muhammadayyoub ar.muhammadjibreel ar.shaatree"
work=$(mktemp -d)
for id in $ids; do
  best=""
  for rate in 128 192 64; do
    head=$(curl -sS -L -I --max-time 30 "$base/$rate/$id/1.mp3" | tr -d '\r')
    status=$(echo "$head" | awk '/^HTTP/{s=$2} END{print s}')
    type=$(echo "$head" | awk -F': ' 'tolower($1)=="content-type"{t=$2} END{print t}')
    size=$(echo "$head" | awk -F': ' 'tolower($1)=="content-length"{l=$2} END{print l}')
    echo "HEAD $id $rate status=$status type=$type bytes=$size"
    if [ "$status" = 200 ] && [ -z "$best" ]; then best=$rate; fi
  done
  [ -z "$best" ] && { echo "NONE $id"; continue; }
  for n in 1 6177 6205; do
    curl -sS -L --max-time 60 -o "$work/$id-$n.mp3" "$base/$best/$id/$n.mp3"
    seconds=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$work/$id-$n.mp3")
    silences=$(ffmpeg -nostdin -i "$work/$id-$n.mp3" -af silencedetect=noise=-35dB:d=0.25 -f null - 2>&1 |
      grep -oE 'silence_(start|end): [0-9.]+' | tr '\n' ' ')
    echo "FILE $id rate=$best ayah=$n seconds=$seconds $silences"
  done
done
