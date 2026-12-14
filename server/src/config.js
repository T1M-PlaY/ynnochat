import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(__dirname, '..');

function loadEnvFile(file) {
  try {
    if (!fs.existsSync(file)) return;
    for (const raw of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
      const line = raw.trim();
      if (!line || line.startsWith('#')) continue;
      const index = line.indexOf('=');
      if (index <= 0) continue;
      const key = line.slice(0, index).trim();
      let value = line.slice(index + 1).trim();
      if (
        (value.startsWith('"') && value.endsWith('"')) ||
        (value.startsWith("'") && value.endsWith("'"))
      ) {
        value = value.slice(1, -1);
      }
      if (process.env[key] === undefined) process.env[key] = value;
    }
  } catch {
    // .env необязателен
  }
}

loadEnvFile(path.join(root, '.env'));

function int(name, fallback) {
  const value = Number.parseInt(process.env[name] ?? '', 10);
  return Number.isFinite(value) ? value : fallback;
}

function bool(name, fallback) {
  const value = process.env[name];
  if (value === undefined) return fallback;
  return ['1', 'true', 'yes', 'on'].includes(value.toLowerCase());
}

// Версия всегда берётся из package.json, чтобы /health не отставал от релиза.
function packageVersion() {
  try {
    const pkg = JSON.parse(fs.readFileSync(path.join(root, 'package.json'), 'utf8'));
    return typeof pkg.version === 'string' ? pkg.version : '0.0.0';
  } catch {
    return '0.0.0';
  }
}

export const config = {
  version: packageVersion(),
  host: process.env.HOST || '0.0.0.0',
  port: int('PORT', 8080),
  dbPath: process.env.DB_PATH || path.join(root, 'data', 'ynnochat.db'),
  mediaDir: process.env.MEDIA_DIR || path.join(root, 'data', 'media'),
  apkPath: process.env.APK_PATH || path.resolve(root, '..', 'android', 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk'),
  tokenTtlDays: int('TOKEN_TTL_DAYS', 30),
  registrationOpen: bool('REGISTRATION_OPEN', true),
  maxMessageLength: int('MAX_MESSAGE_LENGTH', 4000),
  maxMediaBytes: int('MAX_MEDIA_BYTES', 30 * 1024 * 1024),
  maxDisplayNameLength: 40,
  trustProxy: bool('TRUST_PROXY', false),
  botUrl: (process.env.BOT_URL || 'http://127.0.0.1:8090').replace(/\/+$/, ''),
  botTimeoutMs: int('BOT_TIMEOUT_MS', 180000),
  root,
};
