"""Stream URL templates for common IP camera brands.

For every brand the MAIN stream (highest resolution / bitrate) is listed first,
so the default URL always gives the best quality the camera offers.
Placeholders: {host} {port} {ch} (1-based) {ch0} (0-based) {ch2} (two digits) {hik} (ch*100+1)
"""
from __future__ import annotations

BRANDS: dict[str, dict] = {
    "generic": {
        "label": "Generic / Other (RTSP)",
        "port": 554,
        "paths": ["rtsp://{host}:{port}/"],
    },
    "onvif": {
        "label": "ONVIF (auto-detect best stream)",
        "port": 554,
        "paths": [],
    },
    "hikvision": {
        "label": "Hikvision / HiLook / Annke / EZVIZ",
        "port": 554,
        "paths": [
            "rtsp://{host}:{port}/Streaming/Channels/{hik}",
            "rtsp://{host}:{port}/h264/ch{ch}/main/av_stream",
            "rtsp://{host}:{port}/ISAPI/Streaming/Channels/{hik}",
        ],
        "snapshot": "http://{host}/ISAPI/Streaming/channels/{hik}/picture",
    },
    "dahua": {
        "label": "Dahua / Amcrest / Lorex / IMOU",
        "port": 554,
        "paths": [
            "rtsp://{host}:{port}/cam/realmonitor?channel={ch}&subtype=0",
            "rtsp://{host}:{port}/live",
        ],
        "snapshot": "http://{host}/cgi-bin/snapshot.cgi?channel={ch}",
    },
    "uniview": {
        "label": "Uniview (UNV)",
        "port": 554,
        "paths": ["rtsp://{host}:{port}/unicast/c{ch}/s0/live", "rtsp://{host}:{port}/media/video{ch}"],
    },
    "reolink": {
        "label": "Reolink",
        "port": 554,
        "paths": [
            "rtsp://{host}:{port}/Preview_{ch2}_main",
            "rtsp://{host}:{port}/h264Preview_{ch2}_main",
            "rtsp://{host}:{port}/h265Preview_{ch2}_main",
        ],
    },
    "tapo": {
        "label": "TP-Link Tapo / VIGI",
        "port": 554,
        "paths": ["rtsp://{host}:{port}/stream1"],
    },
    "axis": {
        "label": "Axis",
        "port": 554,
        "paths": ["rtsp://{host}:{port}/axis-media/media.amp", "http://{host}/mjpg/video.mjpg"],
        "snapshot": "http://{host}/axis-cgi/jpg/image.cgi",
    },
    "hanwha": {
        "label": "Hanwha / Samsung Wisenet",
        "port": 554,
        "paths": ["rtsp://{host}:{port}/profile2/media.smp", "rtsp://{host}:{port}/profile1/media.smp"],
    },
    "vivotek": {
        "label": "Vivotek",
        "port": 554,
        "paths": ["rtsp://{host}:{port}/live1s1.sdp"],
    },
    "foscam": {
        "label": "Foscam",
        "port": 88,
        "paths": ["rtsp://{host}:{port}/videoMain"],
    },
    "yoosee": {
        "label": "Yoosee / V380 / Chinese ONVIF cams",
        "port": 554,
        "paths": ["rtsp://{host}:{port}/onvif1", "rtsp://{host}:{port}/live/ch00_0", "rtsp://{host}:{port}/11"],
    },
    "ipwebcam": {
        "label": "Android 'IP Webcam' app (HTTP)",
        "port": 8080,
        "paths": ["http://{host}:{port}/video", "rtsp://{host}:{port}/h264_ulaw.sdp"],
        "snapshot": "http://{host}:{port}/shot.jpg",
    },
    "mjpeg": {
        "label": "HTTP MJPEG (generic)",
        "port": 80,
        "paths": [
            "http://{host}:{port}/video",
            "http://{host}:{port}/mjpg/video.mjpg",
            "http://{host}:{port}/video.cgi",
            "http://{host}:{port}/videostream.cgi",
            "http://{host}:{port}/stream",
        ],
    },
}

# Paths tried by "auto probe" when the brand is unknown (main/high streams first)
COMMON_RTSP_PATHS = [
    "/Streaming/Channels/101",
    "/cam/realmonitor?channel=1&subtype=0",
    "/stream1",
    "/Preview_01_main",
    "/h264Preview_01_main",
    "/unicast/c1/s0/live",
    "/live/ch00_0",
    "/onvif1",
    "/profile2/media.smp",
    "/axis-media/media.amp",
    "/live1s1.sdp",
    "/videoMain",
    "/h264/ch1/main/av_stream",
    "/live/main",
    "/main",
    "/live",
    "/live.sdp",
    "/11",
    "/1",
    "/ch0_0.h264",
    "/stream0",
    "/",
]


def _fmt(template: str, host: str, port: int, ch: int) -> str:
    ch = max(1, int(ch or 1))
    return template.format(host=host, port=port, ch=ch, ch0=ch - 1, ch2=f"{ch:02d}", hik=ch * 100 + 1)


def candidate_urls(brand: str, host: str, port: int | None = None, channel: int = 1) -> list[str]:
    info = BRANDS.get(brand) or BRANDS["generic"]
    port = port or info["port"]
    if brand in ("generic", "onvif"):
        urls = [f"rtsp://{host}:{port}{p}" for p in COMMON_RTSP_PATHS]
    else:
        urls = [_fmt(t, host, port, channel) for t in info["paths"]]
    seen, out = set(), []
    for u in urls:
        if u not in seen:
            seen.add(u)
            out.append(u)
    return out


def default_url(brand: str, host: str, port: int | None = None, channel: int = 1) -> str:
    urls = candidate_urls(brand, host, port, channel)
    return urls[0] if urls else ""


def snapshot_url(brand: str, host: str, port: int | None = None, channel: int = 1) -> str:
    info = BRANDS.get(brand) or {}
    t = info.get("snapshot")
    return _fmt(t, host, port or info.get("port", 80), channel) if t else ""
