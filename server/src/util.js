import crypto from 'node:crypto';

export class HttpError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export const now = () => Date.now();

export function randomToken() {
  return crypto.randomBytes(32).toString('base64url');
}

export function sha256(value) {
  return crypto.createHash('sha256').update(value).digest('hex');
}

export function randomPublicId() {
  // 8 цифр, без ведущего нуля: 10 000 000 — 99 999 999
  return String(crypto.randomInt(10_000_000, 100_000_000));
}

export function randomColor() {
  const palette = [
    '#00E676', '#00C853', '#2ECC71', '#1DE9B6', '#64FFDA',
    '#69F0AE', '#4ADE80', '#22C55E', '#10B981', '#34D399',
  ];
  return palette[crypto.randomInt(0, palette.length)];
}

export function normalizeUsername(value) {
  return String(value ?? '').trim().replace(/^@+/, '').toLowerCase();
}

export function validUsername(value) {
  return /^[a-z0-9_]{3,20}$/.test(value);
}

export function validPublicId(value) {
  return /^\d{8}$/.test(String(value ?? ''));
}

export function cleanDisplayName(value, fallback) {
  if (value === undefined || value === null) return fallback;
  const text = String(value)
    .replace(/[\u0000-\u001f\u007f]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  if (!text) return fallback;
  return text.slice(0, 40);
}

export function cleanText(value, maxLength) {
  if (typeof value !== 'string') return null;
  const text = value.replace(/\r\n/g, '\n').trim();
  if (!text) return null;
  if (text.length > maxLength) return null;
  return text;
}

export function cleanBase64(value, maxLength) {
  if (typeof value !== 'string') return null;
  const text = value.trim();
  if (!text || text.length > maxLength) return null;
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(text)) return null;
  return text;
}

export function cleanPublicKey(value, maxLength = 8192) {
  if (typeof value !== 'string') return null;
  const text = value.trim();
  if (!text || text.length > maxLength) return null;
  try {
    const parsed = JSON.parse(text);
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return null;
  } catch {
    return null;
  }
  return text;
}

export function publicUser(row, online = false) {
  return {
    id: row.public_id,
    username: row.username,
    displayName: row.display_name,
    avatarColor: row.avatar_color,
    online: Boolean(online),
    lastSeen: row.last_seen || 0,
  };
}

export function messageJson(row) {
  return {
    id: Number(row.id),
    chatId: Number(row.chat_id),
    senderId: row.sender_public_id ?? row.senderId ?? null,
    text: row.deleted_at ? null : row.text,
    kind: row.kind || 'text',
    enc: Boolean(row.enc),
    mediaId: row.media_id || null,
    clientId: row.client_id || null,
    createdAt: Number(row.created_at),
    editedAt: row.edited_at ? Number(row.edited_at) : null,
    deletedAt: row.deleted_at ? Number(row.deleted_at) : null,
  };
}

export function parseJsonBody(raw) {
  try {
    const data = JSON.parse(raw);
    if (!data || typeof data !== 'object' || Array.isArray(data)) {
      throw new HttpError(400, 'bad_json', 'Ожидается JSON-объект');
    }
    return data;
  } catch (error) {
    if (error instanceof HttpError) throw error;
    throw new HttpError(400, 'bad_json', 'Некорректный JSON');
  }
}

export function escapeHtml(value) {
  return String(value)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}
