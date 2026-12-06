#!/usr/bin/env bash
# Linux / macOS: creates a virtual environment on first run, then starts the viewer
cd "$(dirname "$0")"
if [ ! -d .venv ]; then
  python3 -m venv .venv && .venv/bin/pip install -r requirements.txt || exit 1
fi
exec .venv/bin/python -m ipcam_viewer "$@"
