const express = require('express');
const cors = require('cors');
const fs = require('fs');
const fsp = fs.promises;
const path = require('path');
const crypto = require('crypto');
const zlib = require('zlib');
const http = require('http');
const https = require('https');
const { execFile } = require('child_process');

// 读取可选 config.json
let fileConfig = {};
const configPath = path.join(__dirname, 'config.json');
if (fs.existsSync(configPath)) {
  try {
    fileConfig = JSON.parse(fs.readFileSync(configPath, 'utf8'));
  } catch (e) {
    console.warn('[WARN] 读取 config.json 失败:', e.message);
  }
}

const PORT = Number(process.env.PORT || fileConfig.port || 18189);
const ACCESS_TOKEN = (process.env.ACCESS_TOKEN || fileConfig.accessToken || '').trim();
const COMFYUI_ROOT = process.env.COMFYUI_DIR || fileConfig.comfyuiRoot || path.resolve(__dirname, '..');
const OUTPUT_DIR = path.join(COMFYUI_ROOT, 'output');
const INPUT_DIR = path.join(COMFYUI_ROOT, 'input');
const USERDATA_DIR = process.env.USERDATA_DIR || fileConfig.userdataDir || path.join(COMFYUI_ROOT, 'user', 'default');
const COMFYUI_LOCAL_URL = (process.env.COMFYUI_LOCAL_URL || fileConfig.comfyuiLocalUrl || 'http://127.0.0.1:8188').replace(/\/+$/, '');
const THUMB_CACHE_DIR = path.join(__dirname, '.thumb_cache');

let hasFfmpeg = false;
execFile('ffmpeg', ['-version'], { timeout: 3000 }, (err) => {
  hasFfmpeg = !err;
  console.log(`[INFO] ffmpeg available: ${hasFfmpeg}`);
});

const EXT_KIND_MAP = {
  // 图片
  '.png': 'image',
  '.jpg': 'image',
  '.jpeg': 'image',
  '.webp': 'image',
  '.gif': 'image',
  '.bmp': 'image',
  '.avif': 'image',
  // 视频
  '.mp4': 'video',
  '.webm': 'video',
  '.mov': 'video',
  '.mkv': 'video',
  '.avi': 'video',
  // 文本
  '.txt': 'text',
  '.json': 'text',
  '.csv': 'text',
  '.md': 'text',
  // 音频
  '.mp3': 'audio',
  '.wav': 'audio',
  '.flac': 'audio',
  '.ogg': 'audio',
  '.m4a': 'audio',
};

function classifyFile(filename) {
  const ext = path.extname(filename).toLowerCase();
  return EXT_KIND_MAP[ext] || null;
}

function resolveTargetDir(dirParam) {
  return String(dirParam || 'output').toLowerCase() === 'input' ? INPUT_DIR : OUTPUT_DIR;
}

function isSafeRootFilename(baseDir, name) {
  if (typeof name !== 'string' || !name.trim()) return false;
  if (name.includes('/') || name.includes('\\') || name.includes('..')) return false;
  const resolved = path.resolve(baseDir, name);
  const baseResolved = path.resolve(baseDir);
  return resolved.startsWith(baseResolved + path.sep);
}

async function scanRootFiles(baseDir) {
  if (!fs.existsSync(baseDir)) {
    return [];
  }
  const entries = await fsp.readdir(baseDir, { withFileTypes: true });
  const files = [];
  for (const entry of entries) {
    // 仅保留根目录普通文件，自动过滤所有多级子目录与无关文件
    if (!entry.isFile()) continue;
    const kind = classifyFile(entry.name);
    if (!kind) continue;
    try {
      const stat = await fsp.stat(path.join(baseDir, entry.name));
      files.push({
        filename: entry.name,
        kind,
        size: stat.size,
        createdAt: Math.round(stat.mtimeMs),
      });
    } catch {
      // 忽略正在写入或已移除的瞬时文件
    }
  }
  // 按修改/创建时间倒序，最新在前
  files.sort((a, b) => b.createdAt - a.createdAt);
  return files;
}

function generateVideoThumb(videoPath, outPath) {
  return new Promise((resolve, reject) => {
    execFile(
      'ffmpeg',
      ['-y', '-ss', '0', '-i', videoPath, '-vframes', '1', '-vf', 'scale=480:-1', '-q:v', '4', outPath],
      { timeout: 15000 },
      (err) => {
        if (err || !fs.existsSync(outPath)) {
          reject(err || new Error('缩略图生成失败'));
        } else {
          resolve(outPath);
        }
      }
    );
  });
}

const app = express();
app.use(cors());
app.use(express.json({ limit: '1mb' }));

function tokenMatches(candidate, expected) {
  if (!candidate || candidate.length !== expected.length) return false;
  return crypto.timingSafeEqual(Buffer.from(candidate), Buffer.from(expected));
}

if (ACCESS_TOKEN) {
  console.log('[SECURITY] Access token authentication ENABLED');
  app.use((req, res, next) => {
    const authHeader = (req.headers['authorization'] || '').trim();
    const bearer = authHeader.toLowerCase().startsWith('bearer ') ? authHeader.slice(7).trim() : '';
    let basicMatched = false;
    if (authHeader.toLowerCase().startsWith('basic ')) {
      const decoded = Buffer.from(authHeader.slice(6).trim(), 'base64').toString('utf8');
      const normalizedExpected = ACCESS_TOKEN.includes(';') ? ACCESS_TOKEN.replace(';', ':') : ACCESS_TOKEN;
      basicMatched = tokenMatches(decoded, normalizedExpected);
    }
    const customHeader = (req.headers['x-access-token'] || '').trim();
    const queryToken = typeof req.query.token === 'string' ? req.query.token.trim() : '';
    if (
      basicMatched ||
      tokenMatches(bearer, ACCESS_TOKEN) ||
      tokenMatches(customHeader, ACCESS_TOKEN) ||
      tokenMatches(queryToken, ACCESS_TOKEN)
    ) {
      return next();
    }
    return res.status(401).json({ error: 'Unauthorized: invalid or missing access token' });
  });
}

app.head('/health', (_req, res) => {
  res.status(200).end();
});

app.get('/health', (_req, res) => {
  res.json({
    ok: true,
    port: PORT,
    hasFfmpeg,
    comfyuiRoot: COMFYUI_ROOT,
    outputDir: OUTPUT_DIR,
    inputDir: INPUT_DIR,
    outputExists: fs.existsSync(OUTPUT_DIR),
    inputExists: fs.existsSync(INPUT_DIR),
  });
});

/**
 * 分页获取 output 或 input 根目录资产
 * Query: dir (output|input), page (默认 1), pageSize (默认 10, 最大 100), kind (all|image|video|text|audio)
 */
app.get('/assets', async (req, res) => {
  try {
    const dirName = String(req.query.dir || 'output').toLowerCase() === 'input' ? 'input' : 'output';
    const baseDir = resolveTargetDir(dirName);
    const page = Math.max(1, parseInt(req.query.page, 10) || 1);
    const pageSize = Math.min(100, Math.max(1, parseInt(req.query.pageSize, 10) || 10));
    const kind = String(req.query.kind || 'all').toLowerCase();

    const allFiles = await scanRootFiles(baseDir);
    const counts = {
      all: allFiles.length,
      image: 0,
      video: 0,
      text: 0,
      audio: 0,
    };
    for (const f of allFiles) {
      if (counts[f.kind] !== undefined) counts[f.kind] += 1;
    }

    const filtered = kind === 'all' ? allFiles : allFiles.filter((f) => f.kind === kind);
    const total = filtered.length;
    const start = (page - 1) * pageSize;
    const items = filtered.slice(start, start + pageSize);

    res.json({
      dir: dirName,
      hasFfmpeg,
      items,
      total,
      page,
      pageSize,
      hasMore: start + items.length < total,
      counts,
    });
  } catch (err) {
    console.error('[ERROR] /assets:', err);
    res.status(500).json({ error: err.message || '读取资产目录失败' });
  }
});

/**
 * 使用 ffmpeg 提取并缓存视频首帧缩略图
 * Query: filename, dir (output|input)
 */
app.get('/video-thumb', async (req, res) => {
  try {
    if (!hasFfmpeg) {
      return res.status(404).json({ error: 'ffmpeg 不可用' });
    }
    const dirName = String(req.query.dir || 'output').toLowerCase() === 'input' ? 'input' : 'output';
    const baseDir = resolveTargetDir(dirName);
    const filename = String(req.query.filename || '');
    if (!isSafeRootFilename(baseDir, filename)) {
      return res.status(400).json({ error: '非法文件名' });
    }
    const videoPath = path.join(baseDir, filename);
    if (!fs.existsSync(videoPath)) {
      return res.status(404).json({ error: '视频文件不存在' });
    }
    const stat = await fsp.stat(videoPath);
    if (!fs.existsSync(THUMB_CACHE_DIR)) {
      await fsp.mkdir(THUMB_CACHE_DIR, { recursive: true });
    }
    const hash = crypto
      .createHash('md5')
      .update(`${dirName}:${filename}:${Math.round(stat.mtimeMs)}`)
      .digest('hex');
    const thumbPath = path.join(THUMB_CACHE_DIR, `${hash}.jpg`);

    if (!fs.existsSync(thumbPath)) {
      await generateVideoThumb(videoPath, thumbPath);
    }
    res.setHeader('Cache-Control', 'public, max-age=86400');
    return res.sendFile(thumbPath);
  } catch (err) {
    console.error('[ERROR] /video-thumb:', err.message);
    return res.status(500).json({ error: err.message || '生成视频缩略图失败' });
  }
});

/**
 * 物理删除 output 或 input 根目录下的指定文件
 * Body: { dir?: "output"|"input", filenames: ["xxx.png", ...] }
 */
app.delete('/assets', async (req, res) => {
  try {
    const dirName = String(req.body?.dir || 'output').toLowerCase() === 'input' ? 'input' : 'output';
    const baseDir = resolveTargetDir(dirName);
    const filenames = Array.isArray(req.body?.filenames) ? req.body.filenames : [];
    const deleted = [];
    const failed = [];

    for (const name of filenames) {
      if (!isSafeRootFilename(baseDir, name)) {
        failed.push({ filename: name, reason: '非法文件名' });
        continue;
      }
      const target = path.join(baseDir, name);
      try {
        if (fs.existsSync(target)) {
          await fsp.unlink(target);
        }
        deleted.push(name);
      } catch (e) {
        failed.push({ filename: name, reason: e.message });
      }
    }

    res.json({ dir: dirName, deleted, failed });
  } catch (err) {
    console.error('[ERROR] DELETE /assets:', err);
    res.status(500).json({ error: err.message || '删除文件失败' });
  }
});

// ========== 工作流与节点定义高速只读代理（支持 gzip 压缩） ==========

function sendJsonGzipped(req, res, buf) {
  const acceptEnc = String(req.headers['accept-encoding'] || '');
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  if (acceptEnc.includes('gzip') && buf.length > 1024) {
    zlib.gzip(buf, (err, gz) => {
      if (err) {
        res.send(buf);
        return;
      }
      res.setHeader('Content-Encoding', 'gzip');
      res.setHeader('Vary', 'Accept-Encoding');
      res.send(gz);
    });
  } else {
    res.send(buf);
  }
}

function isInsideDir(baseDir, targetPath) {
  const rel = path.relative(path.resolve(baseDir), path.resolve(targetPath));
  return rel === '' || (!rel.startsWith('..') && !path.isAbsolute(rel));
}

async function collectFilesRecursively(rootDir, currentDir, out) {
  const entries = await fsp.readdir(currentDir, { withFileTypes: true });
  for (const entry of entries) {
    const full = path.join(currentDir, entry.name);
    if (entry.isDirectory()) {
      await collectFilesRecursively(rootDir, full, out);
    } else if (entry.isFile()) {
      out.push(path.relative(rootDir, full).replace(/\\/g, '/'));
    }
  }
}

/**
 * 列出 ComfyUI user/default/<dir> 下的工作流文件列表
 */
app.get('/userdata', async (req, res) => {
  try {
    const cleanDir = String(req.query.dir || '').replace(/^\/+|\/+$/g, '');
    const targetDir = path.resolve(USERDATA_DIR, cleanDir);
    if (!isInsideDir(USERDATA_DIR, targetDir)) {
      return res.status(400).json({ error: '非法目录路径' });
    }
    if (!fs.existsSync(targetDir)) {
      return res.json([]);
    }
    const files = [];
    await collectFilesRecursively(targetDir, targetDir, files);
    sendJsonGzipped(req, res, Buffer.from(JSON.stringify(files), 'utf8'));
  } catch (err) {
    console.error('[ERROR] GET /userdata:', err);
    res.status(500).json({ error: err.message || '读取工作流目录失败' });
  }
});

/**
 * 读取 ComfyUI user/default/<path> 下的工作流 JSON（gzip 压缩传输）
 */
app.get('/userdata-file', async (req, res) => {
  try {
    const cleanPath = String(req.query.path || '').replace(/^\/+/, '');
    if (!cleanPath) {
      return res.status(400).json({ error: '缺少 path 参数' });
    }
    const targetFile = path.resolve(USERDATA_DIR, cleanPath);
    if (!isInsideDir(USERDATA_DIR, targetFile)) {
      return res.status(400).json({ error: '非法文件路径' });
    }
    if (!fs.existsSync(targetFile)) {
      return res.status(404).json({ error: '工作流文件不存在' });
    }
    const buf = await fsp.readFile(targetFile);
    sendJsonGzipped(req, res, buf);
  } catch (err) {
    console.error('[ERROR] GET /userdata-file:', err);
    res.status(500).json({ error: err.message || '读取工作流文件失败' });
  }
});

let objectInfoCache = { buf: null, gz: null, fetchedAt: 0 };
const OBJECT_INFO_TTL_MS = 5 * 60 * 1000;

function fetchLocalComfyObjectInfo() {
  return new Promise((resolve, reject) => {
    const targetUrl = `${COMFYUI_LOCAL_URL}/object_info`;
    const mod = targetUrl.startsWith('https://') ? https : http;
    const req = mod.get(targetUrl, { timeout: 30000 }, (resp) => {
      if (resp.statusCode !== 200) {
        resp.resume();
        return reject(new Error(`ComfyUI /object_info HTTP ${resp.statusCode}`));
      }
      const chunks = [];
      resp.on('data', (c) => chunks.push(c));
      resp.on('end', () => resolve(Buffer.concat(chunks)));
    });
    req.on('error', reject);
    req.on('timeout', () => {
      req.destroy(new Error('ComfyUI /object_info timeout'));
    });
  });
}

/**
 * 代理并内存缓存 ComfyUI /object_info（gzip 压缩传输，大幅加快 5Mbps 公网读取）
 */
app.get('/object_info', async (req, res) => {
  try {
    const forceRefresh = req.query.refresh === '1' || req.query.refresh === 'true';
    const now = Date.now();
    if (!forceRefresh && objectInfoCache.buf && (now - objectInfoCache.fetchedAt) < OBJECT_INFO_TTL_MS) {
      const acceptEnc = String(req.headers['accept-encoding'] || '');
      res.setHeader('Content-Type', 'application/json; charset=utf-8');
      if (acceptEnc.includes('gzip') && objectInfoCache.gz) {
        res.setHeader('Content-Encoding', 'gzip');
        res.setHeader('Vary', 'Accept-Encoding');
        return res.send(objectInfoCache.gz);
      }
      return res.send(objectInfoCache.buf);
    }

    const buf = await fetchLocalComfyObjectInfo();
    const gz = await new Promise((resolve) => zlib.gzip(buf, (e, out) => resolve(e ? null : out)));
    objectInfoCache = { buf, gz, fetchedAt: now };

    const acceptEnc = String(req.headers['accept-encoding'] || '');
    res.setHeader('Content-Type', 'application/json; charset=utf-8');
    if (acceptEnc.includes('gzip') && gz) {
      res.setHeader('Content-Encoding', 'gzip');
      res.setHeader('Vary', 'Accept-Encoding');
      return res.send(gz);
    }
    res.send(buf);
  } catch (err) {
    console.error('[ERROR] GET /object_info:', err);
    res.status(502).json({ error: err.message || '获取节点定义失败' });
  }
});

function generateImageThumb(imagePath, thumbPath) {
  return new Promise((resolve, reject) => {
    execFile(
      'ffmpeg',
      [
        '-y',
        '-i', imagePath,
        '-vf', "scale='min(540,iw)':-2",
        '-c:v', 'libwebp',
        '-quality', '75',
        thumbPath,
      ],
      { timeout: 8000 },
      (err) => {
        if (err) reject(err);
        else resolve(thumbPath);
      }
    );
  });
}

/**
 * 代理 /view（原图/视频直出支持 Range；带 preview 参数时用 ffmpeg 生成并缓存 540px WebP 缩略图，回退透传本机 ComfyUI）
 */
app.get('/view', async (req, res) => {
  try {
    const filename = String(req.query.filename || '');
    const subfolder = String(req.query.subfolder || '');
    const type = String(req.query.type || 'output').toLowerCase();
    const preview = String(req.query.preview || '');

    if (type === 'output' || type === 'input') {
      const rootDir = type === 'input' ? INPUT_DIR : OUTPUT_DIR;
      const candidate = path.resolve(rootDir, subfolder, filename);
      if (filename && isInsideDir(rootDir, candidate) && fs.existsSync(candidate) && fs.statSync(candidate).isFile()) {
        if (!preview) {
          return res.sendFile(candidate);
        }
        if (hasFfmpeg) {
          try {
            const stat = await fsp.stat(candidate);
            if (!fs.existsSync(THUMB_CACHE_DIR)) {
              await fsp.mkdir(THUMB_CACHE_DIR, { recursive: true });
            }
            const hash = crypto
              .createHash('md5')
              .update(`img:${type}:${subfolder}:${filename}:${Math.round(stat.mtimeMs)}`)
              .digest('hex');
            const thumbPath = path.join(THUMB_CACHE_DIR, `${hash}.webp`);
            if (!fs.existsSync(thumbPath)) {
              await generateImageThumb(candidate, thumbPath);
            }
            res.setHeader('Cache-Control', 'public, max-age=86400');
            return res.sendFile(thumbPath);
          } catch (thumbErr) {
            console.warn('[WARN] generateImageThumb fallback:', thumbErr.message);
          }
        }
      }
    }

    const qs = new URLSearchParams();
    for (const [k, v] of Object.entries(req.query)) {
      if (v !== undefined && v !== null) qs.set(k, String(v));
    }
    const targetUrl = `${COMFYUI_LOCAL_URL}/view?${qs.toString()}`;
    const mod = targetUrl.startsWith('https://') ? https : http;
    const headers = {};
    if (req.headers.range) headers.Range = req.headers.range;

    const proxyReq = mod.get(targetUrl, { headers, timeout: 60000 }, (proxyRes) => {
      res.status(proxyRes.statusCode || 200);
      for (const h of ['content-type', 'content-length', 'content-range', 'accept-ranges', 'cache-control', 'etag', 'last-modified']) {
        if (proxyRes.headers[h]) res.setHeader(h, proxyRes.headers[h]);
      }
      proxyRes.pipe(res);
    });
    proxyReq.on('error', (err) => {
      console.error('[ERROR] GET /view proxy:', err.message);
      if (!res.headersSent) res.status(502).json({ error: err.message || '代理 /view 失败' });
    });
    proxyReq.on('timeout', () => {
      proxyReq.destroy(new Error('ComfyUI /view timeout'));
    });
  } catch (err) {
    console.error('[ERROR] GET /view:', err);
    if (!res.headersSent) res.status(500).json({ error: err.message || '处理 /view 失败' });
  }
});

/**
 * 流式代理 POST /upload/image 到本机 ComfyUI，让手机上传参考图/视频/音频走高速 Node NAT 通道
 */
app.post('/upload/image', (req, res) => {
  try {
    const target = new URL(`${COMFYUI_LOCAL_URL}/upload/image`);
    const mod = target.protocol === 'https:' ? https : http;
    const headers = {};
    if (req.headers['content-type']) headers['content-type'] = req.headers['content-type'];
    if (req.headers['content-length']) headers['content-length'] = req.headers['content-length'];

    const proxyReq = mod.request(
      {
        hostname: target.hostname,
        port: target.port || (target.protocol === 'https:' ? 443 : 80),
        path: target.pathname + target.search,
        method: 'POST',
        headers,
        timeout: 120000,
      },
      (proxyRes) => {
        res.status(proxyRes.statusCode || 200);
        if (proxyRes.headers['content-type']) {
          res.setHeader('content-type', proxyRes.headers['content-type']);
        }
        proxyRes.pipe(res);
      }
    );
    proxyReq.on('error', (err) => {
      console.error('[ERROR] POST /upload/image proxy:', err.message);
      if (!res.headersSent) res.status(502).json({ error: err.message || '上传代理失败' });
    });
    proxyReq.on('timeout', () => {
      proxyReq.destroy(new Error('ComfyUI /upload/image timeout'));
    });
    req.pipe(proxyReq);
  } catch (err) {
    console.error('[ERROR] POST /upload/image:', err);
    if (!res.headersSent) res.status(500).json({ error: err.message || '处理上传失败' });
  }
});

// ========== 资产详细元数据提取（PNG ComfyUI 信息 / ffprobe 视频音频信息） ==========

function parsePngMetadata(buf) {
  const result = {};
  if (!buf || buf.length < 24) return result;
  const sig = '89504e470d0a1a0a';
  if (buf.subarray(0, 8).toString('hex') !== sig) return result;
  let offset = 8;
  while (offset + 8 <= buf.length) {
    const length = buf.readUInt32BE(offset);
    const type = buf.subarray(offset + 4, offset + 8).toString('ascii');
    const dataStart = offset + 8;
    const dataEnd = dataStart + length;
    if (dataEnd > buf.length) break;
    const data = buf.subarray(dataStart, dataEnd);
    if (type === 'IHDR' && length >= 8) {
      result.width = data.readUInt32BE(0);
      result.height = data.readUInt32BE(4);
    } else if (type === 'tEXt') {
      const nul = data.indexOf(0);
      if (nul > 0) {
        const key = data.subarray(0, nul).toString('latin1');
        const val = data.subarray(nul + 1).toString('utf8');
        if (key === 'prompt' || key === 'workflow' || key === 'parameters') {
          result[key] = val;
        }
      }
    } else if (type === 'iTXt') {
      const nul = data.indexOf(0);
      if (nul > 0) {
        const key = data.subarray(0, nul).toString('latin1');
        if (key === 'prompt' || key === 'workflow' || key === 'parameters') {
          const compFlag = data[nul + 1];
          let pos = nul + 3;
          const langEnd = data.indexOf(0, pos);
          if (langEnd >= 0) pos = langEnd + 1;
          const transEnd = data.indexOf(0, pos);
          if (transEnd >= 0) pos = transEnd + 1;
          const textBuf = data.subarray(pos);
          try {
            const val = compFlag === 1 ? zlib.inflateSync(textBuf).toString('utf8') : textBuf.toString('utf8');
            result[key] = val;
          } catch (_) {}
        }
      }
    } else if (type === 'IEND') {
      break;
    }
    offset = dataEnd + 4;
  }
  return result;
}

function extractComfySummary(promptJsonStr) {
  const out = {};
  if (!promptJsonStr) return out;
  try {
    const graph = JSON.parse(promptJsonStr);
    const prompts = [];
    for (const node of Object.values(graph)) {
      if (!node || typeof node !== 'object') continue;
      const cls = String(node.class_type || '').toLowerCase();
      const inputs = node.inputs || {};
      if (cls.includes('cliptextencode') || cls.includes('prompt')) {
        const t = inputs.text || inputs.prompt || inputs.global_prompt;
        if (typeof t === 'string' && t.trim()) prompts.push(t.trim());
      }
      if (!out.prompt && typeof inputs.global_prompt === 'string' && inputs.global_prompt.trim()) {
        out.prompt = inputs.global_prompt.trim();
      }
      if (!out.model) {
        const m = inputs.ckpt_name || inputs.unet_name || inputs.model_name;
        if (typeof m === 'string' && m.trim()) out.model = m.trim().split(/[\\/]/).pop();
      }
      if (out.seed === undefined && (inputs.seed !== undefined || inputs.noise_seed !== undefined)) {
        const s = inputs.seed ?? inputs.noise_seed;
        if (typeof s === 'number' || typeof s === 'string') out.seed = String(s);
      }
      if (out.steps === undefined && typeof inputs.steps === 'number') out.steps = String(inputs.steps);
      if (out.cfg === undefined && typeof inputs.cfg === 'number') out.cfg = String(inputs.cfg);
      if (!out.sampler && typeof inputs.sampler_name === 'string') {
        out.sampler = inputs.scheduler ? `${inputs.sampler_name} / ${inputs.scheduler}` : inputs.sampler_name;
      } else if (!out.sampler && typeof inputs.sampler === 'string') {
        out.sampler = inputs.scheduler ? `${inputs.sampler} / ${inputs.scheduler}` : inputs.sampler;
      }
    }
    if (!out.prompt && prompts.length > 0) out.prompt = prompts[0];
    if (prompts.length > 1 && prompts[1] !== out.prompt) out.negativePrompt = prompts[1];
  } catch (_) {}
  return out;
}

function probeMediaWithFfprobe(filePath) {
  return new Promise((resolve) => {
    execFile(
      'ffprobe',
      ['-v', 'quiet', '-print_format', 'json', '-show_format', '-show_streams', filePath],
      { timeout: 6000 },
      (err, stdout) => {
        if (err || !stdout) return resolve({});
        try {
          const info = JSON.parse(stdout);
          const streams = Array.isArray(info.streams) ? info.streams : [];
          const vStream = streams.find((s) => s.codec_type === 'video');
          const aStream = streams.find((s) => s.codec_type === 'audio');
          const fmt = info.format || {};
          const res = {};
          if (vStream) {
            if (vStream.width) res.width = Number(vStream.width);
            if (vStream.height) res.height = Number(vStream.height);
            if (vStream.codec_name) res.codec = String(vStream.codec_name).toUpperCase();
            const rateStr = String(vStream.r_frame_rate || vStream.avg_frame_rate || '');
            const parts = rateStr.split('/');
            if (parts.length === 2 && Number(parts[1]) > 0) {
              res.fps = Math.round((Number(parts[0]) / Number(parts[1])) * 10) / 10;
            }
          } else if (aStream) {
            if (aStream.codec_name) res.codec = String(aStream.codec_name).toUpperCase();
            if (aStream.sample_rate) res.sampleRate = Number(aStream.sample_rate);
          }
          if (fmt.duration) res.durationSec = Math.round(Number(fmt.duration) * 10) / 10;
          resolve(res);
        } catch (_) {
          resolve({});
        }
      }
    );
  });
}

app.get('/asset-meta', async (req, res) => {
  try {
    const dirName = String(req.query.dir || 'output').toLowerCase() === 'input' ? 'input' : 'output';
    const baseDir = resolveTargetDir(dirName);
    const filename = String(req.query.filename || '');
    const subfolder = String(req.query.subfolder || '');
    const target = path.resolve(baseDir, subfolder, filename);
    if (!filename || !isInsideDir(baseDir, target) || !fs.existsSync(target) || !fs.statSync(target).isFile()) {
      return res.status(404).json({ error: '文件不存在' });
    }
    const stat = await fsp.stat(target);
    const kind = classifyFile(filename) || 'file';
    const ext = path.extname(filename).replace('.', '').toUpperCase();
    const meta = {
      filename,
      dir: dirName,
      kind,
      format: ext,
      size: stat.size,
      createdAt: Math.round(stat.mtimeMs),
    };

    if (ext === 'PNG') {
      const buf = await fsp.readFile(target);
      const png = parsePngMetadata(buf);
      if (png.width) meta.width = png.width;
      if (png.height) meta.height = png.height;
      const summary = extractComfySummary(png.prompt);
      Object.assign(meta, summary);
      if (!meta.prompt && png.parameters) meta.prompt = png.parameters;
      meta.hasWorkflow = Boolean(png.workflow || png.prompt);
    } else if (kind === 'image' || kind === 'video' || kind === 'audio') {
      const probe = await probeMediaWithFfprobe(target);
      Object.assign(meta, probe);
    }

    res.json(meta);
  } catch (err) {
    console.error('[ERROR] GET /asset-meta:', err);
    res.status(500).json({ error: err.message || '读取元数据失败' });
  }
});

// 进程保活：捕获未处理异常，避免单次请求异常导致服务退出
process.on('uncaughtException', (err) => {
  console.error('[KEEPALIVE] uncaughtException:', err);
});

process.on('unhandledRejection', (reason) => {
  console.error('[KEEPALIVE] unhandledRejection:', reason);
});

const LISTEN_HOST = process.env.HOST || '::';
app.listen(PORT, LISTEN_HOST, () => {
  console.log(`ComfyUI Mobile Asset Server running at http://[${LISTEN_HOST}]:${PORT} (dual-stack IPv6 + IPv4)`);
  console.log(`Watching output dir: ${OUTPUT_DIR}`);
  console.log(`Watching input dir:  ${INPUT_DIR}`);
});
