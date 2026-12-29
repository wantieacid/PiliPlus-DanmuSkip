@echo off
setlocal
cd /d "%~dp0" || exit /b 1
if exist "native-launcher.flag" (
    echo Restore the original launcher first. See README.md.
    pause
    exit /b 1
)
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -NonInteractive -File "%~dp0Settings.ps1" -Action Restore
if errorlevel 1 goto fail
echo Restored original settings. Open the original piliplus.exe next time.
pause
exit /b 0
:fail
echo Close PiliPlus completely first. No restore point means setup was not applied or was already restored.
pause
exit /b 1
