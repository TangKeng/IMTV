@echo off
rem One-click: build mobile RELEASE apk and install it to the connected device.
rem Release is signed with keystore\release.jks (see local.properties); debug uses
rem the same key, so this also upgrades a debug build and keeps app data.
rem Only the versionCode must be higher than the installed one.
rem Add -Replace to uninstall the installed app first (app data will be lost).
setlocal
chcp 65001 >nul
pwsh -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\build.ps1" -Mode installRelease %*
set "rc=%errorlevel%"
echo.
if not "%rc%"=="0" (echo [install-release] FAILED) else (echo [install-release] DONE)
rem Pause only when started by double click (no arguments given)
if "%~1"=="" pause
exit /b %rc%
