import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { config } from './config.js';
import { db, queries } from './db.js';
import { authenticate } from './auth.js';
import { createRouter } from './router.js';
import { registerRoutes } from './routes.js';
import { attachRealtime, shutdownRealtime } from './realtime.js';
import { landingPage } from './web.js';
import { HttpError, now } from './util.js';

fs.mkdirSync(config.mediaDir, { recursive: true });

const router = createRouter();
registerRoutes(router);

// Мобильному приложению CORS не нужен. Браузерным клиентам доступ выдаётся
// только явно через CORS_ORIGINS=https://example.com (или *).
const ALLOWED_ORIGINS = new Set(
  (process.env.CORS_ORIGINS || '').split(',').map((value) => value.trim()).filter(Boolean),
);

const CORS = {
  'Access-Control-Allow-Methods': 'GET, POST, PATCH, DELETE, OPTIONS',
  'Access-Control-Allow-Headers': 'Authorization, Content-Type',
  'Access-Control-Max-Age': '86400',
};

function corsHeaders(req) {
  const headers = { ...CORS };
  const origin = req.headers.origin;
  if (origin && (ALLOWED_ORIGINS.has('*') || ALLOWED_ORIGINS.has(origin))) {
    headers['Access-Control-Allow-Origin'] = origin;
    headers.Vary = 'Origin';
  }
  return headers;
}

function sendJson(res, status, body) {
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
  res.end(JSON.stringify(body));
}

function sendApk(req, res) {
  const apkPath = config.apkPath;
  if (!apkPath || !fs.existsSync(apkPath)) {
    sendJson(res, 404, { error: { code: 'apk_not_found', message: 'APK ещё не собран' } });
    return;
  }
  const stat = fs.statSync(apkPath);
  res.writeHead(200, {
    'Content-Type': 'application/vnd.android.package-archive',
    'Content-Length': stat.size,
    'Content-Disposition': 'attachment; filename="Ynnochat.apk"',
  });
  fs.createReadStream(apkPath).pipe(res);
}

const server = http.createServer(async (req, res) => {
  const started = Date.now();
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Permissions-Policy', 'interest-cohort=()');
  for (const [header, value] of Object.entries(corsHeaders(req))) res.setHeader(header, value);

  if (req.method === 'OPTIONS') {
    res.writeHead(204);
    res.end();
    return;
  }

  let url;
  try {
    url = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
  } catch {
    sendJson(res, 400, { error: { code: 'bad_url', message: 'Некорректный адрес' } });
    return;
  }

  if (req.method === 'GET' && (url.pathname === '/' || url.pathname === '/index.html')) {
    const html = landingPage({
      version: config.version,
      registrationOpen: config.registrationOpen,
      apkAvailable: Boolean(config.apkPath && fs.existsSync(config.apkPath)),
    });
    res.writeHead(200, {
      'Content-Type': 'text/html; charset=utf-8',
      'Content-Security-Policy': "default-src 'self'; style-src 'unsafe-inline'; img-src 'self' data:",
    });
    res.end(html);
    return;
  }

  if (req.method === 'GET' && url.pathname === '/favicon.ico') {
    res.writeHead(204);
    res.end();
    return;
  }

  if (req.method === 'GET' && (url.pathname === '/download' || url.pathname === '/download/Ynnochat.apk')) {
    sendApk(req, res);
    return;
  }

  try {
    const handled = await router.handle(req, res, url, { authenticate });
    if (!handled) {
      sendJson(res, 404, { error: { code: 'not_found', message: 'Не найдено' } });
    }
  } catch (error) {
    if (error instanceof HttpError) {
      sendJson(res, error.status, {
        error: { code: error.code, message: error.message },
      });
    } else {
      console.error(`[${new Date().toISOString()}] 500 ${req.method} ${url.pathname}`, error);
      sendJson(res, 500, { error: { code: 'internal', message: 'Внутренняя ошибка сервера' } });
    }
  } finally {
    if (process.env.LOG_REQUESTS === '1') {
      console.log(`${req.method} ${url.pathname} → ${res.statusCode} ${Date.now() - started}ms`);
    }
  }
});

attachRealtime(server);

const sessionCleanup = setInterval(() => {
  try {
    queries.deleteExpiredSessions.run(now());
  } catch (error) {
    console.error('session cleanup failed', error);
  }
}, 60 * 60 * 1000);
sessionCleanup.unref();

// Неотправленные медиафайлы (загрузили, но сообщение так и не отправили)
// удаляем через сутки, чтобы диск не заполнялся мусором.
const mediaCleanup = setInterval(() => {
  try {
    const cutoff = now() - 24 * 60 * 60 * 1000;
    for (const row of queries.orphanMedia.all(cutoff)) {
      try { fs.unlinkSync(path.join(config.mediaDir, row.id)); } catch { /* ignore */ }
      try { queries.deleteMedia.run(row.id); } catch { /* ignore */ }
    }
  } catch (error) {
    console.error('media cleanup failed', error);
  }
}, 60 * 60 * 1000);
mediaCleanup.unref();

server.listen(config.port, config.host, () => {
  const addresses = [];
  for (const list of Object.values(os.networkInterfaces())) {
    for (const item of list || []) {
      if (item.family === 'IPv4' && !item.internal) addresses.push(item.address);
    }
  }
  console.log('');
  console.log('  Ynnochat server ' + config.version);
  console.log('  ──────────────────────────────────────');
  console.log(`  Локально:  http://localhost:${config.port}`);
  for (const address of addresses) console.log(`  В сети:    http://${address}:${config.port}`);
  console.log(`  База:      ${config.dbPath}`);
  console.log(`  Регистрация: ${config.registrationOpen ? 'открыта' : 'закрыта'}`);
  console.log('');
});

function shutdown(signal) {
  console.log(`\n${signal}: остановка сервера…`);
  shutdownRealtime();
  server.close(() => {
    try { db.close(); } catch { /* ignore */ }
    process.exit(0);
  });
  setTimeout(() => process.exit(0), 3000).unref();
}

process.on('SIGINT', () => shutdown('SIGINT'));
process.on('SIGTERM', () => shutdown('SIGTERM'));
