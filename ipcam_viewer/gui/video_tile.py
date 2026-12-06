"""Widget that paints one camera at full quality, with digital zoom/pan and an info overlay."""
from __future__ import annotations

from PySide6.QtCore import QPointF, QRectF, Qt, Signal
from PySide6.QtGui import QColor, QFont, QImage, QPainter, QPen
from PySide6.QtWidgets import QSizePolicy, QWidget

from ..i18n import tr
from ..worker import CameraWorker

MAX_ZOOM = 10.0


class VideoTile(QWidget):
    clicked = Signal(object)
    double_clicked = Signal(object)
    context_requested = Signal(object, object)   # tile, global pos

    def __init__(self, worker: CameraWorker, parent=None):
        super().__init__(parent)
        self.worker = worker
        self.image: QImage | None = None
        self._arr = None
        self._last_id = -1
        self.zoom = 1.0
        self.cx = self.cy = 0.5          # zoom centre, normalised image coords
        self._drag: QPointF | None = None
        self.selected = False
        self.show_overlay = True
        self.setSizePolicy(QSizePolicy.Expanding, QSizePolicy.Expanding)
        self.setMinimumSize(160, 90)
        self.setMouseTracking(False)
        self.setAttribute(Qt.WA_OpaquePaintEvent)
        self.setLayoutDirection(Qt.LeftToRight)  # technical overlay text (1920×1080 25 fps) stays readable in RTL

    # ---------------------------------------------------------------- frames
    def refresh(self) -> None:
        fid, frame = self.worker.get_frame()
        if frame is not None and fid != self._last_id:
            self._last_id = fid
            h, w = frame.shape[:2]
            self._arr = frame  # keep buffer alive while the QImage uses it
            self.image = QImage(frame.data, w, h, frame.strides[0], QImage.Format_BGR888)
            self.update()
        elif frame is None or self.worker.status != "live":
            self.update()  # status text / reconnect indicator

    # ---------------------------------------------------------------- geometry
    def _source_rect(self) -> QRectF:
        w, h = self.image.width(), self.image.height()
        sw, sh = w / self.zoom, h / self.zoom
        x = min(max(self.cx * w - sw / 2, 0), w - sw)
        y = min(max(self.cy * h - sh / 2, 0), h - sh)
        return QRectF(x, y, sw, sh)

    def _target_rect(self, src: QRectF) -> QRectF:
        r = QRectF(self.rect())
        if src.width() <= 0 or src.height() <= 0:
            return r
        scale = min(r.width() / src.width(), r.height() / src.height())
        tw, th = src.width() * scale, src.height() * scale
        return QRectF(r.x() + (r.width() - tw) / 2, r.y() + (r.height() - th) / 2, tw, th)

    # ---------------------------------------------------------------- painting
    def paintEvent(self, _):
        p = QPainter(self)
        p.setLayoutDirection(Qt.LeftToRight)
        p.fillRect(self.rect(), Qt.black)
        w = self.worker
        src = tgt = None
        if self.image is not None:
            p.setRenderHint(QPainter.SmoothPixmapTransform, True)
            src = self._source_rect()
            tgt = self._target_rect(src)
            p.drawImage(tgt, self.image, src)
            if w.cam.motion_enabled and w.motion_boxes:
                sx, sy = tgt.width() / src.width(), tgt.height() / src.height()
                p.setPen(QPen(QColor(255, 60, 60), 2))
                for (bx, by, bw, bh) in list(w.motion_boxes):
                    p.drawRect(QRectF(tgt.x() + (bx - src.x()) * sx, tgt.y() + (by - src.y()) * sy, bw * sx, bh * sy))

        if self.show_overlay:
            self._paint_overlay(p)
        if w.status != "live":
            msg = tr(w.status if w.status in ("connecting", "reconnecting", "stopped") else "error")
            if w.status == "error" and w.error:
                msg += f"\n{w.error}"
            p.setPen(QColor(255, 255, 255))
            f = QFont(self.font())
            f.setPointSize(11)
            p.setFont(f)
            box = QRectF(self.rect()).adjusted(10, 10, -10, -10)
            p.fillRect(QRectF(box.center().x() - 160, box.center().y() - 30, 320, 60), QColor(0, 0, 0, 160))
            p.drawText(box, Qt.AlignCenter | Qt.TextWordWrap, msg)

        border = None
        if w.motion and w.cam.motion_enabled:
            border = QColor(255, 40, 40)
        elif self.selected:
            border = QColor(60, 150, 255)
        if border is not None:
            p.setPen(QPen(border, 3))
            p.drawRect(self.rect().adjusted(1, 1, -2, -2))
        p.end()

    def _paint_overlay(self, p: QPainter):
        w = self.worker
        f = QFont(self.font())
        f.setPointSize(9)
        f.setBold(True)
        p.setFont(f)
        fm = p.fontMetrics()
        line_h = fm.height() + 6

        def label(text: str, x: float, y: float, right: bool = False, color=QColor(255, 255, 255)):
            tw = fm.horizontalAdvance(text) + 12
            if right:
                x -= tw
            p.fillRect(QRectF(x, y, tw, line_h), QColor(0, 0, 0, 150))
            p.setPen(color)
            p.drawText(QRectF(x, y, tw, line_h), Qt.AlignCenter, text)

        label(w.cam.name, 6, 6)
        if w.width:
            info = f"{w.width}×{w.height}  {w.fps:.0f} fps"
            if w.codec:
                info += f"  {w.codec}"
            if w.hw_active:
                info += "  GPU"
            label(info, self.width() - 6, 6, right=True)
        y = 6 + line_h + 4
        if w.recording:
            label("● REC", 6, y, color=QColor(255, 70, 70))
            y += line_h + 4
        if self.zoom > 1.01:
            label(f"🔍 {self.zoom:.1f}x", 6, y)

    # ---------------------------------------------------------------- interaction
    def wheelEvent(self, e):
        if self.image is None:
            return
        src = self._source_rect()
        tgt = self._target_rect(src)
        pos = e.position()
        # image point under the cursor stays fixed while zooming
        if tgt.contains(pos):
            ix = src.x() + (pos.x() - tgt.x()) / tgt.width() * src.width()
            iy = src.y() + (pos.y() - tgt.y()) / tgt.height() * src.height()
        else:
            ix, iy = src.center().x(), src.center().y()
        factor = 1.25 if e.angleDelta().y() > 0 else 0.8
        new_zoom = min(MAX_ZOOM, max(1.0, self.zoom * factor))
        if new_zoom == self.zoom:
            return
        W, H = self.image.width(), self.image.height()
        fx = (ix - src.x()) / src.width()
        fy = (iy - src.y()) / src.height()
        self.zoom = new_zoom
        nsw, nsh = W / new_zoom, H / new_zoom
        self.cx = (ix - fx * nsw + nsw / 2) / W
        self.cy = (iy - fy * nsh + nsh / 2) / H
        self._clamp_center()
        self.update()

    def _clamp_center(self):
        half = 0.5 / self.zoom
        self.cx = min(max(self.cx, half), 1 - half)
        self.cy = min(max(self.cy, half), 1 - half)

    def reset_zoom(self):
        self.zoom, self.cx, self.cy = 1.0, 0.5, 0.5
        self.update()

    def mousePressEvent(self, e):
        if e.button() == Qt.LeftButton:
            self.clicked.emit(self)
            if self.zoom > 1.0:
                self._drag = e.position()
                self.setCursor(Qt.ClosedHandCursor)
        elif e.button() == Qt.RightButton:
            self.clicked.emit(self)
            self.context_requested.emit(self, e.globalPosition().toPoint())

    def mouseMoveEvent(self, e):
        if self._drag is None or self.image is None:
            return
        src = self._source_rect()
        tgt = self._target_rect(src)
        d = e.position() - self._drag
        self._drag = e.position()
        self.cx -= d.x() / tgt.width() * src.width() / self.image.width()
        self.cy -= d.y() / tgt.height() * src.height() / self.image.height()
        self._clamp_center()
        self.update()

    def mouseReleaseEvent(self, e):
        self._drag = None
        self.unsetCursor()

    def mouseDoubleClickEvent(self, e):
        if e.button() == Qt.LeftButton:
            self.double_clicked.emit(self)
