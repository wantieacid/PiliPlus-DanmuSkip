@echo off
setlocal
cd /d "%~dp0" || exit /b 1
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -NonInteractive -File "%~dp0Launcher\Integrate.ps1" -Action Restore
if errorlevel 1 goto fail
echo Open PiliSkip.exe or restore settings before using piliplus.exe directly.
pause
exit /b 0
:fail
echo Operation failed. See the error above and README.md.
pause
exit /b 1
