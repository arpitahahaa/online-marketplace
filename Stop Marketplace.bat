@echo off
setlocal
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Stop-Marketplace.ps1"
if errorlevel 1 (
    echo.
    pause
)
