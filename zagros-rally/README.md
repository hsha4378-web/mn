# گەڕانی کوردستان — Drive Kurdistan

یارییەکی 3D ی لێخوڕینی ئازادە لەسەر نەخشەی کوردستان، بۆ ئەندرۆید 8 و سەرووتر. بێ ئینتەرنێت کار دەکات.

- The game is in `app/src/main/assets/www` (three.js, WebGL 2, no build step). `gfx.js` renderer, sky, weather; `map.js` terrain, roads, routing and scenery generation (also runs as a worker); `world.js` streaming and materials; `phys.js` rigid bodies, cars, the motorcycle and the aeroplane; `cars.js` car meshes, insides and denting; `people.js`, `walk.js`, `rider.js`, `town.js` people: skinning and movement, walking and climbing, getting in and out of vehicles, the life of the town; `homes.js`, `places.js`, `signs.js`, `props.js`, `plants.js` houses, public places, name boards, small things and trees of a full-size town; `mats.js` the material shader; `audio.js` sound; `main.js` rules, traffic, cameras and menus.
- The map is real data at 1:12: main roads, 145 towns, rivers, lakes and terrain of the Kurdistan Region and Kirkuk. On this map buildings, trees and cars are generated in code.
- Towns at full size (1:1) live in `www/map/<town>` and open from the big map; Sirwan is the first. `tools/city.py <town> fetch|build` makes them from open data: real streets, crossings, parks, orchards, pylons, water and building footprints. The game starts in Sirwan. Facades, yard walls, gates, colours, most plot lines, transformers, containers and what stands inside the shops are generated.
- Public places of Sirwan (mosques, schools, hospital, police, fuel stations, garage, parks, pitches …) are traced by hand in `tools/sirwan/places1.py`, `places2.py`; `places.py` joins them with every name OpenStreetMap has there and writes `places.json`. Shops without a name in the data carry a general word.
- The player can leave the vehicle anywhere, walk, run, jump, climb over walls, enter open shops and yards, and take any other vehicle; its driver gets out. Vehicles near the player are complete ones with seats, clear glass and a driver.
- `localStorage` keeps the settings; `window.Z` is there for tests.
- Test mode (settings → تاقیکردنەوە, on by default for now): every vehicle and upgrade is free, and the flask button changes vehicle, traffic, damage, power, grip, nitro, weather and place while driving.
- Build: `ANDROID_HOME=<sdk> ./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk` (signed with the local debug key).
- Try it on a computer: serve `app/src/main/assets/www` with any static web server. WASD/arrows drive or walk (in the aeroplane: A/D bank, arrow up/down climb and dive, W/S throttle), F or Enter gets in and out, Space handbrake or jump, Shift nitro or run, C camera, M map, T test panel; drag to look around on foot.

## Sources
- Roads, places, water, boundaries: © OpenStreetMap contributors (ODbL), via Overture Maps 2026-12-16. The derived map files in `www/map` are available under the ODbL.
- Buildings in Sirwan (`www/map/sirwan/houses.json`): derived from GlobalBuildingAtlas LoD1, Zhu et al. 2025, TUM, licensed CC BY-NC 4.0, so this file, and a build that contains it, may not be used commercially.
- Quality has four steps; the automatic mode never picks the top one («زۆر بەرز»: live reflections, widest shadows).
- Trees and green ground in Sirwan (`green.jpg`, `trees` in `map.json`) are read from the same picture as positions and a greenness value.
- Houses inside the town of Sirwan are measured one by one on a satellite picture (Esri World Imagery, Vantor, April 2025) by `tools/roofs.py`, helped by the footprints above. Only the resulting positions and sizes are stored; the picture itself is not in the repository or the app. All houses there are drawn single-storey. Check Esri's terms before any commercial use.
- People (`www/people`, made by `tools/people.py`, `garments.py`, `motion.py`, `lod.mjs`): bodies, hair and part of the clothes from MakeHuman and its community packages (CC0), Kurdish clothes modelled in code. Movement: "The data used in this project was obtained from mocap.cs.cmu.edu. The database was created with funding from NSF EIA-0196217."
- Materials (`www/mat`, made by `tools/mats.py`): CC0 scans from Poly Haven and ambientCG (bark: Poly Haven `bark_brown_02`), the rest (blocks, sheet metal, tiles, paving …) generated.
- Leaves (`mat/plant.*`, made by `tools/plants.py`): twigs of ash, aspen, oak and pine from ez-tree by Daniel Greenheck (MIT, see `mat/ez-tree-LICENSE.txt`); grass, flowers and oleander drawn in code.
- Clouds (`mat/sky.webp`, made by `tools/sky.py`): "Kloofendal 48d Partly Cloudy (Pure Sky)" by Greg Zaal and Jarod Guest, Poly Haven (CC0).
- Recorded sounds (`www/snd`, made by `tools/sound.py`), all CC0 from freesound.org: steps by cris (167685) and Fission9 (521587), thud by leonelmail (504626), metal by Anthousai (406562), glass by dasebr (212698), debris by xkeril (703247), wood by utsuru (183450), door by Lunardrive (48980), whoosh by Dalesome (352719), thunder by Kragnour (473864) and Fission9 (534023), birds (570492) and stream (548373) by Nox_Sound, wind by keweldog (181801), crickets by sengjinn (175020), rain by loopbasedmusic (157487) and soundrecorder7 (167034). Engines, tyres, wind while driving and the music are generated.
- Triangles for people seen from afar are reduced with meshoptimizer (MIT), used only as a tool.
- Names of places in Sirwan (`tools/sirwan/osm_places.json`): © OpenStreetMap contributors (ODbL).
- Terrain: Terrain Tiles on AWS (Mapzen; SRTM and others).
- Land cover: © ESA WorldCover project 2021, contains modified Copernicus Sentinel data (2021) processed by the ESA WorldCover consortium (CC BY 4.0).
- three.js (MIT), Rapier (Apache 2.0, see `js/rapier-LICENSE.txt`), Marhey and Vazirmatn fonts (SIL OFL).
