import fs from 'node:fs';
import path from 'node:path';
import { config, repoRoot } from './config.js';

const MAX_FILE_BYTES = 500 * 1024;
const TARGET_CHUNK = 900;
const MAX_CHUNK = 1200;

function listDocPaths() {
  const paths = new Set(config.docs);

  // Подхватываем и будущие файлы в docs/, чтобы бот не отставал от документации.
  try {
    for (const name of fs.readdirSync(path.join(repoRoot, 'docs'))) {
      if (name.endsWith('.md')) paths.add(`docs/${name}`);
    }
  } catch {
    // docs/ может отсутствовать — не критично.
  }

  return [...paths];
}

function splitMarkdown(relPath, content) {
  const lines = content.replace(/\r\n/g, '\n').split('\n');
  const chunks = [];
  const headings = [];
  let buffer = [];
  let size = 0;
  let ord = 0;
  let docTitle = null;
  let inFence = false;

  const flush = () => {
    const text = buffer.join('\n').trim();
    buffer = [];
    size = 0;
    if (text.length < 40) return;
    const title = headings.length
      ? headings.map((heading) => heading.text).join(' › ')
      : (docTitle || relPath);
    chunks.push({ path: relPath, title, ord: ord++, text });
  };

  for (const line of lines) {
    // Внутри ```code``` строки с # — это комментарии, а не заголовки.
    if (/^\s*(```+|~~~+)/.test(line)) {
      inFence = !inFence;
      buffer.push(line);
      size += line.length + 1;
      continue;
    }

    const heading = inFence ? null : /^(#{1,4})\s+(.+?)\s*$/.exec(line);
    if (heading) {
      flush();
      const level = heading[1].length;
      const text = heading[2].replace(/\s+#+\s*$/, '').trim();
      if (level === 1 && !docTitle) docTitle = text;
      while (headings.length && headings[headings.length - 1].level >= level) headings.pop();
      headings.push({ level, text });
      buffer.push(line);
      size += line.length + 1;
      continue;
    }

    if (!line.trim()) {
      if (size >= TARGET_CHUNK) {
        flush();
      } else {
        buffer.push('');
        size += 1;
      }
      continue;
    }

    buffer.push(line);
    size += line.length + 1;
    if (size >= MAX_CHUNK) flush();
  }

  flush();
  return { docTitle, chunks };
}

export function loadDocuments() {
  const chunks = [];
  const files = [];

  for (const relPath of listDocPaths()) {
    const fullPath = path.join(repoRoot, relPath);
    let stat;
    try {
      stat = fs.statSync(fullPath);
    } catch {
      continue;
    }
    if (!stat.isFile() || stat.size === 0 || stat.size > MAX_FILE_BYTES) continue;

    const content = fs.readFileSync(fullPath, 'utf8');
    const { docTitle, chunks: fileChunks } = splitMarkdown(relPath, content);
    if (!fileChunks.length) continue;

    files.push({ path: relPath, title: docTitle || relPath, chunks: fileChunks.length });
    chunks.push(...fileChunks);
  }

  return { files, chunks };
}
