@echo off
setlocal
cd /d "%~dp0" || exit /b 1
if not exist "..\piliplus.exe" goto fail
if not exist "PiliSkip.exe" goto fail
echo This option leaves settings to you. It does not create a backup.
echo Set the SponsorBlock server in PiliPlus to http://127.0.0.1:38765
echo Press Ctrl+C to cancel, or any key to confirm.
pause
> "configured.flag" echo 1
if not exist "configured.flag" goto fail
echo Manual setup selected. Open PiliSkip.exe next time.
pause
exit /b 0
:fail
echo Check extraction path and folder permissions.
pause
exit /b 1
