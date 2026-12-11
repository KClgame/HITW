@echo off
cd /d "%~dp0"
call gradlew.bat runServer --console=plain
echo.
echo Server process ended. Press any key to close.
pause >nul
