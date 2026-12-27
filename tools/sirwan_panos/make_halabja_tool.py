#!/usr/bin/env python3
"""The same single-file tool for Halabja: python make_halabja_tool.py halabja_data/panos.jsonl halabja.py

Every street with pictures, one picture every 30 m, in this order:
  halabja_NN   the whole town and the villages around it, nearest to the bazaar first
  sirwan_NN    the road from there to Sirwan (one every 40 m)
  xurmal_NN    the roads to Khurmal (one every 40 m)
"""
import csv
import io
import math
import sys
from pathlib import Path

import make_zip_tool
from sirwan_panos import HERE, Area, read_lines, thin_out

make_zip_tool.PER_ZIP = 50  # about 25 MB
KX, KZ = math.cos(math.radians(35.254)) * 111320, 110850
CENTER = (4366, 8342)  # the bazaar in metres of the game
TOWN = (1500, 4100, 8900, 11300)


def xz(p):
    return (p["lon"] - 45.94) * KX, (35.254 - p["lat"]) * KZ


def part_of(p):
    x, z = xz(p)
    if TOWN[0] < x < TOWN[2] and TOWN[1] < z < TOWN[3]:
        return "halabja"
    return "sirwan" if z > -300 and x < 2500 else "xurmal"


def main(source, target):
    area = Area(HERE / "halabja_boundary.geojson")
    panos = [p for p in read_lines(Path(source)) if not p.get("gone") and p["sizes"]
             and area.contains(p["lat"], p["lon"])]
    out, number = io.StringIO(), 0
    rows = csv.writer(out, lineterminator="\n")
    for label, spacing in (("halabja", 30), ("sirwan", 40), ("xurmal", 40)):
        part = thin_out([p for p in panos if part_of(p) == label], spacing)
        groups = make_zip_tool.split(part) if part else []
        groups.sort(key=lambda g: min(math.dist(xz(p), CENTER) for p in g))
        for n, group in enumerate(groups, 1):
            for p in thin_out(group, 0.001):  # neighbours together
                number += 1
                rows.writerow([f"{label}_{n:02d}", f"{number:04d}.jpg", p["id"], round(p["lat"], 7),
                               round(p["lon"], 7), round(p["heading"] or 0, 2), p["date"], p["uploader"]])
        print(label, len(part), "pictures,", len(groups), "zips")
    data = out.getvalue().strip()
    assert '"""' not in data and "\\" not in data
    t = (HERE / "sirwan_zip_template.py").read_text(encoding="utf-8")
    for a, b in (("    python sirwan.py          Sirwan town\n"
                  "    python sirwan.py all      the whole sub-district, villages and roads too\n",
                  "    python halabja.py            everything: Halabja, then the roads to Sirwan and Khurmal\n"
                  "    python halabja.py halabja    only Halabja (or: sirwan, xurmal)\n"),
                 ('load("all" in sys.argv[1:])', "load(sys.argv[1:])"),
                 ("def load(everything):", "def load(wanted):"),
                 ('if everything or p["zip"].startswith("town"):',
                  'if not wanted or p["zip"].split("_")[0] in wanted:'),
                 # the zips are simply called 1.zip, 2.zip, 3.zip ...
                 ("    groups = {}\n", "    groups, numbers = {}, {}\n"),
                 ('            groups.setdefault(p["zip"], [])', '            groups.setdefault(number, [])'),
                 ('"date", "uploader"), row))\n', '"date", "uploader"), row))\n'
                  '        number = numbers.setdefault(p["zip"], str(len(numbers) + 1))\n'),
                 ("street pictures of Sirwan (Halabja, Iraq)", "street pictures of Halabja (Iraq)"),
                 ("pictures of Sirwan and", "pictures of Halabja and"),
                 ("Sirwan_360", "Halabja_360"), (".sirwan_parts", ".halabja_parts")):
        assert a in t, a
        t = t.replace(a, b)
    assert "python sirwan" not in t
    Path(target).write_text(t.replace("@@DATA@@", data), encoding="utf-8")


if __name__ == "__main__":
    main(*sys.argv[1:])
