@echo off
setlocal
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Start-Marketplace.ps1"
if errorlevel 1 (
    echo.
    pause
)
