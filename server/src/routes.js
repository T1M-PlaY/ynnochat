import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { pipeline } from 'node:stream/promises';
import { config } from './config.js';
import { askLocalBot } from './bot.js';
import { hashPassword, verifyPassword, createSession } from './auth.js';
import { queries, dmKeyFor } from './db.js';
import { rateLimit, clientIp } from './ratelimit.js';
import { isOnline, broadcastToChat, sendToUser, peerIds, broadcastPresence } from './realtime.js';
import {
  HttpError, now, randomPublicId, randomColor, normalizeUsername, validUsername,
  validPublicId, cleanDisplayName, cleanText, cleanBase64, cleanPublicKey,
  publicUser, messageJson, sha256,
} from './util.js';

const USERNAME_RE = /^[a-z0-9_]{3,20}$/;
const COLOR_RE = /^#[0-9a-fA-F]{6}$/;
const CLIENT_ID_RE = /^[A-Za-z0-9_-]{1,64}$/;
const MEDIA_ID_RE = /^[a-f0-9]{32}$/;
// Типы сообщений, у которых есть зашифрованный файл. Голосовое сообщение
// использует тот же медиа-пайплайн, что фото и видео.
const MEDIA_KINDS = new Set(['image', 'video', 'voice']);

function newMediaId() {
  return crypto.randomBytes(16).toString('hex');
}

/**
 * Принимает тело запроса потоком и пишет его на диск, не держа файл в памяти.
 * Размер ограничивается и по заголовку Content-Length, и по факту.
 */
async function saveUpload(req, dest, maxBytes) {
  let size = 0;
  const out = fs.createWriteStream(dest, { flags: 'wx' });
  try {
    await pipeline(req, async function* limit(source) {
      for await (const chunk of source) {
        size += chunk.length;
        if (size > maxBytes) {
          throw new HttpError(413, 'media_too_large', 'Файл слишком большой');
        }
        yield chunk;
      }
    }, out);
  } catch (error) {
    out.destroy();
    try { fs.unlinkSync(dest); } catch { /* ignore */ }
    if (error instanceof HttpError) throw error;
    throw new HttpError(400, 'bad_upload', 'Не удалось загрузить файл');
  }
  if (size === 0) {
    try { fs.unlinkSync(dest); } catch { /* ignore */ }
    throw new HttpError(400, 'empty_upload', 'Пустой файл');
  }
  return size;
}

let dummyHashPromise = null;
function dummyHash() {
  dummyHashPromise ??= hashPassword('ynnochat-timing-placeholder');
  return dummyHashPromise;
}

function userJson(row) {
  return publicUser(row, isOnline(row.id));
}

function requireUserByPublicId(publicId) {
  if (!validPublicId(publicId)) throw new HttpError(404, 'user_not_found', 'Пользователь не найден');
  const row = queries.userByPublicId.get(String(publicId));
  if (!row) throw new HttpError(404, 'user_not_found', 'Пользователь не найден');
  return row;
}

function chatJson(row) {
  return {
    id: Number(row.chat_id),
    peer: {
      id: row.peer_public_id,
      username: row.peer_username,
      displayName: row.peer_display_name,
      avatarColor: row.peer_avatar_color,
      online: isOnline(row.peer_internal_id),
      lastSeen: Number(row.peer_last_seen || 0),
    },
    lastMessage: row.last_id ? {
      id: Number(row.last_id),
      chatId: Number(row.chat_id),
      senderId: row.last_sender_public_id || null,
      text: row.last_deleted_at ? null : row.last_text,
      kind: row.last_kind || 'text',
      enc: Boolean(row.last_enc),
      mediaId: row.last_media_id || null,
      clientId: null,
      createdAt: Number(row.last_created_at),
      editedAt: null,
      deletedAt: row.last_deleted_at ? Number(row.last_deleted_at) : null,
    } : null,
    unread: Number(row.unread || 0),
    myRead: Number(row.my_read || 0),
    peerRead: Number(row.peer_read || 0),
    createdAt: Number(row.chat_created_at),
  };
}

function chatFor(chatId, userId) {
  return queries.chatForMember.get(Number(userId), Number(chatId));
}

function membershipOr404(chatId, userId) {
  const membership = queries.membership.get(Number(chatId), Number(userId));
  if (!membership) throw new HttpError(404, 'chat_not_found', 'Чат не найден');
  return membership;
}

export function registerRoutes(router) {
  // ── Служебное ────────────────────────────────────────────────────────────
  router.get('/api/v1/health', () => ({
    body: { ok: true, version: config.version, time: now() },
  }), { auth: false });

  router.get('/api/v1/config', () => ({
    body: {
      version: config.version,
      registrationOpen: config.registrationOpen,
      maxMessageLength: config.maxMessageLength,
      maxDisplayNameLength: config.maxDisplayNameLength,
      serverTime: now(),
    },
  }), { auth: false });

  // ── Регистрация и вход ───────────────────────────────────────────────────
  router.post('/api/v1/auth/register', async ({ body, req }) => {
    if (!config.registrationOpen) {
      throw new HttpError(403, 'registration_closed', 'Регистрация временно закрыта');
    }
    const limit = rateLimit(`register:${clientIp(req)}`, 10, 60 * 60 * 1000);
    if (!limit.ok) throw new HttpError(429, 'rate_limited', 'Слишком много попыток. Попробуйте позже');

    const username = normalizeUsername(body.username);
    if (!USERNAME_RE.test(username)) {
      throw new HttpError(400, 'bad_username',
        'Имя пользователя: 3–20 символов, латиница, цифры и _');
    }
    const password = typeof body.password === 'string' ? body.password : '';
    if (password.length < 8 || password.length > 128) {
      throw new HttpError(400, 'bad_password', 'Пароль должен быть от 8 до 128 символов');
    }
    if (queries.userByUsername.get(username)) {
      throw new HttpError(409, 'username_taken', 'Это имя пользователя уже занято');
    }

    const displayName = cleanDisplayName(body.displayName, username);
    const passwordHash = await hashPassword(password);

    let inserted = null;
    for (let attempt = 0; attempt < 12 && !inserted; attempt += 1) {
      const publicId = randomPublicId();
      try {
        const result = queries.insertUser.run(
          publicId,
          username,
          username,
          displayName,
          passwordHash,
          randomColor(),
          now(),
        );
        inserted = queries.userByInternalId.get(Number(result.lastInsertRowid));
      } catch (error) {
        if (!String(error?.message || '').includes('UNIQUE')) throw error;
        if (queries.userByUsername.get(username)) {
          throw new HttpError(409, 'username_taken', 'Это имя пользователя уже занято');
        }
      }
    }
    if (!inserted) throw new HttpError(500, 'id_generation_failed', 'Не удалось создать ID');

    const session = createSession(inserted.id, req.headers['user-agent']);
    return {
      status: 201,
      body: { token: session.token, expiresAt: session.expiresAt, user: userJson(inserted) },
    };
  }, { auth: false });

  router.post('/api/v1/auth/login', async ({ body, req }) => {
    const ipLimit = rateLimit(`login-ip:${clientIp(req)}`, 30, 60 * 1000);
    if (!ipLimit.ok) throw new HttpError(429, 'rate_limited', 'Слишком много попыток входа');

    const identifier = String(body.identifier ?? '').trim();
    const password = typeof body.password === 'string' ? body.password : '';
    if (!identifier || !password) {
      throw new HttpError(400, 'bad_credentials', 'Укажите ID или @username и пароль');
    }
    const idLimit = rateLimit(`login-id:${identifier.toLowerCase()}`, 10, 5 * 60 * 1000);
    if (!idLimit.ok) throw new HttpError(429, 'rate_limited', 'Слишком много попыток. Подождите 5 минут');

    let row = null;
    if (validPublicId(identifier)) {
      row = queries.userByPublicId.get(identifier);
    } else {
      const username = normalizeUsername(identifier);
      if (USERNAME_RE.test(username)) row = queries.userByUsername.get(username);
    }

    if (!row) {
      await verifyPassword(password, await dummyHash());
      throw new HttpError(401, 'invalid_credentials', 'Неверный ID, @username или пароль');
    }
    const ok = await verifyPassword(password, row.password_hash);
    if (!ok) throw new HttpError(401, 'invalid_credentials', 'Неверный ID, @username или пароль');

    const session = createSession(row.id, req.headers['user-agent']);
    return {
      body: { token: session.token, expiresAt: session.expiresAt, user: userJson(row) },
    };
  }, { auth: false });

  router.post('/api/v1/auth/logout', ({ tokenHash }) => {
    queries.deleteSession.run(tokenHash);
    return { body: { ok: true } };
  });

  // ── Профиль ──────────────────────────────────────────────────────────────
  router.get('/api/v1/me', ({ user }) => ({ body: { user: userJson(user) } }));

  router.patch('/api/v1/me', ({ body, user }) => {
    let displayName = user.display_name;
    if (body.displayName !== undefined) {
      displayName = cleanDisplayName(body.displayName, user.display_name);
      queries.updateUserProfile.run(displayName, user.id);
    }
    if (body.username !== undefined) {
      const username = normalizeUsername(body.username);
      if (!USERNAME_RE.test(username)) {
        throw new HttpError(400, 'bad_username',
          'Имя пользователя: 3–20 символов, латиница, цифры и _');
      }
      const existing = queries.userByUsername.get(username);
      if (existing && existing.id !== user.id) {
        throw new HttpError(409, 'username_taken', 'Это имя пользователя уже занято');
      }
      queries.updateUsername.run(username, username, user.id);
    }
    if (body.avatarColor !== undefined) {
      if (!COLOR_RE.test(String(body.avatarColor))) {
        throw new HttpError(400, 'bad_color', 'Некорректный цвет');
      }
      queries.updateAvatarColor.run(String(body.avatarColor).toUpperCase(), user.id);
    }
    const updated = queries.userByInternalId.get(user.id);
    const payload = {
      type: 'profile.updated',
      user: publicUser(updated, isOnline(updated.id)),
      ts: now(),
    };
    for (const peerId of peerIds(user.id)) sendToUser(peerId, payload);
    sendToUser(user.id, payload);
    return { body: { user: userJson(updated) } };
  });

  router.post('/api/v1/me/password', async ({ body, user, tokenHash }) => {
    const current = typeof body.currentPassword === 'string' ? body.currentPassword : '';
    const next = typeof body.newPassword === 'string' ? body.newPassword : '';
    if (!(await verifyPassword(current, user.password_hash))) {
      throw new HttpError(403, 'wrong_password', 'Текущий пароль неверен');
    }
    if (next.length < 8 || next.length > 128) {
      throw new HttpError(400, 'bad_password', 'Новый пароль должен быть от 8 до 128 символов');
    }
    const hash = await hashPassword(next);
    queries.updatePassword.run(hash, user.id);
    queries.deleteOtherSessions.run(user.id, tokenHash);
    return { body: { ok: true } };
  });

  // ── Локальный ИИ-помощник ────────────────────────────────────────────────
  router.post('/api/v1/bot/ask', async ({ body, user }) => {
    const limit = rateLimit(`bot:${user.id}`, 10, 60 * 1000);
    if (!limit.ok) {
      throw new HttpError(429, 'rate_limited',
        `Слишком много вопросов. Повторите через ${limit.retryAfter} с`);
    }

    const question = cleanText(body.question, 1000);
    if (!question) {
      throw new HttpError(400, 'bad_question', 'Вопрос пустой или длиннее 1000 символов');
    }

    const history = Array.isArray(body.history)
      ? body.history.slice(-6).flatMap((item) => {
          const role = item?.role === 'assistant'
            ? 'assistant'
            : item?.role === 'user' ? 'user' : null;
          const content = typeof item?.content === 'string'
            ? cleanText(item.content, 2000)
            : null;
          return role && content ? [{ role, content }] : [];
        })
      : [];

    return { body: await askLocalBot(question, history) };
  });

  router.delete('/api/v1/me', async ({ body, user }) => {
    const password = typeof body.password === 'string' ? body.password : '';
    if (!(await verifyPassword(password, user.password_hash))) {
      throw new HttpError(403, 'wrong_password', 'Пароль неверен');
    }
    const chatIds = queries.chatIdsOfUser.all(user.id).map((row) => Number(row.chat_id));
    const peers = peerIds(user.id);
    // Файлы удаляем до каскадного удаления строк: иначе они останутся на диске.
    for (const media of queries.mediaForUserChats.all(user.id)) {
      try { fs.unlinkSync(path.join(config.mediaDir, media.id)); } catch { /* ignore */ }
    }
    queries.deleteUser.run(user.id);
    queries.deleteOrphanChats.run();
    for (const peerId of peers) {
      for (const chatId of chatIds) sendToUser(peerId, { type: 'chat.removed', chatId, ts: now() });
    }
    return { body: { ok: true } };
  });

  // ── Поиск пользователей ──────────────────────────────────────────────────
  router.get('/api/v1/users/search', ({ query, user }) => {
    const raw = String(query.q ?? '').trim();
    if (!raw) return { body: { users: [] } };

    if (validPublicId(raw.replace(/^@/, ''))) {
      const found = queries.userByPublicId.get(raw.replace(/^@/, ''));
      if (!found || found.id === user.id) return { body: { users: [] } };
      return { body: { users: [userJson(found)] } };
    }

    const username = normalizeUsername(raw);
    if (username.length < 2) return { body: { users: [] } };
    const rows = queries.searchUsers.all(
      user.id,
      `${username}%`,
      `%${raw.replace(/^@/, '')}%`,
      username,
    );
    return { body: { users: rows.map(userJson) } };
  });

  router.get('/api/v1/users/:id', ({ params, user }) => {
    const found = requireUserByPublicId(params.id);
    if (found.id === user.id) throw new HttpError(400, 'self', 'Это ваш профиль');
    return { body: { user: userJson(found) } };
  });

  // ── Ключи шифрования ─────────────────────────────────────────────────────
  // Публичный ключ устройства (Tink keyset в формате JSON). Приватная часть
  // никогда не покидает телефон.
  router.put('/api/v1/keys', ({ body, user }) => {
    const publicKey = cleanPublicKey(body.publicKey);
    if (!publicKey) throw new HttpError(400, 'bad_key', 'Некорректный публичный ключ');
    queries.upsertUserKey.run(user.id, publicKey, now());
    return { body: { ok: true } };
  });

  router.get('/api/v1/users/:id/key', ({ params }) => {
    const found = requireUserByPublicId(params.id);
    const key = queries.userKey.get(found.id);
    if (!key) throw new HttpError(404, 'key_not_found', 'У пользователя нет ключа шифрования');
    return {
      body: { publicKey: key.public_key, updatedAt: Number(key.updated_at) },
    };
  });

  // Ключ чата, обёрнутый публичным ключом каждого участника. Сервер хранит
  // только шифротекст и не может получить сам ключ чата.
  router.get('/api/v1/chats/:id/key', ({ params, user }) => {
    const chatId = Number(params.id);
    membershipOr404(chatId, user.id);
    const key = queries.chatKey.get(chatId, user.id);
    if (!key) throw new HttpError(404, 'key_not_found', 'Ключ чата ещё не создан');
    return {
      body: { wrappedKey: key.wrapped_key, version: Number(key.version) },
    };
  });

  router.post('/api/v1/chats/:id/keys', ({ params, body, user }) => {
    const chatId = Number(params.id);
    membershipOr404(chatId, user.id);
    const version = Number(body.version);
    if (!Number.isInteger(version) || version <= 0) {
      throw new HttpError(400, 'bad_version', 'Некорректная версия ключа');
    }
    const keys = body.keys;
    if (!keys || typeof keys !== 'object' || Array.isArray(keys)) {
      throw new HttpError(400, 'bad_keys', 'Ожидается объект с ключами участников');
    }

    const members = queries.memberIds.all(chatId)
      .map((row) => queries.userByInternalId.get(Number(row.user_id)))
      .filter(Boolean);

    const wrapped = new Map();
    for (const member of members) {
      const value = cleanBase64(keys[member.public_id], 8192);
      if (!value) {
        throw new HttpError(400, 'bad_keys', 'Нужен ключ для каждого участника чата');
      }
      wrapped.set(member.id, value);
    }

    const stamp = now();
    for (const [memberId, value] of wrapped) {
      queries.upsertChatKey.run(chatId, memberId, value, version, stamp);
    }
    return { body: { ok: true, version } };
  });

  // ── Чаты ─────────────────────────────────────────────────────────────────
  router.get('/api/v1/chats', ({ user }) => {
    const rows = queries.chatList.all(user.id);
    return { body: { chats: rows.map(chatJson) } };
  });

  router.post('/api/v1/chats', ({ body, user }) => {
    let target = null;
    if (body.userId !== undefined) {
      target = requireUserByPublicId(String(body.userId));
    } else if (body.username !== undefined) {
      target = queries.userByUsername.get(normalizeUsername(body.username));
    }
    if (!target) throw new HttpError(404, 'user_not_found', 'Пользователь не найден');
    if (target.id === user.id) throw new HttpError(400, 'self_chat', 'Нельзя создать чат с собой');

    const dmKey = dmKeyFor(user.id, target.id);
    let chat = queries.chatByDmKey.get(dmKey);
    if (!chat) {
      const stamp = now();
      const result = queries.insertChat.run('direct', dmKey, stamp);
      const chatId = Number(result.lastInsertRowid);
      queries.insertMember.run(chatId, user.id, stamp);
      queries.insertMember.run(chatId, target.id, stamp);
      chat = queries.chatById.get(chatId);
      const forTarget = chatFor(chatId, target.id);
      if (forTarget) {
        sendToUser(target.id, { type: 'chat.new', chat: chatJson(forTarget), ts: now() });
      }
    }
    const row = chatFor(chat.id, user.id);
    return { body: { chat: chatJson(row) } };
  });

  // ── Медиа (фото, видео, голосовые) ───────────────────────────────────────
  // Файл приходит уже зашифрованным ключом чата: сервер видит только поток
  // байтов и не может восстановить ни изображение, ни видео, ни голос.
  router.post('/api/v1/chats/:id/media', async ({ req, params, user }) => {
    const chatId = Number(params.id);
    membershipOr404(chatId, user.id);
    const limit = rateLimit(`media:${user.id}`, 20, 60 * 1000);
    if (!limit.ok) throw new HttpError(429, 'rate_limited', 'Слишком много загрузок. Подождите немного');

    const declared = Number(req.headers['content-length'] ?? 0);
    if (!Number.isFinite(declared) || declared <= 0) {
      throw new HttpError(411, 'length_required', 'Нужен заголовок Content-Length');
    }
    if (declared > config.maxMediaBytes + 4096) {
      throw new HttpError(413, 'media_too_large', 'Файл слишком большой');
    }

    fs.mkdirSync(config.mediaDir, { recursive: true });
    const mediaId = newMediaId();
    const finalPath = path.join(config.mediaDir, mediaId);
    const tempPath = `${finalPath}.part`;
    // Шифрование кусками добавляет 16 байт тега на каждые 512 КиБ.
    const size = await saveUpload(req, tempPath, config.maxMediaBytes + 4096);
    try {
      fs.renameSync(tempPath, finalPath);
      queries.insertMedia.run(mediaId, chatId, user.id, size, now());
    } catch (error) {
      try { fs.unlinkSync(tempPath); } catch { /* ignore */ }
      try { fs.unlinkSync(finalPath); } catch { /* ignore */ }
      throw error;
    }
    return { status: 201, body: { mediaId, size } };
  }, { raw: true });

  router.get('/api/v1/chats/:id/media/:mediaId', ({ params, user, res }) => {
    const chatId = Number(params.id);
    membershipOr404(chatId, user.id);
    if (!MEDIA_ID_RE.test(String(params.mediaId))) {
      throw new HttpError(404, 'media_not_found', 'Файл не найден');
    }
    const media = queries.mediaById.get(String(params.mediaId));
    if (!media || Number(media.chat_id) !== chatId) {
      throw new HttpError(404, 'media_not_found', 'Файл не найден');
    }
    const filePath = path.join(config.mediaDir, media.id);
    if (!fs.existsSync(filePath)) {
      throw new HttpError(404, 'media_not_found', 'Файл не найден');
    }
    res.writeHead(200, {
      'Content-Type': 'application/octet-stream',
      'Content-Length': Number(media.size),
      'Cache-Control': 'private, max-age=86400',
      'X-Content-Type-Options': 'nosniff',
    });
    fs.createReadStream(filePath).pipe(res);
    return undefined;
  });

  router.get('/api/v1/chats/:id/messages', ({ params, query, user }) => {
    const chatId = Number(params.id);
    const membership = membershipOr404(chatId, user.id);
    const limit = Math.min(Math.max(Number.parseInt(query.limit ?? '50', 10) || 50, 1), 100);

    let rows;
    let ascending = false;
    if (query.after !== undefined) {
      rows = queries.messagesAfter.all(chatId, Number(query.after) || 0, limit);
      ascending = true;
    } else if (query.before !== undefined) {
      rows = queries.messagesBefore.all(chatId, Number(query.before) || Number.MAX_SAFE_INTEGER, limit);
    } else {
      rows = queries.messagesLatest.all(chatId, limit);
    }
    const hasMore = rows.length === limit;
    if (!ascending) rows = rows.slice().reverse();

    const peer = queries.peerOf.get(chatId, user.id);
    const peerMembership = peer
      ? queries.membership.get(chatId, peer.id)
      : null;

    return {
      body: {
        messages: rows.map(messageJson),
        hasMore,
        myRead: Number(membership.last_read_message_id || 0),
        peerRead: Number(peerMembership?.last_read_message_id || 0),
      },
    };
  });

  router.post('/api/v1/chats/:id/messages', ({ params, body, user }) => {
    const chatId = Number(params.id);
    membershipOr404(chatId, user.id);
    const limit = rateLimit(`message:${user.id}`, 30, 10 * 1000);
    if (!limit.ok) throw new HttpError(429, 'rate_limited', 'Слишком часто. Подождите немного');

    const enc = body.enc === true;
    const maxLength = enc ? Math.max(config.maxMessageLength * 4, 16384) : config.maxMessageLength;
    const text = cleanText(body.text, maxLength);
    if (!text) {
      throw new HttpError(400, 'bad_text',
        `Сообщение должно быть от 1 до ${config.maxMessageLength} символов`);
    }

    let kind = 'text';
    let mediaId = null;
    if (MEDIA_KINDS.has(body.kind)) {
      if (!enc) {
        throw new HttpError(400, 'media_requires_encryption',
          'Медиа можно отправлять только в зашифрованном чате');
      }
      kind = body.kind;
      const candidate = typeof body.mediaId === 'string' ? body.mediaId : '';
      const media = MEDIA_ID_RE.test(candidate) ? queries.mediaById.get(candidate) : null;
      if (!media || Number(media.chat_id) !== chatId || Number(media.uploader_id) !== Number(user.id)) {
        throw new HttpError(400, 'bad_media', 'Файл не найден или уже отправлен');
      }
      mediaId = candidate;
    }

    let clientId = null;
    if (body.clientId !== undefined && body.clientId !== null) {
      const candidate = String(body.clientId);
      if (CLIENT_ID_RE.test(candidate)) clientId = candidate;
    }

    if (clientId) {
      const existing = queries.messageByClientId.get(user.id, clientId);
      if (existing) return { body: { message: messageJson(existing), duplicate: true } };
    }

    const result = queries.insertMessage.run(
      chatId, user.id, kind, text, enc ? 1 : 0, clientId, mediaId, now(),
    );
    const message = queries.messageById.get(Number(result.lastInsertRowid));
    const payload = { type: 'message.new', chatId, message: messageJson(message), ts: now() };
    broadcastToChat(chatId, payload);

    return { status: 201, body: { message: messageJson(message) } };
  });

  router.post('/api/v1/chats/:id/read', ({ params, body, user }) => {
    const chatId = Number(params.id);
    membershipOr404(chatId, user.id);
    const messageId = Number(body.messageId);
    if (!Number.isInteger(messageId) || messageId <= 0) {
      throw new HttpError(400, 'bad_message', 'Некорректный ID сообщения');
    }
    const message = queries.messageById.get(messageId);
    if (!message || Number(message.chat_id) !== chatId) {
      throw new HttpError(404, 'message_not_found', 'Сообщение не найдено');
    }
    const changed = queries.setRead.run(messageId, chatId, user.id, messageId);
    if (changed.changes > 0) {
      broadcastToChat(chatId, {
        type: 'read', chatId, userId: user.public_id, messageId, ts: now(),
      }, user.id);
    }
    return { body: { ok: true, messageId } };
  });

  router.post('/api/v1/chats/:id/typing', ({ params, user }) => {
    const chatId = Number(params.id);
    membershipOr404(chatId, user.id);
    broadcastToChat(chatId, {
      type: 'typing', chatId, userId: user.public_id, ts: now(),
    }, user.id);
    return { body: { ok: true } };
  });

  // ── Сообщения ────────────────────────────────────────────────────────────
  router.patch('/api/v1/messages/:id', ({ params, body, user }) => {
    const message = queries.messageById.get(Number(params.id));
    if (!message) throw new HttpError(404, 'message_not_found', 'Сообщение не найдено');
    membershipOr404(Number(message.chat_id), user.id);
    if (Number(message.sender_id) !== Number(user.id)) {
      throw new HttpError(403, 'not_sender', 'Можно редактировать только свои сообщения');
    }
    if (message.deleted_at) throw new HttpError(400, 'deleted', 'Сообщение удалено');
    const enc = body.enc === true;
    const maxLength = enc ? Math.max(config.maxMessageLength * 4, 16384) : config.maxMessageLength;
    const text = cleanText(body.text, maxLength);
    if (!text) throw new HttpError(400, 'bad_text', 'Некорректный текст сообщения');
    queries.updateMessage.run(text, enc ? 1 : 0, now(), message.id);
    const updated = queries.messageById.get(message.id);
    const payload = {
      type: 'message.updated',
      chatId: Number(updated.chat_id),
      message: messageJson(updated),
      ts: now(),
    };
    broadcastToChat(Number(updated.chat_id), payload);
    return { body: { message: messageJson(updated) } };
  });

  router.delete('/api/v1/messages/:id', ({ params, user }) => {
    const message = queries.messageById.get(Number(params.id));
    if (!message) throw new HttpError(404, 'message_not_found', 'Сообщение не найдено');
    membershipOr404(Number(message.chat_id), user.id);
    if (Number(message.sender_id) !== Number(user.id)) {
      throw new HttpError(403, 'not_sender', 'Можно удалять только свои сообщения');
    }
    if (!message.deleted_at) {
      if (message.media_id) {
        try { fs.unlinkSync(path.join(config.mediaDir, message.media_id)); } catch { /* ignore */ }
        try { queries.deleteMedia.run(message.media_id); } catch { /* ignore */ }
      }
      queries.deleteMessage.run(now(), message.id);
      broadcastToChat(Number(message.chat_id), {
        type: 'message.deleted',
        chatId: Number(message.chat_id),
        messageId: Number(message.id),
        ts: now(),
      });
    }
    return { body: { ok: true } };
  });

  return router;
}
