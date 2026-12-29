@echo off
setlocal
cd /d "%~dp0" || exit /b 1
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -NonInteractive -File "%~dp0Settings.ps1" -Action Install
if errorlevel 1 goto fail
> "configured.flag" echo 1
if not exist "configured.flag" goto fail
echo Enabled. Open PiliSkip.exe next time.
pause
exit /b 0
:fail
echo Close PiliPlus completely first, then retry.
pause
exit /b 1
