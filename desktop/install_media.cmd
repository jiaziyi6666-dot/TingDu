@echo off
setlocal
chcp 65001 >nul
pushd "%~dp0appdata" || exit /b 1
runtime\python.exe -B -X utf8 install_media.py
set "rc=%errorlevel%"
popd
pause
exit /b %rc%
