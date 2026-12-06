@echo off
REM Windows: creates a virtual environment on first run, then starts the viewer
cd /d "%~dp0"
if not exist .venv (
  py -3 -m venv .venv || python -m venv .venv
  .venv\Scripts\pip install -r requirements.txt
)
start "" .venv\Scripts\pythonw.exe -m ipcam_viewer
