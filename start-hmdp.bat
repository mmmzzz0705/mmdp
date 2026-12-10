@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

rem Override by setting MYSQL_PASSWORD / UPLOAD_DIR / MAIL_DEV_ECHO in your environment before double-click.
rem 本地演示验证码回显：先 set MAIL_DEV_ECHO=true 再运行本脚本；生产务必保持 false。
if "%MYSQL_PASSWORD%"=="" set "MYSQL_PASSWORD=123456"
if "%UPLOAD_DIR%"=="" set "UPLOAD_DIR=%~dp0nginx-1.18.0\html\hmdp\imgs"

set "JAR=%~dp0hm-dianping\target\hm-dianping-0.0.1-SNAPSHOT.jar"
set "PY=%USERPROFILE%\.workbuddy-ai\binaries\python\versions\3.13.12\python.exe"

echo [hmdp] Starting services...

if not exist "%JAR%" (
  echo [ERROR] JAR not found: %JAR%
  goto END
)
if not exist "%PY%" (
  echo [ERROR] Python not found: %PY%
  goto END
)

netstat -ano | findstr ":3306 " | findstr "LISTENING" >nul
if errorlevel 1 echo [WARN] MySQL 3306 not running
netstat -ano | findstr ":6379 " | findstr "LISTENING" >nul
if errorlevel 1 echo [WARN] Redis 6379 not running

netstat -ano | findstr ":8081 " | findstr "LISTENING" >nul
if errorlevel 1 (
  start "hmdp-backend" /D "%~dp0hm-dianping" java -jar "%JAR%"
  echo [OK] backend :8081
) else echo [SKIP] backend :8081 already running

netstat -ano | findstr ":8000 " | findstr "LISTENING" >nul
if errorlevel 1 (
  start "hmdp-ai" /D "%~dp0ai-agent" "%PY%" -m uvicorn app.main:app --host 127.0.0.1 --port 8000
  echo [OK] ai-agent :8000
) else echo [SKIP] ai-agent :8000 already running

netstat -ano | findstr ":8080 " | findstr "LISTENING" >nul
if errorlevel 1 (
  start "hmdp-nginx" /D "%~dp0nginx-1.18.0" nginx.exe
  echo [OK] nginx :8080
) else echo [SKIP] nginx :8080 already running

echo [hmdp] Waiting for services to warm up (max 30s)...
set /a TRY=0
:WAIT
set "READY=1"
for %%P in (8080 8081 8000) do (
  netstat -ano | findstr ":%%P " | findstr "LISTENING" >nul
  if errorlevel 1 set "READY=0"
)
if "%READY%"=="1" goto READY
set /a TRY+=1
if %TRY% GEQ 30 goto READY
timeout /t 1 /nobreak >nul
goto WAIT
:READY
call "%~dp0status-hmdp.bat" /q
echo [hmdp] Open http://127.0.0.1:8080

:END
if not "%~1"=="/q" pause
