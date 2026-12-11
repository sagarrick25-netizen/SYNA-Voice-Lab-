@echo off
setlocal
set GRADLE_VERSION=8.13
set GRADLE_SHA256=20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78
if "%GRADLE_USER_HOME%"=="" set GRADLE_USER_HOME=%USERPROFILE%\.gradle
set INSTALL_ROOT=%GRADLE_USER_HOME%\syna-bootstrap
set GRADLE_HOME=%INSTALL_ROOT%\gradle-%GRADLE_VERSION
if exist "%GRADLE_HOME%\bin\gradle.bat" goto run
if not exist "%INSTALL_ROOT%" mkdir "%INSTALL_ROOT%"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $zip=Join-Path '%INSTALL_ROOT%' 'gradle-%GRADLE_VERSION%-bin.zip'; Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile $zip; $hash=(Get-FileHash -Algorithm SHA256 $zip).Hash.ToLower(); if ($hash -ne '%GRADLE_SHA256%') { Remove-Item $zip -Force; throw 'Gradle distribution checksum verification failed.' }; Expand-Archive -Path $zip -DestinationPath '%INSTALL_ROOT%' -Force; Remove-Item $zip -Force"
if errorlevel 1 exit /b 1
:run
call "%GRADLE_HOME%\bin\gradle.bat" -p "%~dp0" %*
exit /b %ERRORLEVEL%
