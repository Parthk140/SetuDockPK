@echo off
setlocal EnableExtensions EnableDelayedExpansion

set ROOT_DIR=%~dp0
set EXE_PATH=%ROOT_DIR%SetuDockPK.exe

if not exist "%EXE_PATH%" (
  set EXE_PATH=%ROOT_DIR%SetuDockPK\SetuDockPK.exe
)

if exist "%EXE_PATH%" (
  start "" "%EXE_PATH%"
  exit /b 0
)

echo SetuDockPK.exe not found.
echo Run scripts\build-windows-exe.bat to build the GUI executable.
endlocal
exit /b 1
