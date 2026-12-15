import fs from 'node:fs';
import path from 'node:path';
import express from 'express';
import { createServer as createViteServer } from 'vite';

const PORT = 3000;
const ANDROID_ROOT = path.resolve(process.cwd(), 'android-yadu');

function collectFiles(dir: string, base: string, out: Array<{ path: string; size: number }>) {
  if (!fs.existsSync(dir)) return;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name.startsWith('.') || entry.name === 'build' || entry.name === '.gradle') continue;
    const full = path.join(dir, entry.name);
    const rel = path.posix.join(base, entry.name);
    if (entry.isDirectory()) {
      collectFiles(full, rel, out);
    } else {
      out.push({ path: rel, size: fs.statSync(full).size });
    }
  }
}

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let i = 0; i < 256; i++) {
    let c = i;
    for (let k = 0; k < 8; k++) {
      c = (c & 1) !== 0 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    table[i] = c >>> 0;
  }
  return table;
})();

function crc32(buf: Buffer): number {
  let crc = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    crc = CRC_TABLE[(crc ^ buf[i]) & 0xff] ^ (crc >>> 8);
  }
  return (crc ^ 0xffffffff) >>> 0;
}

function buildStoreZip(entries: Array<{ arcName: string; data: Buffer }>): Buffer {
  const localParts: Buffer[] = [];
  const centralParts: Buffer[] = [];
  let offset = 0;

  for (const entry of entries) {
    const nameBuf = Buffer.from(entry.arcName, 'utf8');
    const crc = crc32(entry.data);
    const size = entry.data.length;

    const localHeader = Buffer.alloc(30);
    localHeader.writeUInt32LE(0x04034b50, 0);
    localHeader.writeUInt16LE(20, 4);
    localHeader.writeUInt16LE(0x0800, 6);
    localHeader.writeUInt16LE(0, 8);
    localHeader.writeUInt16LE(0, 10);
    localHeader.writeUInt16LE(0, 12);
    localHeader.writeUInt32LE(crc, 14);
    localHeader.writeUInt32LE(size, 18);
    localHeader.writeUInt32LE(size, 22);
    localHeader.writeUInt16LE(nameBuf.length, 26);
    localHeader.writeUInt16LE(0, 28);

    localParts.push(localHeader, nameBuf, entry.data);

    const centralHeader = Buffer.alloc(46);
    centralHeader.writeUInt32LE(0x02014b50, 0);
    centralHeader.writeUInt16LE(20, 4);
    centralHeader.writeUInt16LE(20, 6);
    centralHeader.writeUInt16LE(0x0800, 8);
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

    centralParts.push(centralHeader, nameBuf);
    offset += 30 + nameBuf.length + size;
  }

  const centralDirSize = centralParts.reduce((sum, b) => sum + b.length, 0);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(0x06054b50, 0);
  eocd.writeUInt16LE(0, 4);
  eocd.writeUInt16LE(0, 6);
  eocd.writeUInt16LE(entries.length, 8);
  eocd.writeUInt16LE(entries.length, 10);
  eocd.writeUInt32LE(centralDirSize, 12);
  eocd.writeUInt32LE(offset, 16);
  eocd.writeUInt16LE(0, 20);

  return Buffer.concat([...localParts, ...centralParts, eocd]);
}

async function start() {
  const app = express();
  app.use(express.json());

  app.get('/api/health', (_req, res) => {
    res.json({ ok: true });
  });

  app.get('/api/online/weather', async (req, res) => {
    const city = String(req.query.city || 'Nawada').trim() || 'Nawada';
    try {
      const geoResp = await fetch(
        `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(city)}&count=1&language=en&format=json`,
      );
      if (!geoResp.ok) {
        res.status(502).json({ error: 'Geocoding unavailable' });
        return;
      }
      const geoData = (await geoResp.json()) as {
        results?: Array<{ name: string; country?: string; latitude: number; longitude: number }>;
      };
      const place = geoData.results?.[0];
      if (!place) {
        res.status(404).json({ error: 'City not found' });
        return;
      }
      const wxResp = await fetch(
        `https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}&current=temperature_2m,relative_humidity_2m`,
      );
      if (!wxResp.ok) {
        res.status(502).json({ error: 'Weather unavailable' });
        return;
      }
      const wxData = (await wxResp.json()) as {
        current?: { temperature_2m?: number; relative_humidity_2m?: number };
      };
      res.json({
        city: place.name,
        country: place.country || '',
        temperatureC: Math.round(wxData.current?.temperature_2m ?? 25),
        humidity: Math.round(wxData.current?.relative_humidity_2m ?? 50),
      });
    } catch {
      res.status(502).json({ error: 'Weather lookup failed' });
    }
  });

  app.get('/api/android-tree', (_req, res) => {
    const files: Array<{ path: string; size: number }> = [];
    collectFiles(ANDROID_ROOT, '', files);
    files.sort((a, b) => a.path.localeCompare(b.path));
    res.json({ files });
  });

  app.get('/api/android-file', (req, res) => {
    const rel = String(req.query.path || '');
    const resolved = path.resolve(ANDROID_ROOT, rel);
    if (!resolved.startsWith(ANDROID_ROOT) || !fs.existsSync(resolved) || fs.statSync(resolved).isDirectory()) {
      res.status(404).json({ error: 'File not found' });
      return;
    }
    res.json({ path: rel, content: fs.readFileSync(resolved, 'utf8') });
  });

  app.get('/api/android-bundle.zip', (_req, res) => {
    const entries: Array<{ arcName: string; data: Buffer }> = [];
    const androidFiles: Array<{ path: string; size: number }> = [];
    collectFiles(ANDROID_ROOT, '', androidFiles);
    for (const f of androidFiles) {
      const full = path.join(ANDROID_ROOT, f.path);
      if (fs.existsSync(full)) {
        entries.push({ arcName: path.posix.join('android-yadu', f.path), data: fs.readFileSync(full) });
      }
    }
    const wfPath = path.resolve(process.cwd(), '.github', 'workflows', 'android-build.yml');
    if (fs.existsSync(wfPath)) {
      entries.push({ arcName: '.github/workflows/android-build.yml', data: fs.readFileSync(wfPath) });
    }
    const zipBuffer = buildStoreZip(entries);
    res.setHeader('Content-Type', 'application/zip');
    res.setHeader('Content-Disposition', 'attachment; filename="yadu-android-source.zip"');
    res.setHeader('Content-Length', String(zipBuffer.length));
    res.send(zipBuffer);
  });

  const isProd = process.env.NODE_ENV === 'production';
  if (isProd && fs.existsSync(path.resolve(process.cwd(), 'dist'))) {
    const distDir = path.resolve(process.cwd(), 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  } else {
    const vite = await createViteServer({
      server: { middlewareMode: true, hmr: false, allowedHosts: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  }

  const port = Number(process.env.PORT) || PORT;
  app.listen(port, '0.0.0.0', () => {
    console.log(`YADU server listening on http://localhost:${port}`);
  });
}

start().catch((err) => {
  console.error('Failed to start YADU server:', err);
  process.exit(1);
});
