# ڕالی زاگرۆس — Zagros Rally

یارییەکی 3D ی لێخوڕینە لە چیاکانی زاگرۆس، بۆ ئەندرۆید 8 و سەرووتر. بێ ئینتەرنێت کار دەکات.

- The game is in `app/src/main/assets/www` (three.js, WebGL 2, no build step). `gfx.js` renderer, sky and themes; `world.js` road and scenery; `cars.js` car models; `audio.js` sound; `main.js` rules and menus.
- Everything (models, textures, sound) is generated in code. Third-party files: three.js (MIT), Marhey and Vazirmatn fonts (SIL OFL).
- Build: `ANDROID_HOME=<sdk> ./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk` (signed with the local debug key).
- Try it on a computer: serve `app/src/main/assets/www` with any static web server. Arrow keys steer and brake, Space is nitro.
