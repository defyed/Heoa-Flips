@echo off
setlocal
cd /d "%~dp0"

where java >nul 2>&1
if errorlevel 1 (
  echo Java was not found.
  echo Install a 64-bit Java JDK 11 or newer, then run this file again.
  echo Download: https://adoptium.net/temurin/releases/
  pause
  exit /b 1
)

set "PLUGIN_JAR=%~dp0heoa-flips-test.jar"
if not exist "%PLUGIN_JAR%" set "PLUGIN_JAR=%~dp0build\libs\heoa-flips-test.jar"
if not exist "%PLUGIN_JAR%" (
  echo.
  echo The Heoa-Flips test JAR could not be found.
  echo Expected either:
  echo   %~dp0heoa-flips-test.jar
  echo or:
  echo   %~dp0build\libs\heoa-flips-test.jar
  echo Please re-download and extract the latest test bundle.
  pause
  exit /b 1
)

echo Starting the official RuneLite client with the Heoa-Flips test plugin...
echo This is a local development test build. It is not a Plugin Hub release.
java -ea -jar "%PLUGIN_JAR%" --developer-mode --debug --profile=heoa-test

if errorlevel 1 (
  echo.
  echo RuneLite closed with an error. Please keep the window open and share the message.
)
pause
