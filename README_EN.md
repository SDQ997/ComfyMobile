# ComfyMobile — Mobile Workbench for ComfyUI

[简体中文](README.md) | **English**

> Keep complex ComfyUI node wiring on your desktop, and enjoy a clean, responsive creation experience on your phone.

**ComfyMobile** is a Jetpack Compose **Android client** paired with a lightweight **Node.js companion asset server**. Simply add a `mobile-` prefix to your workflows and exposed nodes, and the app automatically parses them into a clean mobile form—supporting media uploads, parameter tuning, AI prompt enhancement, live task progress, asset management, and image comparison anywhere.

---

## Preview

| Studio | Create | Tasks | Assets (Output) | Assets (Input) |
|---|---|---|---|---|
| <img src="docs/screenshots/workbench.jpg" width="180" alt="Studio"/> | <img src="docs/screenshots/create.jpg" width="180" alt="Create"/> | <img src="docs/screenshots/tasks.jpg" width="180" alt="Tasks"/> | <img src="docs/screenshots/assets_output.jpg" width="180" alt="Assets Output"/> | <img src="docs/screenshots/assets_input.jpg" width="180" alt="Assets Input"/> |

---

## 1. Key Features

- **Dynamic Workflow Forms**: No hardcoded UI per workflow. The app reads ComfyUI node schemas (`/object_info`) and workflow JSONs to dynamically render media pickers, prompt editors, multi-LoRA selectors, sliders, dropdowns, and switches.
- **Creation & Enhancement**:
  - Pick media directly from **device gallery/files**, **server `input`**, or **server `output`** (selecting from `output` automatically imports into `input` for nodes to read).
  - **AI Prompt Enhancement** (compatible with any OpenAI-format API), **Skill Management** (import `.md` / `.txt` / `.zip`), and **Workflow-specific Prompt Presets** (organized in collapsible workflow groups).
  - Supports **workflow parameter drafts**, random seed dice, and optional **VRAM cleanup** before submission.
- **Live Tasks & Logs**: Real-time WebSocket progress, execution logs, and duration tracking; survives backgrounding and supports one-tap **Regenerate** with the original workflow and parameters.
- **Assets & Privacy**: Browse images, videos, audio, and text in `output` / `input` with metadata inspection (Seed / Steps / CFG / Model / Prompt), batch deletion, gallery saving, one-tap forwarding to Img2Img / Img2Vid, and **NSFW Privacy Mode**.
- **Built-in Tools**: **Image Compare** tool (pick from device, `input`, or `output`; supports Side-by-Side, Top/Bottom, Horizontal Slider, and Vertical Slider).
- **Bilingual & Remote Ready**: Instant **Chinese / English** switching in **Settings → General** (defaults to Chinese), and supports HTTP/HTTPS, `Bearer / X-Access-Token`, and `BasicAuth` (`user:password`).

---

## 2. Workflow & Node Naming Protocol

ComfyMobile does **not** dump every desktop workflow and low-level node onto your phone. Instead, the `mobile-` prefix lets you control exactly what appears on mobile.

### 1. Workflow Filename Convention (API Format Required)

In desktop ComfyUI, use **File → Export (API)** to save `.json` workflows into your ComfyUI workflows directory (default: `user/default/workflows/`, customizable in Settings). Filenames must follow:

```text
mobile-<type_code>-<custom_name>.json
```

Supported type codes:

| Code | Category | Example |
|---|---|---|
| `t2i` | Text2Img | `mobile-t2i-portrait.json` |
| `i2i` | Img2Img | `mobile-i2i-inpaint.json` |
| `t2v` | Text2Vid | `mobile-t2v-wan22.json` |
| `i2v` | Img2Vid | `mobile-i2v-animate.json` |
| `fl2v` | First-Last Frame | `mobile-fl2v-transition.json` |
| `v2v` | Video Edit | `mobile-v2v-edit.json` |
| `other` | Other | `mobile-other-caption.json` |

> **Tip**: Workflows without the `mobile-` prefix are automatically ignored by the app.

### 2. Node Title Convention (Exposed Mobile Inputs)

In ComfyUI, right-click any node you want to adjust from your phone → **Properties / Title**, and rename it to:

```text
mobile-<Mobile Display Name>
```

Examples:
- Rename `LoadImage` to `mobile-Reference Image` → renders an image upload card titled "Reference Image".
- Rename `VHS_LoadVideo` to `mobile-Source Video` → renders a video upload card titled "Source Video".
- Rename `PrimitiveStringMultiline` to `mobile-Positive Prompt` → renders a multiline prompt box with AI Enhance, Clear, Done, and preset chips.
- Rename `PrimitiveInt` / `PrimitiveFloat` / `PrimitiveBoolean` to `mobile-Frames` / `mobile-Limit FPS` → renders numeric inputs or switches.

Nodes without the `mobile-` prefix (model loaders, samplers, VAEs, acceleration nodes, etc.) stay untouched in the background.

---

## 3. Special Node Adaptations

Several complex nodes have dedicated mobile adaptations (see [MobileWorkflowParser.kt](app/src/main/java/com/comfyui/mobile/data/local/MobileWorkflowParser.kt)):

1. **Director Node (`MiniMaxH3Director`)**:
   - Automatically detects the active mode (T2V / I2V / First-Last Frame / V2V / Multi-Ref Audio-Video).
   - Splits nested parameters into clean mobile controls (First/Last Frame, Ref Images/Videos/Audio 1–3, Duration, Aspect Ratio, Megapixels, FPS, Audio Mode) and writes them back on submission.
2. **Multi-LoRA Loader (`Power Lora Loader (rgthree)`)**:
   - Prefixing with `mobile-` renders a clean **dynamic LoRA list card** with searchable picker (with persistent search history), per-LoRA toggles, strength sliders (`0.00 ~ 1.00`), and removal.
3. **Video Loaders (`VHS_LoadVideo` / `LoadVideo`)**:
   - Hides redundant fields (`force_rate`, `format`, `select_every_nth`, `custom_width`) and presents a clean video picker/upload card.
4. **Prompts vs. Plain Strings**:
   - Nodes with `prompt` / `text` / `提示词` markers are grouped under **Prompts** (with Skill binding, AI Enhance, Undo, and preset chips); other strings appear compactly under **Parameters**.
5. **Random Seed (`Seed`)**:
   - Automatically attaches a dice button to generate random integer seeds.

---

## 4. Companion Node Asset Server (`server/proxy-server.js`)

ComfyUI's native API has limited support for paginated `output`/`input` browsing, server-side video first-frame thumbnails, cached `/object_info`, physical file deletion, and media metadata inspection. The included lightweight Node.js server (default port **`18189`**) unlocks all of these.

> **Note**: The app still works for basic workflow submission without the Node server, while starting the Node server unlocks fast asset browsing, thumbnails, video covers, deletion, and picking from `input`/`output`.

### Deployment (Desktop / Windows or Linux)

1. Install **Node.js** (v18+ recommended), and optionally **ffmpeg** on `PATH` for automatic video first-frame thumbnails.
2. Install dependencies inside `server/`:
   ```bash
   cd server
   npm install
   ```
3. Copy and edit `server/config.json`:
   ```bash
   cp config.json.example config.json
   ```
   ```json
   {
     "comfyuiRoot": "C:\\path\\to\\ComfyUI",
     "port": 18189,
     "accessToken": ""
   }
   ```
   - `comfyuiRoot`: Path to your ComfyUI root folder (containing `main.py`, `input`, `output`, `user`).
   - `port`: Default `18189` (can also be overridden via the `PORT` environment variable).
   - `accessToken`: Optional secret token for public access (leave empty to disable).
4. Start the server:
   ```bash
   node proxy-server.js
   ```
   Windows users can also customize `start_comfyui_with_server.bat` or `server/start_server.bat`.

---

## 5. Connecting from Mobile & Tips

1. **LAN Connection**
   - Launch ComfyUI with `--listen 0.0.0.0` (e.g., `python main.py --listen 0.0.0.0 --port 8188`) and allow ports `8188` and `18189` in your firewall.
   - Enter your desktop LAN IP and port in **Settings → ComfyUI Connection**.
   - Keep **Settings → Node Asset Server** port as `18189` (leaving the host blank reuses the ComfyUI host).

2. **Public / Remote Access**
   - If your ComfyUI server is reachable over the public internet (via reverse proxy, tunneling, VPN, etc.), you can use the app remotely in the exact same way.
   - Enter your `http://` or `https://` URL and port in Settings; if authentication is enabled, fill in your token or `user:password` under **Settings → General → Access Token / BasicAuth**.

3. **NSFW Privacy Mode**
   - Toggle in **Settings → General → NSFW Mode**.
   - Outputs from tasks submitted while NSFW Mode is on are automatically tagged NSFW and blurred/hidden in Assets until tapped.
   - Prompt presets can be marked as "NSFW Preset"; turning off NSFW Mode hides all NSFW presets, assets, and tool picker entries.

4. **Quick Tips**
   - After downloading new LoRAs or installing custom nodes, tap **Settings → ComfyUI Connection → Refresh Nodes**.
   - Switch between **简体中文** and **English** anytime in **Settings → General → Language**.

---

## 6. License & Support

- Released under the **MIT License** for personal learning and workflow productivity research.
- If ComfyMobile helps your workflow, you can buy the author a coffee under **Settings → Donate** in the app!
