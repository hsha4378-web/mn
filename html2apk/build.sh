#!/usr/bin/env bash
# فایلەکانی www دەکات بە APK  ->  output/app.apk
set -e
cd "$(dirname "$0")"
if [ ! -f www/index.html ]; then
  echo "هەڵە: www/index.html نییە. فایلەکانی پڕۆژەکەت بخە ناو فۆڵدەری www" >&2
  exit 1
fi
./gradlew --no-daemon -q assembleRelease
mkdir -p output
cp app/build/outputs/apk/release/app-release.apk output/app.apk
echo "تەواو بوو: $(pwd)/output/app.apk"
