"""Run blocking work (network probes, ONVIF calls) off the GUI thread."""
from __future__ import annotations

import inspect
from typing import Callable

from PySide6.QtCore import QObject, QRunnable, QThreadPool, Signal

_active: set = set()


class _Signals(QObject):
    done = Signal(object)
    failed = Signal(str)
    progress = Signal(int, int)


class _Task(QRunnable):
    def __init__(self, fn: Callable, args, kwargs):
        super().__init__()
        self.setAutoDelete(False)
        self.fn, self.args, self.kwargs = fn, args, kwargs
        self.signals = _Signals()

    def run(self):
        try:
            if "progress" in inspect.signature(self.fn).parameters:
                self.kwargs.setdefault("progress", self.signals.progress.emit)
            res = self.fn(*self.args, **self.kwargs)
        except Exception as e:  # report every error to the GUI
            self.signals.failed.emit(str(e) or e.__class__.__name__)
        else:
            self.signals.done.emit(res)


def run_task(fn: Callable, *args, on_done=None, on_fail=None, on_progress=None, **kwargs) -> None:
    task = _Task(fn, args, kwargs)
    _active.add(task)

    def finish(*_):
        _active.discard(task)

    if on_done:
        task.signals.done.connect(on_done)
    if on_fail:
        task.signals.failed.connect(on_fail)
    if on_progress:
        task.signals.progress.connect(on_progress)
    task.signals.done.connect(finish)
    task.signals.failed.connect(finish)
    QThreadPool.globalInstance().start(task)
