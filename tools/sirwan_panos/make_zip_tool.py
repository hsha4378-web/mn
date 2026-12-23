#!/usr/bin/env python3
"""Build the single-file tool: python make_zip_tool.py sirwan_data/panos.jsonl sirwan.py"""
import csv
import io
import math
import sys
from pathlib import Path

from sirwan_panos import HERE, TOWN, Area, read_lines, thin_out

PER_ZIP = 60  # about 25 MB, small enough to attach in most AI chats


def split(panos):
    """Cut across the longer side until every piece fits into one zip."""
    if len(panos) <= PER_ZIP:
        return [panos]
    lat = [p["lat"] for p in panos]
    lon = [p["lon"] * 0.8165 for p in panos]
    key = "lat" if max(lat) - min(lat) > max(lon) - min(lon) else "lon"
    panos = sorted(panos, key=lambda p: -p["lat"] if key == "lat" else p["lon"])
    middle = math.ceil(len(panos) / PER_ZIP / 2) * PER_ZIP
    middle = middle if len(panos) > 2 * PER_ZIP else len(panos) // 2
    return split(panos[:middle]) + split(panos[middle:])


def side(group, everyone):
    """Which part of the area: 'north-west', 'center', ..."""
    out = []
    for key, low, high in (("lat", "south", "north"), ("lon", "west", "east")):
        values = sorted(p[key] for p in everyone)
        lo, hi = values[len(values) // 50], values[-len(values) // 50]
        where = (sum(p[key] for p in group) / len(group) - lo) / (hi - lo)
        out += [low] if where < 0.36 else [high] if where > 0.64 else []
    return "-".join(out) or "center"


def main(source, target):
    area = Area(HERE / "sirwan_boundary.geojson")
    panos = [p for p in read_lines(Path(source)) if not p.get("gone") and p["sizes"]
             and area.contains(p["lat"], p["lon"])]
    town, rest = [], []
    for p in panos:
        s, w, n, e = TOWN
        (town if s <= p["lat"] <= n and w <= p["lon"] <= e else rest).append(p)
    out, number = io.StringIO(), 0
    rows = csv.writer(out, lineterminator="\n")
    for label, part in (("town", town), ("villages", rest)):
        part = thin_out(part, 25)
        groups = split(part)
        for n, group in enumerate(groups, 1):
            name = f"{label}_{n:02d}_{side(group, part)}"
            for p in thin_out(group, 0.001):  # same order as `pack`: neighbours together
                number += 1
                rows.writerow([name, f"{number:04d}.jpg", p["id"], round(p["lat"], 7), round(p["lon"], 7),
                               round(p["heading"] or 0, 2), p["date"], p["uploader"]])
        print(label, len(part), "pictures,", len(groups), "zips", [len(g) for g in groups])
    data = out.getvalue().strip()
    assert '"""' not in data and "\\" not in data
    template = (HERE / "sirwan_zip_template.py").read_text(encoding="utf-8")
    Path(target).write_text(template.replace("@@DATA@@", data), encoding="utf-8")


if __name__ == "__main__":
    main(*sys.argv[1:])
