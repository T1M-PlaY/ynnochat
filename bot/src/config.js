import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));

export const botRoot = path.resolve(here, '..');
export const repoRoot = path.resolve(botRoot, '..');

function int(name, fallback) {
  const value = Number.parseInt(process.env[name] ?? '', 10);
  return Number.isFinite(value) ? value : fallback;
}

export const config = {
  host: process.env.BOT_HOST || '127.0.0.1',
  port: int('BOT_PORT', 8090),
  dbPath: process.env.BOT_DB || path.join(botRoot, 'data', 'bot.db'),
  llmUrl: (process.env.LLM_URL || 'http://127.0.0.1:8081').replace(/\/+$/, ''),
  llmModel: process.env.LLM_MODEL || 'local',
  topK: int('BOT_TOP_K', 4),
  maxQuestion: int('BOT_MAX_QUESTION', 1000),
  maxHistory: int('BOT_MAX_HISTORY', 6),
  maxContextChars: int('BOT_MAX_CONTEXT_CHARS', 5000),
  maxAnswerTokens: int('BOT_MAX_TOKENS', 400),
  llmTimeoutMs: int('BOT_LLM_TIMEOUT_MS', 180000),
  docs: [
    'README.md',
    'SECURITY.md',
    'CONTRIBUTING.md',
    'docs/API.md',
    'docs/FEDORA.md',
    'docs/SECURITY.md',
    'docs/SECURITY-AUDIT.md',
    'docs/TOR.md',
    'docs/WSL2.md',
  ],
};
