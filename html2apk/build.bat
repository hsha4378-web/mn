@echo off
rem فایلەکانی www دەکات بە APK  ->  output\app.apk
cd /d "%~dp0"
if not exist www\index.html (
  echo Error: www\index.html not found. Put your project files in the www folder.
  exit /b 1
)
call gradlew.bat --no-daemon -q assembleRelease || exit /b 1
if not exist output mkdir output
copy /y app\build\outputs\apk\release\app-release.apk output\app.apk >nul
echo Done: %cd%\output\app.apk
