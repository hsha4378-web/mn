# بینەری کامیرای IP — ئەپی ئەندرۆید

ئەپێکی ئەندرۆیدە کە **هەموو جۆرە کامیرایەکی IP** دەخوێنێتەوە و بە **بەرزترین کوالیتی و ڕیسلەیشنی ڕەسەنی کامیرا** پیشانی دەدات. ئەندرۆیدی 9 یان نوێتری پێویستە.

## دامەزراندن لەسەر مۆبایل

1. فایلی `ipcam-viewer-arm64.apk` بنێرە بۆ مۆبایلەکەت. ئەمە بۆ زۆربەی مۆبایلە نوێکانە. بۆ مۆبایلی زۆر کۆن، `armeabi-v7a` بەکاربهێنە. ئەگەر دڵنیا نیت، `universal` بەکاربهێنە، کە لەسەر هەموو مۆبایلێک کار دەکات بەڵام قەبارەی گەورەترە.
2. فایلەکە بکەرەوە. ئەگەر ئەندرۆید پرسیاری کرد، ڕێگە بدە بە **«دامەزراندن لە سەرچاوەی نەناسراو»** (Install unknown apps).
3. ئەپەکە بکەرەوە. خۆکارانە تۆڕەکە دەپشکنێت و کامیراکان دەدۆزێتەوە. تۆ تەنها **یوسەر و پاسۆرد** دەنووسیت و «زیادکردنی کامیراکان» دادەگریت. ئەگەر کامیرایەک پاسۆردێکی جیاوازی هەبوو، دەستی لەسەر دابگرە.

> مۆبایلەکەت دەبێت بە هەمان Wi-Fi ی کامیراکانەوە بەسترابێت. ئەگەر لە دەرەوەی ماڵ سەیری دەکەیت، دەبێت Port Forwarding یان VPN ت هەبێت.

## تایبەتمەندییەکان

| | |
|---|---|
| 📡 **هەموو جۆرەکان** | RTSP، ONVIF، HTTP/MJPEG، وێنەی JPEG، HLS، RTMP. پشت بە libVLC دەبەستێت |
| ⭐ **بەرزترین کوالیتی** | دوگمەی «دۆزینەوەی باشترین ستریم» لە ڕێگەی ONVIF لە کامیراکە دەپرسێت. ئەگەر ONVIF نەبوو، ڕێڕەوەکانی RTSP تاقی دەکاتەوە و ڕیسلەیشنی ڕاستەقینەی هەر ستریمێک لە SPS ی H.264/H.265 دەخوێنێتەوە، پاشان گەورەترینیان هەڵدەبژێرێت |
| 🎯 **کوالیتی** | RTSP بە TCP، دیکۆدکردنی H.264 و H.265 بە GPU، و هیچ فرەیمێک فڕێ نادرێت |
| 🔍 **دۆزینەوەی خۆکار** | ئەپەکە خۆی Wi-Fi ـەکە دەپشکنێت (ONVIF و پۆرتەکانی 554، 8554، 37777، 34567، 8899، 2020، 9000). تۆ تەنها یوسەر و پاسۆرد دەنووسیت، و هەموو کامیراکان بە باشترین ستریمیانەوە زیاد دەکرێن |
| 🖥️ **چەند کامیرا** | هەموو کامیراکان پێکەوە لە یەک شاشەدا (خۆکار، یان 1 تا 4 لە هەر ڕیزێک) |
| 🔎 **زوومی دیجیتاڵ** | بە دوو پەنجە تا 10×، و دوو جار لێدان بۆ زووم |
| 📸 **وێنەگرتن** | بە PNG و ڕیسلەیشنی تەواو، دەچێتە گەلەری: `Pictures/IPCamViewer` |
| ⏺️ **تۆمارکردن** | ستریمی کامیراکە بێ دووبارە ئینکۆدکردن کۆپی دەکرێت، بۆیە کوالیتی ١٠٠٪ وەک خۆیەتی. دەچێتە `Movies/IPCamViewer` |
| 🚶 **هەستکردن بە جوڵە** | چوارچێوەی سوور لە دەوری ڤیدیۆکە، و تۆمارکردنی خۆکار کاتی جوڵە |
| 🎮 **PTZ** | دوگمەی PTZ دابگرە، پاشان پەنجە لە هەر شوێنێکی وێنەکە دابنێ و ڕایبکێشە: کامیراکە بەو لایەدا دەسووڕێت (هەتا دوورتر ڕابکێشیت خێراترە). بە دوو پەنجە زووم دەکات. لە خوارەوە دوگمەی بچووک هەیە بۆ زووم، Home، ⇄ پێچەوانەی چەپ/ڕاست و ⇅ پێچەوانەی سەر/خوار |
| ℹ️ **زانیاری ستریم** | لە سەرەوە بە بچووکی ڕیسلەیشن، fps ی ڕاستەقینە، کۆدێک و خێرایی داتا (Mbps) پیشان دەدرێت |
| 🤖 **ناسینەوەی زیرەک (AI)** | دوگمەی AI لە پڕ بە شاشە (یان پەنجە ڕاگرتن لەسەر کامیرا ← «ناسینەوەی زیرەک»): مرۆڤ و ئۆتۆمبێل و پاس و بارهەڵگر و ماتۆڕ دەدۆزێتەوە و چوارگۆشەیان لەسەر دەکێشێت. هەر یەکێک **یەک جار** تۆمار دەکرێت لەگەڵ وێنەکەی |
| 🔢 **خوێندنەوەی ژمارەی ئۆتۆمبێل** | ژمارەکە لەسەر مۆبایل دەخوێندرێتەوە (بێ ئینتەرنێت) و ڕەنگی ئۆتۆمبێلەکەش دەناسرێتەوە. هیچ API یان خزمەتگوزارییەکی ئۆنلاین بەکارناهێنرێت. لە «دۆزراوەکان» بە ژمارە دەگەڕێیت |
| 🔔 **ئاگادارکردنەوە** | لە «ئاگادارکردنەوەکان» هەڵیبژێرە: کاتێک کەسێک یان ئۆتۆمبێلێک دەبینرێت، یان کامیرایەک یەک خولەک دەپچڕێت. دەتوانیت تەنها بۆ شەو یان بۆ کاتژمێرانێکی دیاریکراو هەڵیبکەیت. کاتێک ئەپەکە کراوەیە و کامیراکان پیشان دەدات کار دەکات |
| ⛔ **لیستی ڕەش و سپی** | «لیستی ژمارەکان»: ژمارەی لیستی ڕەش هەر کاتێک ببینرێت ئاگادارت دەکاتەوە. ئۆتۆمبێلی لیستی سپی (خێزان، کارمەند) تۆمار ناکرێت. لە «دۆزراوەکان» دەتوانیت ژمارەیەک ڕاستەوخۆ زیاد بکەیت |
| 💾 **پاشەکەوت و گەڕاندنەوە** | هەموو کامیراکان و لیستی ژمارەکان و ڕێکخستنەکان لە یەک فایلی JSON پاشەکەوت دەکرێن و لە مۆبایلێکی تر دەگەڕێندرێنەوە. فایلەکە پاسۆردی کامیراکانی تێدایە، بە پارێزراوی دایبنێ |
| 🔒 **قوفڵی PIN** | PIN ی ٤ تا ٨ ژمارە، یان پەنجەمۆر، پێش پیشاندانی کامیراکان. دوای ٣٠ چرکە لە دەرەوەی ئەپ دووبارە دەپرسێت |
| 📼 **NVR / DVR** | کاتێک ئامێرێکی چەند چەناڵی (NVR/DVR) زیاد دەکەیت، هەموو چەناڵەکانی خۆکارانە دەدۆزرێنەوە و هەر چەناڵێک وەک کامیرایەکی جیا زیاد دەکرێت. بە دەستیش دەتوانیت ژمارەی چەناڵ بنووسیت |
| 🗂️ **گروپ** | کامیراکانی هەر ئایپییەک (کامیرا یان NVR) خۆکارانە لە گروپێکی جیادان و لە سەرەوە تابێکیان هەیە. تەنها کامیراکانی گروپە کراوەکە کار دەکەن. پەنجە لەسەر تاب ڕابگرە بۆ گۆڕینی ناو یان سڕینەوەی تەواوی گروپەکە؛ پەنجە لەسەر کامیرا ڕابگرە ← «گواستنەوە بۆ گروپ» |
| 🔐 **پاسۆرد و قوفڵبوون** | ئەپەکە پاسۆردی هەڵە زیاتر لە دوو جار تاقی ناکاتەوە، بۆ ئەوەی هایکڤیژن چوونەژوورەوە قوفڵ نەکات. ئەگەر تەنها ONVIF ڕەتی کردەوە (لە هایکڤیژن ONVIF یوسەری جیای هەیە)، ئەپەکە بە RTSP بەردەوام دەبێت و ڕێنمایی دەدات |
| 🏷️ **پرۆتۆکۆڵی هایکڤیژن (ISAPI)** | بۆ هایکڤیژن، ئەپەکە بە پرۆتۆکۆڵی خۆی پرسیار دەکات: یەک هەوڵ بەسە بۆ زانینی ئەوەی پاسۆرد ڕاستە، هەڵەیە (و چەند هەوڵ ماوە)، قوفڵە (و چەند خولەکی ماوە)، یان کامیراکە Activate نەکراوە. چەناڵەکان و ڕیسلەیشنەکانیان و پۆرتی RTSP ڕاستەوخۆ لە کامیراکەوە دەخوێندرێنەوە |
| ⌨️ **کیبۆردی کوردی** | ژمارەی کوردی/عەرەبی (١٢٣) لە یوسەر و پاسۆرددا خۆکارانە دەکرێن بە 123 و نیشانە نادیارەکانی ئاراستە لادەبرێن |
| 📶 **کوالیتیی کامیرا** | دوگمەی ⓘ ڕیسلەیشنی ئێستا و هەموو پرۆفایلەکان و بەرزترین ڕیسلەیشنی کامیراکە پیشان دەدات. «کامیراکە بکە بە بەرزترین کوالیتی» Main Stream ی کامیراکە لە ڕێگەی ONVIF دەکات بە بەرزترین ڕیسلەیشن (بۆ نموونە ٥ مێگاپێکسڵ) |
| 🏠 **کردنەوەی ڕاستەوخۆ** | دوگمەی 🏠 لە پڕ بە شاشە (یان پەنجە ڕاگرتن لەسەر کامیرا ← «ئەم کامیرایە لە کاتی کردنەوەی ئەپەکە بکەرەوە»): ئەپەکە ڕاستەوخۆ ئەو کامیرایە دەکاتەوە |
| 🔊 **دەنگ** | لە شاشەی تەواودا دەنگ دادەگیرسێت یان دەکوژێتەوە |
| 🔁 **پەیوەندیی خۆکار** | ئەگەر Wi-Fi یان کامیرا پچڕا، خۆی دووبارە پەیوەندی دەکاتەوە |
| 🌐 **زمان** | کوردی (سۆرانی) و ئینگلیزی |

## دروستکردنی APK

```bash
cd android
./gradlew assembleRelease          # APK ـەکان لە app/build/outputs/apk/release/
./gradlew testDebugUnitTest        # تاقیکردنەوەکان
```

پێویستە Android SDK (API 36) و JDK 17 دامەزرابن. یان پرۆژەکە لە **Android Studio** بکەرەوە.
لەسەر GitHub، workflow ی `.github/workflows/android.yml` بە شێوەیەکی خۆکار APK دروست دەکات (بڕوانە Actions → Artifacts).

## English

An Android app (Kotlin, libVLC) that plays any IP camera (RTSP, ONVIF, HTTP MJPEG, JPEG snapshot, HLS, RTMP) at its native, highest quality.

- **Best stream:** ONVIF profiles are sorted by resolution. Without ONVIF, brand and common RTSP paths are probed with `DESCRIBE` (Basic/Digest auth), and the real resolution is read from the H.264/H.265 SPS in the SDP.
- **Quality:** RTSP over TCP, hardware H.264/H.265 decoding, and no frame dropping. Recording is a stream copy through `MediaPlayer.record()`, so there is no re-encoding. Snapshots are full-resolution PNG taken from the TextureView.
- **Other features:** multi-camera grid, pinch zoom, motion detection with auto-record, touch PTZ (drag anywhere on the video, two fingers = optical zoom, per-camera reverse pan/tilt), a live resolution/fps/bitrate line, on-device AI (MediaPipe EfficientDet-Lite0 for people and vehicles, ML Kit OCR for number plates, vehicle colour) with a searchable detections log (everything on the phone, no online service), phone notifications (people, vehicles, black-list plates, camera offline, with quiet hours), plate black and white lists, backup and restore to a JSON file, a PIN or fingerprint lock, "set camera to maximum quality" over ONVIF (SetVideoEncoderConfiguration), a startup camera, auto-reconnect with a stall watchdog, LAN discovery, and a Kurdish/English UI.

| Path | Contents |
|---|---|
| `data/` | camera model, JSON store, brand URL templates |
| `net/` | HTTP Basic/Digest, ONVIF client + WS-Discovery, RTSP probe, SPS parser, stream finder, LAN scan |
| `player/` | `CameraView` (libVLC / JPEG polling, reconnect, record, snapshot, motion, zoom), gallery saver |
| `ui/` | main grid, full-screen player, camera editor, discovery |

Tests: `ParsersTest` covers SPS/SDP parsing, Digest auth and brand URLs. `LiveCameraTest` runs against real RTSP/ONVIF servers when `IPCAM_LIVE_TEST=1`.

## Updates (the app updates itself)

From version 2.1.0 the app reads `android/updates/latest.txt` on the branch `claude/eager-curie-j6dmtv`
at start (at most every 6 hours) and from the menu (“Check for updates”). When it names a newer
`code`, the app downloads the APK for the phone's CPU from `android/download/` and opens the phone's
install page. An update installs over the app (cameras and settings stay) only when it is signed with
the same key as the installed app: `signing/ipcam.keystore`, kept out of git because the repository is public.

To publish: put the key at `android/signing/ipcam.keystore`, raise `versionCode` / `versionName` in
`app/build.gradle.kts`, run `./publish.sh "note" "note"`, then commit `download/` and `updates/latest.txt` and push.
