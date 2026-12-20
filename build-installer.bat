@echo off
setlocal
cd /d "%~dp0"

set "JPACKAGE=D:/Java/jdk-21.0.12.1/bin/jpackage.exe"
if not exist "%JPACKAGE%" set "JPACKAGE=jpackage"
set "ISCC=%~dp0tools\InnoSetup\ISCC.exe"

echo [1/5] Maven package ...
call mvn -q -DskipTests package
if errorlevel 1 exit /b 1
if not exist dist mkdir dist
copy /Y target\desk-pet.jar dist\desk-pet.jar >nul

echo [2/5] Export skin GIFs ...
java -Djava.awt.headless=true -cp dist\desk-pet.jar com.deskpet.GifExporter dist\gifs >nul

echo [3/5] jpackage app-image ...
if not exist build\pkg-input mkdir build\pkg-input
copy /Y target\desk-pet.jar build\pkg-input\desk-pet.jar >nul
if exist build\app rmdir /S /Q build\app
"%JPACKAGE%" --type app-image --name DeskPet --app-version 1.0.0 --input build\pkg-input --main-jar desk-pet.jar --main-class com.deskpet.Main --dest build\app --icon "%~dp0assets\icon.ico" --vendor "DeskPet" --description "3D Input Method Desk Pet" --add-modules java.base,java.desktop,java.logging,java.prefs,java.xml,jdk.unsupported --jlink-options "--strip-debug --no-man-pages --no-header-files --compress=2" --java-options "-Xmx256m" --java-options "-Dfile.encoding=UTF-8" --java-options "-Ddeskpet.home=$APPDIR"
if errorlevel 1 exit /b 1

echo [4/5] Copy assets ...
if not exist build\app\DeskPet\assets\pet mkdir build\app\DeskPet\assets\pet
copy /Y assets\pet\config.properties build\app\DeskPet\assets\pet\ >nul
copy /Y assets\pet\messages.txt build\app\DeskPet\assets\pet\ >nul

echo [5/5] Inno Setup ...
if not exist "%ISCC%" exit /b 1
"%ISCC%" installer\DeskPet.iss
if errorlevel 1 exit /b 1
echo Done. Output: dist\DeskPet-Setup-1.0.0.exe
