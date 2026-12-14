@echo off
chcp 65001 >nul
echo ==========================================
echo   一键启动 ComfyUI + Node 资产伴生服务
echo ==========================================
echo.

:: ========== 路径配置（按需修改） ==========
:: ComfyUI 根目录（包含 main.py 与 output 目录）
set "COMFYUI_DIR=C:\path\to\ComfyUI"
:: Node 资产服务目录
set "NODE_SERVER_DIR=%~dp0server"
:: Node 资产服务端口（默认 8189，需与 App 一致）
set "NODE_PORT=8189"

:: 允许外部环境变量覆盖
if defined ENV_COMFYUI_DIR set "COMFYUI_DIR=%ENV_COMFYUI_DIR%"
if defined ENV_NODE_SERVER_DIR set "NODE_SERVER_DIR=%ENV_NODE_SERVER_DIR%"
if defined ENV_NODE_PORT set "NODE_PORT=%ENV_NODE_PORT%"

:: 1. 启动 ComfyUI
if exist "%COMFYUI_DIR%\main.py" (
  echo [1/2] 正在启动 ComfyUI ^(端口 8188^)...
  pushd "%COMFYUI_DIR%"
  start "ComfyUI" cmd /k "python main.py --listen 0.0.0.0"
  popd
) else (
  echo [警告] 未找到 ComfyUI main.py: %COMFYUI_DIR%
)

:: 2. 启动 Node 资产伴生服务
if exist "%NODE_SERVER_DIR%\proxy-server.js" (
  echo [2/2] 正在启动 Node 资产伴生服务 ^(端口 %NODE_PORT%^)...
  pushd "%NODE_SERVER_DIR%"
  set "PORT=%NODE_PORT%"
  start "ComfyUI Mobile Asset Server" cmd /k "node proxy-server.js"
  popd
) else (
  echo [警告] 未找到 Node 服务脚本: %NODE_SERVER_DIR%\proxy-server.js
)

echo.
echo 启动命令已发出！
echo - ComfyUI:        http://localhost:8188
echo - Node 资产服务:  http://localhost:%NODE_PORT%
echo - 监听输出目录:   %COMFYUI_DIR%\output
echo.
echo 按任意键关闭此引导窗口...
pause >nul
