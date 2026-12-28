#!/bin/bash
# build.sh iphoneos|iphonesimulator <output folder> <folder of prepare.sh> : makes MyTown.app (needs a Mac with Xcode)
set -euo pipefail
SDK=$1; OUT=$2; HERE=$(cd "$(dirname "$0")" && pwd); PRE=$3; WWW=$PRE/www; APP=$OUT/MyTown.app
VER=$(sed -n "s/^const VER='\([0-9.]*\)'.*/\1/p" "$WWW/js/main.js")
mkdir -p "$APP"
T=arm64-apple-ios16.4; P=iPhoneOS
if [ "$SDK" = iphonesimulator ]; then T=$(uname -m)-apple-ios16.4-simulator; P=iPhoneSimulator; cp "$HERE/sim.js" "$APP/"; VER=8.0.00; fi # plays the owner's game, which first updates itself
xcrun -sdk "$SDK" swiftc -O -parse-as-library -target $T -module-name MyTown "$HERE/App.swift" "$HERE/Update.swift" -o "$APP/MyTown"
cp "$HERE/key.der" "$APP/"
cp -R "$WWW" "$APP/www"
for q in "60x60@2x 120" "60x60@3x 180" "76x76@2x~ipad 152" "83.5x83.5@2x~ipad 167"; do set -- $q; sips -z $2 $2 "$PRE/icon.png" --out "$APP/AppIcon$1.png" >/dev/null; done
sed -e "s/@VER@/$VER/g" -e "s/@BASE@/$(cat "$PRE/base")/" -e "s/@PLATFORM@/$P/g" "$HERE/Info.plist" > "$APP/Info.plist"
plutil -convert binary1 "$APP/Info.plist"
printf 'APPL????' > "$APP/PkgInfo"
codesign -f -s - "$APP"
echo "$VER"
