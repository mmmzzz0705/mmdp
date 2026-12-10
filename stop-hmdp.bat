@echo off
chcp 65001 >nul
setlocal EnableDelayedExpansion
cd /d "%~dp0"

echo [hmdp] Stopping services...

if exist "%~dp0nginx-1.18.0\nginx.exe" (
  pushd "%~dp0nginx-1.18.0"
  nginx.exe -s stop >nul 2>&1
  popd
  echo [OK] nginx stop signal sent
)

for %%P in (8081 8000) do (
  for /f "tokens=5" %%a in ('netstat -ano ^| findstr ":%%P " ^| findstr "LISTENING"') do (
    echo [OK] kill PID %%a on :%%P
    taskkill /F /PID %%a >nul 2>&1
  )
)

echo [hmdp] Done. MySQL/Redis left running.
if not "%~1"=="/q" pause
