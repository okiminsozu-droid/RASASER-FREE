#!/usr/bin/env bash
set -euo pipefail
out="${1:-app/build/generated/tinimaxTestAssets}"
mkdir -p "$out"
audio=( -f lavfi -i sine=frequency=440:sample_rate=44100:duration=12 )
video=( -f lavfi -i testsrc2=size=320x180:rate=24:duration=12 )
ffmpeg -hide_banner -loglevel error -y "${audio[@]}" -c:a libmp3lame -b:a 96k "$out/tone.mp3"
ffmpeg -hide_banner -loglevel error -y "${audio[@]}" -c:a pcm_s16le "$out/tone.wav"
ffmpeg -hide_banner -loglevel error -y "${audio[@]}" -c:a flac "$out/tone.flac"
ffmpeg -hide_banner -loglevel error -y "${audio[@]}" -c:a libopus -b:a 48k "$out/tone.ogg"
ffmpeg -hide_banner -loglevel error -y "${video[@]}" "${audio[@]}" -c:v libx264 -pix_fmt yuv420p -preset ultrafast -c:a aac -shortest "$out/sample.mp4"
ffmpeg -hide_banner -loglevel error -y -i "$out/sample.mp4" -c copy "$out/sample.mkv"
ffmpeg -hide_banner -loglevel error -y "${video[@]}" "${audio[@]}" -c:v mpeg4 -q:v 5 -c:a libmp3lame -shortest "$out/sample.avi"
ffmpeg -hide_banner -loglevel error -y "${video[@]}" "${audio[@]}" -c:v libvpx -deadline realtime -cpu-used 6 -b:v 250k -c:a libopus -shortest "$out/sample.webm"
printf '1\n00:00:01,000 --> 00:00:04,000\nİstanbul — test\n\n' > "$out/sample.srt"
for file in "$out"/*; do
  ffprobe -v error -show_entries stream=codec_name,codec_type -of compact "$file"
done
