import express from 'express';
import dns from 'node:dns/promises';
import net from 'node:net';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import fs from 'node:fs';
import { Readable } from 'node:stream';
import { spawn, ChildProcess } from 'node:child_process';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const app = express();
app.use(express.json({ limit: '256kb' }));

const PORT = Number(process.env.PORT ?? 3000);
const MAX_PROXY_BYTES = 8 * 1024 * 1024; // 8 MB safety cap for JSON/text API proxy
const MAX_ACTIVE_TRANSCODES = 2;
const activeTranscodes = new Set<ChildProcess>();

function isPrivateIp(ip: string): boolean {
  const clean = ip.replace(/^::ffff:/i, '');
  if (net.isIPv4(clean)) {
    const parts = clean.split('.').map(Number);
    if (parts[0] === 10) return true;
    if (parts[0] === 127) return true;
    if (parts[0] === 0) return true;
    if (parts[0] === 169 && parts[1] === 254) return true;
    if (parts[0] === 192 && parts[1] === 168) return true;
    if (parts[0] === 172 && parts[1] >= 16 && parts[1] <= 31) return true;
    return false;
  }
  if (net.isIPv6(clean)) {
    const lower = clean.toLowerCase();
    return (
      lower === '::1' ||
      lower === '::' ||
      lower.startsWith('fc') ||
      lower.startsWith('fd') ||
      lower.startsWith('fe80:')
    );
  }
  return false;
}

async function assertUrlAllowed(rawUrl: string, allowLan: boolean): Promise<URL> {
  const parsed = new URL(rawUrl);
  if (parsed.protocol !== 'https:' && !(allowLan && parsed.protocol === 'http:')) {
    throw new Error('Only HTTPS URLs are allowed (enable local servers for HTTP LAN).');
  }
  const host = parsed.hostname.toLowerCase().replace(/^\[|\]$/g, '');
  if (!allowLan) {
    if (host === 'localhost' || host.endsWith('.local') || host.endsWith('.internal')) {
      throw new Error('Blocked private or local host.');
    }
    if (net.isIP(host) && isPrivateIp(host)) {
      throw new Error('Blocked private IP address.');
    }
    try {
      const resolved = await dns.lookup(host, { all: true });
      if (resolved.some((r) => isPrivateIp(r.address))) {
        throw new Error('Blocked DNS target resolving to private network.');
      }
    } catch (err) {
      if (err instanceof Error && err.message.startsWith('Blocked')) throw err;
    }
  }
  return parsed;
}

async function fetchWithValidatedRedirects(
  startUrl: string,
  init: RequestInit,
  allowLan: boolean,
  maxHops = 5
): Promise<{ response: Response; finalUrl: URL }> {
  let currentUrl = await assertUrlAllowed(startUrl, allowLan);
  for (let hop = 0; hop <= maxHops; hop++) {
    const resp = await fetch(currentUrl.toString(), { ...init, redirect: 'manual' });
    if (resp.status >= 300 && resp.status < 400) {
      const location = resp.headers.get('location');
      if (!location) return { response: resp, finalUrl: currentUrl };
      const nextRaw = new URL(location, currentUrl).toString();
      currentUrl = await assertUrlAllowed(nextRaw, allowLan);
      continue;
    }
    return { response: resp, finalUrl: currentUrl };
  }
  throw new Error('Too many redirects.');
}

function redactUrl(raw: string): string {
  return raw.replace(
    /([?&](?:api_key|apikey|token|access_token|auth|key|password|secret|sig)=)[^&\s]+/gi,
    '$1[REDACTED]'
  );
}

function rewriteHlsPlaylist(text: string, baseUrl: URL, allowLan: boolean): string {
  const wrap = (raw: string) => {
    try {
      const resolved = new URL(raw.trim(), baseUrl).toString();
      const params = new URLSearchParams({ url: resolved });
      if (allowLan) params.set('allowLan', '1');
      return `/api/media?${params.toString()}`;
    } catch {
      return raw;
    }
  };

  return text
    .split(/\r?\n/)
    .map((line) => {
      const trimmed = line.trim();
      if (!trimmed) return line;
      if (trimmed.startsWith('#')) {
        return line.replace(/URI="([^"]+)"/g, (_m, uri: string) => `URI="${wrap(uri)}"`);
      }
      return wrap(trimmed);
    })
    .join('\n');
}

function sanitizeSeekSec(raw: unknown): number {
  const n = Number(raw);
  if (!Number.isFinite(n) || n < 0) return 0;
  return Math.min(n, 86_400);
}

function sanitizeAudioIndex(raw: unknown): number {
  const n = Number.parseInt(String(raw ?? '0'), 10);
  if (!Number.isFinite(n) || n < 0) return 0;
  return Math.min(n, 15);
}

// Secure CORS-bypass proxy for Stremio addons, Nuvio manifests, M3U/XMLTV, TMDB, MDBList, and Jellyfin/Emby
app.post('/api/proxy', async (req, res) => {
  const { url, method = 'GET', headers = {}, body, allowLan = false, timeoutMs = 12000 } = req.body ?? {};
  if (typeof url !== 'string' || !url.trim()) {
    return res.status(400).json({ error: 'Missing url parameter' });
  }
  let targetUrl: URL;
  try {
    targetUrl = await assertUrlAllowed(url.trim(), Boolean(allowLan));
  } catch (err) {
    return res.status(403).json({ error: err instanceof Error ? err.message : 'URL blocked by security policy' });
  }

  const safeHeaders: Record<string, string> = {};
  if (headers && typeof headers === 'object') {
    for (const [k, v] of Object.entries(headers as Record<string, unknown>)) {
      if (typeof v === 'string' && !['host', 'content-length', 'connection'].includes(k.toLowerCase())) {
        safeHeaders[k] = v;
      }
    }
  }
  if (!safeHeaders['User-Agent'] && !safeHeaders['user-agent']) {
    safeHeaders['User-Agent'] = 'NoirWeb/1.0';
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), Math.min(Math.max(Number(timeoutMs) || 12000, 2000), 25000));
  const startedAt = Date.now();
  try {
    const { response: upstream } = await fetchWithValidatedRedirects(
      targetUrl.toString(),
      {
        method: method === 'POST' ? 'POST' : 'GET',
        headers: safeHeaders,
        body: method === 'POST' && body != null ? (typeof body === 'string' ? body : JSON.stringify(body)) : undefined,
        signal: controller.signal,
      },
      Boolean(allowLan)
    );

    const contentLength = Number(upstream.headers.get('content-length') ?? 0);
    if (contentLength > MAX_PROXY_BYTES) {
      return res.status(413).json({ error: 'Upstream response exceeds 8 MB safety cap.' });
    }

    const reader = upstream.body?.getReader();
    const chunks: Uint8Array[] = [];
    let total = 0;
    if (reader) {
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        total += value.byteLength;
        if (total > MAX_PROXY_BYTES) {
          controller.abort();
          return res.status(413).json({ error: 'Upstream response exceeded 8 MB limit.' });
        }
        chunks.push(value);
      }
    }
    const text = new TextDecoder('utf-8', { fatal: false }).decode(Buffer.concat(chunks));
    return res.status(200).json({
      ok: upstream.ok,
      status: upstream.status,
      contentType: upstream.headers.get('content-type') ?? '',
      latencyMs: Date.now() - startedAt,
      text,
    });
  } catch (err) {
    const msg =
      err instanceof Error && err.name === 'AbortError'
        ? `Request timed out (${redactUrl(url)})`
        : err instanceof Error
        ? redactUrl(err.message)
        : 'Upstream fetch failed';
    return res.status(502).json({ error: msg, latencyMs: Date.now() - startedAt });
  } finally {
    clearTimeout(timer);
  }
});

// Stream health & latency prober (HEAD -> short Range GET) matching StreamAvailabilityProber.kt
app.post('/api/probe', async (req, res) => {
  const { url, headers = {}, allowLan = false } = req.body ?? {};
  if (typeof url !== 'string' || !url.trim()) {
    return res.status(400).json({ state: 'Unavailable', detail: 'Missing URL' });
  }
  let targetUrl: URL;
  try {
    targetUrl = await assertUrlAllowed(url.trim(), Boolean(allowLan));
  } catch {
    return res.status(200).json({ state: 'Unverified', detail: 'Blocked URL' });
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 5000);
  const start = Date.now();
  try {
    const safeHeaders: Record<string, string> = { Range: 'bytes=0-131071', 'User-Agent': 'NoirWeb/1.0' };
    if (headers && typeof headers === 'object') {
      for (const [k, v] of Object.entries(headers as Record<string, unknown>)) {
        if (typeof v === 'string' && !['host', 'content-length'].includes(k.toLowerCase())) {
          safeHeaders[k] = v;
        }
      }
    }
    const { response: resp } = await fetchWithValidatedRedirects(
      targetUrl.toString(),
      {
        method: 'GET',
        headers: safeHeaders,
        signal: controller.signal,
      },
      Boolean(allowLan)
    );
    const latencyMs = Date.now() - start;
    const contentType = (resp.headers.get('content-type') ?? '').toLowerCase();
    controller.abort();

    if (resp.status === 404 || resp.status === 410 || resp.status === 403 || resp.status === 401) {
      return res.json({
        state: 'Unavailable',
        detail: `HTTP ${resp.status}`,
        responseTimeMs: latencyMs,
        isExpiredUrl: resp.status === 403 || resp.status === 410,
      });
    }
    if (contentType.includes('text/html')) {
      return res.json({
        state: 'Unavailable',
        detail: 'HTML error page',
        responseTimeMs: latencyMs,
        isHtmlError: true,
      });
    }
    if (resp.ok || resp.status === 206) {
      const slow = latencyMs > 1800;
      return res.json({
        state: slow ? 'Slow' : 'Ready',
        detail: `${latencyMs}ms`,
        responseTimeMs: latencyMs,
      });
    }
    return res.json({ state: 'Unverified', detail: `HTTP ${resp.status}`, responseTimeMs: latencyMs });
  } catch (err) {
    const latencyMs = Date.now() - start;
    return res.json({
      state: 'Unverified',
      detail: err instanceof Error && err.name === 'AbortError' ? 'Timeout' : 'Unreachable',
      responseTimeMs: latencyMs,
    });
  } finally {
    clearTimeout(timer);
  }
});

// Range-capable streaming media proxy with HLS playlist rewriting
app.get('/api/media', async (req, res) => {
  const rawUrl = typeof req.query.url === 'string' ? req.query.url.trim() : '';
  const allowLan = req.query.allowLan === '1' || req.query.allowLan === 'true';
  if (!rawUrl) return res.status(400).send('Missing url');

  const controller = new AbortController();
  const cleanup = () => {
    if (!res.writableEnded) controller.abort();
  };
  res.on('close', cleanup);

  try {
    const upstreamHeaders: Record<string, string> = { 'User-Agent': 'NoirWeb/1.0' };
    if (typeof req.headers.range === 'string') {
      upstreamHeaders.Range = req.headers.range;
    }

    const { response: upstream, finalUrl } = await fetchWithValidatedRedirects(
      rawUrl,
      { method: 'GET', headers: upstreamHeaders, signal: controller.signal },
      allowLan
    );

    const contentType = upstream.headers.get('content-type') ?? 'application/octet-stream';
    const isHls =
      contentType.toLowerCase().includes('mpegurl') ||
      finalUrl.pathname.toLowerCase().endsWith('.m3u8');

    if (isHls && upstream.ok) {
      const rawText = await upstream.text();
      if (rawText.trimStart().startsWith('#EXTM3U')) {
        const rewritten = rewriteHlsPlaylist(rawText, finalUrl, allowLan);
        res.setHeader('Content-Type', 'application/vnd.apple.mpegurl; charset=utf-8');
        res.setHeader('Cache-Control', 'no-store');
        return res.status(200).send(rewritten);
      }
      res.setHeader('Content-Type', contentType);
      return res.status(upstream.status).send(rawText);
    }

    res.status(upstream.status);
    res.setHeader('Content-Type', contentType);
    const acceptRanges = upstream.headers.get('accept-ranges');
    const contentRange = upstream.headers.get('content-range');
    const contentLength = upstream.headers.get('content-length');
    if (acceptRanges) res.setHeader('Accept-Ranges', acceptRanges);
    if (contentRange) res.setHeader('Content-Range', contentRange);
    if (contentLength) res.setHeader('Content-Length', contentLength);
    res.setHeader('Cache-Control', 'no-store');

    if (!upstream.body) return res.end();
    const nodeStream = Readable.fromWeb(upstream.body as unknown as import('node:stream/web').ReadableStream);
    nodeStream.on('error', () => {
      if (!res.headersSent) res.status(502).end();
      else res.destroy();
    });
    nodeStream.pipe(res);
  } catch (err) {
    if (!res.headersSent) {
      const rawMsg = err instanceof Error ? err.message : 'Media proxy failed';
      const isPolicyError = rawMsg.startsWith('Blocked') || rawMsg.startsWith('Only HTTPS');
      res.status(isPolicyError ? 403 : 502).send(redactUrl(rawMsg));
    }
  } finally {
    res.off('close', cleanup);
  }
});

// Media metadata & audio-track prober via ffprobe (no shell interpolation)
app.get('/api/probe-media', async (req, res) => {
  const rawUrl = typeof req.query.url === 'string' ? req.query.url.trim() : '';
  const allowLan = req.query.allowLan === '1' || req.query.allowLan === 'true';
  if (!rawUrl) return res.status(400).json({ error: 'Missing url' });

  let safeUrl: URL;
  try {
    safeUrl = await assertUrlAllowed(rawUrl, allowLan);
    // Validate redirects before passing URL to ffprobe
    const probeCheck = await fetchWithValidatedRedirects(
      safeUrl.toString(),
      { method: 'GET', headers: { Range: 'bytes=0-1024', 'User-Agent': 'NoirWeb/1.0' } },
      allowLan
    );
    safeUrl = probeCheck.finalUrl;
    await probeCheck.response.body?.cancel?.().catch(() => {});
  } catch (err) {
    return res.status(403).json({ error: err instanceof Error ? redactUrl(err.message) : 'URL blocked' });
  }

  const args = [
    '-v', 'error',
    '-probesize', '2M',
    '-analyzeduration', '2M',
    '-print_format', 'json',
    '-show_entries', 'format=format_name,duration',
    '-show_entries', 'stream=index,codec_type,codec_name,profile,width,height,channels:stream_tags=language,title',
    safeUrl.toString(),
  ];

  const proc = spawn('ffprobe', args, { shell: false, stdio: ['ignore', 'pipe', 'pipe'] });
  let stdout = '';
  let killed = false;
  const timer = setTimeout(() => {
    killed = true;
    proc.kill('SIGKILL');
  }, 12_000);

  const onResClose = () => {
    if (!res.writableEnded && !proc.killed) proc.kill('SIGKILL');
  };
  res.on('close', onResClose);

  proc.stdout.on('data', (chunk: Buffer) => {
    if (stdout.length < 1_000_000) stdout += chunk.toString('utf8');
  });
  proc.on('error', () => {
    clearTimeout(timer);
    if (!res.headersSent) res.status(500).json({ error: 'ffprobe unavailable' });
  });
  proc.on('close', (code) => {
    clearTimeout(timer);
    res.off('close', onResClose);
    if (res.headersSent) return;
    if (killed || code !== 0) {
      return res.status(502).json({ error: killed ? 'Probe timed out' : 'Could not inspect media' });
    }
    try {
      const parsed = JSON.parse(stdout) as {
        format?: { format_name?: string; duration?: string };
        streams?: Array<{
          index: number;
          codec_type?: string;
          codec_name?: string;
          profile?: string;
          width?: number;
          height?: number;
          channels?: number;
          tags?: { language?: string; title?: string };
        }>;
      };
      const streams = parsed.streams ?? [];
      const videoStream = streams.find((s) => s.codec_type === 'video' && (s.codec_name ?? '').toLowerCase() !== 'png' && (s.codec_name ?? '').toLowerCase() !== 'mjpeg');
      const audioTracks = streams
        .filter((s) => s.codec_type === 'audio')
        .map((s, idx) => ({
          audioIndex: idx,
          streamIndex: s.index,
          codec: s.codec_name ?? 'unknown',
          channels: s.channels ?? 0,
          language: s.tags?.language ?? 'und',
          title: s.tags?.title ?? `Track ${idx + 1}`,
        }));
      const durationSec = Number(parsed.format?.duration ?? 0);
      return res.json({
        format: parsed.format?.format_name ?? '',
        durationSec: Number.isFinite(durationSec) && durationSec > 0 ? durationSec : 0,
        videoCodec: videoStream?.codec_name ?? '',
        videoProfile: videoStream?.profile ?? '',
        width: videoStream?.width ?? 0,
        height: videoStream?.height ?? 0,
        audioTracks,
      });
    } catch {
      return res.status(502).json({ error: 'Invalid probe response' });
    }
  });
});

// Live ffmpeg transmux/transcode to browser-playable fragmented MP4 (H.264 + stereo AAC)
app.get('/api/transcode', async (req, res) => {
  const rawUrl = typeof req.query.url === 'string' ? req.query.url.trim() : '';
  const allowLan = req.query.allowLan === '1' || req.query.allowLan === 'true';
  const startSec = sanitizeSeekSec(req.query.ss);
  const audioIndex = sanitizeAudioIndex(req.query.audioIndex);
  const copyVideo = req.query.mode === 'copy';

  if (!rawUrl) return res.status(400).send('Missing url');
  if (activeTranscodes.size >= MAX_ACTIVE_TRANSCODES) {
    // Evict the oldest transcode so the user's newest seek/play always wins immediately
    const oldest = activeTranscodes.values().next().value;
    if (oldest) {
      activeTranscodes.delete(oldest);
      try { oldest.kill('SIGKILL'); } catch { /* ignore */ }
    }
  }

  let safeUrl: URL;
  try {
    safeUrl = await assertUrlAllowed(rawUrl, allowLan);
    const probeCheck = await fetchWithValidatedRedirects(
      safeUrl.toString(),
      { method: 'GET', headers: { Range: 'bytes=0-1024', 'User-Agent': 'NoirWeb/1.0' } },
      allowLan
    );
    safeUrl = probeCheck.finalUrl;
    await probeCheck.response.body?.cancel?.().catch(() => {});
  } catch (err) {
    return res.status(403).send(err instanceof Error ? redactUrl(err.message) : 'URL blocked');
  }

  const args: string[] = [
    '-hide_banner',
    '-loglevel', 'error',
    '-probesize', '2M',
    '-analyzeduration', '2M',
    '-fflags', '+genpts',
  ];
  if (startSec > 0) {
    args.push('-ss', String(startSec));
  }
  args.push(
    '-i', safeUrl.toString(),
    '-map', '0:v:0',
    '-map', `0:a:${audioIndex}?`,
    '-sn',
  );
  if (copyVideo) {
    args.push('-c:v', 'copy');
  } else {
    args.push(
      '-c:v', 'libx264',
      '-preset', 'ultrafast',
      '-tune', 'zerolatency',
      '-pix_fmt', 'yuv420p',
      '-crf', '24',
      '-maxrate', '4500k',
      '-bufsize', '9000k',
      '-g', '48',
      '-vf', "scale='min(1280,iw)':-2",
    );
  }
  args.push(
    '-c:a', 'aac',
    '-ac', '2',
    '-ar', '48000',
    '-b:a', '160k',
    '-movflags', 'frag_keyframe+empty_moov+default_base_moof',
    '-f', 'mp4',
    'pipe:1',
  );

  res.status(200);
  res.setHeader('Content-Type', 'video/mp4');
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('X-Noir-Transcode', copyVideo ? 'copy-aac' : 'h264-aac');

  const proc = spawn('ffmpeg', args, { shell: false, stdio: ['ignore', 'pipe', 'pipe'] });
  activeTranscodes.add(proc);

  const stopProc = () => {
    activeTranscodes.delete(proc);
    if (!proc.killed) {
      try { proc.kill('SIGKILL'); } catch { /* ignore */ }
    }
  };

  res.on('close', () => {
    if (!res.writableEnded) stopProc();
  });

  proc.stdout.pipe(res);
  proc.on('error', () => {
    stopProc();
    if (!res.headersSent) res.status(500).end('ffmpeg unavailable');
  });
  proc.on('close', () => {
    activeTranscodes.delete(proc);
    if (!res.writableEnded) res.end();
  });
});

async function start() {
  const isProd = process.env.NODE_ENV === 'production' && fs.existsSync(path.resolve(__dirname, 'dist'));
  if (isProd) {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    app.get(/^(?!\/api\/).*/, (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  } else {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true, hmr: false },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Noir server running at http://0.0.0.0:${PORT}`);
  });
}

start().catch((err) => {
  console.error('Failed to start Noir server:', err);
  process.exit(1);
});
