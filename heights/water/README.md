# Water of the Sirwan and Halabja area

`water.geojson` (lon, lat; 27 December 2026). Properties of every feature:

- `kind`: river, stream, ditch, drain, water (lakes, ponds), wetland, spring, well, waterfall, weir, dam, water_tower, drinking_water, covered_reservoir, storage_tank, water_works, wastewater_plant, pumping_station, drainage_path
- `name`, `height` (m above sea level), `game` = [x, y, z] in the joined map of the game (y = height - 477.4; for lines and areas one point in the middle), `in_game_map`
- `source`: `osm` (with the id in `osm`) or `computed from heights`; `note` where the tag looks wrong

`drainage_path`: where rain water would run by the heights, from 0.7 km2 of catchment on (`catchment_km2`), only where OpenStreetMap has no watercourse within 75 m. These are computed, not seen; on flat ground they can be off, and water that comes in from beyond the edge of the area is not counted.

Not in here: sewers. OpenStreetMap has no sewer network for these towns.

`water_fetch.py`, `water_build.py`, `water_page.py`: how the files were made.

© OpenStreetMap contributors (ODbL). Heights: Copernicus GLO-30, credit in `../README.md`.
