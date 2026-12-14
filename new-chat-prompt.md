Build an Android IP-camera viewer app. Kotlin, minSdk 28, Material3, libVLC 3.7.8 for video, MediaPipe (object detection) + ML Kit (text recognition) for on-device AI. UI languages: Kurdish Sorani (default, RTL) and English; every string goes in both values/ and values-b+ckb/. Dark design: bg #080C12, surface #0F1520, accent cyan #00C8F0, text #DDE5F0, 1dp borders #22FFFFFF, no elevation.

## How to work (saves credits; follow strictly)
- Do not ask questions. Decide and go. No long explanations, no plans, no summaries: after each phase reply with at most 3 short lines in Kurdish Sorani.
- Write whole files in one call; do not re-read files you just wrote; do not re-run builds that already passed.
- One build per phase (`assembleDebug`). Unit tests only for pure parsing/logic (Digest, URL building, plate matching, hour windows). No emulator screenshots unless I ask.
- Register every Activity, Service and Receiver in AndroidManifest and add every string to both languages BEFORE building; this was the most common build/crash cause.
- Phases: do 1-2 now, then stop and wait for "continue".

## Phase 1: cameras and viewing
1. Add/edit camera: name, brand, host, port, user, password, channel, main + sub stream URL (grid tiles use sub stream, full screen uses main), TCP/UDP, hardware decoding, group. Brand list with RTSP templates: Hikvision, Dahua, Xiongmai/iCSee/XMEye, ONVIF, Reolink, TP-Link, Axis, Uniview, generic.
2. "Find best stream": tries RTSP paths (about 22) with the login, 6 at a time, picks the highest resolution, also the sub stream and the channel typed by the user.
3. Grid of live tiles: columns auto/1-4, tab per group (default one group per IP address, custom groups, delete a whole group). Tile overlay: name, resolution, fps, codec, bitrate. Reconnect with backoff; if video is black, switch to software decoding; show the real reason on the tile (port closed, 401, 404, no data, black picture) and a diagnostics dialog (copy/send).
4. Full-screen player: snapshot, record, sound, pinch zoom + reset, stream info, "open this camera on start", motion detection (sensitivity, record on motion).
5. PTZ over ONVIF: drag anywhere on the video to pan/tilt, zoom in/out/home, invert left-right and up-down. Button "set camera to max quality".
6. Language switch, overlay on/off, screen stays on.

## Phase 2: automatic setup and network
1. Auto setup: scan the LAN (ONVIF WS-Discovery + port scan), find streams with the typed login, add found cameras. NVR/DVR: add every channel as its own camera (ONVIF, else RTSP).
2. Hikvision (ISAPI): /ISAPI/Security/userCheck gives the real reason (wrong password with attempts left, locked with minutes left, not activated); read model, channels, resolutions, RTSP port. If RTSP stays black, show ISAPI snapshots; offer switching the channel to H.264.
3. Network scan of all devices: IP, web page title, open ports. Buttons: open in Chrome, open in-app (WebView, asks user/password, reuses a saved camera's login), copy IP, add as camera. Fast: check about 8 common ports first with 256 parallel connections on its own thread pool; other ports and page titles only for found devices.
4. Never lock cameras: at most 2 wrong-password tries on Hikvision/Dahua, stop on first 401 from ISAPI/ONVIF, show how many tries are left.
5. Clean typed credentials: Kurdish/Arabic digits to 0-9, remove invisible characters, trim.
6. Show exact codes per attempt (ISAPI 401 · RTSP 401 …) with passwords masked (`password=***`).

## Phase 3: AI
1. On-device person + vehicle detection once per second on a 640 px frame, one shared AI thread; full-resolution frame only for new objects. Boxes drawn on the video (people yellow, vehicles cyan).
2. Plate reading on the phone only (no internet). Vehicle colour from the car body. One event per object: picture, camera, time; the same plate within 30 min updates the earlier event.
3. Detections screen: list with thumbnails, filters (all/vehicles/plates/people), search by plate (tolerant matching), smart search by camera, colour, day, hours.
4. Plate lists: black list (alarm when seen) and white list (family cars: not logged, no alert); per-plate report (times seen, days, first/last, cameras).
5. AI zones: draw rectangles on the video; only objects whose feet/wheels are inside count.
6. Statistics: bar chart of people vs vehicles per hour/day for today/7/30 days, per camera, plus top plates.

## Phase 4: alerts, remote, extras
1. Notifications: person, vehicle (with plate if read), black-list plate (always), camera offline after 60 s / back online; hour window (supports past midnight); at most 1 alert per camera per minute; Android 13 notification permission.
2. Background monitor (foreground service, specialUse): chosen cameras are watched with the app closed by fetching a JPEG every ~3 s; online check every 30 s; restart after boot; skip cameras that an open player already analyses; battery-optimisation hint.
3. Remote address per camera (DDNS/public IP/VPN, own ports): use the inside address if it answers, else the outside one; re-check when the network changes.
4. DVR/NVR playback (Hikvision ISAPI search): day picker, timeline of recordings, buttons -5 min/-30 s/+30 s/+5 min, timeline zoom.
5. Two-way audio (Hikvision ISAPI) with microphone permission.
6. Home-screen widget: picture of a chosen camera, refresh every 30 min and by button.
7. Backup/restore JSON: cameras (with logins), plate lists, settings; merge or replace; the PIN is never included.
8. App lock: PIN (and biometrics if available), asked on start and after time in the background.
9. Wall/TV mode: Leanback launcher, full-screen grid without bars, groups rotate every 10/20/30/60 s, back leaves it; starts as a wall on Android TV.

## Known pitfalls (avoid repeating)
- Some cameras (Xiongmai/iCSee, cheap ONVIF) bind the Digest nonce to the TCP connection: answer the challenge on the SAME connection. They also accept one connection at a time: close every HTTP connection after use, never send ISAPI requests to ONVIF-only ports (8899, 2020), retry a timed-out ONVIF call once.
- Their 401 does not mean a wrong password: for such cameras try every RTSP path. Xiongmai also accepts `rtsp://host:554/user=U&password=P&channel=1&stream=0.sdp?`; port 34567 = XMEye.
- Digest: when the camera offers both SHA-256 and MD5, answer with the algorithm you named.
- Count RTSP bytes at the demuxer, not the socket, or bitrate and "no data" are wrong.
- Never show or log passwords.

## Last, only when I ask
A desktop app (Python, PySide6, libVLC) with the same grid, groups, ONVIF PTZ, and an import of the phone's backup file.
