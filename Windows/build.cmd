@echo off
setlocal
set PATH=C:\msys64\ucrt64\bin;%PATH%
cd /d "%~dp0src"
if not exist ..\payload mkdir ..\payload
if not exist ..\payload\Launcher mkdir ..\payload\Launcher
windres launcher.rc -O coff -o launcher.res.o || exit /b 1
g++ -std=c++17 -O2 -Wall -Wextra -static -s -finput-charset=UTF-8 launcher.cpp launcher.res.o -o ..\payload\Launcher\PiliSkipLauncher.exe -mwindows -municode || exit /b 1
g++ -std=c++17 -O2 -Wall -Wextra -static -s -finput-charset=UTF-8 main.cpp -o ..\payload\PiliSkip.exe -mwindows -municode -lwinhttp -lws2_32 -ljsoncpp -lz || exit /b 1
