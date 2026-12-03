@echo off
cd /d "%~dp0\Back End"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0\Back End\iniciar.ps1"
if %ERRORLEVEL% NEQ 0 (
    pause
)
