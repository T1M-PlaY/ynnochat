import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { config } from './config.js';

fs.mkdirSync(path.dirname(config.dbPath), { recursive: true });

export const db = new DatabaseSync(config.dbPath);

db.exec(`
  PRAGMA journal_mode = WAL;
  PRAGMA foreign_keys = ON;
  PRAGMA busy_timeout = 5000;
  PRAGMA synchronous = NORMAL;

  CREATE TABLE IF NOT EXISTS users (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    public_id     TEXT    NOT NULL UNIQUE,
    username      TEXT    NOT NULL,
    username_lower TEXT   NOT NULL UNIQUE,
    display_name  TEXT    NOT NULL,
    password_hash TEXT    NOT NULL,
    avatar_color  TEXT    NOT NULL DEFAULT '#00E676',
    created_at    INTEGER NOT NULL,
    last_seen     INTEGER NOT NULL DEFAULT 0
  );

  CREATE TABLE IF NOT EXISTS sessions (
    token_hash  TEXT    PRIMARY KEY,
    user_id     INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at  INTEGER NOT NULL,
    last_used   INTEGER NOT NULL,
    expires_at  INTEGER NOT NULL,
    user_agent  TEXT
  );
  CREATE INDEX IF NOT EXISTS idx_sessions_user ON sessions(user_id);

  CREATE TABLE IF NOT EXISTS chats (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    kind       TEXT    NOT NULL DEFAULT 'direct',
    dm_key     TEXT    UNIQUE,
    created_at INTEGER NOT NULL
  );

  CREATE TABLE IF NOT EXISTS chat_members (
    chat_id              INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    user_id              INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    joined_at            INTEGER NOT NULL,
    last_read_message_id INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (chat_id, user_id)
  );
  CREATE INDEX IF NOT EXISTS idx_members_user ON chat_members(user_id);

  CREATE TABLE IF NOT EXISTS messages (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    chat_id    INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    sender_id  INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind       TEXT    NOT NULL DEFAULT 'text',
    text       TEXT,
    enc        INTEGER NOT NULL DEFAULT 0,
    client_id  TEXT,
    media_id   TEXT,
    created_at INTEGER NOT NULL,
    edited_at  INTEGER,
    deleted_at INTEGER
  );
  CREATE INDEX IF NOT EXISTS idx_messages_chat ON messages(chat_id, id);
  CREATE UNIQUE INDEX IF NOT EXISTS idx_messages_client
    ON messages(sender_id, client_id) WHERE client_id IS NOT NULL;

  CREATE TABLE IF NOT EXISTS user_keys (
    user_id    INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    public_key TEXT    NOT NULL,
    updated_at INTEGER NOT NULL
  );

  CREATE TABLE IF NOT EXISTS chat_keys (
    chat_id     INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    user_id     INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    wrapped_key TEXT    NOT NULL,
    version     INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL,
    PRIMARY KEY (chat_id, user_id)
  );

  CREATE TABLE IF NOT EXISTS media (
    id          TEXT    PRIMARY KEY,
    chat_id     INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    uploader_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    size        INTEGER NOT NULL,
    created_at  INTEGER NOT NULL
  );
  CREATE INDEX IF NOT EXISTS idx_media_chat ON media(chat_id);

  CREATE TABLE IF NOT EXISTS meta (
    key   TEXT PRIMARY KEY,
    value TEXT
  );
`);

// Миграции старых баз: колонка enc появилась вместе с E2EE,
// media_id — вместе с фото и видео.
const messageColumns = db.prepare('PRAGMA table_info(messages)').all();
if (!messageColumns.some((column) => column.name === 'enc')) {
  db.exec('ALTER TABLE messages ADD COLUMN enc INTEGER NOT NULL DEFAULT 0');
}
if (!messageColumns.some((column) => column.name === 'media_id')) {
  db.exec('ALTER TABLE messages ADD COLUMN media_id TEXT');
}

export const queries = {
  userByPublicId: db.prepare('SELECT * FROM users WHERE public_id = ?'),
  userByUsername: db.prepare('SELECT * FROM users WHERE username_lower = ?'),
  userByInternalId: db.prepare('SELECT * FROM users WHERE id = ?'),

  insertUser: db.prepare(`
    INSERT INTO users (public_id, username, username_lower, display_name, password_hash, avatar_color, created_at)
    VALUES (?, ?, ?, ?, ?, ?, ?)
  `),

  insertSession: db.prepare(`
    INSERT INTO sessions (token_hash, user_id, created_at, last_used, expires_at, user_agent)
    VALUES (?, ?, ?, ?, ?, ?)
  `),
  sessionUser: db.prepare(`
    SELECT s.token_hash, s.expires_at, s.last_used, u.*
    FROM sessions s JOIN users u ON u.id = s.user_id
    WHERE s.token_hash = ?
  `),
  touchSession: db.prepare('UPDATE sessions SET last_used = ? WHERE token_hash = ?'),
  deleteSession: db.prepare('DELETE FROM sessions WHERE token_hash = ?'),
  deleteOtherSessions: db.prepare('DELETE FROM sessions WHERE user_id = ? AND token_hash != ?'),
  deleteExpiredSessions: db.prepare('DELETE FROM sessions WHERE expires_at <= ?'),

  updateUserProfile: db.prepare('UPDATE users SET display_name = ? WHERE id = ?'),
  updateUsername: db.prepare('UPDATE users SET username = ?, username_lower = ? WHERE id = ?'),
  updateAvatarColor: db.prepare('UPDATE users SET avatar_color = ? WHERE id = ?'),
  updatePassword: db.prepare('UPDATE users SET password_hash = ? WHERE id = ?'),
  setLastSeen: db.prepare('UPDATE users SET last_seen = ? WHERE id = ?'),
  deleteUser: db.prepare('DELETE FROM users WHERE id = ?'),

  chatByDmKey: db.prepare('SELECT * FROM chats WHERE dm_key = ?'),
  chatById: db.prepare('SELECT * FROM chats WHERE id = ?'),
  insertChat: db.prepare('INSERT INTO chats (kind, dm_key, created_at) VALUES (?, ?, ?)'),
  insertMember: db.prepare('INSERT INTO chat_members (chat_id, user_id, joined_at) VALUES (?, ?, ?)'),
  membership: db.prepare('SELECT * FROM chat_members WHERE chat_id = ? AND user_id = ?'),
  memberIds: db.prepare('SELECT user_id FROM chat_members WHERE chat_id = ?'),
  peerOf: db.prepare(`
    SELECT u.* FROM chat_members cm JOIN users u ON u.id = cm.user_id
    WHERE cm.chat_id = ? AND cm.user_id != ?
  `),
  setRead: db.prepare(`
    UPDATE chat_members SET last_read_message_id = ?
    WHERE chat_id = ? AND user_id = ? AND last_read_message_id < ?
  `),

  insertMessage: db.prepare(`
    INSERT INTO messages (chat_id, sender_id, kind, text, enc, client_id, media_id, created_at)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
  `),
  messageById: db.prepare(`
    SELECT m.*, u.public_id AS sender_public_id
    FROM messages m JOIN users u ON u.id = m.sender_id WHERE m.id = ?
  `),
  messageByClientId: db.prepare(`
    SELECT m.*, u.public_id AS sender_public_id
    FROM messages m JOIN users u ON u.id = m.sender_id
    WHERE m.sender_id = ? AND m.client_id = ?
  `),
  messagesBefore: db.prepare(`
    SELECT m.*, u.public_id AS sender_public_id
    FROM messages m JOIN users u ON u.id = m.sender_id
    WHERE m.chat_id = ? AND m.id < ?
    ORDER BY m.id DESC LIMIT ?
  `),
  messagesLatest: db.prepare(`
    SELECT m.*, u.public_id AS sender_public_id
    FROM messages m JOIN users u ON u.id = m.sender_id
    WHERE m.chat_id = ?
    ORDER BY m.id DESC LIMIT ?
  `),
  messagesAfter: db.prepare(`
    SELECT m.*, u.public_id AS sender_public_id
    FROM messages m JOIN users u ON u.id = m.sender_id
    WHERE m.chat_id = ? AND m.id > ?
    ORDER BY m.id ASC LIMIT ?
  `),
  updateMessage: db.prepare('UPDATE messages SET text = ?, enc = ?, edited_at = ? WHERE id = ?'),
  deleteMessage: db.prepare('UPDATE messages SET deleted_at = ?, text = NULL, media_id = NULL WHERE id = ?'),

  insertMedia: db.prepare(`
    INSERT INTO media (id, chat_id, uploader_id, size, created_at) VALUES (?, ?, ?, ?, ?)
  `),
  mediaById: db.prepare('SELECT * FROM media WHERE id = ?'),
  deleteMedia: db.prepare('DELETE FROM media WHERE id = ?'),
  orphanMedia: db.prepare(`
    SELECT id FROM media
    WHERE created_at < ? AND id NOT IN (SELECT media_id FROM messages WHERE media_id IS NOT NULL)
  `),
  mediaForUserChats: db.prepare(`
    SELECT id FROM media
    WHERE chat_id IN (SELECT chat_id FROM chat_members WHERE user_id = ?)
  `),

  userKey: db.prepare('SELECT public_key, updated_at FROM user_keys WHERE user_id = ?'),
  upsertUserKey: db.prepare(`
    INSERT INTO user_keys (user_id, public_key, updated_at) VALUES (?, ?, ?)
    ON CONFLICT(user_id) DO UPDATE SET public_key = excluded.public_key, updated_at = excluded.updated_at
  `),
  chatKey: db.prepare('SELECT wrapped_key, version FROM chat_keys WHERE chat_id = ? AND user_id = ?'),
  upsertChatKey: db.prepare(`
    INSERT INTO chat_keys (chat_id, user_id, wrapped_key, version, updated_at) VALUES (?, ?, ?, ?, ?)
    ON CONFLICT(chat_id, user_id) DO UPDATE SET
      wrapped_key = excluded.wrapped_key,
      version = excluded.version,
      updated_at = excluded.updated_at
  `),

  searchUsers: db.prepare(`
    SELECT * FROM users
    WHERE id != ? AND (lower(username) LIKE ? OR display_name LIKE ?)
    ORDER BY (username_lower = ?) DESC, username_lower ASC
    LIMIT 20
  `),

  chatList: db.prepare(`
    SELECT
      c.id AS chat_id,
      c.created_at AS chat_created_at,
      cm.last_read_message_id AS my_read,
      pcm.last_read_message_id AS peer_read,
      m.id AS last_id, m.text AS last_text, m.kind AS last_kind, m.created_at AS last_created_at,
      m.enc AS last_enc, m.media_id AS last_media_id,
      m.deleted_at AS last_deleted_at, m.sender_id AS last_sender_internal,
      sender.public_id AS last_sender_public_id,
      p.id AS peer_internal_id, p.public_id AS peer_public_id, p.username AS peer_username,
      p.display_name AS peer_display_name, p.avatar_color AS peer_avatar_color, p.last_seen AS peer_last_seen,
      (SELECT COUNT(*) FROM messages um
        WHERE um.chat_id = c.id AND um.id > cm.last_read_message_id AND um.sender_id != cm.user_id) AS unread
    FROM chat_members cm
    JOIN chats c ON c.id = cm.chat_id
    JOIN chat_members pcm ON pcm.chat_id = c.id AND pcm.user_id != cm.user_id
    JOIN users p ON p.id = pcm.user_id
    LEFT JOIN messages m ON m.id = (SELECT MAX(id) FROM messages WHERE chat_id = c.id)
    LEFT JOIN users sender ON sender.id = m.sender_id
    WHERE cm.user_id = ?
    ORDER BY COALESCE(m.created_at, c.created_at) DESC
  `),

  peersOfUser: db.prepare(`
    SELECT DISTINCT cm2.user_id FROM chat_members cm1
    JOIN chat_members cm2 ON cm1.chat_id = cm2.chat_id
    WHERE cm1.user_id = ? AND cm2.user_id != ?
  `),

  chatIdsOfUser: db.prepare('SELECT chat_id FROM chat_members WHERE user_id = ?'),
  deleteOrphanChats: db.prepare('DELETE FROM chats WHERE id NOT IN (SELECT chat_id FROM chat_members)'),

  chatForMember: db.prepare(`
    SELECT
      c.id AS chat_id,
      c.created_at AS chat_created_at,
      cm.last_read_message_id AS my_read,
      pcm.last_read_message_id AS peer_read,
      m.id AS last_id, m.text AS last_text, m.kind AS last_kind, m.created_at AS last_created_at,
      m.enc AS last_enc, m.media_id AS last_media_id,
      m.deleted_at AS last_deleted_at, m.sender_id AS last_sender_internal,
      sender.public_id AS last_sender_public_id,
      p.id AS peer_internal_id, p.public_id AS peer_public_id, p.username AS peer_username,
      p.display_name AS peer_display_name, p.avatar_color AS peer_avatar_color, p.last_seen AS peer_last_seen,
      (SELECT COUNT(*) FROM messages um
        WHERE um.chat_id = c.id AND um.id > cm.last_read_message_id AND um.sender_id != cm.user_id) AS unread
    FROM chat_members cm
    JOIN chats c ON c.id = cm.chat_id
    JOIN chat_members pcm ON pcm.chat_id = c.id AND pcm.user_id != cm.user_id
    JOIN users p ON p.id = pcm.user_id
    LEFT JOIN messages m ON m.id = (SELECT MAX(id) FROM messages WHERE chat_id = c.id)
    LEFT JOIN users sender ON sender.id = m.sender_id
    WHERE cm.user_id = ? AND c.id = ?
  `),
};

export function internalUser(publicId) {
  return queries.userByPublicId.get(String(publicId));
}

export function dmKeyFor(a, b) {
  return a < b ? `${a}:${b}` : `${b}:${a}`;
}
