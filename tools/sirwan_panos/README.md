# Sirwan 360° panoramas

Finds the user-contributed 360° panoramas (mostly by Halabja Municipalities) inside
Sirwan sub-district and saves their metadata and pictures. Needs only `requests`
(no `streetlevel`, `scipy` or `pyproj`), so it runs in Termux.

```sh
pip install requests
python sirwan_panos.py crawl                  # follow the links from the known pano
python sirwan_panos.py scan                   # also find groups no link leads to
python sirwan_panos.py images --limit 5       # try a few pictures first
python sirwan_panos.py images --width 3840    # then all of them
python sirwan_panos.py pack                   # or: a small set for an AI, in one zip
```

`pack` (needs `pillow`) takes one panorama every 25 m in Sirwan town, cuts off the sky and
the car, and writes `sirwan_for_ai.zip` with the pictures, `index.csv` and an explanation.
`--box S W N E` takes another part, `--spacing` more or fewer pictures.

`make_zip_tool.py sirwan_data/panos.jsonl sirwan.py` builds a single file that needs nothing
but Pillow. `python sirwan.py` then makes the folder `Sirwan_360` next to itself, with one zip
of about 25 MB per neighbourhood (`python sirwan.py all` adds the villages and roads).

Every command can be stopped with Ctrl+C; run it again to continue.

Results are in `sirwan_data/`: `sirwan_panos.csv`, `sirwan_panos.json`,
`images_<width>/<Pano_ID>.jpg`. `panos.jsonl` and `scanned.jsonl` are the saved progress.

- `Heading` is in degrees (0 = north, 90 = east). `streetlevel` gives radians.
- The area is `sirwan_boundary.geojson`, © OpenStreetMap contributors (ODbL),
  relation 13331416. Halabja city is a hole in it. Use `--area` for another polygon.
- `scan` can miss a lone panorama less than about 100 m from one already found; a smaller
  `--step` narrows that.
- The addresses are Google's internal ones and can change without notice. On HTTP 403 or
  429 the tool stops instead of retrying.
- Google's terms restrict bulk downloading, and the pictures belong to their uploader.
  Ask Halabja Municipalities before publishing them or anything made from them.

Halabja: scan with `--area halabja_boundary.geojson` (the town, the villages around it, the roads to Sirwan and Khurmal), then `make_halabja_tool.py panos.jsonl halabja.py` makes the same kind of file: every street, nearest to the bazaar first (`python halabja.py halabja` for the town only). The list of pictures and the pictures themselves are not kept in this repository.
