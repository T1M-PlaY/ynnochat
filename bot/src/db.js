import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { config } from './config.js';

fs.mkdirSync(path.dirname(config.dbPath), { recursive: true });

export const db = new DatabaseSync(config.dbPath);

db.exec(`
  PRAGMA journal_mode = WAL;
  PRAGMA busy_timeout = 5000;
  PRAGMA synchronous = NORMAL;

  CREATE TABLE IF NOT EXISTS chunks (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    path       TEXT    NOT NULL,
    title      TEXT    NOT NULL,
    ord        INTEGER NOT NULL,
    text       TEXT    NOT NULL,
    updated_at INTEGER NOT NULL,
    UNIQUE (path, ord)
  );

  CREATE TABLE IF NOT EXISTS meta (
    key   TEXT PRIMARY KEY,
    value TEXT
  );

  CREATE VIRTUAL TABLE IF NOT EXISTS chunks_fts USING fts5(
    path,
    title,
    text,
    content = 'chunks',
    content_rowid = 'id',
    tokenize = 'unicode61'
  );
`);

const metaGet = db.prepare('SELECT value FROM meta WHERE key = ?');
const metaSet = db.prepare(`
  INSERT INTO meta (key, value) VALUES (?, ?)
  ON CONFLICT (key) DO UPDATE SET value = excluded.value
`);

export function replaceChunks(chunks, fileCount) {
  const stamp = Date.now();
  const insert = db.prepare(`
    INSERT INTO chunks (path, title, ord, text, updated_at)
    VALUES (?, ?, ?, ?, ?)
  `);

  db.exec('BEGIN IMMEDIATE');
  try {
    db.exec('DELETE FROM chunks');
    for (const chunk of chunks) {
      insert.run(chunk.path, chunk.title, chunk.ord, chunk.text, stamp);
    }
    // Пересобрать полнотекстовый индекс из таблицы chunks.
    db.exec("INSERT INTO chunks_fts(chunks_fts) VALUES ('rebuild')");
    metaSet.run('indexed_at', String(stamp));
    metaSet.run('doc_count', String(fileCount));
    metaSet.run('chunk_count', String(chunks.length));
    db.exec('COMMIT');
  } catch (error) {
    db.exec('ROLLBACK');
    throw error;
  }
}

export function stats() {
  const chunks = db.prepare('SELECT count(*) AS c FROM chunks').get().c;
  const docs = db.prepare('SELECT count(DISTINCT path) AS c FROM chunks').get().c;
  const indexedAt = Number(metaGet.get('indexed_at')?.value || 0);
  return { docs, chunks, indexedAt };
}
