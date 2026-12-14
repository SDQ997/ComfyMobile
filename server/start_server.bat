@echo off
setlocal

set "NODE_SERVER_DIR=%~dp0"
set "NODE_PORT=18189"
if defined ENV_NODE_PORT set "NODE_PORT=%ENV_NODE_PORT%"
set "PORT=%NODE_PORT%"

if "%~1"=="--node-loop" goto :node_loop

echo ==========================================
echo   ComfyUI + Node Asset Server Launcher
echo ==========================================
echo.

:: ComfyUI root directory (contains main.py and output folder)
set "COMFYUI_DIR=C:\path\to\ComfyUI"
if defined ENV_COMFYUI_DIR set "COMFYUI_DIR=%ENV_COMFYUI_DIR%"

:: Auto-detect ComfyUI bundled/venv Python
set "PYTHON_EXE=python"
if defined ENV_PYTHON_EXE (
  set "PYTHON_EXE=%ENV_PYTHON_EXE%"
) else if exist "%COMFYUI_DIR%\..\standalone-env\python.exe" (
  set "PYTHON_EXE=%COMFYUI_DIR%\..\standalone-env\python.exe"
) else if exist "%COMFYUI_DIR%\..\python_embeded\python.exe" (
  set "PYTHON_EXE=%COMFYUI_DIR%\..\python_embeded\python.exe"
) else if exist "%COMFYUI_DIR%\..\python\python.exe" (
  set "PYTHON_EXE=%COMFYUI_DIR%\..\python\python.exe"
) else if exist "%COMFYUI_DIR%\venv\Scripts\python.exe" (
  set "PYTHON_EXE=%COMFYUI_DIR%\venv\Scripts\python.exe"
) else if exist "%COMFYUI_DIR%\.venv\Scripts\python.exe" (
  set "PYTHON_EXE=%COMFYUI_DIR%\.venv\Scripts\python.exe"
)

echo [INFO] COMFYUI_DIR     = "%COMFYUI_DIR%"
echo [INFO] PYTHON_EXE      = "%PYTHON_EXE%"
echo [INFO] NODE_SERVER_DIR = "%NODE_SERVER_DIR%"
echo [INFO] NODE_PORT       = %NODE_PORT%
echo.

:: 1. Start Node Asset Server with auto-restart keepalive in current terminal
if exist "%NODE_SERVER_DIR%proxy-server.js" (
  echo [1/2] Starting Node Asset Server ^(keepalive^) on port %NODE_PORT%...
  start /b "" cmd /c ""%~f0" --node-loop"
) else (
  echo [WARN] proxy-server.js not found in: "%NODE_SERVER_DIR%"
)

:: 2. Start ComfyUI with auto-restart keepalive in current terminal
if not exist "%COMFYUI_DIR%\main.py" (
  echo [WARN] main.py not found in: "%COMFYUI_DIR%"
  pause
  exit /b 1
)

:comfy_loop
echo [2/2] Starting ComfyUI on port 8188...
echo.
cd /d "%COMFYUI_DIR%"
"%PYTHON_EXE%" -s main.py --listen 0.0.0.0 --windows-standalone-build
echo.
echo [KEEPALIVE] ComfyUI exited with code %ERRORLEVEL%, restarting in 3s...
timeout /t 3 /nobreak >nul
goto :comfy_loop

:node_loop
node "%NODE_SERVER_DIR%proxy-server.js"
echo [KEEPALIVE] Node Asset Server exited with code %ERRORLEVEL%, restarting in 2s...
timeout /t 2 /nobreak >nul
goto :node_loop
