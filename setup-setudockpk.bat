@echo off
setlocal enabledelayedexpansion

REM ========================================
REM   SetuDockPK Project Build
REM ========================================

echo ========================================
echo   Building SetuDockPK Project
echo ========================================

echo Building SetuDockPK JAR with Gradle...
.\gradlew.bat clean build -x test --no-daemon

if errorlevel 1 (
    echo ERROR: Build failed! 
    exit /b 1
)

echo ========================================
echo   Build Completed Successfully
echo   JAR file: build\libs\setudock-1.0.0.jar
echo ========================================
echo.
echo To start SetuDockPK, run: .\start-setudockpk.bat
echo.

endlocal