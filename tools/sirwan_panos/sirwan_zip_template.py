#!/usr/bin/env python3
"""Downloads the 360° street pictures of Sirwan and packs them into several zips.

    python sirwan.py          Sirwan town
    python sirwan.py all      the whole sub-district, villages and roads too

Everything goes into the folder Sirwan_360 next to this file. If it stops, run it again.
Only needs Pillow (in Termux: pkg install python-pillow).
"""
import csv
import io
import random
import sys
import time
import urllib.error
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

try:
    from PIL import Image, ImageDraw
except ImportError:
    sys.exit("Pillow niye. Eme binuse:   pkg install python-pillow")

OUT = Path(__file__).resolve().parent / "Sirwan_360"
URL = "https://lh3.ggpht.com/jsapi2/a/b/c/w3840-h1920/{}"
COLUMNS = ["zip", "picture", "lat", "lon", "heading_deg", "date", "uploader", "pano_id", "google_maps_link"]
NOTE = """360-degree street pictures of Sirwan (Halabja, Iraq), uploaded to Google Maps by the
people named in index.csv. Each JPEG is one spot. Most of the sky and the car are cut off.
Top half: 180 degrees to the left of heading_deg. Bottom half: 180 degrees to the right.
Compass direction of a point x pixels from the left edge, in a picture W pixels wide:
  top half:     heading_deg - 180 + 180 * x / W
  bottom half:  heading_deg       + 180 * x / W        (modulo 360; 0 = north, 90 = east)
index.csv gives the position and direction of every picture in this zip. The pictures of one
zip were taken close to each other, so the same building shows in several of them.
map.png shows where every zip lies.
"""


class Stop(Exception):
    pass


def link(p):
    return (f"https://www.google.com/maps/@{p['lat']},{p['lon']},3a,75y,{p['heading']}h,90t"
            f"/data=!3m4!1e1!3m2!1s{p['id']}!2e10")


def fetch(p, target):
    """Save one picture without sky and car. False = Google does not have it any more."""
    if target.exists():
        return True
    for attempt in range(5):
        time.sleep(random.uniform(0.2, 0.6) + (2 ** attempt if attempt else 0))
        try:
            with urllib.request.urlopen(URL.format(p["id"]), timeout=60) as r:
                data = r.read()
            im = Image.open(io.BytesIO(data)).convert("RGB")
            break
        except urllib.error.HTTPError as e:
            if e.code in (403, 429):
                raise Stop(f"Google rega nada (HTTP {e.code}). Chend katjmerek chawerwan be.")
            if e.code < 500:
                return False
        except OSError:
            pass  # network trouble or half a picture: try again
    else:
        raise Stop("Internet keshey heye.")
    w, h = im.size
    top, bottom, half = int(h * 0.30), int(h * 0.66), w // 2
    view = Image.new("RGB", (half, 2 * (bottom - top) + 8))
    view.paste(im.crop((0, top, half, bottom)), (0, 0))
    view.paste(im.crop((half, top, w, bottom)), (0, bottom - top + 8))
    part = target.with_suffix(".part")
    view.save(part, "JPEG", quality=70, optimize=True)
    part.replace(target)
    return True


def load(everything):
    groups = {}
    for row in csv.reader(DATA.strip().splitlines()):
        p = dict(zip(("zip", "picture", "id", "lat", "lon", "heading", "date", "uploader"), row))
        if everything or p["zip"].startswith("town"):
            groups.setdefault(p["zip"], []).append(p)
    return groups


def write_index(f, name, pictures):
    w = csv.writer(f)
    w.writerow(COLUMNS)
    for p in pictures:
        w.writerow([p.get("in", name), p["picture"], p["lat"], p["lon"], p["heading"], p["date"],
                    p["uploader"], p["id"], link(p)])


def draw_map(groups, path):
    points = [(float(p["lon"]) * 0.8165, float(p["lat"])) for g in groups.values() for p in g]
    x0, y1 = min(p[0] for p in points), max(p[1] for p in points)
    scale = 1500 / max(max(p[0] for p in points) - x0, y1 - min(p[1] for p in points))
    im = Image.new("RGB", (1600, 1600), "white")
    d = ImageDraw.Draw(im)
    labels = []
    for n, (name, group) in enumerate(groups.items()):
        color = f"hsl({n * 137 % 360}, 75%, 42%)"
        spots = [((float(p["lon"]) * 0.8165 - x0) * scale + 50, (y1 - float(p["lat"])) * scale + 50)
                 for p in group]
        for x, y in spots:
            d.ellipse((x - 4, y - 4, x + 4, y + 4), fill=color)
        labels.append((sum(x for x, _ in spots) / len(spots), sum(y for _, y in spots) / len(spots),
                       "_".join(name.split("_")[:2])))
    for x, y, text in labels:
        x -= 22
        box = d.textbbox((x, y), text)
        d.rectangle((box[0] - 4, box[1] - 3, box[2] + 4, box[3] + 3), fill="white", outline="black")
        d.text((x, y), text, fill="black")
    im.save(path)


def main():
    groups = load("all" in sys.argv[1:])
    parts = Path.home() / ".sirwan_parts"  # not in Download, where other apps can delete files
    parts.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    draw_map(groups, OUT / "map.png")
    total = sum(map(len, groups.values()))
    print(f"{total} wene, {len(groups)} zip -> {OUT}")
    done = 0
    for n, (name, group) in enumerate(groups.items(), 1):
        target = OUT / f"{name}.zip"
        if target.exists():
            done += len(group)
            print(f"[{n}/{len(groups)}] {target.name} - amadeye")
            continue
        files = [parts / f"{p['id']}.jpg" for p in group]
        ok = []
        pool = ThreadPoolExecutor(3)
        try:
            for good in pool.map(fetch, group, files):
                ok.append(good)
                print(f"\r[{n}/{len(groups)}] {name}: {len(ok)}/{len(group)}   "
                      f"(hemu: {done + len(ok)}/{total})  ", end="", flush=True)
        finally:
            pool.shutdown(cancel_futures=True)
        done += len(group)
        have = [(p, f) for p, f, good in zip(group, files, ok) if good]
        part = OUT / f"{name}.part"
        with zipfile.ZipFile(part, "w", zipfile.ZIP_STORED) as z:
            for p, f in have:
                fetch(p, f)  # does nothing unless the file has vanished meanwhile
                z.write(f, p["picture"])
            index = io.StringIO()
            write_index(index, name, [p for p, _ in have])
            z.writestr("index.csv", index.getvalue())
            z.writestr("README.txt", NOTE)
            z.write(OUT / "map.png", "map.png")
        part.replace(target)  # a .zip is always complete
        for _, f in have:
            f.unlink(missing_ok=True)  # another app may have removed it already
        missing = f", {len(group) - len(have)} wene nemawe" if len(have) < len(group) else ""
        print(f"\n    {target.name}  {target.stat().st_size / 1e6:.0f} MB{missing}")
    with open(OUT / "index_hemu.csv", "w", newline="", encoding="utf-8-sig") as f:
        write_index(f, "", [dict(p, **{"in": name}) for name, g in groups.items() for p in g])
    print(f"\nTEWAW BU!  Zipekan leren: {OUT}")


# zip, picture, pano id, lat, lon, heading, date, uploader
DATA = """
@@DATA@@
"""

if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        sys.exit("\nWesta. Heman ferman dubare binuse, berdewam debet.")
    except Stop as e:
        sys.exit(f"\n{e}\nHemu shtek parezrawe. Heman ferman dubare binuse, berdewam debet.")
