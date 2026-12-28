@echo off
rem One-click: build mobile DEBUG apk and install it to the connected device.
rem NOTE: both variants are signed with the same release keystore, so debug can
rem       overwrite a release build (and vice versa); only versionCode matters.
rem       Add -Replace to uninstall the installed app first (app data will be lost).
setlocal
chcp 65001 >nul
pwsh -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\build.ps1" -Mode installDebug %*
set "rc=%errorlevel%"
echo.
if not "%rc%"=="0" (echo [install-debug] FAILED) else (echo [install-debug] DONE)
rem Pause only when started by double click (no arguments given)
if "%~1"=="" pause
exit /b %rc%
