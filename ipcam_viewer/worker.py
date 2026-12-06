"""Per-camera background worker: connect, read, auto-reconnect, motion, recording, snapshots."""
from __future__ import annotations

import re
import shutil
import subprocess
import sys
import threading
import time
from datetime import datetime
from pathlib import Path
from typing import Callable

import cv2
import numpy as np

from .config import Camera
from .sources import BaseReader, inject_credentials, is_ffmpeg_url, open_source, split_credentials

def _find_ffmpeg() -> str | None:
    """System ffmpeg, else the binary bundled with the imageio-ffmpeg package."""
    exe = shutil.which("ffmpeg")
    if exe:
        return exe
    try:
        import imageio_ffmpeg
        return imageio_ffmpeg.get_ffmpeg_exe()
    except Exception:
        return None


FFMPEG = _find_ffmpeg()
MOTION_HOLD_SECONDS = 10


def _safe_name(name: str) -> str:
    return re.sub(r'[\\/:*?"<>|\s]+', "_", name).strip("_") or "camera"


class MotionDetector:
    def __init__(self):
        self.reset()

    def reset(self):
        self.bg = cv2.createBackgroundSubtractorMOG2(history=300, varThreshold=25, detectShadows=False)
        self.frames = 0
        self.boxes: list[tuple[int, int, int, int]] = []

    def process(self, frame: np.ndarray, sensitivity: int) -> bool:
        h, w = frame.shape[:2]
        scale = 320.0 / w if w > 320 else 1.0
        small = cv2.resize(frame, (max(1, int(w * scale)), max(1, int(h * scale))), interpolation=cv2.INTER_AREA)
        gray = cv2.GaussianBlur(cv2.cvtColor(small, cv2.COLOR_BGR2GRAY), (5, 5), 0)
        mask = self.bg.apply(gray)
        self.frames += 1
        if self.frames < 30:  # learning background
            self.boxes = []
            return False
        mask = cv2.morphologyEx(mask, cv2.MORPH_OPEN, np.ones((3, 3), np.uint8))
        mask = cv2.dilate(mask, None, iterations=2)
        ratio = cv2.countNonZero(mask) / float(mask.size)
        sensitivity = min(100, max(1, sensitivity))
        threshold = 0.0003 + 0.015 * ((100 - sensitivity) / 99.0) ** 2  # fraction of changed pixels
        moving = ratio >= threshold
        boxes = []
        if moving:
            contours, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
            min_area = mask.size * threshold / 4
            for c in contours:
                if cv2.contourArea(c) >= min_area:
                    x, y, bw, bh = cv2.boundingRect(c)
                    boxes.append((int(x / scale), int(y / scale), int(bw / scale), int(bh / scale)))
        self.boxes = boxes
        return moving and bool(boxes)


class Recorder:
    """Records at the ORIGINAL quality.

    * FFmpeg-compatible streams (RTSP/RTMP/HLS...): a separate ffmpeg process copies the
      camera's own H.264/H.265 bitstream into .mkv -> zero quality loss, almost no CPU.
    * Other sources (MJPEG, snapshots, or no ffmpeg installed): frames are stored as
      high quality (95) Motion-JPEG .avi at full resolution.
    """

    def __init__(self, base: Path, source_url: str, user: str, password: str, transport: str,
                 fps: float, size: tuple[int, int]):
        self.proc: subprocess.Popen | None = None
        self.writer: cv2.VideoWriter | None = None
        self._lock = threading.Lock()
        self.started = time.time()
        base.parent.mkdir(parents=True, exist_ok=True)
        if FFMPEG and is_ffmpeg_url(source_url):
            self.path = base.with_suffix(".mkv")
            url = inject_credentials(split_credentials(source_url)[0], user, password)
            cmd = [FFMPEG, "-hide_banner", "-loglevel", "error", "-y"]
            if url.lower().startswith(("rtsp://", "rtsps://")) and transport in ("tcp", "udp"):
                cmd += ["-rtsp_transport", transport]
            cmd += ["-fflags", "+genpts", "-i", url, "-map", "0:v", "-map", "0:a?", "-c", "copy",
                    "-f", "matroska", str(self.path)]
            flags = subprocess.CREATE_NO_WINDOW if sys.platform == "win32" else 0
            self.proc = subprocess.Popen(cmd, stdin=subprocess.PIPE, stdout=subprocess.DEVNULL,
                                         stderr=subprocess.DEVNULL, creationflags=flags)
        else:
            self.path = base.with_suffix(".avi")
            fps = fps if 1 <= fps <= 120 else 15.0
            self.size = size
            self.writer = cv2.VideoWriter(str(self.path), cv2.VideoWriter_fourcc(*"MJPG"), fps, size)
            if not self.writer.isOpened():
                raise RuntimeError("cannot create video file")
            self.writer.set(cv2.VIDEOWRITER_PROP_QUALITY, 95)

    @property
    def uses_frames(self) -> bool:
        return self.writer is not None

    def write(self, frame: np.ndarray) -> None:
        with self._lock:
            if self.writer is not None:
                if frame.shape[1] != self.size[0] or frame.shape[0] != self.size[1]:
                    frame = cv2.resize(frame, self.size)  # camera changed resolution mid-recording
                self.writer.write(frame)

    def alive(self) -> bool:
        return self.writer is not None or (self.proc is not None and self.proc.poll() is None)

    def stop(self) -> None:
        with self._lock:
            if self.writer is not None:
                self.writer.release()
                self.writer = None
        if self.proc is not None:
            try:
                if self.proc.poll() is None:
                    self.proc.stdin.write(b"q")
                    self.proc.stdin.flush()
                self.proc.wait(timeout=8)
            except Exception:
                self.proc.terminate()
                try:
                    self.proc.wait(timeout=3)
                except subprocess.TimeoutExpired:
                    self.proc.kill()
            self.proc = None


class CameraWorker(threading.Thread):
    """Reads one camera in the background. The GUI polls `get_frame()`."""

    def __init__(self, cam: Camera, media_dir: str | Path,
                 on_event: Callable[[str, str, str], None] | None = None):
        super().__init__(daemon=True, name=f"cam-{cam.name}")
        self.cam = cam
        self.media_dir = Path(media_dir)
        self.on_event = on_event or (lambda *a: None)
        self._stop_evt = threading.Event()
        self._lock = threading.Lock()
        self._frame: np.ndarray | None = None
        self.frame_id = 0
        self.status = "connecting"   # connecting | live | reconnecting | error | stopped
        self.error = ""
        self.width = self.height = 0
        self.fps = 0.0
        self.codec = ""
        self.kind = ""
        self.hw_active = False
        self.motion = False
        self.motion_boxes: list = []
        self._last_motion = 0.0
        self._detector = MotionDetector()
        self.recorder: Recorder | None = None
        self._auto_recording = False
        self._reader: BaseReader | None = None

    # ------------------------------------------------------------------ public API (any thread)
    def get_frame(self) -> tuple[int, np.ndarray | None]:
        with self._lock:
            return self.frame_id, self._frame

    def stop(self) -> None:
        self._stop_evt.set()

    @property
    def recording(self) -> bool:
        return self.recorder is not None

    def _media_base(self, prefix: str) -> Path:
        stamp = datetime.now().strftime("%Y%m%d_%H%M%S")
        return self.media_dir / _safe_name(self.cam.name) / f"{prefix}_{stamp}"

    def snapshot(self) -> Path | None:
        _, frame = self.get_frame()
        if frame is None:
            return None
        path = self._media_base("snapshot").with_suffix(".png")  # PNG = lossless, full resolution
        path.parent.mkdir(parents=True, exist_ok=True)
        ok, buf = cv2.imencode(".png", frame)
        if not ok:
            return None
        path.write_bytes(buf.tobytes())  # works with non-ASCII paths on Windows too
        self.on_event(self.cam.id, "snapshot", str(path))
        return path

    def start_recording(self, auto: bool = False) -> Path | None:
        if self.recorder is not None:
            return self.recorder.path
        if not self.width:
            return None
        try:
            self.recorder = Recorder(self._media_base("motion" if auto else "record"), self.cam.url,
                                     self.cam.username, self.cam.password, self.cam.transport,
                                     self.fps or 15.0, (self.width, self.height))
        except Exception as e:
            self.on_event(self.cam.id, "error", f"record: {e}")
            return None
        self._auto_recording = auto
        self.on_event(self.cam.id, "record_start", str(self.recorder.path))
        return self.recorder.path

    def stop_recording(self) -> None:
        rec, self.recorder = self.recorder, None
        if rec is None:
            return
        self._auto_recording = False

        def finish():  # ffmpeg may need a few seconds to close the file: don't block the caller
            rec.stop()
            self.on_event(self.cam.id, "record_stop", str(rec.path))

        threading.Thread(target=finish, daemon=False).start()

    # ------------------------------------------------------------------ thread body
    def run(self) -> None:
        backoff = 1.0
        while not self._stop_evt.is_set():
            self.status = "connecting" if self.frame_id == 0 else "reconnecting"
            try:
                reader = open_source(self.cam.url, self.cam.username, self.cam.password,
                                     self.cam.transport, self.cam.hw_accel)
            except Exception as e:
                self.status, self.error = "error", str(e) or e.__class__.__name__
                self._stop_evt.wait(backoff)
                backoff = min(backoff * 2, 15.0)
                continue
            self._reader = reader
            self.kind, self.codec = reader.kind, reader.codec
            self.hw_active = getattr(reader, "hw_active", False)
            self.width, self.height = reader.width, reader.height
            self.error = ""
            self._read_loop(reader)
            reader.close()
            self._reader = None
            if not self._stop_evt.is_set():
                backoff = 1.0
                self._stop_evt.wait(1.0)
        self.stop_recording()
        self.status = "stopped"

    def _read_loop(self, reader: BaseReader) -> None:
        fails, count, t0 = 0, 0, time.monotonic()
        while not self._stop_evt.is_set():
            frame = reader.read()
            if frame is None:
                fails += 1
                if fails >= 3:
                    self.error = "stream lost"
                    return
                continue
            fails = 0
            self.status = "live"
            self.height, self.width = frame.shape[:2]
            with self._lock:
                self._frame = frame
                self.frame_id += 1
            count += 1
            now = time.monotonic()
            if now - t0 >= 1.0:
                self.fps = count / (now - t0)
                count, t0 = 0, now
            self._handle_motion(frame, now)
            rec = self.recorder
            if rec is not None:
                if rec.uses_frames:
                    rec.write(frame)
                elif not rec.alive():
                    self.stop_recording()

    def _handle_motion(self, frame: np.ndarray, now: float) -> None:
        if not self.cam.motion_enabled:
            if self.motion or self.motion_boxes:
                self.motion, self.motion_boxes = False, []
                self._detector.reset()
            return
        moving = self._detector.process(frame, self.cam.motion_sensitivity)
        self.motion_boxes = self._detector.boxes
        if moving:
            if not self.motion:
                self.on_event(self.cam.id, "motion", "")
            self._last_motion = now
            if self.cam.record_on_motion and self.recorder is None:
                self.start_recording(auto=True)
        self.motion = moving or (now - self._last_motion < 1.5)
        if self._auto_recording and now - self._last_motion > MOTION_HOLD_SECONDS:
            self.stop_recording()
