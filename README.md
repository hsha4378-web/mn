# بینەری کامیرای IP — IP Camera Viewer

> 🆕 لەم ڕیپۆیەدا ئەپێکی تریش هەیە: **[خوێنەری کارتی فەوج ٣](cardreader/README.md)** — خوێندنەوەی کارتی نیشتمانی لە PDF/وێنە/کامێرا و هەناردن بۆ ئێکسڵی وەزارەت.

بەرنامەیەکی کۆمپیوتەرە (Windows / Linux / macOS) و **ئەپی ئەندرۆیدە** ([`android/`](android/README.md)) کە **هەموو جۆرە کامیرایەکی IP** دەخوێنێتەوە و بە **بەرزترین کوالیتی و ڕیسلەیشنی ڕەسەنی کامیرا** پیشانی دەدات.

![screenshot](docs/screenshot.png)

## تایبەتمەندییەکان

| | |
|---|---|
| 📡 **هەموو جۆرەکان** | RTSP، RTSPS، ONVIF، HTTP/MJPEG، HTTP Snapshot (JPEG)، HLS (`.m3u8`)، RTMP، HTTP-TS/FLV، کامیرای USB |
| ⭐ **بەرزترین کوالیتی** | لە ڕێگەی ONVIF لە کامیراکە دەپرسێت و بەرزترین Profile (Main Stream) هەڵدەبژێرێت. ئەگەر ONVIF نەبوو، ڕێڕەوەکانی RTSP تاقی دەکاتەوە و ڕیسلەیشنی ڕاستەقینەی هەر یەکێک دەپێوێت و گەورەترینیان هەڵدەبژێرێت |
| 🎯 **بێ لەدەستدانی کوالیتی** | RTSP بە TCP (هیچ پاکێتێک ون نابێت)، وێنە بە ڕیسلەیشنی ڕەسەن پیشان دەدرێت، H.264 و H.265 هەردووکیان پشتگیری دەکرێن |
| 🔍 **دۆزینەوە لە تۆڕ** | گەڕانی ONVIF (WS-Discovery) و پشکنینی تۆڕ بۆ پۆرتی RTSP (554/8554) |
| 🏷️ **مارکەکان** | Hikvision، Dahua، Uniview، Reolink، TP-Link Tapo، Axis، Hanwha، Vivotek، Foscam، Yoosee/V380، ئەپی IP Webcam ی ئەندرۆید، و هەر کامیرایەکی تر |
| 🖥️ **چەند کامیرا پێکەوە** | دابەشکردنی شاشە (خۆکار، 1×1 تا 5×5)، دوو کلیک بۆ گەورەکردن، پڕ بە شاشە (F11) |
| 🔎 **زوومی دیجیتاڵ** | بە ویلی ماوس تا 10× زووم دەکرێت و بە ڕاکێشان دەجووڵێت. بۆ کامیرای 4K زۆر بەسوودە |
| 📸 **وێنەگرتن** | بە PNG (بێ لەدەستدانی کوالیتی) و بە ڕیسلەیشنی تەواوی کامیرا |
| ⏺️ **تۆمارکردن** | ستریمی H.264/H.265ی کامیراکە **بێ دووبارە ئینکۆدکردن** کۆپی دەکرێت بۆ `.mkv`. کوالیتی ١٠٠٪ وەک خۆیەتی و CPU زۆر کەم بەکاردێت |
| 🚶 **هەستکردن بە جوڵە** | چوارگۆشەی سوور لەسەر شوێنی جوڵەکە دەکێشێت، هەستیاری ڕێکدەخرێت، و تۆمارکردنی خۆکار کاتی جوڵە دەکات |
| 🎮 **کۆنترۆڵی PTZ** | بە ONVIF کامیرا دەسووڕێنیت و زووم دەکەیت |
| 🔁 **پەیوەندیی خۆکار** | ئەگەر پەیوەندی پچڕا، خۆی دووبارە پەیوەندی دەکاتەوە |
| ⚡ **GPU** | دیکۆدکردن بە کارتی شاشە، ئەگەر بەردەست بێت |
| 🌐 **زمان** | کوردی (سۆرانی) و ئینگلیزی |

## دامەزراندن و کارپێکردن

پێویستە **Python 3.10** یان نوێتر دامەزرابێت.

**Windows:** دوو کلیک لە `run.bat` بکە. جاری یەکەم پاکێجەکان خۆکارانە دادەمەزرێن.

**Linux / macOS:**
```bash
./run.sh
```

یان بە دەست:
```bash
pip install -r requirements.txt
python -m ipcam_viewer
```

## چۆن کامیرا زیاد بکەم؟

1. کلیک لە **«دۆزینەوە لە تۆڕ»** بکە. کامیراکانی ناو تۆڕەکەت دەدۆزرێنەوە. یەکێکیان هەڵبژێرە.
   یان کلیک لە **«زیادکردن»** بکە و ئایپیی کامیراکە بنووسە.
2. مارکەی کامیراکە هەڵبژێرە. ئەگەر نایزانیت، **ONVIF** یان **Generic** هەڵبژێرە.
3. ناوی بەکارهێنەر و وشەی نهێنی بنووسە.
4. کلیک لە **«⭐ دۆزینەوەی باشترین ستریم»** بکە. بەرنامەکە بەرزترین کوالیتی دەدۆزێتەوە.
5. **«باشە»** دابگرە.

دەتوانیت ڕاستەوخۆ لینکیش بنووسیت، بۆ نموونە:

```
rtsp://192.168.1.64:554/Streaming/Channels/101                 (Hikvision - Main stream)
rtsp://192.168.1.108:554/cam/realmonitor?channel=1&subtype=0   (Dahua - Main stream)
http://192.168.1.20:8080/video                                 (MJPEG)
http://192.168.1.30/snapshot.jpg                               (Snapshot)
0                                                              (USB webcam)
```

## کورتەڕێگاکانی تەختەکلیل

| کلیل | کار |
|---|---|
| `Ctrl+N` | زیادکردنی کامیرا |
| `Ctrl+D` | دۆزینەوە لە تۆڕ |
| `Ctrl+S` | وێنەگرتن |
| `Ctrl+R` | تۆمارکردن / وەستاندن |
| `Ctrl+M` | هەستکردن بە جوڵە |
| `Ctrl+P` | کۆنترۆڵی PTZ |
| `F11` / `Esc` | پڕ بە شاشە |
| دوو کلیک | گەورەکردنی یەک کامیرا |
| ویلی ماوس | زوومی دیجیتاڵ |
| کلیکی ڕاست | لیستی کردارەکان |

وێنە و ڤیدیۆکان لە فۆڵدەری `~/IPCamViewer/<ناوی کامیرا>/` پاشەکەوت دەکرێن. ڕێکخستنەکان لە `~/.ipcam_viewer/config.json` هەڵدەگیرێن. ئەم فایلە وشەی نهێنیی کامیراکانی تێدایە، بۆیە هاوبەشی پێمەکە.

---

## English

A desktop viewer for **any IP camera** (RTSP/RTSPS, ONVIF, HTTP MJPEG, JPEG snapshot, HLS, RTMP, HTTP-TS/FLV, USB) that always shows the camera's **native, highest-quality stream**.

- **Best stream detection:** asks the camera over ONVIF for its highest-resolution profile. Without ONVIF, it probes brand-specific and common RTSP paths (fast RTSP `DESCRIBE` with Basic/Digest auth), measures the real resolution of each working stream and picks the largest.
- **No quality loss:** RTSP over TCP and native-resolution rendering with smooth scaling. Snapshots are lossless PNG. Recordings are a bit-exact **stream copy** into `.mkv` through ffmpeg (system ffmpeg, or the one bundled by `imageio-ffmpeg`), so there is no re-encoding. MJPEG and snapshot sources are recorded as quality-95 MJPEG `.avi`.
- Multi-camera grid, fullscreen, digital zoom/pan, motion detection with boxes and auto-record, ONVIF PTZ, auto-reconnect, GPU decoding, LAN discovery, and a Kurdish (Sorani) / English UI.

Run it with `pip install -r requirements.txt && python -m ipcam_viewer`.

### Project layout

```
ipcam_viewer/
  sources.py      readers: FFmpeg (RTSP/RTMP/HLS...), MJPEG, Snapshot, USB device
  worker.py       per-camera thread: reconnect, motion detection, recording, snapshots
  onvif.py        dependency-free ONVIF client: discovery, profiles, best stream, PTZ
  rtsp_probe.py   RTSP DESCRIBE probe, stream ranking, LAN port scan
  brands.py       main-stream URL templates for common brands
  config.py       JSON storage
  i18n.py         Kurdish / English strings
  gui/            PySide6 UI (main window, video tile, dialogs)
```
