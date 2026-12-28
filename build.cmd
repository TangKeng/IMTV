@echo off
rem One-click build: debug + release by default, logs go to build-logs\
rem Examples:
rem   build.cmd                     -> debug + release
rem   build.cmd -Mode debug
rem   build.cmd -Mode both -Install
rem   build.cmd -Mode installRelease -Replace
setlocal
chcp 65001 >nul
where pwsh >nul 2>nul
if errorlevel 1 (
    echo [build] pwsh ^(PowerShell 7^) not found in PATH.
    pause
    exit /b 1
)
pwsh -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\build.ps1" %*
set "rc=%errorlevel%"
echo.
if not "%rc%"=="0" (
    echo [build] FAILED - check the newest log under build-logs\
) else (
    echo [build] DONE
)
rem Only pause when launched by double click, so CI / console use is not blocked
rem Pause only when started by double click (no arguments given)
if "%~1"=="" pause
exit /b %rc%
