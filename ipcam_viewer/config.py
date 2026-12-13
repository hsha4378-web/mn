"""Persistent storage of cameras and application settings (JSON)."""
from __future__ import annotations

import json
import os
import uuid
from dataclasses import asdict, dataclass, field
from pathlib import Path

APP_DIR = Path(os.environ.get("IPCAM_VIEWER_HOME", Path.home() / ".ipcam_viewer"))
CONFIG_FILE = APP_DIR / "config.json"


@dataclass
class Camera:
    name: str = "Camera"
    url: str = ""                 # full stream URL (rtsp://, http://, rtmp://, .m3u8, device index ...)
    username: str = ""
    password: str = ""
    brand: str = "generic"        # key in brands.BRANDS
    host: str = ""
    port: int = 0
    channel: int = 1
    onvif_port: int = 80
    transport: str = "tcp"        # tcp | udp | auto  (RTSP transport; tcp = no packet loss = best quality)
    hw_accel: bool = True         # hardware video decoding when available
    motion_enabled: bool = False
    motion_sensitivity: int = 50  # 1..100
    record_on_motion: bool = False
    ptz_profile: str = ""         # ONVIF profile token used for PTZ (empty = no PTZ)
    onvif_xaddr: str = ""         # ONVIF device service URL
    id: str = field(default_factory=lambda: uuid.uuid4().hex[:12])

    @classmethod
    def from_dict(cls, d: dict) -> "Camera":
        known = {k: v for k, v in d.items() if k in cls.__dataclass_fields__}
        return cls(**known)


@dataclass
class Settings:
    language: str = "ckb"         # ckb (Kurdish Sorani) | en
    media_dir: str = str(Path.home() / "IPCamViewer")
    grid: int = 0                 # 0 = automatic, else columns (1..5)
    show_overlay: bool = True


_ANDROID_FIELDS = {
    "id": "id", "name": "name", "url": "url", "username": "username", "password": "password", "brand": "brand",
    "host": "host", "port": "port", "channel": "channel", "onvifPort": "onvif_port", "transport": "transport",
    "hwDecoding": "hw_accel", "motionEnabled": "motion_enabled", "motionSensitivity": "motion_sensitivity",
    "recordOnMotion": "record_on_motion", "ptzProfile": "ptz_profile", "onvifXaddr": "onvif_xaddr",
}


ANDROID_BACKUP_FORMATS = ("ipcamviewer-backup", "ipcam-viewer-backup")


def cameras_from_android_backup(data) -> list[Camera]:
    """Cameras of a backup file made by the Android app (menu → Backup → Save), or a plain list of cameras."""
    if isinstance(data, list):
        cams = data
    elif isinstance(data, dict) and data.get("format") in ANDROID_BACKUP_FORMATS:
        cams = data.get("cameras", [])
    else:
        raise ValueError("not a backup of the Android app")
    out = []
    for c in cams:
        if not isinstance(c, dict):
            continue
        d = {dst: c[src] for src, dst in _ANDROID_FIELDS.items() if src in c}
        if not d.get("url"):
            continue
        out.append(Camera.from_dict(d))
    return out


class Store:
    def __init__(self, path: Path = CONFIG_FILE):
        self.path = Path(path)
        self.cameras: list[Camera] = []
        self.settings = Settings()
        self.load()

    def load(self) -> None:
        if not self.path.exists():
            return
        try:
            data = json.loads(self.path.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            return
        self.cameras = [Camera.from_dict(c) for c in data.get("cameras", [])]
        s = data.get("settings", {})
        self.settings = Settings(**{k: v for k, v in s.items() if k in Settings.__dataclass_fields__})

    def save(self) -> None:
        self.path.parent.mkdir(parents=True, exist_ok=True)
        data = {"cameras": [asdict(c) for c in self.cameras], "settings": asdict(self.settings)}
        tmp = self.path.with_suffix(".tmp")
        tmp.write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding="utf-8")
        os.replace(tmp, self.path)
        try:
            os.chmod(self.path, 0o600)  # file contains camera passwords
        except OSError:
            pass

    def get(self, cam_id: str) -> Camera | None:
        return next((c for c in self.cameras if c.id == cam_id), None)
