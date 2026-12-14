# ComfyUI + 代理服务器启动脚本
Write-Host "启动 ComfyUI 和代理服务器..." -ForegroundColor Green

# ========== 路径配置（按需修改） ==========
# ComfyUI 数据/安装目录（运行 main.py 的地方）
$COMFYUI_DIR = if ($env:ENV_COMFYUI_DIR) { $env:ENV_COMFYUI_DIR } else { "C:\path\to\ComfyUI" }
# 代理服务器目录（可放在 ComfyUI 之外，避免更新被删除）
$PROXY_DIR   = if ($env:ENV_PROXY_DIR)   { $env:ENV_PROXY_DIR }   else { Join-Path $PSScriptRoot "server" }

# 启动 ComfyUI
if (Test-Path (Join-Path $COMFYUI_DIR "main.py")) {
  $comfyuiProcess = Start-Process -FilePath "python" -ArgumentList "main.py", "--enable-manager", "--listen", "0.0.0.0" -WorkingDirectory $COMFYUI_DIR -PassThru
  Write-Host "ComfyUI 已启动，PID: $($comfyuiProcess.Id)" -ForegroundColor Yellow
} else {
  Write-Host "[警告] 未找到 ComfyUI: $COMFYUI_DIR" -ForegroundColor Red
}

# 启动代理服务器
if (Test-Path (Join-Path $PROXY_DIR "proxy-server.js")) {
  $serverProcess = Start-Process -FilePath "node" -ArgumentList "proxy-server.js" -WorkingDirectory $PROXY_DIR -PassThru
  Write-Host "代理服务器已启动，PID: $($serverProcess.Id)" -ForegroundColor Cyan
} else {
  Write-Host "[警告] 未找到代理服务器: $PROXY_DIR" -ForegroundColor Red
}

Write-Host "`n两个服务启动命令已发出！" -ForegroundColor Green
Write-Host "ComfyUI 运行在: http://localhost:8188" -ForegroundColor White
Write-Host "代理服务器运行在: http://localhost:8189" -ForegroundColor White
Write-Host "`n按任意键关闭此窗口..." -ForegroundColor Gray
$null = $Host.UI.RawUI.ReadKey("NoEcho,IncludeKeyDown")
