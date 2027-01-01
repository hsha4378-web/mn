#!/bin/bash
# ship.sh <version> "<commit message>": makes the update for every phone, commits and pushes it. VER in js/main.js has to be the version already.
# Needs the signing key as ~/.android/debug.keystore (never in the repository) and cloud.json and mat/saman.webp in the game (ignored by git).
# The phones read updates/latest.txt on the branch named in www/update-from.txt, so it has to be pushed there.
set -e; cd "$(dirname "$0")/.."; B=claude/modest-heisenberg-7rotvf
for f in ~/.android/debug.keystore app/src/main/assets/www/cloud.json app/src/main/assets/www/mat/saman.webp;do [ -f "$f" ]||{ echo "missing: $f";exit 1;};done
python3 tools/publish.py tools/base-39.json "$1" | tail -6
git add -A .; n=$(git diff --cached --text | grep -a '^+' | grep -acE '[0-9]-[a-z0-9]{20,}\.apps\.googleusercontent|"AI''za[0-9A-Za-z_-]{20}|BEGIN [A-Z ]*PRIVATE KEY' || true); [ "$n" = 0 ] || { echo "a secret is among the changes: $n"; exit 1; }
git commit -q -m "$2"; git push -q origin HEAD:$B; git status -sb | head -2; ls -la updates
