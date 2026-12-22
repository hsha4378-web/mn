# گەڕانی کوردستان — Drive Kurdistan

یارییەکی 3D ی لێخوڕینی ئازادە لەسەر نەخشەی کوردستان، بۆ ئەندرۆید 8 و سەرووتر. بێ ئینتەرنێت کار دەکات.

- The game is in `app/src/main/assets/www` (three.js, WebGL 2, no build step). `gfx.js` renderer, sky, weather; `map.js` terrain, roads, routing and scenery generation (also runs as a worker); `world.js` streaming and materials; `phys.js` rigid bodies, cars, the motorcycle and the aeroplane; `cars.js` car meshes and denting; `audio.js` sound; `main.js` rules and menus.
- The map is real data at 1:12: main roads, 145 towns, rivers, lakes and terrain of the Kurdistan Region and Kirkuk. Buildings, trees, cars and sound are generated in code.
- Build: `ANDROID_HOME=<sdk> ./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk` (signed with the local debug key).
- Try it on a computer: serve `app/src/main/assets/www` with any static web server. WASD/arrows drive (in the aeroplane: A/D bank, arrow up/down climb and dive, W/S throttle), Space handbrake, Shift nitro, C camera, M map.

## Sources
- Roads, places, water, boundaries: © OpenStreetMap contributors (ODbL), via Overture Maps 2026-12-16. The derived map files in `www/map` are available under the ODbL.
- Terrain: Terrain Tiles on AWS (Mapzen; SRTM and others).
- Land cover: © ESA WorldCover project 2021, contains modified Copernicus Sentinel data (2021) processed by the ESA WorldCover consortium (CC BY 4.0).
- three.js (MIT), Rapier (Apache 2.0, see `js/rapier-LICENSE.txt`), Marhey and Vazirmatn fonts (SIL OFL).
