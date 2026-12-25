#!/bin/bash
# Puts the built KurdCast APKs in update/; once that is pushed, every phone with KurdCast 2.8+ updates itself, and its TV.
#   raise versionCode in app/build.gradle.kts, then:
#   ./gradlew testTvDebugUnitTest assembleRelease && ./publish.sh, then commit and push
# They must be signed with the same key as the installed app, or Android refuses them.
set -euo pipefail
cd "$(dirname "$0")"
OUT=app/build/outputs/apk
CERT=2a539961cd8759cdc40d49d34d1a224295fb58f29651f1e69cd2e25034dd08fd
BT=$(ls -d "${ANDROID_HOME:-/opt/android-sdk}"/build-tools/* | tail -1)
ABIS="arm64-v8a armeabi-v7a"
for v in tv phone; do for abi in $ABIS; do
  "$BT/apksigner" verify --print-certs "$OUT/$v/release/app-$v-$abi-release.apk" 2>/dev/null | grep -q "$CERT" || { echo "$v $abi: signed with another key" >&2; exit 1; }
done; done
# the phone's APK must stay free of the TV's accessibility service: Play Protect blocks such apps on phones
"$BT/aapt2" dump xmltree --file AndroidManifest.xml "$OUT/phone/release/app-phone-arm64-v8a-release.apk" 2>/dev/null | grep -q BIND_ACCESSIBILITY && { echo "phone APK has the accessibility service" >&2; exit 1; }
mkdir -p update
rm -f update/kurdcast-*.apk
python3 - "$OUT" $ABIS <<'PY'
import sys,json,hashlib,shutil
out,*abis=sys.argv[1:]
def put(v):
    apks={}
    for a in abis:
        n=f"kurdcast-{e['versionName']}-{v}-{a}.apk"
        shutil.copy(f"{out}/{v}/release/app-{v}-{a}-release.apk","update/"+n)
        d=open("update/"+n,"rb").read()
        apks[a]={"url":n,"size":len(d),"sha256":hashlib.sha256(d).hexdigest()}
    return apks
e,p=[json.load(open(f"{out}/{v}/release/output-metadata.json"))["elements"][0] for v in ("tv","phone")]
assert e["versionCode"]==p["versionCode"]
json.dump({"ver":e["versionCode"],"name":e["versionName"],"apks":put("tv"),"phone":put("phone")},open("update/latest.json","w"),indent=1)
print("ready:",e["versionName"],e["versionCode"])
PY
