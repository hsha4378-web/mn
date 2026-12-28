#!/usr/bin/env bash
# Publishes a new version for the phones: builds the APKs (same key as the installed app), puts them in
# download/ (named by version, so a cached old copy can never be taken for the new one) and writes
# updates/latest.txt. Then commit and push: the apps read latest.txt from the branch in Updater.LATEST.
#   ./publish.sh "note line 1" "note line 2"
set -euo pipefail
cd "$(dirname "$0")"
REPO=hsha4378-web/mn
BRANCH=claude/eager-curie-j6dmtv
CODE=$(grep -oP 'versionCode = \K[0-9]+' app/build.gradle.kts)
VER=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts)
gradle --no-daemon -q assembleRelease
OUT=app/build/outputs/apk/release
mkdir -p download updates
rm -f download/*.apk
LATEST="# IP camera viewer: read by the app (Updater.kt)
code $CODE
version $VER"
# GitHub keeps files up to 100 MB: one APK per CPU type (the universal one is too big)
for abi in arm64-v8a armeabi-v7a; do
  name=ipcam-$VER-$abi.apk
  cp "$OUT/app-$abi-release.apk" "download/$name"
  LATEST+=$'\n'"apk-$abi https://raw.githubusercontent.com/$REPO/$BRANCH/android/download/$name"
done
for n in "$@"; do LATEST+=$'\n'"notes $n"; done
printf '%s\n' "$LATEST" > updates/latest.txt
echo "ready: $VER (code $CODE); commit download/ and updates/latest.txt, then push"
