import crypto from 'node:crypto';
import { promisify } from 'node:util';
import { config } from './config.js';
import { queries } from './db.js';
import { now, randomToken, sha256 } from './util.js';

const scrypt = promisify(crypto.scrypt);

const SCRYPT_N = 16384;
const SCRYPT_R = 8;
const SCRYPT_P = 1;
const KEY_LENGTH = 64;

export async function hashPassword(password) {
  const salt = crypto.randomBytes(16);
  const key = await scrypt(password, salt, KEY_LENGTH, {
    N: SCRYPT_N, r: SCRYPT_R, p: SCRYPT_P, maxmem: 64 * 1024 * 1024,
  });
  return `scrypt$${SCRYPT_N}$${SCRYPT_R}$${SCRYPT_P}$${salt.toString('base64')}$${key.toString('base64')}`;
}

export async function verifyPassword(password, stored) {
  try {
    const [scheme, n, r, p, saltB64, keyB64] = String(stored).split('$');
    if (scheme !== 'scrypt') return false;
    const salt = Buffer.from(saltB64, 'base64');
    const expected = Buffer.from(keyB64, 'base64');
    const actual = await scrypt(password, salt, expected.length, {
      N: Number(n), r: Number(r), p: Number(p), maxmem: 64 * 1024 * 1024,
    });
    return actual.length === expected.length && crypto.timingSafeEqual(actual, expected);
  } catch {
    return false;
  }
}

export function createSession(userId, userAgent) {
  const token = randomToken();
  const created = now();
  const expires = created + config.tokenTtlDays * 24 * 60 * 60 * 1000;
  queries.insertSession.run(
    sha256(token),
    userId,
    created,
    created,
    expires,
    String(userAgent || '').slice(0, 200),
  );
  return { token, expiresAt: expires };
}

export function authenticate(req) {
  const header = req.headers.authorization || '';
  const match = /^Bearer\s+(.+)$/i.exec(header);
  if (!match) return null;
  const tokenHash = sha256(match[1].trim());
  const row = queries.sessionUser.get(tokenHash);
  if (!row) return null;
  if (Number(row.expires_at) <= now()) {
    queries.deleteSession.run(tokenHash);
    return null;
  }
  // Обновляем отметку активности не чаще раза в час.
  if (now() - Number(row.last_used) > 60 * 60 * 1000) {
    queries.touchSession.run(now(), tokenHash);
  }
  return { tokenHash, user: row };
}

export function authenticateToken(token) {
  if (!token) return null;
  const tokenHash = sha256(token);
  const row = queries.sessionUser.get(tokenHash);
  if (!row) return null;
  if (Number(row.expires_at) <= now()) {
    queries.deleteSession.run(tokenHash);
    return null;
  }
  queries.touchSession.run(now(), tokenHash);
  return { tokenHash, user: row };
}
