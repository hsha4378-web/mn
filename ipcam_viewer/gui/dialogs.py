"""Add/edit camera, network discovery and PTZ dialogs."""
from __future__ import annotations

from dataclasses import replace

from PySide6.QtCore import Qt
from PySide6.QtWidgets import (QAbstractItemView, QCheckBox, QComboBox, QDialog, QDialogButtonBox,
                               QFormLayout, QGridLayout, QGroupBox, QHBoxLayout, QHeaderView, QLabel,
                               QLineEdit, QMessageBox, QProgressBar, QPushButton, QSlider, QSpinBox,
                               QTableWidget, QTableWidgetItem, QVBoxLayout, QWidget)

from .. import brands, onvif, rtsp_probe
from ..config import Camera
from ..i18n import tr
from .tasks import run_task


# =============================================================================== find best stream
def find_best_stream(cam: Camera, progress=None) -> dict:
    """ONVIF first (asks the camera itself for its highest-resolution profile),
    then brand / common RTSP paths. Returns {'streams': [...], 'onvif': {...}|None, 'auth_failed': bool}."""
    streams: list[dict] = []
    onvif_info = None
    auth_failed = False
    if cam.host:
        try:
            cl = onvif.OnvifClient(cam.host, cam.onvif_port or 80, cam.username, cam.password, cam.onvif_xaddr)
            dev = cl.connect()
            best = cl.best_stream()
            onvif_info = {"device": dev, "best": best, "xaddr": cl.device_url}
            for p in best["all"]:
                try:
                    uri = best["uri"] if p["token"] == best["token"] else cl.stream_uri(p["token"])
                except onvif.OnvifError:
                    continue
                streams.append({"url": uri, "width": p["width"], "height": p["height"],
                                "codec": p["encoding"], "source": f"ONVIF {p['name']}"})
        except onvif.OnvifError as e:
            if "auth" in str(e).lower():
                auth_failed = True
    if not streams and cam.host:
        brand = cam.brand if cam.brand not in ("onvif",) else "generic"
        port = cam.port or None
        urls = brands.candidate_urls(brand, cam.host, port, cam.channel)
        if brand != "generic":  # also try the common paths as a fallback
            urls += [u for u in brands.candidate_urls("generic", cam.host, port or 554, cam.channel) if u not in urls]
        found, af = rtsp_probe.probe_streams(urls, cam.username, cam.password, cam.transport, progress=progress)
        auth_failed = auth_failed or af
        for f in found:
            f["source"] = "probe"
        streams += found
    streams.sort(key=lambda s: s["width"] * s["height"], reverse=True)
    return {"streams": streams, "onvif": onvif_info, "auth_failed": auth_failed}


# =============================================================================== camera dialog
class CameraDialog(QDialog):
    def __init__(self, cam: Camera | None = None, parent=None):
        super().__init__(parent)
        self.setWindowTitle(tr("camera"))
        self.setMinimumWidth(560)
        self.cam = replace(cam) if cam else Camera()
        self._url_touched = bool(self.cam.url)
        self._busy = False

        lay = QVBoxLayout(self)
        form = QFormLayout()
        lay.addLayout(form)

        self.name = QLineEdit(self.cam.name)
        form.addRow(tr("name"), self.name)

        self.brand = QComboBox()
        for key, info in brands.BRANDS.items():
            self.brand.addItem(info["label"], key)
        self.brand.setCurrentIndex(max(0, self.brand.findData(self.cam.brand)))
        form.addRow(tr("brand"), self.brand)

        self.host = QLineEdit(self.cam.host)
        self.host.setPlaceholderText("192.168.1.64")
        self.port = QSpinBox()
        self.port.setRange(0, 65535)
        self.port.setSpecialValueText(tr("port_default"))
        self.port.setValue(self.cam.port)
        self.channel = QSpinBox()
        self.channel.setRange(1, 256)
        self.channel.setValue(self.cam.channel)
        row = QHBoxLayout()
        row.addWidget(self.host, 3)
        row.addWidget(QLabel(tr("port")))
        row.addWidget(self.port, 1)
        row.addWidget(QLabel(tr("channel")))
        row.addWidget(self.channel, 1)
        form.addRow(tr("host"), row)

        self.user = QLineEdit(self.cam.username)
        self.pw = QLineEdit(self.cam.password)
        self.pw.setEchoMode(QLineEdit.Password)
        show = QCheckBox(tr("show_password"))
        show.toggled.connect(lambda on: self.pw.setEchoMode(QLineEdit.Normal if on else QLineEdit.Password))
        form.addRow(tr("username"), self.user)
        prow = QHBoxLayout()
        prow.addWidget(self.pw)
        prow.addWidget(show)
        form.addRow(tr("password"), prow)

        self.onvif_port = QSpinBox()
        self.onvif_port.setRange(1, 65535)
        self.onvif_port.setValue(self.cam.onvif_port or 80)
        form.addRow(tr("onvif_port"), self.onvif_port)

        self.url = QLineEdit(self.cam.url)
        self.url.setPlaceholderText(tr("url_hint"))
        self.url.setLayoutDirection(Qt.LeftToRight)
        self.url.textEdited.connect(lambda _: setattr(self, "_url_touched", True))
        form.addRow(tr("url"), self.url)

        btns = QHBoxLayout()
        self.best_btn = QPushButton("⭐ " + tr("find_best"))
        self.test_btn = QPushButton(tr("test"))
        btns.addWidget(self.best_btn, 3)
        btns.addWidget(self.test_btn, 1)
        lay.addLayout(btns)

        self.streams = QComboBox()
        self.streams.setVisible(False)
        self.streams.activated.connect(self._pick_stream)
        lay.addWidget(self.streams)
        self.progress = QProgressBar()
        self.progress.setVisible(False)
        lay.addWidget(self.progress)
        self.info = QLabel()
        self.info.setWordWrap(True)
        self.info.setTextInteractionFlags(Qt.TextSelectableByMouse)
        lay.addWidget(self.info)

        adv = QGroupBox(tr("advanced"))
        af = QFormLayout(adv)
        self.transport = QComboBox()
        self.transport.addItem(tr("tcp_best"), "tcp")
        self.transport.addItem(tr("udp"), "udp")
        self.transport.addItem(tr("auto"), "auto")
        self.transport.setCurrentIndex(max(0, self.transport.findData(self.cam.transport)))
        af.addRow(tr("transport"), self.transport)
        self.hw = QCheckBox(tr("hw_accel"))
        self.hw.setChecked(self.cam.hw_accel)
        af.addRow(self.hw)
        self.motion = QCheckBox(tr("motion_enable"))
        self.motion.setChecked(self.cam.motion_enabled)
        af.addRow(self.motion)
        self.sens = QSlider(Qt.Horizontal)
        self.sens.setRange(1, 100)
        self.sens.setValue(self.cam.motion_sensitivity)
        af.addRow(tr("sensitivity"), self.sens)
        self.rec_motion = QCheckBox(tr("record_on_motion"))
        self.rec_motion.setChecked(self.cam.record_on_motion)
        af.addRow(self.rec_motion)
        lay.addWidget(adv)

        bb = QDialogButtonBox(QDialogButtonBox.Ok | QDialogButtonBox.Cancel)
        bb.button(QDialogButtonBox.Ok).setText(tr("ok"))
        bb.button(QDialogButtonBox.Cancel).setText(tr("cancel"))
        bb.accepted.connect(self._accept)
        bb.rejected.connect(self.reject)
        lay.addWidget(bb)

        for sig in (self.brand.currentIndexChanged, self.host.textChanged, self.port.valueChanged,
                    self.channel.valueChanged):
            sig.connect(self._regen_url)
        self.best_btn.clicked.connect(self._find_best)
        self.test_btn.clicked.connect(self._test)
        if self.cam.ptz_profile:
            self.info.setText("✓ " + tr("ptz_available"))

    # ------------------------------------------------------------------ helpers
    def _collect(self) -> Camera:
        c = self.cam
        c.name = self.name.text().strip() or self.host.text().strip() or "Camera"
        c.brand = self.brand.currentData()
        c.host = self.host.text().strip()
        c.port = self.port.value()
        c.channel = self.channel.value()
        c.username = self.user.text()
        c.password = self.pw.text()
        c.onvif_port = self.onvif_port.value()
        c.url = self.url.text().strip()
        c.transport = self.transport.currentData()
        c.hw_accel = self.hw.isChecked()
        c.motion_enabled = self.motion.isChecked()
        c.motion_sensitivity = self.sens.value()
        c.record_on_motion = self.rec_motion.isChecked()
        return c

    def _regen_url(self, *_):
        if self._url_touched:
            return
        brand, host = self.brand.currentData(), self.host.text().strip()
        if host and brand != "onvif":
            self.url.setText(brands.default_url(brand, host, self.port.value() or None, self.channel.value()))

    def _set_busy(self, busy: bool):
        self._busy = busy
        self.best_btn.setEnabled(not busy)
        self.test_btn.setEnabled(not busy)
        self.progress.setVisible(busy)
        self.progress.setRange(0, 0)
        if busy:
            self.info.setText(tr("working"))

    def _on_progress(self, done: int, total: int):
        self.progress.setRange(0, max(1, total))
        self.progress.setValue(done)

    # ------------------------------------------------------------------ actions
    def _find_best(self):
        cam = self._collect()
        if not cam.host:
            QMessageBox.warning(self, tr("camera"), tr("need_host"))
            return
        self._set_busy(True)
        run_task(find_best_stream, replace(cam), on_done=self._best_done, on_fail=self._fail,
                 on_progress=self._on_progress)

    def _best_done(self, res: dict):
        self._set_busy(False)
        streams = res["streams"]
        lines = []
        ov = res.get("onvif")
        if ov:
            d = ov["device"]
            lines.append(tr("onvif_found") + " ".join(x for x in (d.get("Manufacturer"), d.get("Model")) if x))
            self.cam.onvif_xaddr = ov["xaddr"]
            self.cam.ptz_profile = ov["best"].get("ptz_token", "")
            if self.cam.ptz_profile:
                lines.append("✓ " + tr("ptz_available"))
        if not streams:
            lines.append(tr("auth_failed") if res.get("auth_failed") else tr("none_found"))
            self.info.setText("\n".join(lines))
            self.streams.setVisible(False)
            return
        self.streams.clear()
        for s in streams:
            res_txt = f"{s['width']}×{s['height']}" if s["width"] else "?"
            self.streams.addItem(f"{res_txt}  {s.get('codec', '')}  —  {s['url']}  ({s.get('source', '')})", s["url"])
        self.streams.setVisible(len(streams) > 1)
        self._pick_stream(0)
        best = streams[0]
        lines.append(f"⭐ {tr('detected_streams')}: {best['width']}×{best['height']} {best.get('codec', '')}")
        self.info.setText("\n".join(lines))

    def _pick_stream(self, idx: int):
        url = self.streams.itemData(idx)
        if url:
            self.url.setText(url)
            self._url_touched = True

    def _test(self):
        cam = self._collect()
        if not cam.url:
            QMessageBox.warning(self, tr("camera"), tr("need_url"))
            return
        self._set_busy(True)
        run_task(rtsp_probe.measure, cam.url, cam.username, cam.password, cam.transport,
                 on_done=self._test_done, on_fail=self._fail)

    def _test_done(self, res):
        self._set_busy(False)
        if res:
            self.info.setText(f"✓ {tr('test_ok')}: {res['width']}×{res['height']}  {res['codec']}  ({res['kind']})")
        else:
            self.info.setText("✗ " + tr("test_fail"))

    def _fail(self, msg: str):
        self._set_busy(False)
        self.info.setText(f"✗ {tr('error')}: {msg}")

    def _accept(self):
        cam = self._collect()
        if not cam.url:
            if cam.host and cam.brand != "onvif":
                self._regen_url()
                cam.url = self.url.text().strip()
            if not cam.url:
                QMessageBox.warning(self, tr("camera"), tr("need_url") + "\n" + tr("find_best"))
                return
        self.cam = cam
        self.accept()


# =============================================================================== discovery dialog
class DiscoverDialog(QDialog):
    def __init__(self, parent=None):
        super().__init__(parent)
        self.setWindowTitle(tr("discover"))
        self.resize(640, 420)
        self.selected: list[dict] = []
        lay = QVBoxLayout(self)
        top = QHBoxLayout()
        self.onvif_btn = QPushButton(tr("onvif_discovery"))
        self.scan_btn = QPushButton(tr("scan_network"))
        top.addWidget(self.onvif_btn)
        top.addWidget(self.scan_btn)
        lay.addLayout(top)
        self.progress = QProgressBar()
        self.progress.setVisible(False)
        lay.addWidget(self.progress)
        self.table = QTableWidget(0, 4)
        self.table.setHorizontalHeaderLabels([tr("ip"), tr("name"), tr("model"), tr("port")])
        self.table.horizontalHeader().setSectionResizeMode(QHeaderView.Stretch)
        self.table.setSelectionBehavior(QAbstractItemView.SelectRows)
        self.table.setEditTriggers(QAbstractItemView.NoEditTriggers)
        self.table.doubleClicked.connect(self._add)
        lay.addWidget(self.table)
        self.status = QLabel()
        lay.addWidget(self.status)
        bottom = QHBoxLayout()
        add = QPushButton(tr("add_selected"))
        close = QPushButton(tr("close"))
        bottom.addStretch()
        bottom.addWidget(add)
        bottom.addWidget(close)
        lay.addLayout(bottom)
        add.clicked.connect(self._add)
        close.clicked.connect(self.reject)
        self.onvif_btn.clicked.connect(self._onvif)
        self.scan_btn.clicked.connect(self._scan)
        self.rows: list[dict] = []
        self._onvif()

    def _busy(self, on: bool):
        self.onvif_btn.setEnabled(not on)
        self.scan_btn.setEnabled(not on)
        self.progress.setVisible(on)
        self.progress.setRange(0, 0)
        if on:
            self.status.setText(tr("searching"))

    def _merge(self, items: list[dict]):
        known = {r["ip"]: r for r in self.rows}
        for it in items:
            if it["ip"] in known:
                known[it["ip"]].update({k: v for k, v in it.items() if v})
            else:
                self.rows.append(it)
                known[it["ip"]] = it
        self.table.setRowCount(len(self.rows))
        for i, r in enumerate(self.rows):
            port = str(r.get("port") or ",".join(map(str, r.get("ports", []))))
            for col, val in enumerate((r["ip"], r.get("name", ""), r.get("hardware", ""), port)):
                self.table.setItem(i, col, QTableWidgetItem(val))
        self.status.setText(f"{tr('found_n')}{len(self.rows)}")

    def _onvif(self):
        self._busy(True)
        run_task(onvif.discover, 3.0, on_done=self._done_onvif, on_fail=self._fail)

    def _done_onvif(self, items):
        self._busy(False)
        for it in items:
            it["onvif"] = True
        self._merge(items)

    def _scan(self):
        self._busy(True)
        run_task(rtsp_probe.scan_network, on_done=self._done_scan, on_fail=self._fail,
                 on_progress=lambda a, b: (self.progress.setRange(0, b), self.progress.setValue(a)))

    def _done_scan(self, items):
        self._busy(False)
        self._merge(items)

    def _fail(self, msg):
        self._busy(False)
        self.status.setText(f"{tr('error')}: {msg}")

    def _add(self, *_):
        rows = sorted({i.row() for i in self.table.selectedIndexes()})
        if not rows:
            return
        self.selected = [self.rows[r] for r in rows]
        self.accept()


def camera_from_discovery(item: dict) -> Camera:
    cam = Camera(name=item.get("name") or item["ip"], host=item["ip"])
    if item.get("onvif"):
        cam.brand = "onvif"
        cam.onvif_port = item.get("port") or 80
        cam.onvif_xaddr = item.get("xaddr", "")
    else:
        cam.brand = "generic"
        ports = item.get("ports", [])
        cam.port = 8554 if 8554 in ports and 554 not in ports else 0
    hw = (item.get("hardware", "") + " " + item.get("name", "")).lower()
    for key in ("hikvision", "dahua", "reolink", "uniview", "axis", "tapo", "hanwha", "vivotek", "foscam"):
        if key in hw and not item.get("onvif"):
            cam.brand = key
    return cam


# =============================================================================== PTZ dialog
class PtzDialog(QDialog):
    def __init__(self, cam: Camera, parent=None):
        super().__init__(parent)
        self.cam = cam
        self.setWindowTitle(f"{tr('ptz')} — {cam.name}")
        self.client = onvif.OnvifClient(cam.host, cam.onvif_port, cam.username, cam.password, cam.onvif_xaddr)
        self._connected = False
        lay = QVBoxLayout(self)
        grid = QGridLayout()
        grid_w = QWidget()
        grid_w.setLayout(grid)
        grid_w.setLayoutDirection(Qt.LeftToRight)  # arrows must not be mirrored in RTL
        dirs = {(0, 0): (-1, 1, "↖"), (0, 1): (0, 1, "↑"), (0, 2): (1, 1, "↗"),
                (1, 0): (-1, 0, "←"), (1, 2): (1, 0, "→"),
                (2, 0): (-1, -1, "↙"), (2, 1): (0, -1, "↓"), (2, 2): (1, -1, "↘")}
        for (r, c), (x, y, sym) in dirs.items():
            b = QPushButton(sym)
            b.setFixedSize(56, 56)
            b.pressed.connect(lambda x=x, y=y: self._move(x, y, 0))
            b.released.connect(self._stop)
            grid.addWidget(b, r, c)
        home = QPushButton("⌂")
        home.setFixedSize(56, 56)
        home.setToolTip(tr("home"))
        home.clicked.connect(lambda: self._call(self.client.goto_home, cam.ptz_profile))
        grid.addWidget(home, 1, 1)
        lay.addWidget(grid_w, alignment=Qt.AlignCenter)
        zrow = QHBoxLayout()
        for text, z in ((tr("zoom_out") + " −", -1), (tr("zoom_in") + " +", 1)):
            b = QPushButton(text)
            b.pressed.connect(lambda z=z: self._move(0, 0, z))
            b.released.connect(self._stop)
            zrow.addWidget(b)
        lay.addLayout(zrow)
        srow = QHBoxLayout()
        srow.addWidget(QLabel(tr("speed")))
        self.speed = QSlider(Qt.Horizontal)
        self.speed.setRange(1, 10)
        self.speed.setValue(5)
        srow.addWidget(self.speed)
        lay.addLayout(srow)
        self.status = QLabel()
        lay.addWidget(self.status)

    def _call(self, fn, *args):
        def job():
            if not self._connected:
                self.client.connect()
                self._connected = True
            fn(*args)
        run_task(job, on_fail=lambda m: self.status.setText(f"{tr('error')}: {m}"),
                 on_done=lambda _: self.status.setText(""))

    def _move(self, x, y, z):
        s = self.speed.value() / 10.0
        self._call(self.client.continuous_move, self.cam.ptz_profile, x * s, y * s, z * s)

    def _stop(self):
        self._call(self.client.stop, self.cam.ptz_profile)
