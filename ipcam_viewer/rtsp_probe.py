"""Find working stream URLs of an unknown camera and rank them by resolution,
plus a quick LAN scan for devices with an open RTSP port."""
from __future__ import annotations

import base64
import hashlib
import ipaddress
import re
import socket
from concurrent.futures import ThreadPoolExecutor
from typing import Callable
from urllib.parse import urlsplit

from .onvif import _local_ipv4
from .sources import open_source, split_credentials


def _parse_auth(headers: list[str]) -> dict:
    digest = next((h for h in headers if h.lower().startswith("digest")), None)
    if digest:
        params = dict(re.findall(r'(\w+)="?([^",]*)"?', digest[6:]))
        return {"scheme": "digest", **params}
    if any(h.lower().startswith("basic") for h in headers):
        return {"scheme": "basic"}
    return {}


def rtsp_describe(url: str, user: str = "", password: str = "", timeout: float = 3.0) -> int:
    """Send RTSP DESCRIBE. Returns the status code (200 = stream exists), or -1 on connection error."""
    url, u0, p0 = split_credentials(url)
    user, password = user or u0, password or p0
    p = urlsplit(url)
    if p.scheme.lower() != "rtsp" or not p.hostname:
        return -1
    port = p.port or 554

    def request(auth_header: str, cseq: int) -> tuple[int, list[str]]:
        with socket.create_connection((p.hostname, port), timeout=timeout) as s:
            s.settimeout(timeout)
            msg = (f"DESCRIBE {url} RTSP/1.0\r\nCSeq: {cseq}\r\nAccept: application/sdp\r\n"
                   f"User-Agent: IPCamViewer\r\n{auth_header}\r\n")
            s.sendall(msg.encode())
            data = b""
            while b"\r\n\r\n" not in data and len(data) < 65536:
                chunk = s.recv(4096)
                if not chunk:
                    break
                data += chunk
        head = data.split(b"\r\n\r\n", 1)[0].decode("latin-1", "replace").split("\r\n")
        m = re.match(r"RTSP/\d\.\d\s+(\d+)", head[0] if head else "")
        status = int(m.group(1)) if m else -1
        auth = [h.split(":", 1)[1].strip() for h in head[1:] if h.lower().startswith("www-authenticate:")]
        return status, auth

    try:
        status, auth = request("", 1)
        if status == 401 and user:
            a = _parse_auth(auth)
            if a.get("scheme") == "digest":
                ha1 = hashlib.md5(f"{user}:{a.get('realm', '')}:{password}".encode()).hexdigest()
                ha2 = hashlib.md5(f"DESCRIBE:{url}".encode()).hexdigest()
                resp = hashlib.md5(f"{ha1}:{a.get('nonce', '')}:{ha2}".encode()).hexdigest()
                hdr = (f'Authorization: Digest username="{user}", realm="{a.get("realm", "")}", '
                       f'nonce="{a.get("nonce", "")}", uri="{url}", response="{resp}"\r\n')
            else:
                hdr = "Authorization: Basic " + base64.b64encode(f"{user}:{password}".encode()).decode() + "\r\n"
            status, _ = request(hdr, 2)
        return status
    except OSError:
        return -1


def measure(url: str, user: str, password: str, transport: str = "tcp") -> dict | None:
    """Open the stream, read one frame and return its real resolution."""
    try:
        r = open_source(url, user, password, transport, hw_accel=False)
    except Exception:
        return None
    try:
        frame = None
        for _ in range(30):
            frame = r.read()
            if frame is not None:
                break
        if frame is None:
            return None
        h, w = frame.shape[:2]
        return {"url": url, "width": w, "height": h, "codec": r.codec, "kind": r.kind}
    finally:
        r.close()


def probe_streams(urls: list[str], user: str = "", password: str = "", transport: str = "tcp",
                  progress: Callable[[int, int], None] | None = None) -> tuple[list[dict], bool]:
    """Try candidate URLs; return (working streams sorted best-first, auth_failed_seen)."""
    progress = progress or (lambda a, b: None)
    rtsp = [u for u in urls if u.lower().startswith("rtsp://")]
    other = [u for u in urls if u not in rtsp]
    auth_failed = False
    alive = []
    done = 0
    total = len(urls)
    with ThreadPoolExecutor(max_workers=6) as ex:
        for u, st in zip(rtsp, ex.map(lambda u: rtsp_describe(u, user, password), rtsp)):
            done += 1
            progress(done, total)
            if st == 200:
                alive.append(u)
            elif st == 401:
                auth_failed = True
    results = []
    with ThreadPoolExecutor(max_workers=3) as ex:
        for res in ex.map(lambda u: measure(u, user, password, transport), alive + other):
            if res:
                results.append(res)
    progress(total, total)
    # same physical stream can answer on several paths: keep unique (url) and sort by pixels
    results.sort(key=lambda r: r["width"] * r["height"], reverse=True)
    return results, auth_failed


def scan_network(ports=(554, 8554, 80, 8080), timeout: float = 0.35,
                 progress: Callable[[int, int], None] | None = None) -> list[dict]:
    """Scan the local /24 subnets for hosts with camera ports open."""
    progress = progress or (lambda a, b: None)
    targets = []
    for ip in _local_ipv4():
        net = ipaddress.ip_network(f"{ip}/24", strict=False)
        targets += [str(h) for h in net.hosts() if str(h) != ip]
    targets = list(dict.fromkeys(targets))
    if not targets:
        return []

    def check(host: str) -> dict | None:
        open_ports = []
        for port in ports:
            try:
                with socket.create_connection((host, port), timeout=timeout):
                    open_ports.append(port)
            except OSError:
                pass
        return {"ip": host, "ports": open_ports} if any(p in (554, 8554) for p in open_ports) else None

    found = []
    with ThreadPoolExecutor(max_workers=128) as ex:
        for i, r in enumerate(ex.map(check, targets), 1):
            if r:
                found.append(r)
            if i % 16 == 0:
                progress(i, len(targets))
    progress(len(targets), len(targets))
    return found


__all__ = ["rtsp_describe", "probe_streams", "scan_network", "measure"]
