@echo off
chcp 65001 >nul
cd /d "%~dp0"
if not exist out mkdir out
javac -encoding UTF-8 -d out src\main\java\tableturn\*.java
if errorlevel 1 pause & exit /b 1
java -cp out tableturn.Main 8080
pause
