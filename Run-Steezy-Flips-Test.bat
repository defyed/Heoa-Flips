@echo off
setlocal EnableExtensions
cd /d "%~dp0"

title Steezy Flips Test Launcher
set "LOG_FILE=%~dp0steezy-launch.log"

echo ==========================================
echo        STEEZY FLIPS TEST LAUNCHER
echo ==========================================
echo.
echo Checking Java...
where java
if errorlevel 1 (
  echo ERROR: Java was not found on PATH.
  echo Install a 64-bit Java 17 runtime, then try again.
  echo https://adoptium.net/temurin/releases/
  goto :finish
)

echo.
java -version 2>&1
echo.

set "PLUGIN_JAR=%~dp0heoa-flips-test.jar"
if not exist "%PLUGIN_JAR%" set "PLUGIN_JAR=%~dp0build\libs\heoa-flips-test.jar"
if not exist "%PLUGIN_JAR%" (
  echo ERROR: The Steezy Flips test JAR could not be found.
  echo Expected either:
  echo   %~dp0heoa-flips-test.jar
  echo   %~dp0build\libs\heoa-flips-test.jar
  goto :finish
)

echo Starting the RuneLite development client...
echo A diagnostic log will be saved beside this launcher:
echo %LOG_FILE%
echo.
echo Do not close this window while RuneLite is starting.
echo.

del "%LOG_FILE%" >nul 2>&1
java -ea -jar "%PLUGIN_JAR%" --developer-mode --debug --profile=heoa-test > "%LOG_FILE%" 2>&1
set "EXIT_CODE=%ERRORLEVEL%"

echo.
echo ==========================================
echo RuneLite process ended. Exit code: %EXIT_CODE%
echo ==========================================
echo.
if exist "%LOG_FILE%" (
  echo ---- Last 100 lines of diagnostic log ----
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Get-Content -LiteralPath '%LOG_FILE%' -Tail 100"
  echo ------------------------------------------
) else (
  echo No diagnostic log was created.
)

:finish
echo.
echo If RuneLite did not open, please take a screenshot of this window.
echo The file heoa-launch.log is also beside this BAT file.
echo.
pause
