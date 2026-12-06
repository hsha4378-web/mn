"""IP Camera Viewer - reads any IP camera at its native (highest) quality."""
import os as _os

# must be set before OpenCV is imported anywhere
_os.environ.setdefault("OPENCV_LOG_LEVEL", "ERROR")
_os.environ.setdefault("OPENCV_FFMPEG_LOGLEVEL", "-8")

__version__ = "1.0.0"
