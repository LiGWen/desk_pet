@echo off
setlocal
cd /d "%~dp0"
call mvn -q -DskipTests package
if errorlevel 1 (
  echo Maven build failed.
  exit /b 1
)
if not exist dist mkdir dist
copy /Y target\desk-pet.jar dist\desk-pet.jar >nul
if errorlevel 1 exit /b 1
echo Built dist\desk-pet.jar
