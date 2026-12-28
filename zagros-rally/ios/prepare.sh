#!/bin/bash
# prepare.sh <output folder> : what the iPhone app holds, as far as any computer with ffmpeg can make it: www/, icon.png and base (the Android versionCode whose updates fit)
set -euo pipefail
OUT=$1; HERE=$(cd "$(dirname "$0")" && pwd); mkdir -p "$OUT"
cp -R "$HERE/../app/src/main/assets/www" "$OUT/www"
rm -f "$OUT/www/cloud.json"
sed -n 's/.*versionCode = .* else \([0-9]*\).*/\1/p' "$HERE/../app/build.gradle.kts" > "$OUT/base"; grep -q . "$OUT/base"
# older iPhones do not know Opus: the same sounds, without loss, under the same names
for f in "$OUT"/www/snd/*.ogg; do ffmpeg -v error -y -i "$f" -c:a flac -sample_fmt s16 "$OUT/s.flac"; mv "$OUT/s.flac" "$f"; done
python3 "$HERE/voices.py" "$OUT/www/snd"
ART=$HERE/../app/src/main/res/mipmap-xxxhdpi/ic_art.png
ffmpeg -v error -y -f lavfi -i color=0x0b0f15:s=432x432 -i "$ART" -filter_complex "overlay,crop=300:300,format=rgb24" -frames:v 1 "$OUT/icon.png"
