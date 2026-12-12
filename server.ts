import express from 'express';
import fs from 'fs';
import path from 'path';
import { createServer as createViteServer } from 'vite';

const PORT = 3000;
const ROOT_DIR = process.cwd();
const ANDROID_DIR = path.join(ROOT_DIR, 'android-yadu');
const WORKFLOW_FILE = path.join(ROOT_DIR, '.github', 'workflows', 'android-build.yml');
const README_FILE = path.join(ROOT_DIR, 'ANDROID_README.md');

// Minimal CRC-32 + Store ZIP builder (zero external deps)
const CRC_TABLE = (() => {
  const tbl = new Uint32Array(256);
  for (let i = 0; i < 256; i++) {
    let c = i;
    for (let k = 0; k < 8; k++) {
      c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    tbl[i] = c >>> 0;
  }
  return tbl;
})();

function crc32(buf: Buffer): number {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

function buildZipBuffer(entries: Array<{ archivePath: string; data: Buffer }>): Buffer {
  const localChunks: Buffer[] = [];
  const centralChunks: Buffer[] = [];
  let offset = 0;

  for (const entry of entries) {
    const nameBuf = Buffer.from(entry.archivePath, 'utf8');
    const crc = crc32(entry.data);
    const size = entry.data.length;

    const localHeader = Buffer.alloc(30);
    localHeader.writeUInt32LE(0x04034b50, 0);
    localHeader.writeUInt16LE(20, 4);
    localHeader.writeUInt16LE(0, 6);
    localHeader.writeUInt16LE(0, 8);
    localHeader.writeUInt16LE(0, 10);
    localHeader.writeUInt16LE(0, 12);
    localHeader.writeUInt32LE(crc, 14);
    localHeader.writeUInt32LE(size, 18);
    localHeader.writeUInt32LE(size, 22);
    localHeader.writeUInt16LE(nameBuf.length, 26);
    localHeader.writeUInt16LE(0, 28);

    localChunks.push(localHeader, nameBuf, entry.data);

    const centralHeader = Buffer.alloc(46);
    centralHeader.writeUInt32LE(0x02014b50, 0);
    centralHeader.writeUInt16LE(20, 4);
    centralHeader.writeUInt16LE(20, 6);
    centralHeader.writeUInt16LE(0, 8);
    centralHeader.writeUInt16LE(0, 10);
    centralHeader.writeUInt16LE(0, 12);
    centralHeader.writeUInt16LE(0, 14);
    centralHeader.writeUInt32LE(crc, 16);
    centralHeader.writeUInt32LE(size, 20);
    centralHeader.writeUInt32LE(size, 24);
    centralHeader.writeUInt16LE(nameBuf.length, 28);
    centralHeader.writeUInt16LE(0, 30);
    centralHeader.writeUInt16LE(0, 32);
    centralHeader.writeUInt16LE(0, 34);
    centralHeader.writeUInt16LE(0, 36);
    centralHeader.writeUInt32LE(0, 38);
    centralHeader.writeUInt32LE(offset, 42);

    centralChunks.push(centralHeader, nameBuf);
    offset += 30 + nameBuf.length + size;
  }

  const centralDir = Buffer.concat(centralChunks);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(0x06054b50, 0);
  eocd.writeUInt16LE(0, 4);
  eocd.writeUInt16LE(0, 6);
  eocd.writeUInt16LE(entries.length, 8);
  eocd.writeUInt16LE(entries.length, 10);
  eocd.writeUInt32LE(centralDir.length, 12);
  eocd.writeUInt32LE(offset, 16);
  eocd.writeUInt16LE(0, 20);

  return Buffer.concat([...localChunks, centralDir, eocd]);
}

function collectAndroidFiles(): Array<{ archivePath: string; fullPath: string }> {
  const results: Array<{ archivePath: string; fullPath: string }> = [];

  function walk(dir: string, prefix: string) {
    if (!fs.existsSync(dir)) return;
    const items = fs.readdirSync(dir, { withFileTypes: true });
    for (const item of items) {
      const full = path.join(dir, item.name);
      const rel = `${prefix}/${item.name}`;
      if (item.isDirectory()) {
        walk(full, rel);
      } else {
        results.push({ archivePath: rel, fullPath: full });
      }
    }
  }

  walk(ANDROID_DIR, 'android-yadu');
  if (fs.existsSync(WORKFLOW_FILE)) {
    results.push({ archivePath: '.github/workflows/android-build.yml', fullPath: WORKFLOW_FILE });
  }
  if (fs.existsSync(README_FILE)) {
    results.push({ archivePath: 'ANDROID_README.md', fullPath: README_FILE });
  }

  return results.sort((a, b) => a.archivePath.localeCompare(b.archivePath));
}

async function startServer() {
  const app = express();
  app.use(express.json());

  // Health endpoint
  app.get('/api/health', (_req, res) => {
    res.json({ ok: true, assistant: 'YADU', developer: 'Ankit Yadav', zeroCloudAiApi: true });
  });

  // List Android multi-module files
  app.get('/api/android-tree', (_req, res) => {
    const files = collectAndroidFiles().map((f) => ({
      path: f.archivePath,
      size: fs.statSync(f.fullPath).size,
    }));
    res.json({ files });
  });

  // Read single Android source file safely
  app.get('/api/android-file', (req, res) => {
    const requested = String(req.query.path || '');
    const files = collectAndroidFiles();
    const match = files.find((f) => f.archivePath === requested);
    if (!match) {
      res.status(404).json({ error: 'File not found' });
      return;
    }
    const content = fs.readFileSync(match.fullPath, 'utf8');
    res.json({ path: match.archivePath, content });
  });

  // Download complete Android Kotlin + Jetpack Compose + CI project as .zip
  app.get('/api/android-bundle.zip', (_req, res) => {
    const files = collectAndroidFiles();
    const entries = files.map((f) => ({
      archivePath: f.archivePath,
      data: fs.readFileSync(f.fullPath),
    }));
    const zipBuffer = buildZipBuffer(entries);
    res.setHeader('Content-Type', 'application/zip');
    res.setHeader('Content-Disposition', 'attachment; filename="yadu-android-project.zip"');
    res.send(zipBuffer);
  });

  // Optional non-AI public weather lookup (Open-Meteo, zero API keys)
  app.get('/api/online/weather', async (req, res) => {
    const city = String(req.query.city || 'Nawada').trim();
    try {
      const geoUrl = `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(city)}&count=1&language=en&format=json`;
      const geoResp = await fetch(geoUrl);
      const geoData = (await geoResp.json()) as {
        results?: Array<{ name: string; country: string; latitude: number; longitude: number }>;
      };
      const loc = geoData.results?.[0];
      if (!loc) {
        res.status(404).json({ error: `Location "${city}" not found` });
        return;
      }
      const wxUrl = `https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}&current=temperature_2m,relative_humidity_2m,wind_speed_10m`;
      const wxResp = await fetch(wxUrl);
      const wxData = (await wxResp.json()) as {
        current?: { temperature_2m: number; relative_humidity_2m: number; wind_speed_10m: number };
      };
      res.json({
        city: loc.name,
        country: loc.country,
        temperatureC: wxData.current?.temperature_2m,
        humidity: wxData.current?.relative_humidity_2m,
        windKmh: wxData.current?.wind_speed_10m,
      });
    } catch {
      res.status(502).json({ error: 'Public weather service unreachable' });
    }
  });

  // Optional non-AI public news headlines (HackerNews Algolia public API)
  app.get('/api/online/news', async (_req, res) => {
    try {
      const resp = await fetch('https://hn.algolia.com/api/v1/search?tags=front_page&hitsPerPage=5');
      const data = (await resp.json()) as {
        hits?: Array<{ title: string; url: string }>;
      };
      const items = (data.hits || []).slice(0, 5).map((h) => ({
        title: h.title,
        url: h.url || 'https://news.ycombinator.com',
      }));
      res.json({ headlines: items });
    } catch {
      res.status(502).json({ error: 'Public headlines unreachable' });
    }
  });

  if (process.env.NODE_ENV === 'production') {
    const distDir = path.join(ROOT_DIR, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  } else {
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`YADU server running on http://localhost:${PORT}`);
  });
}

startServer();
