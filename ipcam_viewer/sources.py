"""Frame readers for every kind of IP camera source.

* FFmpegReader   - RTSP / RTSPS / RTMP / HLS (.m3u8) / HTTP-TS / FLV / files  (H.264, H.265, MJPEG, MPEG4 ...)
* MjpegReader    - HTTP multipart MJPEG streams (with Basic or Digest auth)
* SnapshotReader - cameras that only serve single JPEG pictures over HTTP (polled as fast as possible)
* DeviceReader   - local USB / built-in cameras (index 0, 1, ...)

All readers deliver frames at the camera's native resolution: nothing is scaled here.
"""
from __future__ import annotations

import os
import threading
import time
from urllib.parse import quote, unquote, urlsplit, urlunsplit

import cv2
import numpy as np
import requests
from requests.auth import HTTPBasicAuth, HTTPDigestAuth

FFMPEG_EXTS = (".m3u8", ".ts", ".flv", ".mp4", ".mkv", ".sdp", ".mpd")
_open_lock = threading.Lock()


class SourceError(Exception):
    pass


# --------------------------------------------------------------------------- URL helpers
def split_credentials(url: str) -> tuple[str, str, str]:
    """Return (url_without_credentials, user, password)."""
    p = urlsplit(url)
    if not p.username and not p.password:
        return url, "", ""
    host = p.hostname or ""
    if ":" in host:  # IPv6
        host = f"[{host}]"
    netloc = host + (f":{p.port}" if p.port else "")
    return urlunsplit((p.scheme, netloc, p.path, p.query, p.fragment)), unquote(p.username or ""), unquote(p.password or "")


def inject_credentials(url: str, user: str, password: str) -> str:
    clean, u0, p0 = split_credentials(url)
    user, password = user or u0, password or p0
    if not user:
        return clean
    p = urlsplit(clean)
    cred = quote(user, safe="") + (":" + quote(password, safe="") if password else "")
    return urlunsplit((p.scheme, f"{cred}@{p.netloc}", p.path, p.query, p.fragment))


def mask_url(url: str) -> str:
    clean, user, _ = split_credentials(url)
    if not user:
        return url
    p = urlsplit(clean)
    return urlunsplit((p.scheme, f"{user}:***@{p.netloc}", p.path, p.query, p.fragment))


def fourcc_to_str(v: float) -> str:
    i = int(v)
    s = "".join(chr((i >> 8 * k) & 0xFF) for k in range(4))
    return s.strip("\x00 ").upper() if s.isprintable() else ""


# --------------------------------------------------------------------------- readers
class BaseReader:
    kind = "base"

    def __init__(self):
        self.width = 0
        self.height = 0
        self.native_fps = 0.0
        self.codec = ""

    def read(self) -> np.ndarray | None:  # pragma: no cover - interface
        raise NotImplementedError

    def close(self) -> None:
        pass

    def _set_size(self, frame: np.ndarray) -> None:
        self.height, self.width = frame.shape[:2]


class FFmpegReader(BaseReader):
    kind = "ffmpeg"

    def __init__(self, url: str, transport: str = "tcp", hw_accel: bool = True, timeout_ms: int = 10000):
        super().__init__()
        self.url = url
        self.cap = None
        opts = []
        if url.lower().startswith(("rtsp://", "rtsps://")):
            if transport in ("tcp", "udp"):
                opts.append(f"rtsp_transport;{transport}")
            opts.append(f"timeout;{timeout_ms * 1000}")
        # keep latency low; frames are never dropped or scaled
        opts += ["fflags;nobuffer", "flags;low_delay", "analyzeduration;2000000", "probesize;5000000"]
        params = [cv2.CAP_PROP_OPEN_TIMEOUT_MSEC, timeout_ms, cv2.CAP_PROP_READ_TIMEOUT_MSEC, timeout_ms]
        attempts = [params + [cv2.CAP_PROP_HW_ACCELERATION, cv2.VIDEO_ACCELERATION_ANY], params] if hw_accel else [params]
        for p in attempts:
            with _open_lock:  # the FFmpeg option env var is process-wide
                os.environ["OPENCV_FFMPEG_CAPTURE_OPTIONS"] = "|".join(opts)
                cap = cv2.VideoCapture(url, cv2.CAP_FFMPEG, p)
            if cap.isOpened():
                self.cap = cap
                break
            cap.release()
        if self.cap is None:
            raise SourceError("cannot open stream")
        self.cap.set(cv2.CAP_PROP_BUFFERSIZE, 1)
        self.width = int(self.cap.get(cv2.CAP_PROP_FRAME_WIDTH))
        self.height = int(self.cap.get(cv2.CAP_PROP_FRAME_HEIGHT))
        fps = self.cap.get(cv2.CAP_PROP_FPS)
        self.native_fps = fps if 0 < fps < 240 else 0.0
        self.codec = fourcc_to_str(self.cap.get(cv2.CAP_PROP_FOURCC))
        hw = int(self.cap.get(cv2.CAP_PROP_HW_ACCELERATION) or 0)
        self.hw_active = hw not in (0, cv2.VIDEO_ACCELERATION_NONE)

    def read(self):
        ok, frame = self.cap.read()
        if not ok or frame is None:
            return None
        if not self.width:
            self._set_size(frame)
        return frame

    def close(self):
        if self.cap is not None:
            self.cap.release()
            self.cap = None


def _http_session(url: str, user: str, password: str, timeout=(5, 10)) -> tuple[requests.Session, requests.Response]:
    """GET url (streaming); negotiates Basic/Digest auth automatically."""
    s = requests.Session()
    s.headers["User-Agent"] = "IPCamViewer/1.0"
    r = s.get(url, stream=True, timeout=timeout)
    if r.status_code == 401 and user:
        r.close()
        challenge = r.headers.get("WWW-Authenticate", "").lower()
        s.auth = HTTPDigestAuth(user, password) if "digest" in challenge else HTTPBasicAuth(user, password)
        r = s.get(url, stream=True, timeout=timeout)
    if r.status_code == 401:
        r.close()
        raise SourceError("authentication failed (401)")
    if r.status_code >= 400:
        r.close()
        raise SourceError(f"HTTP {r.status_code}")
    return s, r


class NotMjpeg(Exception):
    def __init__(self, content_type: str):
        super().__init__(content_type)
        self.content_type = content_type


class MjpegReader(BaseReader):
    kind = "mjpeg"

    def __init__(self, url: str, user: str = "", password: str = ""):
        super().__init__()
        self.session, self.resp = _http_session(url, user, password)
        ctype = self.resp.headers.get("Content-Type", "").lower()
        if "multipart" not in ctype:
            self.close()
            raise NotMjpeg(ctype)
        self.codec = "MJPG"
        self._it = self.resp.iter_content(chunk_size=65536)
        self._buf = bytearray()

    def read(self):
        try:
            while True:
                start = self._buf.find(b"\xff\xd8")
                if start >= 0:
                    end = self._buf.find(b"\xff\xd9", start + 2)
                    if end >= 0:
                        jpg = bytes(self._buf[start:end + 2])
                        del self._buf[:end + 2]
                        frame = cv2.imdecode(np.frombuffer(jpg, np.uint8), cv2.IMREAD_COLOR)
                        if frame is not None:
                            self._set_size(frame)
                            return frame
                        continue
                    if start > 0:
                        del self._buf[:start]
                elif len(self._buf) > 2:
                    del self._buf[:-1]
                if len(self._buf) > 50_000_000:  # garbage protection
                    self._buf.clear()
                chunk = next(self._it, None)
                if not chunk:
                    return None
                self._buf.extend(chunk)
        except (requests.RequestException, OSError):
            return None

    def close(self):
        try:
            self.resp.close()
            self.session.close()
        except Exception:
            pass


class SnapshotReader(BaseReader):
    kind = "snapshot"

    def __init__(self, url: str, user: str = "", password: str = "", min_interval: float = 0.04):
        super().__init__()
        self.url = url
        self.min_interval = min_interval
        self.session, r = _http_session(url, user, password)
        self.codec = "JPEG"
        self._first = self._decode(r.content)
        r.close()
        if self._first is None:
            raise SourceError("response is not an image")
        self._last = 0.0

    @staticmethod
    def _decode(data: bytes):
        return cv2.imdecode(np.frombuffer(data, np.uint8), cv2.IMREAD_COLOR) if data else None

    def read(self):
        if self._first is not None:
            f, self._first = self._first, None
            self._set_size(f)
            return f
        wait = self.min_interval - (time.monotonic() - self._last)
        if wait > 0:
            time.sleep(wait)
        self._last = time.monotonic()
        try:
            r = self.session.get(self.url, timeout=(5, 10))
            if r.status_code != 200:
                return None
            f = self._decode(r.content)
        except requests.RequestException:
            return None
        if f is not None:
            self._set_size(f)
        return f

    def close(self):
        self.session.close()


class DeviceReader(BaseReader):
    kind = "device"

    def __init__(self, index: int):
        super().__init__()
        self.cap = cv2.VideoCapture(index)
        if not self.cap.isOpened():
            raise SourceError(f"cannot open device {index}")
        # ask for a huge size; the driver picks the highest supported resolution
        self.cap.set(cv2.CAP_PROP_FOURCC, cv2.VideoWriter_fourcc(*"MJPG"))
        self.cap.set(cv2.CAP_PROP_FRAME_WIDTH, 7680)
        self.cap.set(cv2.CAP_PROP_FRAME_HEIGHT, 4320)
        self.width = int(self.cap.get(cv2.CAP_PROP_FRAME_WIDTH))
        self.height = int(self.cap.get(cv2.CAP_PROP_FRAME_HEIGHT))
        self.native_fps = self.cap.get(cv2.CAP_PROP_FPS) or 0.0
        self.codec = fourcc_to_str(self.cap.get(cv2.CAP_PROP_FOURCC))

    def read(self):
        ok, frame = self.cap.read()
        return frame if ok else None

    def close(self):
        self.cap.release()


# --------------------------------------------------------------------------- factory
def is_ffmpeg_url(url: str) -> bool:
    low = url.lower()
    if low.startswith(("rtsp://", "rtsps://", "rtmp://", "rtmps://", "rtp://", "udp://", "srt://", "file:")):
        return True
    path = urlsplit(low).path
    return path.endswith(FFMPEG_EXTS)


def open_source(url: str, user: str = "", password: str = "", transport: str = "tcp", hw_accel: bool = True) -> BaseReader:
    url = url.strip()
    if not url:
        raise SourceError("empty URL")
    if url.isdigit():
        return DeviceReader(int(url))
    clean, u0, p0 = split_credentials(url)
    user, password = user or u0, password or p0

    if clean.lower().startswith(("http://", "https://")) and not is_ffmpeg_url(clean):
        try:
            return MjpegReader(clean, user, password)
        except NotMjpeg as e:
            if e.content_type.startswith("image/"):
                return SnapshotReader(clean, user, password)
            # some other HTTP video (e.g. raw H.264/TS/FLV): let FFmpeg handle it
        except requests.RequestException as e:
            raise SourceError(f"HTTP error: {e.__class__.__name__}") from e
    if not os.path.exists(url) and "://" not in url:
        raise SourceError("unsupported URL")
    return FFmpegReader(inject_credentials(clean, user, password), transport, hw_accel)
