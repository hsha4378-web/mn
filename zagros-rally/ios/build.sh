#!/bin/bash
# build.sh iphoneos|iphonesimulator <output folder> : makes MyTown.app out of App.swift and the web files of the Android app (needs a Mac with Xcode and ffmpeg)
set -euo pipefail
SDK=$1; OUT=$2; HERE=$(cd "$(dirname "$0")" && pwd); WWW=$HERE/../app/src/main/assets/www; APP=$OUT/MyTown.app
VER=$(sed -n "s/^const VER='\([0-9.]*\)'.*/\1/p" "$WWW/js/main.js")
mkdir -p "$APP"
T=arm64-apple-ios16.4; P=iPhoneOS
if [ "$SDK" = iphonesimulator ]; then T=$(uname -m)-apple-ios16.4-simulator; P=iPhoneSimulator; cp "$HERE/sim.js" "$APP/"; fi
xcrun -sdk "$SDK" swiftc -O -parse-as-library -target $T -module-name MyTown "$HERE/App.swift" -o "$APP/MyTown"
cp "$HERE/ios.js" "$APP/"
cp -R "$WWW" "$APP/www"
rm -f "$APP/www/cloud.json" "$APP/www/update-from.txt"
# older iPhones do not know Opus: the same sounds, without loss, under the same names
for f in "$APP"/www/snd/*.ogg; do ffmpeg -v error -y -i "$f" -c:a flac -sample_fmt s16 "$OUT/s.flac"; mv "$OUT/s.flac" "$f"; done
python3 "$HERE/voices.py" "$APP/www/snd"
ART=$HERE/../app/src/main/res/mipmap-xxxhdpi/ic_art.png
ffmpeg -v error -y -f lavfi -i color=0x0b0f15:s=432x432 -i "$ART" -filter_complex "overlay,crop=300:300,format=rgb24" -frames:v 1 "$OUT/icon.png"
for q in "60x60@2x 120" "60x60@3x 180" "76x76@2x~ipad 152" "83.5x83.5@2x~ipad 167"; do set -- $q; sips -z $2 $2 "$OUT/icon.png" --out "$APP/AppIcon$1.png" >/dev/null; done
sed -e "s/@VER@/$VER/g" -e "s/@PLATFORM@/$P/g" "$HERE/Info.plist" > "$APP/Info.plist"
plutil -convert binary1 "$APP/Info.plist"
printf 'APPL????' > "$APP/PkgInfo"
codesign -f -s - "$APP"
echo "$VER"
