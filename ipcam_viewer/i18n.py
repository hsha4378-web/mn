"""UI strings: Kurdish (Sorani) and English."""
from __future__ import annotations

_lang = "ckb"

STRINGS: dict[str, tuple[str, str]] = {
    # key: (Kurdish Sorani, English)
    "app_title": ("بینەری کامیرای IP", "IP Camera Viewer"),
    "cameras": ("کامیراکان", "Cameras"),
    "add": ("زیادکردن", "Add"),
    "edit": ("دەستکاری", "Edit"),
    "remove": ("سڕینەوە", "Remove"),
    "discover": ("دۆزینەوە لە تۆڕ", "Discover"),
    "layout": ("دابەشکردنی شاشە", "Layout"),
    "auto": ("خۆکار", "Auto"),
    "snapshot": ("وێنەگرتن", "Snapshot"),
    "record": ("تۆمارکردن", "Record"),
    "stop_record": ("وەستاندنی تۆمار", "Stop recording"),
    "motion": ("هەستکردن بە جوڵە", "Motion detection"),
    "ptz": ("کۆنترۆڵی PTZ", "PTZ control"),
    "fullscreen": ("پڕ بە شاشە", "Fullscreen"),
    "media_folder": ("فۆڵدەری وێنە و ڤیدیۆ", "Media folder"),
    "choose_media_folder": ("گۆڕینی فۆڵدەری پاشەکەوت", "Change save folder"),
    "language": ("زمان", "Language"),
    "reconnect": ("دووبارە پەیوەندیکردن", "Reconnect"),
    "reset_zoom": ("گەڕانەوەی زووم", "Reset zoom"),
    "maximize": ("گەورەکردن / گەڕانەوە", "Maximize / restore"),
    "overlay": ("پیشاندانی زانیاری", "Show info overlay"),
    "snapshot_all": ("وێنەگرتن لە هەموو", "Snapshot all"),
    "about": ("دەربارە", "About"),
    "import_phone": ("هێنانی کامیراکان لە پاشەکەوتی مۆبایل…", "Import cameras from phone backup…"),
    "import_done": ("{n} کامیرا زیاد کران ({skipped} پێشتر هەبوون).", "{n} cameras added ({skipped} were already here)."),
    "import_failed": ("فایلەکە نەخوێندرایەوە", "The file could not be read"),
    "about_text": (
        "بینەری کامیرای IP\nهەموو جۆرە کامیرایەکی IP دەخوێنێتەوە (RTSP، ONVIF، HTTP/MJPEG، HLS، RTMP)"
        " بە بەرزترین کوالیتی و ڕیسلەیشنی ڕەسەنی کامیرا.",
        "IP Camera Viewer\nReads any IP camera (RTSP, ONVIF, HTTP/MJPEG, HLS, RTMP) at the camera's"
        " native, highest quality and resolution."),
    "no_camera_selected": ("هیچ کامیرایەک هەڵنەبژێردراوە", "No camera selected"),
    "confirm_remove": ("ئەم کامیرایە بسڕدرێتەوە؟", "Remove this camera?"),
    "no_cameras_hint": ("هیچ کامیرایەک نییە. کلیک لە «زیادکردن» یان «دۆزینەوە لە تۆڕ» بکە.",
                        "No cameras yet. Click “Add” or “Discover”."),
    # status
    "connecting": ("پەیوەندی دەکرێت…", "Connecting…"),
    "reconnecting": ("دووبارە پەیوەندی دەکرێت…", "Reconnecting…"),
    "live": ("ڕاستەوخۆ", "Live"),
    "error": ("هەڵە", "Error"),
    "stopped": ("وەستاوە", "Stopped"),
    "saved_snapshot": ("وێنە پاشەکەوت کرا: ", "Snapshot saved: "),
    "record_started": ("تۆمارکردن دەستی پێکرد: ", "Recording started: "),
    "record_stopped": ("تۆمارکردن پاشەکەوت کرا: ", "Recording saved: "),
    "motion_detected": ("جوڵە دۆزرایەوە: ", "Motion detected: "),
    # camera dialog
    "camera": ("کامیرا", "Camera"),
    "name": ("ناو", "Name"),
    "brand": ("جۆر / مارکە", "Brand / type"),
    "host": ("ئایپی / ناونیشان", "IP / host"),
    "port": ("پۆرت", "Port"),
    "port_default": ("بنەڕەت", "default"),
    "channel": ("کەناڵ", "Channel"),
    "username": ("ناوی بەکارهێنەر", "Username"),
    "password": ("وشەی نهێنی", "Password"),
    "show_password": ("پیشاندان", "Show"),
    "url": ("لینکی ستریم", "Stream URL"),
    "url_hint": ("rtsp://… یان http://… یان ژمارەی کامیرای USB (0)", "rtsp://… or http://… or USB camera index (0)"),
    "onvif_port": ("پۆرتی ONVIF", "ONVIF port"),
    "find_best": ("دۆزینەوەی باشترین ستریم (بەرزترین کوالیتی)", "Find best stream (highest quality)"),
    "test": ("تاقیکردنەوە", "Test"),
    "detected_streams": ("ستریمە دۆزراوەکان", "Detected streams"),
    "advanced": ("ڕێکخستنی پێشکەوتوو", "Advanced"),
    "transport": ("ڕێگای گواستنەوەی RTSP", "RTSP transport"),
    "tcp_best": ("TCP (باشترین کوالیتی، بێ لەدەستدانی پاکێت)", "TCP (best quality, no packet loss)"),
    "udp": ("UDP (کەمترین دواکەوتن)", "UDP (lowest latency)"),
    "hw_accel": ("بەکارهێنانی کارتی شاشە بۆ دیکۆد (GPU)", "Hardware (GPU) decoding"),
    "motion_enable": ("هەستکردن بە جوڵە چالاک بێت", "Enable motion detection"),
    "sensitivity": ("هەستیاری", "Sensitivity"),
    "record_on_motion": ("تۆمارکردنی خۆکار کاتی جوڵە", "Auto-record on motion"),
    "working": ("چاوەڕێ بکە…", "Working…"),
    "test_ok": ("پەیوەندی سەرکەوتوو بوو", "Connection OK"),
    "test_fail": ("پەیوەندی سەرنەکەوت", "Connection failed"),
    "need_host": ("تکایە ئایپیی کامیرا بنووسە", "Please enter the camera IP/host"),
    "need_url": ("تکایە لینکی ستریم بنووسە", "Please enter a stream URL"),
    "onvif_found": ("ONVIF: ", "ONVIF: "),
    "none_found": ("هیچ ستریمێک نەدۆزرایەوە. ئایپی، ناو و وشەی نهێنی بپشکنە.",
                   "No stream found. Check IP, username and password."),
    "auth_failed": ("ناوی بەکارهێنەر یان وشەی نهێنی هەڵەیە", "Wrong username or password"),
    "ptz_available": ("PTZ بەردەستە", "PTZ available"),
    # discover dialog
    "onvif_discovery": ("گەڕان بە ONVIF", "ONVIF discovery"),
    "scan_network": ("پشکنینی تۆڕ (پۆرتی RTSP)", "Scan network (RTSP port)"),
    "ip": ("ئایپی", "IP"),
    "model": ("مۆدێل", "Model"),
    "add_selected": ("زیادکردنی هەڵبژێردراو", "Add selected"),
    "searching": ("گەڕان…", "Searching…"),
    "found_n": ("دۆزرایەوە: ", "Found: "),
    "close": ("داخستن", "Close"),
    # ptz
    "zoom_in": ("نزیککردنەوە", "Zoom in"),
    "zoom_out": ("دوورخستنەوە", "Zoom out"),
    "home": ("ماڵەوە", "Home"),
    "speed": ("خێرایی", "Speed"),
    "no_ptz": ("ئەم کامیرایە PTZی ONVIFی نییە. لە دەستکاریدا «دۆزینەوەی باشترین ستریم» دابگرە.",
               "This camera has no ONVIF PTZ. Use “Find best stream” in the camera editor."),
    "ok": ("باشە", "OK"),
    "cancel": ("پاشگەزبوونەوە", "Cancel"),
}


def set_language(lang: str) -> None:
    global _lang
    _lang = lang if lang in ("ckb", "en") else "ckb"


def language() -> str:
    return _lang


def is_rtl() -> bool:
    return _lang == "ckb"


def tr(key: str) -> str:
    pair = STRINGS.get(key)
    if not pair:
        return key
    return pair[0] if _lang == "ckb" else pair[1]
