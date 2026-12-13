"""Main window: camera list, video grid, toolbar."""
from __future__ import annotations

import math
import sys
from pathlib import Path

from PySide6.QtCore import QObject, Qt, QTimer, QUrl, Signal
from PySide6.QtGui import QAction, QActionGroup, QDesktopServices, QKeySequence
from PySide6.QtWidgets import (QApplication, QComboBox, QDockWidget, QFileDialog, QGridLayout, QHBoxLayout,
                               QLabel, QListWidget, QListWidgetItem, QMainWindow, QMenu, QMessageBox,
                               QPushButton, QStyle, QToolBar, QVBoxLayout, QWidget)

from .. import __version__
from ..config import Camera, Store, cameras_from_android_backup
from ..i18n import is_rtl, set_language, tr
from ..worker import CameraWorker
from .dialogs import CameraDialog, DiscoverDialog, PtzDialog, camera_from_discovery
from .video_tile import VideoTile


class _EventBridge(QObject):
    """Worker threads -> GUI thread."""
    event = Signal(str, str, str)


class MainWindow(QMainWindow):
    def __init__(self, store: Store):
        super().__init__()
        self.store = store
        self.workers: dict[str, CameraWorker] = {}
        self.tiles: dict[str, VideoTile] = {}
        self.selected_id: str | None = None
        self.maximized_id: str | None = None
        self.bridge = _EventBridge()
        self.bridge.event.connect(self._on_event)
        self._ptz_dialogs: dict[str, PtzDialog] = {}

        self.setWindowTitle(f"{tr('app_title')} {__version__}")
        self.resize(1400, 850)
        self._build_ui()
        for cam in self.store.cameras:
            self._start_camera(cam)
        self._refresh_list()
        self._relayout()

        self.timer = QTimer(self)
        self.timer.timeout.connect(self._tick)
        self.timer.start(15)

    # ================================================================== UI
    def _build_ui(self):
        st = self.style()
        tb = QToolBar()
        tb.setMovable(False)
        tb.setToolButtonStyle(Qt.ToolButtonTextBesideIcon)
        self.addToolBar(tb)

        def act(text, icon, slot, shortcut=None):
            a = QAction(st.standardIcon(icon), text, self)
            a.triggered.connect(slot)
            if shortcut:
                a.setShortcut(QKeySequence(shortcut))
            tb.addAction(a)
            return a

        act(tr("add"), QStyle.SP_FileDialogNewFolder, self.add_camera, "Ctrl+N")
        act(tr("discover"), QStyle.SP_BrowserReload, self.discover, "Ctrl+D")
        tb.addSeparator()
        tb.addWidget(QLabel(" " + tr("layout") + " "))
        self.layout_combo = QComboBox()
        self.layout_combo.addItem(tr("auto"), 0)
        for n in range(1, 6):
            self.layout_combo.addItem(f"{n}×{n}", n)
        self.layout_combo.setCurrentIndex(max(0, self.layout_combo.findData(self.store.settings.grid)))
        self.layout_combo.currentIndexChanged.connect(self._layout_changed)
        tb.addWidget(self.layout_combo)
        tb.addSeparator()
        act(tr("snapshot"), QStyle.SP_DialogSaveButton, self.snapshot_selected, "Ctrl+S")
        self.rec_action = act(tr("record"), QStyle.SP_MediaPlay, self.toggle_record_selected, "Ctrl+R")
        act(tr("motion"), QStyle.SP_MessageBoxWarning, self.toggle_motion_selected, "Ctrl+M")
        act(tr("ptz"), QStyle.SP_ArrowUp, self.open_ptz_selected, "Ctrl+P")
        tb.addSeparator()
        act(tr("fullscreen"), QStyle.SP_TitleBarMaxButton, self.toggle_fullscreen, "F11")
        act(tr("media_folder"), QStyle.SP_DirOpenIcon, self.open_media_folder)

        # menu bar
        mb = self.menuBar()
        m_file = mb.addMenu(tr("app_title"))
        m_file.addAction(tr("snapshot_all"), self.snapshot_all)
        m_file.addAction(tr("import_phone"), self.import_phone_backup)
        m_file.addAction(tr("choose_media_folder"), self.choose_media_folder)
        self.overlay_action = m_file.addAction(tr("overlay"))
        self.overlay_action.setCheckable(True)
        self.overlay_action.setChecked(self.store.settings.show_overlay)
        self.overlay_action.toggled.connect(self._overlay_toggled)
        m_lang = m_file.addMenu(tr("language"))
        grp = QActionGroup(self)
        for code, label in (("ckb", "کوردی (سۆرانی)"), ("en", "English")):
            a = m_lang.addAction(label)
            a.setCheckable(True)
            a.setChecked(self.store.settings.language == code)
            a.triggered.connect(lambda _=False, c=code: self._set_language(c))
            grp.addAction(a)
        m_file.addSeparator()
        m_file.addAction(tr("about"), self._about)

        # camera list dock
        dock = QDockWidget(tr("cameras"), self)
        dock.setFeatures(QDockWidget.DockWidgetMovable | QDockWidget.DockWidgetClosable)
        w = QWidget()
        v = QVBoxLayout(w)
        v.setContentsMargins(4, 4, 4, 4)
        self.cam_list = QListWidget()
        self.cam_list.currentItemChanged.connect(self._list_selected)
        self.cam_list.itemDoubleClicked.connect(lambda it: self._toggle_maximize(it.data(Qt.UserRole)))
        v.addWidget(self.cam_list)
        row = QHBoxLayout()
        for text, slot in ((tr("add"), self.add_camera), (tr("edit"), self.edit_selected),
                           (tr("remove"), self.remove_selected)):
            b = QPushButton(text)
            b.clicked.connect(slot)
            row.addWidget(b)
        v.addLayout(row)
        dock.setWidget(w)
        self.addDockWidget(Qt.RightDockWidgetArea if is_rtl() else Qt.LeftDockWidgetArea, dock)
        self.dock = dock

        # video grid
        self.grid_host = QWidget()
        self.grid_host.setStyleSheet("background:#111;")
        self.grid = QGridLayout(self.grid_host)
        self.grid.setContentsMargins(2, 2, 2, 2)
        self.grid.setSpacing(2)
        self.empty_hint = QLabel(tr("no_cameras_hint"))
        self.empty_hint.setAlignment(Qt.AlignCenter)
        self.empty_hint.setStyleSheet("color:#aaa;font-size:16px;")
        self.setCentralWidget(self.grid_host)
        self.statusBar()

    # ================================================================== camera lifecycle
    def _start_camera(self, cam: Camera):
        worker = CameraWorker(cam, self.store.settings.media_dir, self.bridge.event.emit)
        tile = VideoTile(worker)
        tile.show_overlay = self.store.settings.show_overlay
        tile.clicked.connect(lambda t: self._select(t.worker.cam.id))
        tile.double_clicked.connect(lambda t: self._toggle_maximize(t.worker.cam.id))
        tile.context_requested.connect(self._tile_menu)
        self.workers[cam.id] = worker
        self.tiles[cam.id] = tile
        worker.start()

    def _stop_camera(self, cam_id: str):
        w = self.workers.pop(cam_id, None)
        t = self.tiles.pop(cam_id, None)
        if w:
            w.stop()
        if t:
            self.grid.removeWidget(t)
            t.setParent(None)
            t.deleteLater()
        if self.maximized_id == cam_id:
            self.maximized_id = None
        dlg = self._ptz_dialogs.pop(cam_id, None)
        if dlg:
            dlg.close()

    def _restart_camera(self, cam_id: str):
        cam = self.store.get(cam_id)
        if cam:
            self._stop_camera(cam_id)
            self._start_camera(cam)
            self._relayout()
            self._select(cam_id)

    # ================================================================== layout
    def _relayout(self):
        while self.grid.count():
            it = self.grid.takeAt(0)
            if it.widget():
                it.widget().hide()
        ids = [c.id for c in self.store.cameras if c.id in self.tiles]
        if self.maximized_id in ids:
            ids = [self.maximized_id]
        if not ids:
            self.grid.addWidget(self.empty_hint, 0, 0)
            self.empty_hint.show()
            return
        self.empty_hint.hide()
        cols = self.store.settings.grid or math.ceil(math.sqrt(len(ids)))
        if len(ids) == 1:
            cols = 1
        rows = math.ceil(len(ids) / cols)
        for i in range(5):
            self.grid.setColumnStretch(i, 1 if i < cols else 0)
            self.grid.setRowStretch(i, 1 if i < rows else 0)
        for i, cid in enumerate(ids):
            t = self.tiles[cid]
            self.grid.addWidget(t, i // cols, i % cols)
            t.show()

    def _layout_changed(self):
        self.store.settings.grid = self.layout_combo.currentData()
        self.store.save()
        self.maximized_id = None
        self._relayout()

    def _toggle_maximize(self, cam_id: str):
        self.maximized_id = None if self.maximized_id == cam_id else cam_id
        self._select(cam_id)
        self._relayout()

    # ================================================================== list / selection
    def _refresh_list(self):
        self.cam_list.blockSignals(True)
        self.cam_list.clear()
        for cam in self.store.cameras:
            it = QListWidgetItem(cam.name)
            it.setData(Qt.UserRole, cam.id)
            self.cam_list.addItem(it)
            if cam.id == self.selected_id:
                self.cam_list.setCurrentItem(it)
        self.cam_list.blockSignals(False)
        self._update_list_status()

    def _update_list_status(self):
        icons = {"live": "🟢", "connecting": "🟡", "reconnecting": "🟠", "error": "🔴", "stopped": "⚪"}
        for i in range(self.cam_list.count()):
            it = self.cam_list.item(i)
            w = self.workers.get(it.data(Qt.UserRole))
            if not w:
                continue
            txt = f"{icons.get(w.status, '⚪')} {w.cam.name}"
            if w.width and w.status == "live":
                txt += f"  \u2066({w.width}×{w.height})\u2069"  # isolate LTR numbers inside RTL text
            if w.recording:
                txt += "  ● REC"
            if it.text() != txt:
                it.setText(txt)
            if w.status == "error" and w.error:
                it.setToolTip(w.error)

    def _list_selected(self, cur, _prev):
        if cur:
            self._select(cur.data(Qt.UserRole), from_list=True)

    def _select(self, cam_id: str, from_list: bool = False):
        self.selected_id = cam_id
        for cid, t in self.tiles.items():
            if t.selected != (cid == cam_id):
                t.selected = cid == cam_id
                t.update()
        if not from_list:
            for i in range(self.cam_list.count()):
                if self.cam_list.item(i).data(Qt.UserRole) == cam_id:
                    self.cam_list.blockSignals(True)
                    self.cam_list.setCurrentRow(i)
                    self.cam_list.blockSignals(False)
        w = self.workers.get(cam_id)
        self.rec_action.setText(tr("stop_record") if (w and w.recording) else tr("record"))

    def _selected_worker(self) -> CameraWorker | None:
        w = self.workers.get(self.selected_id or "")
        if w is None:
            if len(self.workers) == 1:
                return next(iter(self.workers.values()))
            self.statusBar().showMessage(tr("no_camera_selected"), 3000)
        return w

    # ================================================================== tick
    def _tick(self):
        for t in self.tiles.values():
            if t.isVisible():
                t.refresh()
        self._tick_n = getattr(self, "_tick_n", 0) + 1
        if self._tick_n % 30 == 0:
            self._update_list_status()

    # ================================================================== actions
    def import_phone_backup(self):
        """Cameras from the Android app's backup file (same cameras on the PC / big screen)."""
        path, _ = QFileDialog.getOpenFileName(self, tr("import_phone"), str(Path.home()), "JSON (*.json);;*")
        if not path:
            return
        try:
            import json
            cams = cameras_from_android_backup(json.loads(Path(path).read_text(encoding="utf-8-sig")))
        except (OSError, ValueError) as e:
            QMessageBox.warning(self, tr("import_phone"), f"{tr('import_failed')}: {e}")
            return
        have = {c.url.strip() for c in self.store.cameras} | {c.id for c in self.store.cameras}
        added = [c for c in cams if c.url.strip() not in have and c.id not in have]
        for c in added:
            self.store.cameras.append(c)
            self._start_camera(c)
        self.store.save()
        self._refresh_list()
        self._relayout()
        QMessageBox.information(self, tr("import_phone"),
                                tr("import_done").format(n=len(added), skipped=len(cams) - len(added)))

    def add_camera(self, cam: Camera | None = None):
        dlg = CameraDialog(cam if isinstance(cam, Camera) else None, self)
        if dlg.exec():
            self.store.cameras.append(dlg.cam)
            self.store.save()
            self._start_camera(dlg.cam)
            self.selected_id = dlg.cam.id
            self._refresh_list()
            self._relayout()
            self._select(dlg.cam.id)

    def edit_selected(self):
        w = self._selected_worker()
        if not w:
            return
        dlg = CameraDialog(w.cam, self)
        if dlg.exec():
            idx = next(i for i, c in enumerate(self.store.cameras) if c.id == w.cam.id)
            self.store.cameras[idx] = dlg.cam
            self.store.save()
            self._restart_camera(dlg.cam.id)
            self._refresh_list()

    def remove_selected(self):
        w = self._selected_worker()
        if not w:
            return
        if QMessageBox.question(self, tr("remove"), f"{tr('confirm_remove')}\n{w.cam.name}") != QMessageBox.Yes:
            return
        cid = w.cam.id
        self._stop_camera(cid)
        self.store.cameras = [c for c in self.store.cameras if c.id != cid]
        self.store.save()
        self.selected_id = None
        self._refresh_list()
        self._relayout()

    def discover(self):
        dlg = DiscoverDialog(self)
        if dlg.exec():
            for item in dlg.selected:
                self.add_camera(camera_from_discovery(item))

    def snapshot_selected(self):
        w = self._selected_worker()
        if w and not w.snapshot():
            self.statusBar().showMessage(tr("error"), 3000)

    def snapshot_all(self):
        for w in self.workers.values():
            w.snapshot()

    def toggle_record_selected(self):
        w = self._selected_worker()
        if not w:
            return
        if w.recording:
            w.stop_recording()
        else:
            w.start_recording()
        self._select(w.cam.id)

    def toggle_motion_selected(self):
        w = self._selected_worker()
        if not w:
            return
        w.cam.motion_enabled = not w.cam.motion_enabled
        self.store.save()
        self.statusBar().showMessage(f"{tr('motion')}: {'ON' if w.cam.motion_enabled else 'OFF'} — {w.cam.name}", 3000)

    def open_ptz_selected(self):
        w = self._selected_worker()
        if not w:
            return
        if not w.cam.ptz_profile:
            QMessageBox.information(self, tr("ptz"), tr("no_ptz"))
            return
        dlg = self._ptz_dialogs.get(w.cam.id)
        if dlg is None:
            dlg = PtzDialog(w.cam, self)
            self._ptz_dialogs[w.cam.id] = dlg
        dlg.show()
        dlg.raise_()

    def toggle_fullscreen(self):
        if self.isFullScreen():
            self.showNormal()
            self.dock.show()
            self.menuBar().show()
            for tb in self.findChildren(QToolBar):
                tb.show()
        else:
            self.dock.hide()
            self.menuBar().hide()
            for tb in self.findChildren(QToolBar):
                tb.hide()
            self.showFullScreen()

    def keyPressEvent(self, e):
        if e.key() == Qt.Key_Escape and self.isFullScreen():
            self.toggle_fullscreen()
        else:
            super().keyPressEvent(e)

    def open_media_folder(self):
        p = Path(self.store.settings.media_dir)
        p.mkdir(parents=True, exist_ok=True)
        QDesktopServices.openUrl(QUrl.fromLocalFile(str(p)))

    def choose_media_folder(self):
        d = QFileDialog.getExistingDirectory(self, tr("choose_media_folder"), self.store.settings.media_dir)
        if d:
            self.store.settings.media_dir = d
            self.store.save()
            for w in self.workers.values():
                w.media_dir = Path(d)

    def _overlay_toggled(self, on: bool):
        self.store.settings.show_overlay = on
        self.store.save()
        for t in self.tiles.values():
            t.show_overlay = on
            t.update()

    def _set_language(self, code: str):
        self.store.settings.language = code
        self.store.save()
        QMessageBox.information(self, tr("language"),
                                "زمان دوای دووبارە کردنەوەی بەرنامەکە دەگۆڕێت.\nRestart the app to apply the language.")

    def _about(self):
        QMessageBox.about(self, tr("about"), f"{tr('about_text')}\n\nv{__version__}")

    def _tile_menu(self, tile: VideoTile, pos):
        w = tile.worker
        m = QMenu(self)
        m.addAction(tr("snapshot"), w.snapshot)
        m.addAction(tr("stop_record") if w.recording else tr("record"), self.toggle_record_selected)
        a = m.addAction(tr("motion"), self.toggle_motion_selected)
        a.setCheckable(True)
        a.setChecked(w.cam.motion_enabled)
        if w.cam.ptz_profile:
            m.addAction(tr("ptz"), self.open_ptz_selected)
        m.addSeparator()
        m.addAction(tr("maximize"), lambda: self._toggle_maximize(w.cam.id))
        m.addAction(tr("reset_zoom"), tile.reset_zoom)
        m.addAction(tr("reconnect"), lambda: self._restart_camera(w.cam.id))
        m.addAction(tr("edit"), self.edit_selected)
        m.exec(pos)

    # ================================================================== events from workers
    def _on_event(self, cam_id: str, kind: str, payload: str):
        cam = self.store.get(cam_id)
        name = cam.name if cam else ""
        msgs = {"snapshot": tr("saved_snapshot"), "record_start": tr("record_started"),
                "record_stop": tr("record_stopped"), "motion": tr("motion_detected"), "error": tr("error") + ": "}
        text = msgs.get(kind, kind + ": ")
        self.statusBar().showMessage(f"{name} — {text}{payload}", 6000)
        if kind in ("record_start", "record_stop") and cam_id == self.selected_id:
            self._select(cam_id)
        self._update_list_status()

    def closeEvent(self, e):
        self.timer.stop()
        for w in self.workers.values():
            w.stop_recording()  # finalize video files properly
            w.stop()
        for w in self.workers.values():
            w.join(timeout=3)
        super().closeEvent(e)


def main():
    store = Store()
    set_language(store.settings.language)
    app = QApplication(sys.argv)
    app.setApplicationName("IP Camera Viewer")
    app.setWindowIcon(app.style().standardIcon(QStyle.SP_ComputerIcon))
    if is_rtl():
        app.setLayoutDirection(Qt.RightToLeft)
    win = MainWindow(store)
    win.show()
    sys.exit(app.exec())
