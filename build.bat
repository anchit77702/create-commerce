@echo off
setlocal
cd /d "%~dp0"
set "GRADLE_VERSION=9.2.1"
set "GRADLE_BASE=%USERPROFILE%\.gradle\create-commerce-bootstrap"
set "GRADLE_HOME=%GRADLE_BASE%\gradle-%GRADLE_VERSION%"
set "GRADLE_ZIP=%GRADLE_BASE%\gradle-%GRADLE_VERSION%-bin.zip"

rem Prefer the JDK selected by JAVA_HOME over any older Java launcher on PATH.
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "PATH=%JAVA_HOME%\bin;%PATH%"
if not defined JAVA_HOME (
  echo ERROR: JAVA_HOME is not set. Point it to your JDK 21 folder.
  pause
  exit /b 1
)
if not exist "%JAVA_HOME%\bin\java.exe" (
  echo ERROR: java.exe was not found under JAVA_HOME: %JAVA_HOME%
  pause
  exit /b 1
)
if not exist "%JAVA_HOME%\bin\javac.exe" (
  echo ERROR: javac.exe was not found. Install a JDK 21, not a JRE.
  pause
  exit /b 1
)
"%JAVA_HOME%\bin\java.exe" -version 2>&1 | findstr /C:"21." >nul
if errorlevel 1 (
  echo ERROR: This project requires Java 21. Current JAVA_HOME: %JAVA_HOME%
  "%JAVA_HOME%\bin\java.exe" -version
  pause
  exit /b 1
)
"%JAVA_HOME%\bin\javac.exe" -version 2>&1 | findstr /C:"21." >nul
if errorlevel 1 (
  echo ERROR: javac must also be version 21.
  "%JAVA_HOME%\bin\javac.exe" -version
  pause
  exit /b 1
)
echo Using JDK:
echo %JAVA_HOME%
"%JAVA_HOME%\bin\java.exe" -version

if not exist "%GRADLE_HOME%\bin\gradle.bat" (
  if not exist "%GRADLE_BASE%" mkdir "%GRADLE_BASE%"
  echo Downloading Gradle %GRADLE_VERSION%...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest -UseBasicParsing -Uri 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%GRADLE_ZIP%'"
  if errorlevel 1 (
    echo ERROR: Gradle download failed. Check your internet connection.
    pause
    exit /b 1
  )
  echo Extracting Gradle...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Expand-Archive -LiteralPath '%GRADLE_ZIP%' -DestinationPath '%GRADLE_BASE%' -Force"
  if errorlevel 1 (
    echo ERROR: Could not extract Gradle.
    pause
    exit /b 1
  )
)

echo.
echo Building Create: Commerce. The first build may download Minecraft, NeoForge and Create dependencies.
echo Keep this window open until the build finishes.
call "%GRADLE_HOME%\bin\gradle.bat" --no-daemon clean build
if errorlevel 1 (
  echo.
  echo BUILD FAILED. Copy the first error and the final 30 lines from this window.
  pause
  exit /b 1
)
set "JAR_FILE=build\libs\create_commerce-0.2.1-alpha.jar"
if not exist "%JAR_FILE%" (
  echo ERROR: Expected JAR was not found: %JAR_FILE%
  echo Check the contents of build\libs.
  pause
  exit /b 2
)
if not exist "release" mkdir "release"
copy /Y "%JAR_FILE%" "release\create_commerce-0.2.1-alpha.jar" >nul
if errorlevel 1 (
  echo ERROR: Could not copy JAR into release folder.
  pause
  exit /b 3
)
echo.
echo BUILD SUCCESSFUL
echo Installable JAR:
echo %CD%\release\create_commerce-0.2.1-alpha.jar
echo Required: Minecraft 1.21.1, NeoForge 21.1.265, Create 6.0.10.
pause
exit /b 0
