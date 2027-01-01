import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');
const PORT = Number(process.env.DEV_PORT || process.env.PORT || 3000);
const HOST = '0.0.0.0';

function readText(rel) {
  try {
    return fs.readFileSync(path.join(ROOT, rel), 'utf8');
  } catch {
    return '';
  }
}

function readCargoVersion(rel) {
  const txt = readText(rel);
  const m = txt.match(/\[package\][\s\S]*?^version\s*=\s*"([^"]+)"/m);
  return m ? m[1] : 'unknown';
}

function readGradleVersion(rel) {
  const txt = readText(rel);
  const name = txt.match(/versionName\s*=\s*(?:System\.getenv\("OPENBRO_VERSION"\)\s*\?:\s*)?"([^"]+)"/);
  const code = txt.match(/versionCode\s*=\s*(\d+)/);
  return {
    versionName: name ? name[1] : 'unknown',
    versionCode: code ? code[1] : '?',
  };
}

function escapeHtml(str) {
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function renderHtml() {
  const rootVer = readCargoVersion('Cargo.toml');
  const coreVer = readCargoVersion('crates/openbro-core/Cargo.toml');
  const desktopVer = readCargoVersion('crates/openbro-desktop/Cargo.toml');
  const android = readGradleVersion('android/app/build.gradle.kts');
  const synced =
    rootVer === coreVer && rootVer === desktopVer && rootVer === android.versionName;

  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>openbro ${escapeHtml(rootVer)}</title>
  <link rel="icon" type="image/png" href="/assets/openbro-logo.png" />
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      min-height: 100vh;
      background: #000000;
      color: #eef1f6;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Inter, sans-serif;
      padding: 36px 20px 60px;
    }
    .wrap { max-width: 880px; margin: 0 auto; }
    header {
      display: flex;
      align-items: center;
      gap: 18px;
      padding-bottom: 24px;
      border-bottom: 1px solid rgba(255,255,255,0.08);
    }
    .logo-btn {
      width: 60px; height: 60px;
      border: 0; background: transparent; padding: 0;
      perspective: 280px; cursor: pointer; flex-shrink: 0;
    }
    .logo-frame {
      display: flex; width: 100%; height: 100%;
      overflow: hidden; border-radius: 13px; background: #000;
      transition: transform 120ms ease-out, box-shadow 180ms ease;
    }
    .logo-frame img {
      width: 100%; height: 100%; object-fit: cover; transform: scale(1.35);
    }
    h1 { font-size: 26px; font-weight: 700; letter-spacing: -0.02em; }
    .sub { color: #7d8696; font-size: 14px; margin-top: 4px; }
    .ver-pill {
      margin-left: auto;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: 12px;
      padding: 6px 12px;
      border-radius: 8px;
      background: ${synced ? 'rgba(16,185,129,0.12)' : 'rgba(255,36,36,0.14)'};
      border: 1px solid ${synced ? 'rgba(16,185,129,0.35)' : 'rgba(255,36,36,0.45)'};
      color: ${synced ? '#34d399' : '#ff6b6b'};
      white-space: nowrap;
    }
    .grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
      gap: 14px;
      margin-top: 24px;
    }
    .card {
      background: #0b0e13;
      border: 1px solid rgba(255,255,255,0.08);
      border-radius: 14px;
      padding: 18px;
    }
    .card h2 { font-size: 15px; margin-bottom: 6px; display: flex; justify-content: space-between; align-items: center; }
    .tag {
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: 11px; color: #ff6b6b;
    }
    .card p, .card li { font-size: 13px; color: #9ba5b7; line-height: 1.55; }
    .card ul { margin: 10px 0 0 16px; }
    code {
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: 12px;
      background: #141922;
      color: #eef1f6;
      padding: 2px 6px;
      border-radius: 5px;
    }
    .lab {
      margin-top: 24px;
      background: #0b0e13;
      border: 1px solid rgba(255,255,255,0.08);
      border-radius: 14px;
      padding: 18px;
    }
    .lab h2 { font-size: 15px; margin-bottom: 10px; }
    .input {
      width: 100%;
      background: #141922;
      border: 1px solid rgba(255,255,255,0.1);
      color: #eef1f6;
      padding: 10px 12px;
      border-radius: 9px;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: 12px;
      outline: none;
    }
    .input:focus { border-color: rgba(255,36,36,0.7); }
    .out {
      margin-top: 10px;
      padding: 10px 12px;
      background: #06080b;
      border: 1px solid rgba(255,255,255,0.06);
      border-radius: 9px;
      font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
      font-size: 12px;
      word-break: break-all;
      color: #34d399;
    }
    .meta { font-size: 12px; color: #7d8696; margin-top: 6px; }
  </style>
</head>
<body>
  <div class="wrap">
    <header>
      <button class="logo-btn" id="logoBtn" aria-label="openbro">
        <span class="logo-frame" id="logoFrame">
          <img src="/assets/openbro-logo.png" alt="openbro logo" />
        </span>
      </button>
      <div>
        <h1>openbro</h1>
        <p class="sub">Native cross-platform browser repository · built &amp; released via GitHub Actions</p>
      </div>
      <div class="ver-pill">${synced ? `v${escapeHtml(rootVer)} synced` : 'version mismatch'}</div>
    </header>

    <div class="grid">
      <div class="card">
        <h2>Android <span class="tag">v${escapeHtml(android.versionName)} (${escapeHtml(android.versionCode)})</span></h2>
        <p>Mozilla GeckoView 136 + Rust JNI core.</p>
        <ul>
          <li>Multi-tab switcher &amp; swipe-to-switch bar</li>
          <li>Built-in <strong>uBlock Origin</strong> with ON/OFF switch</li>
          <li><code>openbro-${escapeHtml(android.versionName)}-android.apk</code></li>
          <li><code>openbro-${escapeHtml(android.versionName)}-android.aab</code></li>
        </ul>
      </div>

      <div class="card">
        <h2>Linux <span class="tag">v${escapeHtml(desktopVer)}</span></h2>
        <p>Standalone desktop browser (<code>tao</code> + <code>wry</code> + <code>openbro-core</code>).</p>
        <ul>
          <li><code>openbro-${escapeHtml(desktopVer)}-x86_64.AppImage</code></li>
          <li><code>openbro_${escapeHtml(desktopVer)}_amd64.deb</code></li>
          <li><code>openbro-${escapeHtml(desktopVer)}-linux-x86_64.tar.gz</code></li>
        </ul>
      </div>

      <div class="card">
        <h2>Windows <span class="tag">v${escapeHtml(desktopVer)}</span></h2>
        <p>Standalone desktop browser (WebView2 + <code>openbro-core</code>).</p>
        <ul>
          <li><code>openbro-${escapeHtml(desktopVer)}-windows-x64-setup.exe</code></li>
          <li><code>openbro-${escapeHtml(desktopVer)}-windows-x64-portable.zip</code></li>
        </ul>
      </div>
    </div>

    <div class="lab">
      <h2>Live openbro-core Tracking Parameter Stripper</h2>
      <input
        id="urlInput"
        class="input"
        value="https://example.com/article?id=42&utm_source=twitter&fbclid=abc123&gclid=xyz"
      />
      <div id="urlOut" class="out"></div>
      <div id="urlMeta" class="meta"></div>
    </div>
  </div>

  <script>
    const logoBtn = document.getElementById('logoBtn');
    const logoFrame = document.getElementById('logoFrame');
    logoBtn.addEventListener('mousemove', (ev) => {
      const r = logoBtn.getBoundingClientRect();
      const px = (ev.clientX - r.left) / r.width - 0.5;
      const py = (ev.clientY - r.top) / r.height - 0.5;
      logoFrame.style.transform =
        'rotateX(' + (-py * 30).toFixed(1) + 'deg) rotateY(' + (px * 30).toFixed(1) + 'deg) scale(1.1)';
      logoFrame.style.boxShadow = '0 0 18px rgba(255,36,36,0.7)';
    });
    logoBtn.addEventListener('mouseleave', () => {
      logoFrame.style.transform = 'rotateX(0deg) rotateY(0deg) scale(1)';
      logoFrame.style.boxShadow = 'none';
    });

    const PARAMS = new Set([
      'utm_source','utm_medium','utm_campaign','utm_term','utm_content','utm_id',
      'fbclid','gclid','dclid','msclkid','twclid','ttclid','mc_cid','mc_eid',
      'igshid','yclid','_hsenc','_hsmi','mkt_tok'
    ]);
    const input = document.getElementById('urlInput');
    const out = document.getElementById('urlOut');
    const meta = document.getElementById('urlMeta');

    function update() {
      const raw = input.value.trim();
      try {
        const u = new URL(raw);
        const removed = [];
        for (const [k] of [...u.searchParams.entries()]) {
          const lk = k.toLowerCase();
          if (lk.startsWith('utm_') || PARAMS.has(lk)) {
            removed.push(k);
            u.searchParams.delete(k);
          }
        }
        out.textContent = u.toString();
        meta.textContent = removed.length
          ? 'Stripped (' + removed.length + '): ' + removed.join(', ')
          : 'Clean URL — no tracking parameters found.';
      } catch {
        out.textContent = raw;
        meta.textContent = 'Enter a valid http:// or https:// URL.';
      }
    }
    input.addEventListener('input', update);
    update();
  </script>
</body>
</html>`;
}

const server = http.createServer((req, res) => {
  const urlPath = (req.url || '/').split('?')[0];
  if (urlPath === '/assets/openbro-logo.png') {
    const logoPath = path.join(ROOT, 'assets', 'openbro-logo.png');
    if (fs.existsSync(logoPath)) {
      res.writeHead(200, { 'Content-Type': 'image/png', 'Cache-Control': 'public, max-age=3600' });
      fs.createReadStream(logoPath).pipe(res);
      return;
    }
  }
  res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
  res.end(renderHtml());
});

server.listen(PORT, HOST, () => {
  console.log(`openbro preview server listening at http://${HOST}:${PORT}`);
});
