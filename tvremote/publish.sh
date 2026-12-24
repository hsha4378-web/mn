#!/bin/bash
# Publishes the built KurdCast APKs; every phone with KurdCast 2.8+ then updates itself, and its TV.
#   raise versionCode in app/build.gradle.kts, then:
#   ./gradlew testDebugUnitTest assembleRelease && ./publish.sh
# They must be signed with the same key as the installed app, or Android refuses them.
set -euo pipefail
cd "$(dirname "$0")"
REPO=hsha4378-web/mn TAG=kurdcast
OUT=app/build/outputs/apk/release
CERT=2a539961cd8759cdc40d49d34d1a224295fb58f29651f1e69cd2e25034dd08fd
BT=$(ls -d "${ANDROID_HOME:-/opt/android-sdk}"/build-tools/* | tail -1)
read -r VER NAME < <(python3 -c "import json;e=json.load(open('$OUT/output-metadata.json'))['elements'][0];print(e['versionCode'],e['versionName'])")
API=repos/$REPO/releases
ID=$(gh api "$API/tags/$TAG" --jq .id 2>/dev/null) || ID=$(gh api -X POST "$API" -f tag_name=$TAG -f target_commitish="$(git rev-parse HEAD)" \
  -f name="KurdCast" -f body="KurdCast APKs. The app reads latest.json here to update itself." -f make_latest=false --jq .id)
assets() { gh api "$API/$ID/assets?per_page=100" --jq '.[]|"\(.id) \(.name)"'; }
put() { # file name
  local old; old=$(assets | awk -v n="$2" '$2==n{print $1}')
  [ -z "$old" ] || gh api -X DELETE "$API/assets/$old"
  gh api -X POST "https://uploads.github.com/$API/$ID/assets?name=$2" -H "Content-Type: application/octet-stream" --input "$1" --jq '"\(.name) \(.size) \(.state)"'
}
J=$(mktemp)
echo '{}' > "$J"
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
  f=$OUT/app-$abi-release.apk n=kurdcast-$NAME-$abi.apk
  "$BT/apksigner" verify --print-certs "$f" 2>/dev/null | grep -q "$CERT" || { echo "$f: signed with another key" >&2; exit 1; }
  put "$f" "$n"
  python3 - "$J" "$abi" "$f" "https://github.com/$REPO/releases/download/$TAG/$n" <<'PY'
import sys,json,hashlib,os
j,abi,f,url=sys.argv[1:]
o=json.load(open(j)); o[abi]={"url":url,"size":os.path.getsize(f),"sha256":hashlib.sha256(open(f,"rb").read()).hexdigest()}
json.dump(o,open(j,"w"))
PY
done
# last: only now do the phones see the new version
python3 -c "import json;a=json.load(open('$J'));json.dump({'ver':$VER,'name':'$NAME','apks':a},open('$J','w'),indent=1)"
put "$J" latest.json
echo "published $NAME ($VER)"
