#!/usr/bin/env python3
"""Find the user-contributed 360° panoramas inside Sirwan sub-district and save them.

    python sirwan_panos.py crawl            # follow the links from the known pano
    python sirwan_panos.py scan             # also search the whole area for separate groups
    python sirwan_panos.py images           # download the pictures (see --width)
    python sirwan_panos.py pack             # small set for an AI: one zip (needs pillow)
    python sirwan_panos.py export           # rewrite the CSV/JSON from saved data

Only needs `requests` (`pack` also needs `pillow`). Every command can be stopped (Ctrl+C) and run again: it
continues where it stopped.
"""
import argparse
import csv
import io
import json
import math
import os
import random
import sys
import time
import zipfile
from pathlib import Path

import requests

HERE = Path(__file__).resolve().parent
START_ID = "CIHM0ogKEICAgICxrMvukQE"
RPC = "https://maps.googleapis.com/$rpc/google.internal.maps.mapsjs.v1.MapsJsInternalService/"
IMAGE_URL = "https://lh3.ggpht.com/jsapi2/a/b/c/w{w}-h{h}/{id}"
THIRD_PARTY = 10  # 2 would be Google's own cars, which have not been to Sirwan
TOWN = (35.243, 45.927, 35.267, 45.952)  # south, west, north, east of Sirwan town
FIELDS = [1, 2, 3, 4, 6, 8, 12]  # sizes, date, uploader, neighbours, ...
BATCH = 25


class Blocked(Exception):
    """Google is refusing requests; carrying on would only make it worse."""


# ---------------------------------------------------------------- network

class Client:
    def __init__(self, delay):
        self.session = requests.Session()
        self.delay = delay

    def request(self, method, url, **kw):
        """One polite request. Retries network errors and 5xx, stops on 403/429."""
        error = None
        for attempt in range(5):
            time.sleep(self.delay * random.uniform(0.8, 1.4) + (2 ** attempt if attempt else 0))
            try:
                r = self.session.request(method, url, timeout=60, **kw)
            except requests.RequestException as e:
                error = e
                continue
            if r.status_code in (403, 429):
                raise Blocked(f"HTTP {r.status_code} from {url[:70]}: {r.text[:200]}")
            if r.status_code < 500:
                return r
            error = f"HTTP {r.status_code}"
        raise ConnectionError(f"gave up after 5 tries: {error}")

    def rpc(self, method, body):
        r = self.request("POST", RPC + method, data=json.dumps(body),
                         headers={"content-type": "application/json+protobuf"})
        r.raise_for_status()
        return r.json()

    def by_ids(self, ids):
        """{id: pano or None (= Google does not have it)}"""
        reply = self.rpc("GetMetadata", [
            ["apiv3", None, None, None, "US"], ["en", "US"],
            [[[THIRD_PARTY, i]] for i in ids], [FIELDS]])
        found = {m[1][1]: parse(m) for m in reply[1]}
        return {i: found[i] for i in ids if i in found}

    def near(self, lat, lon, radius):
        reply = self.rpc("SingleImageSearch", [
            ["apiv3", None, None, None, "US"],
            [[None, None, lat, lon], float(radius)],
            [None, ["en", "en"], None, None, None, None, None, None, [2], None,
             [[[THIRD_PARTY, True, 2]]]],
            [FIELDS, None, None, None, [], []]])
        if reply[0][0] == 5:  # "Search returned no images."
            return None
        if reply[0][0] != 0:
            raise RuntimeError(f"unexpected search reply: {reply[0]}")
        return parse(reply[1])


def dig(obj, *path):
    for key in path:
        try:
            obj = obj[key]
        except (IndexError, TypeError):
            return None
    return obj


def parse(m):
    if dig(m, 0, 0) not in (1, 3):
        return None
    pid = m[1][1]
    where = m[5][0][1]
    neighbors = []
    for other in dig(m, 5, 0, 3, 0) or []:
        if other[0][1] != pid:
            neighbors.append([other[0][1], dig(other, 2, 0, 2), dig(other, 2, 0, 3)])
    listed = dig(m, 5, 0, 3, 0) or []
    links = [listed[x[0]][0][1] for x in dig(m, 5, 0, 6) or [] if (x[0] or 0) < len(listed)]
    day = dig(m, 6, 7)
    return {
        "id": pid,
        "lat": where[0][2],
        "lon": where[0][3],
        "date": "-".join(f"{n:02d}" for n in day if n) if day else "",
        "heading": dig(where, 2, 0),  # degrees, 0 = north, 90 = east
        "tilt": dig(where, 2, 1),
        "roll": dig(where, 2, 2),
        "elevation": dig(where, 1, 0),
        "uploader": dig(m, 4, 1, 0, 0, 0) or "",
        "sizes": [[s[0][1], s[0][0]] for s in dig(m, 2, 3, 0) or []],  # [width, height]
        "links": links,
        "neighbors": neighbors,
    }


# ---------------------------------------------------------------- area

class Area:
    def __init__(self, path):
        geo = json.loads(Path(path).read_text(encoding="utf-8"))["geometry"]
        polys = geo["coordinates"] if geo["type"] == "MultiPolygon" else [geo["coordinates"]]
        self.rings = [ring for poly in polys for ring in poly]
        self.lons = [p[0] for r in self.rings for p in r]
        self.lats = [p[1] for r in self.rings for p in r]

    def contains(self, lat, lon):
        if lat is None or lon is None:
            return True  # unknown position: look it up, then decide
        inside = False
        for ring in self.rings:
            for (x1, y1), (x2, y2) in zip(ring, ring[1:]):
                if (y1 > lat) != (y2 > lat) and lon < (x2 - x1) * (lat - y1) / (y2 - y1) + x1:
                    inside = not inside
        return inside

    def touches(self, lat, lon, dlat, dlon):
        """Does the area reach into this square? (lat, lon) is its south-west corner."""
        return (any(lat <= y <= lat + dlat and lon <= x <= lon + dlon
                    for x, y in zip(self.lons, self.lats))
                or self.contains(lat + dlat / 2, lon + dlon / 2))


# ---------------------------------------------------------------- saved data

def read_lines(path):
    rows = []
    if path.exists():
        for line in path.read_text(encoding="utf-8").splitlines():
            try:
                rows.append(json.loads(line))
            except ValueError:
                pass  # half-written last line after a sudden stop
    return rows


def append(path, row):
    # A sudden stop can leave a line without its newline; never glue onto it.
    broken = False
    if path.exists() and path.stat().st_size:
        with open(path, "rb") as f:
            f.seek(-1, os.SEEK_END)
            broken = f.read(1) != b"\n"
    with open(path, "a", encoding="utf-8") as f:
        f.write(("\n" if broken else "") + json.dumps(row, ensure_ascii=False) + "\n")


class Store:
    def __init__(self, out, area):
        self.out = Path(out)
        self.out.mkdir(parents=True, exist_ok=True)
        self.area = area
        self.file = self.out / "panos.jsonl"
        self.scan_file = self.out / "scanned.jsonl"
        self.panos = {}     # id -> record
        self.inside = []    # the records that lie in the area
        self.gone = set()   # ids Google no longer has
        self.waiting = {}   # neighbours inside the area, seen but not fetched yet
        for row in read_lines(self.file):
            self.remember(row["id"], None if row.get("gone") else row)

    def remember(self, pid, pano):
        self.waiting.pop(pid, None)
        if pano is None:
            self.gone.add(pid)
            return
        self.panos[pid] = pano
        if not self.area.contains(pano["lat"], pano["lon"]):
            return
        self.inside.append(pano)
        for other, lat, lon in pano["neighbors"]:
            if (other not in self.panos and other not in self.gone and other not in self.waiting
                    and self.area.contains(lat, lon)):
                self.waiting[other] = True

    def add(self, pid, pano):
        if pid not in self.panos and pid not in self.gone:
            append(self.file, pano or {"id": pid, "gone": True})
            self.remember(pid, pano)

    def export(self):
        rows = [{
            "Pano_ID": p["id"],
            "Lat": p["lat"],
            "Lon": p["lon"],
            "Date": p["date"],
            "Heading": None if p["heading"] is None else round(p["heading"], 3),
            "Uploader": p["uploader"],
            "Google_Maps_Link": maps_link(p),
            "Elevation": p["elevation"],
            "Width": p["sizes"][-1][0] if p["sizes"] else None,
            "Height": p["sizes"][-1][1] if p["sizes"] else None,
            "Links": " ".join(p["links"]),
        } for p in sorted(self.inside, key=lambda p: p["id"])]
        if rows:
            with open(self.out / "sirwan_panos.csv", "w", newline="", encoding="utf-8-sig") as f:
                w = csv.DictWriter(f, rows[0].keys())
                w.writeheader()
                w.writerows(rows)
            (self.out / "sirwan_panos.json").write_text(
                json.dumps(rows, ensure_ascii=False, indent=1), encoding="utf-8")
        print(f"{len(rows)} panoramas inside the area -> {self.out / 'sirwan_panos.csv'}")


def maps_link(p):
    return (f"https://www.google.com/maps/@{p['lat']},{p['lon']},3a,75y,{p['heading'] or 0:.2f}h,90t"
            f"/data=!3m4!1e1!3m2!1s{p['id']}!2e10")


# ---------------------------------------------------------------- commands

def crawl(client, store, start=()):
    for pid in start:
        if pid not in store.panos and pid not in store.gone:
            store.waiting[pid] = True
    while store.waiting:
        batch = list(store.waiting)[:BATCH]
        result = client.by_ids(batch)
        if len(result) < len(batch):
            raise RuntimeError("Google left some panoramas out of its reply")
        for pid, pano in result.items():
            store.add(pid, pano)
        print(f"\r{len(store.panos)} fetched, {len(store.waiting)} waiting   ", end="", flush=True)
    print()


def scan(client, store, step):
    """Find groups that no link leads to.

    A search returns the nearest panorama, reliably so up to a radius of about
    5 km. So one search around a big square shows whether it is empty; only
    squares with something in them are cut into four and searched again.
    """
    size = step
    while size * 2 <= 5000:
        size *= 2
    area = store.area
    lat0, lon0 = min(area.lats), min(area.lons)
    unit_lat = 1 / 111_000
    unit_lon = unit_lat / math.cos(math.radians(sum(area.lats) / len(area.lats)))
    done = {tuple(r["square"]): r["found"] for r in read_lines(store.scan_file)}
    todo = [(x, y, size)
            for y in range(0, math.ceil((max(area.lats) - lat0) / unit_lat), size)
            for x in range(0, math.ceil((max(area.lons) - lon0) / unit_lon), size)]
    searches = 0
    while todo:
        x, y, size = square = todo.pop()
        lat, lon = lat0 + y * unit_lat, lon0 + x * unit_lon
        if not area.touches(lat, lon, size * unit_lat, size * unit_lon):
            continue
        if square not in done:
            pano = client.near(lat + size / 2 * unit_lat, lon + size / 2 * unit_lon,
                               math.ceil(size * 0.72))  # a little over half the diagonal
            searches += 1
            if pano and pano["id"] not in store.panos:
                store.add(pano["id"], pano)
                if area.contains(pano["lat"], pano["lon"]):
                    print(f"\nnew group at {pano['lat']:.5f},{pano['lon']:.5f} ({pano['uploader']})")
                    crawl(client, store)
            done[square] = bool(pano)
            append(store.scan_file, {"square": square, "found": bool(pano)})
            print(f"\r{searches} searches, {len(todo)} squares waiting, "
                  f"{len(store.inside)} panoramas   ", end="", flush=True)
        if done[square] and size > step:
            half = size // 2
            todo += [(x + a, y + b, half) for a in (0, half) for b in (0, half)]
    print()


def images(client, store, width, limit):
    folder = store.out / f"images_{width}"
    folder.mkdir(exist_ok=True)
    todo = [p for p in sorted(store.inside, key=lambda p: p["id"])
            if p["sizes"] and not (folder / f"{p['id']}.jpg").exists()]
    print(f"{len(todo)} pictures to download into {folder}")
    failed = 0
    for n, p in enumerate(todo[:limit], 1):
        # the largest size Google offers that is not wider than asked for
        w, h = max((s for s in p["sizes"] if s[0] <= width), default=p["sizes"][0])
        r = client.request("GET", IMAGE_URL.format(w=w, h=h, id=p["id"]))
        data = r.content
        if r.status_code != 200 or data[:2] != b"\xff\xd8":
            failed += 1
            print(f"\n{p['id']}: HTTP {r.status_code}, not a JPEG: {data[:80]!r}")
            if failed == n == 5:
                raise RuntimeError("the first 5 all failed, so the image address has probably changed")
            continue
        part = folder / f"{p['id']}.part"
        part.write_bytes(data)
        part.replace(folder / f"{p['id']}.jpg")  # a .jpg is always a whole file
        print(f"\r{n}/{min(len(todo), limit or len(todo))}  {len(data) // 1024} KB   ", end="", flush=True)
    print(f"\ndone, {failed} failed")


def thin_out(panos, spacing):
    """Newest first, drop every panorama closer than `spacing` metres to one that is kept."""
    kx = 111_000 * math.cos(math.radians(35.26))
    cells, kept = {}, []
    for p in sorted(panos, key=lambda p: (p["date"], p["id"]), reverse=True):
        x, y = p["lon"] * kx, p["lat"] * 111_000
        cx, cy = int(x // spacing), int(y // spacing)
        if all(math.hypot(x - a, y - b) >= spacing
               for i in (-1, 0, 1) for j in (-1, 0, 1) for a, b in cells.get((cx + i, cy + j), ())):
            cells.setdefault((cx, cy), []).append((x, y))
            kept.append(p)
    # number them block by block (150 m), so that pictures next to each other show the same place
    def block(p):
        row, col = int(p["lat"] * 111_000 // 150), int(p["lon"] * kx // 150)
        return -row, col if row % 2 else -col, p["lat"], p["lon"]
    return sorted(kept, key=block)


PACK_NOTE = """These are 360-degree street pictures of Sirwan (Halabja, Iraq), uploaded to Google Maps
by the people named in index.csv. Each JPEG is one spot. The sky and the car are cut off.
Top half: 180 degrees to the left of heading_deg. Bottom half: 180 degrees to the right.
Compass direction of a point x pixels from the left edge, in a picture W pixels wide:
  top half:     heading_deg - 180 + 180 * x / W
  bottom half:  heading_deg       + 180 * x / W        (modulo 360; 0 = north, 90 = east)
index.csv gives the position and direction of every picture. Pictures with numbers close to
each other were taken close to each other, so the same building shows in several of them.
"""


def pack(client, store, box, spacing, limit):
    try:
        from PIL import Image
    except ImportError:
        sys.exit("pack needs Pillow: pip install pillow")
    south, west, north, east = box
    chosen = thin_out([p for p in store.inside if p["sizes"]
                       and south <= p["lat"] <= north and west <= p["lon"] <= east], spacing)[:limit]
    folder = store.out / "pack_parts"
    folder.mkdir(exist_ok=True)
    ready, failed = [], 0
    for n, p in enumerate(chosen, 1):
        name = folder / f"{p['id']}.jpg"
        if not name.exists():
            w, h = max((s for s in p["sizes"] if s[0] <= 3840), default=p["sizes"][0])
            r = client.request("GET", IMAGE_URL.format(w=w, h=h, id=p["id"]))
            if r.status_code != 200 or r.content[:2] != b"\xff\xd8":
                failed += 1
                print(f"\n{p['id']}: HTTP {r.status_code}, not a JPEG")
                if failed == n == 5:
                    raise RuntimeError("the first 5 all failed, so the image address has probably changed")
                continue
            im = Image.open(io.BytesIO(r.content)).convert("RGB")
            w, h = im.size
            top, bottom, half = int(h * 0.30), int(h * 0.66), w // 2  # 36 deg up to 29 deg down
            view = Image.new("RGB", (half, 2 * (bottom - top) + 8))
            view.paste(im.crop((0, top, half, bottom)), (0, 0))
            view.paste(im.crop((half, top, w, bottom)), (0, bottom - top + 8))
            part = folder / f"{p['id']}.part"
            view.save(part, "JPEG", quality=70, optimize=True)
            part.replace(name)
        ready.append(p)
        print(f"\r{n}/{len(chosen)}   ", end="", flush=True)
    index = io.StringIO()
    rows = csv.writer(index)
    rows.writerow(["picture", "lat", "lon", "heading_deg", "date", "uploader", "pano_id", "google_maps_link"])
    target = store.out / "sirwan_for_ai.zip"
    part = store.out / "sirwan_for_ai.part"
    with zipfile.ZipFile(part, "w", zipfile.ZIP_STORED) as z:
        for n, p in enumerate(ready, 1):
            z.write(folder / f"{p['id']}.jpg", f"{n:04d}.jpg")
            rows.writerow([f"{n:04d}.jpg", p["lat"], p["lon"], round(p["heading"] or 0, 2), p["date"],
                           p["uploader"], p["id"], maps_link(p)])
        z.writestr("index.csv", index.getvalue())
        z.writestr("README.txt", PACK_NOTE)
    part.replace(target)
    print(f"\n{len(ready)} pictures, {failed} failed, {target.stat().st_size / 1e6:.0f} MB -> {target}")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("command", choices=["crawl", "scan", "images", "pack", "export"])
    ap.add_argument("--out", default="sirwan_data", help="folder for the results")
    ap.add_argument("--area", default=HERE / "sirwan_boundary.geojson", help="GeoJSON polygon")
    ap.add_argument("--start", nargs="*", default=[START_ID], help="pano IDs to start from")
    ap.add_argument("--step", type=int, default=150, help="scan: smallest square to search, in metres")
    ap.add_argument("--width", type=int, default=3840, help="images: 480, 960, 1920, 3840 or 7680")
    ap.add_argument("--limit", type=int, help="images, pack: stop after this many")
    ap.add_argument("--box", type=float, nargs=4, default=TOWN, metavar=("S", "W", "N", "E"),
                    help="pack: which part to take (default: Sirwan town)")
    ap.add_argument("--spacing", type=float, default=25, help="pack: metres between pictures")
    ap.add_argument("--delay", type=float, default=0.5, help="seconds between requests")
    a = ap.parse_args()

    store = Store(a.out, Area(a.area))
    client = Client(a.delay)
    try:
        if a.command in ("crawl", "scan"):
            crawl(client, store, a.start)
        if a.command == "scan":
            scan(client, store, a.step)
        if a.command == "images":
            images(client, store, a.width, a.limit)
        if a.command == "pack":
            pack(client, store, a.box, a.spacing, a.limit)
    except KeyboardInterrupt:
        print("\nstopped; run the same command again to continue")
    except Blocked as e:
        sys.exit(f"\n{e}\nGoogle is refusing requests. Wait some hours, then run the same command again.")
    except (ConnectionError, RuntimeError, requests.RequestException) as e:
        sys.exit(f"\n{e}\nProgress is saved; run the same command again to continue.")
    finally:
        if a.command not in ("images", "pack"):
            store.export()


if __name__ == "__main__":
    main()
