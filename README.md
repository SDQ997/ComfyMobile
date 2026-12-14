# ComfyMobile — 专为手机端打造的 ComfyUI 移动工作台

**简体中文** | [English](README_EN.md)

> 把复杂的 ComfyUI 连线留在电脑上配置，把清爽、顺手的创作体验装进手机里。

**ComfyMobile** 是一个基于 Jetpack Compose 开发的 **Android 客户端** + 轻量级 **Node.js 伴生资产服务**。只要按简单的命名约定给工作流和节点加上 `mobile-` 前缀，App 就能自动把工作流解析成干净的手机表单，支持随时随地上传媒体、改参数、AI 润色提示词、看任务进度、管理生成资产和对比图片。

---

## 界面预览

| 工作台 | 创作页 | 任务队列 | 资产库（输出） | 资产库（输入） |
|---|---|---|---|---|
| <img src="docs/screenshots/workbench.jpg" width="180" alt="工作台"/> | <img src="docs/screenshots/create.jpg" width="180" alt="创作页"/> | <img src="docs/screenshots/tasks.jpg" width="180" alt="任务队列"/> | <img src="docs/screenshots/assets_output.jpg" width="180" alt="资产库输出"/> | <img src="docs/screenshots/assets_input.jpg" width="180" alt="资产库输入"/> |

---

## 一、核心功能一览

- **工作流动态表单**：无需针对每个工作流写死界面，App 自动读取 ComfyUI 节点定义（`/object_info`）与工作流 JSON，自动生成媒体上传、提示词输入、LoRA 多选、滑动条、下拉框、开关等控件。
- **创作与增强**：
  - 媒体支持从**手机本地**、**服务端 `input`**、**服务端 `output`** 直接挑选（选 `output` 会自动导入到 `input` 供节点读取）。
  - 支持 **AI 提示词润色**（兼容任意 OpenAI 格式接口）、**Skill 规范管理**（支持导入 `.md` / `.txt` / `.zip`）、**工作流专属预留提示词模板**（按工作流分类折叠管理）。
  - 支持工作流参数**暂存草稿**、随机 Seed 摇骰子、提交前自动清理显存。
- **实时任务与日志**：WebSocket 实时同步队列进度、运行日志、耗时统计；支持切后台保活恢复上下文，支持一键**重新生成**（带回原工作流与原参数）。
- **资产中心 & 隐私模式**：浏览 `output` / `input` 中的图片、视频、音频、文本，支持原图参数（Seed/Steps/CFG/模型/提示词）查看、批量删除、保存到相册、一键转发到图生图/图生视频；支持独立 **NSFW 隐私模式**与单图隐藏。
- **实用工具**：内置 **图像对比工具**（支持本地 / `input` / `output` 选图，支持并排、上下、左右滑动、上下滑动四种对比方式）。
- **公网安全访问**：原生支持 HTTP/HTTPS 访问、`Bearer / X-Access-Token` 以及 `BasicAuth`（`用户名:密码`）。

---

## 二、工作流与节点命名协议（必看）

App **不会**把你电脑上所有工作流和所有底层节点全塞到手机上，而是通过 `mobile-` 前缀精确控制“手机端要显示什么”。

### 1. 工作流文件名规范（必须为 API 格式导出）

在电脑端 ComfyUI 中，请使用 **「文件 → 导出 (API)」**（API Format）保存 `.json` 工作流到 ComfyUI 的工作流目录（默认为 `user/default/workflows/`，可在 App 设置中自定义目录），文件名必须遵循：

```text
mobile-<类型短码>-<自定义名称>.json
```

支持的类型短码如下：

| 短码 | 对应分类 | 示例文件名 |
|---|---|---|
| `t2i` | 文生图 | `mobile-t2i-写实人像.json` |
| `i2i` | 图生图 | `mobile-i2i-局部重绘.json` |
| `t2v` | 文生视频 | `mobile-t2v-Wan2.2文生视频.json` |
| `i2v` | 图生视频 | `mobile-i2v-首帧动起来.json` |
| `fl2v` | 首尾帧生视频 | `mobile-fl2v-首尾帧过渡.json` |
| `v2v` | 视频编辑 | `mobile-v2v-bernini视频编辑.json` |
| `other` | 其他 | `mobile-other-视频反推.json` |

> **小提示**：如果不带 `mobile-` 前缀，App 会自动忽略该工作流，不会显示在手机列表里。

### 2. 节点标题规范（决定手机上显示哪些输入框）

在 ComfyUI 画布中，右键需要暴露给手机端手动修改的节点 → **「属性 / 标题」**，把节点标题改写成：

```text
mobile-<手机端显示名称>
```

例如：
- `LoadImage` 节点改名为 `mobile-参考图` → 手机上显示为图片上传卡片，标题为「参考图」。
- `VHS_LoadVideo` 节点改名为 `mobile-加载视频` → 手机上显示为视频上传卡片，标题为「加载视频」。
- `PrimitiveStringMultiline` 节点改名为 `mobile-正面提示词` → 手机上显示为多行提示词输入框（带 AI 优化、清空、收起和预留模板胶囊）。
- `PrimitiveInt` / `PrimitiveFloat` / `PrimitiveBoolean` 等节点改名为 `mobile-帧数`、`mobile-是否限制帧率` → 手机上自动渲染成对应的数字框或开关。

没有 `mobile-` 前缀的节点（如模型加载器、采样器、VAE、加速节点等）会全部在后台保持原有连线运行，**不会**干扰手机界面。

---

## 三、特殊节点的专门适配说明

为了让常用复杂节点在手机上更好用，App 内置了多类节点的特殊解析逻辑（详见 [MobileWorkflowParser.kt](app/src/main/java/com/comfyui/mobile/data/local/MobileWorkflowParser.kt)）：

1. **导演台全能节点（`MiniMaxH3Director`）**
   - 自动识别导演台所处模式（文生视频 / 图生视频 / 首尾帧 / 视频编辑 / 多参考图音视频模式）。
   - 自动解析并拆解出对应模式下的专属手机控件：**首帧 / 尾帧**、**参考图 1~3 / 参考视频 1~3 / 参考音频 1~3**、**时长（秒）**、**画面比例**、**百万像素（保留 1 位小数）**、**帧率**、**声音模式（保留原声 / AI 生成 / 静音）** 等，并在提交时自动回填到导演台节点的复杂嵌套参数结构中。
   - 对接导演台的视频输入时，还会自动探测上传视频的真实时长以便对齐生成参数。
2. **多选 LoRA 加载器（`Power Lora Loader (rgthree)`）**
   - 标题加上 `mobile-`（如 `mobile-高噪lora加载器`）后，手机端不会显示一堆杂乱字段，而是直接渲染成一个**动态 LoRA 列表卡片**。
   - 支持点击「添加 LoRA」弹窗搜索（自动读取 ComfyUI `/object_info` 里的全量 LoRA，带本地持久化搜索历史）、独立开关、滑块调强度（`0.00 ~ 1.00`）、以及移除。
3. **视频加载节点（`VHS_LoadVideo` / `LoadVideo`）**
   - 自动隐藏 `force_rate`、`format`、`select_every_nth`、`custom_width` 等冗余附属控件，只保留一个清爽的**视频选择与上传卡片**。
   - 若需要手机端控制抽帧/限帧，建议另外用 `PrimitiveInt` / `PrimitiveBoolean` 命名 `mobile-xxx` 连到对应输入口。
4. **提示词与常规字符串区分**
   - 节点类型或标题包含 `prompt` / `提示词` / `text` 等特征时，归入顶部的「提示词区」（带 Skill 绑定、✦ AI 优化、撤销优化、预留提示词胶囊）；其余字符串参数归入「参数配置区」的紧凑多行输入框。
5. **随机种子（`Seed`）**
   - 自动在输入框旁附带随机骰子按钮，一键生成随机整数种子；`Int` / `Float` 带 `min/max/step` 定义时会自动转成滑动条或数值输入框。

---

## 四、Node 伴生资产服务部署（`server/proxy-server.js`）

ComfyUI 原生接口对**按目录分页浏览 `output`/`input`、服务端视频第一帧缩略图、高速缓存 `/object_info`、删除服务端资产、读取图像/视频真实分辨率与时长**等能力支持有限。因此项目配套了一个极轻量的 Node.js 伴生服务（默认端口 **`18189`**）。

> **说明**：即使不启动 Node 服务，App 也能连接 ComfyUI 进行基础提交和运行；但开启 Node 服务后，资产浏览速度、缩略图、视频首帧封面、资产删除、从 `input`/`output` 选图等功能才会完整解锁。

### 部署步骤（电脑端 / Windows 或 Linux）

1. 确保电脑已安装 **Node.js**（推荐 v18+）；如果需要自动生成视频第一帧封面，建议同时安装 **ffmpeg** 并加入系统 `PATH`。
2. 进入 `server/` 目录安装依赖：
   ```bash
   cd server
   npm install
   ```
3. 复制并修改配置文件：
   ```bash
   cp config.json.example config.json
   ```
   编辑 `server/config.json`：
   ```json
   {
     "comfyuiRoot": "C:\\path\\to\\ComfyUI",
     "port": 18189,
     "accessToken": ""
   }
   ```
   - `comfyuiRoot`：填你的 ComfyUI 根目录（包含 `main.py`、`input`、`output`、`user` 文件夹的路径）。
   - `port`：默认 `18189`（如果使用 Docker / 反向代理，也可通过环境变量 `PORT` 覆盖）。
   - `accessToken`：若通过公网访问，建议填写自定义密钥（留空则不开启 Token 校验）。
4. 启动服务：
   ```bash
   node proxy-server.js
   ```
   Windows 用户也可以直接参考修改根目录的 `start_comfyui_with_server.bat` 或 `server/start_server.bat` 一键启动。

---

## 五、手机端连接与使用

1. **局域网直连**
   - 电脑端启动 ComfyUI 时加上 `--listen 0.0.0.0`（例如 `python main.py --listen 0.0.0.0 --port 8188`），并确保防火墙放行 ComfyUI 端口（如 `8188`）和 Node 服务端口（`18189`）。
   - 在 App **设置 → ComfyUI 连接** 填写电脑内网地址与端口（如 `http://192.168.1.100`，端口 `8188`）。
   - 在 **设置 → Node 文件服务** 端口保持 `18189`（地址留空则自动复用 ComfyUI 主机）。

2. **公网远程访问**
   - 如果您的 ComfyUI 服务端支持公网访问（例如通过反向代理、内网穿透、VPN 等方式暴露服务），一样可以使用 App 进行远程操作。
   - 在 App 设置中填入对应的公网 `http://` 或 `https://` 地址与端口即可；如果服务端配置了鉴权，可在 **访问密钥 / BasicAuth** 中填写对应的 Token 或 `用户名:密码`。

3. **NSFW 隐私模式**
   - 可在 **设置 → 偏好设置 → NSFW 模式** 中随时开启或关闭。
   - **自动标记与防误看**：在开启 NSFW 模式下提交的任务，生成的资产会自动打上 NSFW 标记并在资产库中默认遮罩隐藏，需要手动点击眼睛图标才能查看；即使切出 App 再切回来，任务完成后的 NSFW 标记也不会丢失。
   - **模板与列表隔离**：创建提示词模板时可勾选「NSFW 模板」；关闭 NSFW 模式后，所有 NSFW 模板和已标记的 NSFW 资产都会在界面和工具选图列表中自动隐藏。
   - **手动切换**：资产库中任意资产也支持手动切换隐藏/显示或调整 NSFW 标记。

4. **常用小技巧**
   - 新下载的 LoRA 或改动了节点后，去 **设置 → ComfyUI 连接 → 刷新节点** 拉取最新节点定义。
   - **设置 → 提示词模板** 支持按工作流类型筛选与折叠管理；**AI 润色与 Skill 管理** 支持直接导入本地 `.md` / `.txt` / `.zip` 提示词规范文件。

---

## 六、开源许可与赞赏

- 本项目基于 **MIT License** 开源，仅用于个人学习与工作流效率工具研究，请遵守当地法律法规使用 AI 生成工具。
- 如果 ComfyMobile 对你有帮助，可以在 App 的 **设置 → 捐款支持** 中请作者喝杯咖啡，感谢支持！
