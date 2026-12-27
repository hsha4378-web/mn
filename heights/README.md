# Heights of the Sirwan and Halabja area

- `page/`: the height map as a web page (tap a place or paste a location; compare two places). Covers lat 35.05-35.40, lon 45.75-46.25.
- `compare_game.py`: compares the ground of the game (zagros-rally, joined map of Sirwan and Halabja) with Copernicus GLO-30.
- `make_data.py`: how `page/data.js` was made. It expects the downloaded tiles, `osm.json` and `streets.json` in `dl/`, which are not kept here.

Heights: https://copernicus-dem-30m.s3.amazonaws.com/Copernicus_DSM_COG_10_N35_00_E045_00_DEM/Copernicus_DSM_COG_10_N35_00_E045_00_DEM.tif and the same with E046.
Copernicus GLO-30 is a surface model: roofs and trees are partly in it. Real height = height in the game + 477.4 m.

© DLR e.V. 2010-2014 and © Airbus Defence and Space GmbH 2014-2018, provided under COPERNICUS by the European Union and ESA; all rights reserved. Roads and names © OpenStreetMap contributors (ODbL).
