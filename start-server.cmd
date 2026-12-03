@echo off
chcp 65001 >nul
setlocal
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-server.ps1" -Lan %*
if errorlevel 1 pause
endlocal
