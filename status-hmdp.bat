@echo off
chcp 65001 >nul
setlocal

echo ============ hmdp status ============
for %%P in (8080 8081 8000 3306 6379) do (
  netstat -ano | findstr ":%%P " | findstr "LISTENING" >nul
  if errorlevel 1 (
    echo   :%%P  STOPPED
  ) else (
    echo   :%%P  RUNNING
  )
)
echo ====================================
if not "%~1"=="/q" pause
