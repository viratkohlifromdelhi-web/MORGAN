import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.PREVIEW_PORT || process.env.PORT || 3000);

const APK_CANDIDATES = [
  {
    variant: 'release',
    apkPath: path.join(__dirname, 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk'),
    metadataPath: path.join(__dirname, 'app', 'build', 'outputs', 'apk', 'release', 'output-metadata.json'),
  },
  {
    variant: 'debug',
    apkPath: path.join(__dirname, 'app', 'build', 'outputs', 'apk', 'debug', 'app-debug.apk'),
    metadataPath: path.join(__dirname, 'app', 'build', 'outputs', 'apk', 'debug', 'output-metadata.json'),
  },
  {
    variant: 'synced',
    apkPath: path.join(__dirname, 'releases', 'morgan-latest.apk'),
    metadataPath: path.join(__dirname, 'app', 'build', 'outputs', 'apk', 'debug', 'output-metadata.json'),
  },
  {
    variant: 'cached',
    apkPath: path.join(__dirname, '.build-outputs', 'app-debug.apk'),
    metadataPath: path.join(__dirname, 'app', 'build', 'outputs', 'apk', 'debug', 'output-metadata.json'),
  },
];

const VERSION_PROPERTIES_PATH = path.join(__dirname, 'version.properties');

function readVersionProperties() {
  const result = { versionName: '2.16', versionCode: 118 };
  if (!fs.existsSync(VERSION_PROPERTIES_PATH)) return result;
  try {
    const raw = fs.readFileSync(VERSION_PROPERTIES_PATH, 'utf8');
    for (const line of raw.split(/\r?\n/)) {
      const idx = line.indexOf('=');
      if (idx <= 0) continue;
      const key = line.slice(0, idx).trim();
      const val = line.slice(idx + 1).trim();
      if (key === 'VERSION_NAME' && val) result.versionName = val;
      if (key === 'VERSION_CODE' && /^\d+$/.test(val)) result.versionCode = Number(val);
    }
  } catch {
    // Fall back to defaults
  }
  return result;
}

function selectNewestApk() {
  const available = [];
  for (const candidate of APK_CANDIDATES) {
    if (!fs.existsSync(candidate.apkPath)) continue;
    const stat = fs.statSync(candidate.apkPath);
    if (!stat.isFile() || stat.size <= 0) continue;
    available.push({ ...candidate, stat });
  }
  if (!available.length) return null;
  available.sort((a, b) => b.stat.mtimeMs - a.stat.mtimeMs);
  return available[0];
}

function resolveApkInfo() {
  const baseline = readVersionProperties();
  let versionName = baseline.versionName;
  let versionCode = baseline.versionCode;
  let applicationId = 'com.aistudio.morganchat.kmpzqx';

  const selected = selectNewestApk();
  const metadataPath = selected?.metadataPath || APK_CANDIDATES[1].metadataPath;

  if (fs.existsSync(metadataPath)) {
    try {
      const meta = JSON.parse(fs.readFileSync(metadataPath, 'utf8'));
      applicationId = meta.applicationId || applicationId;
      const el = Array.isArray(meta.elements) ? meta.elements[0] : null;
      if (el) {
        if (el.versionName) versionName = String(el.versionName);
        if (el.versionCode != null) versionCode = Number(el.versionCode);
      }
    } catch {
      // Fall back to version.properties
    }
  }

  const downloadFileName = `Morgan-v${versionName}-b${versionCode}.apk`;

  if (!selected) {
    return {
      exists: false,
      apkPath: null,
      sizeMb: '0.0',
      updatedAt: 'Not built',
      shaShort: '',
      versionName,
      versionCode,
      applicationId,
      downloadFileName,
    };
  }

  const stat = selected.stat;
  const sizeMb = (stat.size / (1024 * 1024)).toFixed(1);
  const updatedAt = stat.mtime.toISOString().replace('T', ' ').slice(0, 16) + ' UTC';
  let shaShort = '';
  try {
    const hash = crypto.createHash('sha256');
    hash.update(fs.readFileSync(selected.apkPath));
    shaShort = hash.digest('hex').slice(0, 12);
  } catch {
    shaShort = '';
  }

  return {
    exists: true,
    apkPath: selected.apkPath,
    sizeMb,
    updatedAt,
    shaShort,
    versionName,
    versionCode,
    applicationId,
    downloadFileName,
  };
}

function renderHtml(info) {
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <meta http-equiv="Cache-Control" content="no-cache, no-store, must-revalidate" />
  <meta http-equiv="Pragma" content="no-cache" />
  <meta http-equiv="Expires" content="0" />
  <title>Morgan — Android App</title>
  <style>
    :root {
      color-scheme: dark;
      --bg: #09090d;
      --surface: #13131a;
      --elevated: #1b1b24;
      --border: rgba(255, 255, 255, 0.08);
      --text: #f5f6fa;
      --muted: #9499ad;
      --accent: linear-gradient(135deg, #8b5cf6 0%, #ec4899 55%, #f59e0b 100%);
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 24px;
      background: radial-gradient(circle at top center, rgba(139, 92, 246, 0.14), transparent 48%), var(--bg);
      color: var(--text);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Inter, sans-serif;
    }
    .card {
      width: 100%;
      max-width: 460px;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 20px;
      padding: 28px;
    }
    .brand {
      display: flex;
      align-items: center;
      gap: 14px;
      margin-bottom: 20px;
    }
    .monogram {
      width: 52px;
      height: 52px;
      border-radius: 50%;
      background: var(--accent);
      display: grid;
      place-items: center;
      font-weight: 800;
      font-size: 22px;
      color: #fff;
      flex-shrink: 0;
    }
    h1 {
      margin: 0;
      font-size: 24px;
      font-weight: 800;
      letter-spacing: -0.02em;
    }
    .sub {
      margin: 4px 0 0;
      font-size: 13px;
      color: var(--muted);
    }
    .desc {
      margin: 0 0 20px;
      font-size: 14px;
      line-height: 1.55;
      color: var(--muted);
    }
    .meta-grid {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      gap: 10px;
      margin-bottom: 22px;
    }
    .meta-item {
      background: var(--elevated);
      border: 1px solid var(--border);
      border-radius: 14px;
      padding: 12px 14px;
    }
    .meta-label {
      font-size: 11px;
      text-transform: uppercase;
      letter-spacing: 0.06em;
      color: var(--muted);
      margin-bottom: 4px;
    }
    .meta-val {
      font-size: 14px;
      font-weight: 700;
      color: var(--text);
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .cta {
      display: flex;
      align-items: center;
      justify-content: center;
      width: 100%;
      height: 48px;
      border-radius: 999px;
      background: var(--accent);
      color: #fff;
      text-decoration: none;
      font-weight: 700;
      font-size: 15px;
      transition: opacity 0.15s ease;
    }
    .cta:hover { opacity: 0.92; }
    .note {
      margin: 14px 0 0;
      font-size: 12px;
      line-height: 1.5;
      color: var(--muted);
      text-align: center;
    }
  </style>
</head>
<body>
  <main class="card">
    <div class="brand">
      <div class="monogram">M</div>
      <div>
        <h1>Morgan</h1>
        <p class="sub">Native Android (Kotlin &amp; Jetpack Compose)</p>
      </div>
    </div>
    <p class="desc">
      Real-time messaging, Connect with the World directory, Ludo multiplayer, and Admin inspector built for Android phones and tablets.
    </p>
    <div class="meta-grid">
      <div class="meta-item">
        <div class="meta-label">Version</div>
        <div class="meta-val">v${info.versionName} (${info.versionCode})</div>
      </div>
      <div class="meta-item">
        <div class="meta-label">APK Size</div>
        <div class="meta-val">${info.sizeMb} MB</div>
      </div>
      <div class="meta-item">
        <div class="meta-label">Package ID</div>
        <div class="meta-val" title="${info.applicationId}">${info.applicationId}</div>
      </div>
      <div class="meta-item">
        <div class="meta-label">SHA-256</div>
        <div class="meta-val">${info.shaShort || 'Ready'}</div>
      </div>
    </div>
    ${
      info.exists
        ? `<a class="cta" href="/download/${info.downloadFileName}" download="${info.downloadFileName}">Download Morgan APK (v${info.versionName})</a>`
        : `<div class="note">APK build not found yet. Run Gradle build to generate morgan-latest.apk.</div>`
    }
    <p class="note">
      Updated ${info.updatedAt}. Install on Android directly or push to GitHub to publish a Firebase-configured APK via GitHub Actions.
    </p>
  </main>
</body>
</html>`;
}

const NO_CACHE_HEADERS = {
  'Cache-Control': 'no-store, no-cache, must-revalidate, proxy-revalidate',
  Pragma: 'no-cache',
  Expires: '0',
};

const server = http.createServer((req, res) => {
  const urlPath = (req.url || '/').split('?')[0];

  if (urlPath === '/health') {
    res.writeHead(200, { 'Content-Type': 'application/json', ...NO_CACHE_HEADERS });
    res.end(JSON.stringify({ status: 'ok' }));
    return;
  }

  if (
    urlPath === '/download/morgan-latest.apk' ||
    urlPath === '/releases/morgan-latest.apk' ||
    /^\/download\/Morgan-[A-Za-z0-9._-]+\.apk$/.test(urlPath)
  ) {
    const info = resolveApkInfo();
    if (!info.exists || !info.apkPath) {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8', ...NO_CACHE_HEADERS });
      res.end('APK not found');
      return;
    }
    const stat = fs.statSync(info.apkPath);
    res.writeHead(200, {
      'Content-Type': 'application/vnd.android.package-archive',
      'Content-Disposition': `attachment; filename="${info.downloadFileName}"`,
      'Content-Length': stat.size,
      ...NO_CACHE_HEADERS,
    });
    fs.createReadStream(info.apkPath).pipe(res);
    return;
  }

  const info = resolveApkInfo();
  res.writeHead(200, {
    'Content-Type': 'text/html; charset=utf-8',
    ...NO_CACHE_HEADERS,
  });
  res.end(renderHtml(info));
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Morgan Android preview server listening on http://0.0.0.0:${PORT}`);
});
