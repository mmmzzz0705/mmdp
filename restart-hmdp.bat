@echo off
call "%~dp0stop-hmdp.bat" /q
timeout /t 2 /nobreak >nul
call "%~dp0start-hmdp.bat" /q
pause
