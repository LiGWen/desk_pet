@echo off
setlocal
cd /d "%~dp0"
if not exist out mkdir out
dir /s /b src\main\java\*.java > out\sources.txt
javac -encoding UTF-8 -cp "lib\*" -d out @out\sources.txt
if errorlevel 1 (
  echo Compile failed.
  exit /b 1
)
java -cp "out;lib\*" com.deskpet.Main %*
