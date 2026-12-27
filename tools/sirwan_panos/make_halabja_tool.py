#!/usr/bin/env python3
"""The same single-file tool for Halabja: python make_halabja_tool.py halabja_data/panos.jsonl halabja.py

Halabja has thousands of panoramas, so they come in two parts:
  main_NN   main streets and the bazaar, one picture every 40 m   (python halabja.py)
  rest_NN   all other streets, one picture every 70 m             (python halabja.py all)
"""
import csv
import io
import json
import math
import sys
from pathlib import Path

import numpy as np

from make_zip_tool import side, split
from sirwan_panos import HERE, Area, read_lines, thin_out

MAP = HERE.parents[1] / "zagros-rally/app/src/main/assets/www/map/halabja"
KX, KZ = math.cos(math.radians(35.254)) * 111320, 110850
CENTER, BAZAAR = (4366, 8342), 260  # middle of the bazaar in metres of the game, and how far it reaches


def xz(p):
    return (p["lon"] - 45.94) * KX, (35.254 - p["lat"]) * KZ


def main_streets():
    """Points along the main streets of the game's map (class 3 and 4)."""
    edges = json.loads((MAP / "map.json").read_text(encoding="utf-8"))["edges"]
    r = np.fromfile(MAP / "roads.bin", "<f4").reshape(-1, 4)
    out, o = [], 0
    for e in edges:
        if e[2] >= 3:
            out.append(r[o:o + e[3], :2])
        o += e[3]
    assert o == len(r), (o, len(r))
    return np.concatenate(out)


def main(source, target):
    area = Area(HERE / "halabja_boundary.geojson")
    panos = [p for p in read_lines(Path(source)) if not p.get("gone") and p["sizes"]
             and area.contains(p["lat"], p["lon"])]
    streets = main_streets()
    first, rest = [], []
    for p in panos:
        x, z = xz(p)
        near = math.hypot(x - CENTER[0], z - CENTER[1]) < BAZAAR or \
            np.min((streets[:, 0] - x) ** 2 + (streets[:, 1] - z) ** 2) < 81
        (first if near else rest).append(p)
    out, number = io.StringIO(), 0
    rows = csv.writer(out, lineterminator="\n")
    for label, part, spacing in (("main", first, 40), ("rest", rest, 70)):
        part = thin_out(part, spacing)
        groups = split(part)
        # the zips nearest to the bazaar first
        groups.sort(key=lambda g: min(math.dist(xz(p), CENTER) for p in g))
        for n, group in enumerate(groups, 1):
            name = f"{label}_{n:02d}_{side(group, part)}"
            for p in thin_out(group, 0.001):
                number += 1
                rows.writerow([name, f"{number:04d}.jpg", p["id"], round(p["lat"], 7), round(p["lon"], 7),
                               round(p["heading"] or 0, 2), p["date"], p["uploader"]])
        print(label, len(part), "pictures,", len(groups), "zips", [len(g) for g in groups])
    data = out.getvalue().strip()
    assert '"""' not in data and "\\" not in data
    t = (HERE / "sirwan_zip_template.py").read_text(encoding="utf-8")
    for a, b in (('startswith("town")', 'startswith("main")'),
                 ("Sirwan town\n", "main streets and the bazaar\n"),
                 ("the whole sub-district, villages and roads too", "all other streets too"),
                 ("street pictures of Sirwan (Halabja, Iraq)", "street pictures of Halabja (Iraq)"),
                 ("pictures of Sirwan and", "pictures of Halabja and"),
                 ("Sirwan_360", "Halabja_360"), (".sirwan_parts", ".halabja_parts"),
                 ("python sirwan.py", "python halabja.py")):
        assert a in t, a
        t = t.replace(a, b)
    assert "irwan" not in t, t[t.index("irwan") - 40:][:80]
    Path(target).write_text(t.replace("@@DATA@@", data), encoding="utf-8")


if __name__ == "__main__":
    main(*sys.argv[1:])
