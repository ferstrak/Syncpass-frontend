@echo off
REM ==========================================================
REM  SyncPass - Conecta el celular (USB) y el emulador al backend del PC.
REM  Ejecutar con doble clic DESPUES de conectar el celular y abrir el emulador.
REM  Repetirlo cada vez que desconectes y vuelvas a conectar el cable.
REM ==========================================================
set ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe
if not exist "%ADB%" set ADB=adb

echo Dispositivos conectados:
"%ADB%" devices
echo.

for /f "skip=1 tokens=1,2" %%A in ('"%ADB%" devices') do (
  if "%%B"=="device" (
    echo Conectando %%A ...
    "%ADB%" -s %%A reverse tcp:8081 tcp:8081
    "%ADB%" -s %%A reverse tcp:8082 tcp:8082
    "%ADB%" -s %%A reverse tcp:8083 tcp:8083
    "%ADB%" -s %%A reverse tcp:8084 tcp:8084
    "%ADB%" -s %%A reverse --list
  )
)
echo.
echo Listo. Puertos 8081-8084 del PC disponibles en los dispositivos.
pause
