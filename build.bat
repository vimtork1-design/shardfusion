@echo off
cd /d "%~dp0"
call gradlew.bat build
if errorlevel 1 (echo BUILD FAILED - copy the text above and send it back) else (echo DONE - your mod is build\libs\shardfusion-1.0.0.jar)
pause
