import http from 'node:http';
import { config } from './config.js';
import { stats, replaceChunks } from './db.js';
import { loadDocuments } from './docs.js';
import { answerQuestion } from './answer.js';
import { llmHealth, LlmUnavailableError } from './llm.js';

const MAX_BODY = 16 * 1024;

class HttpError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

function sendJson(res, status, body) {
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
  res.end(JSON.stringify(body));
}

function readJson(req) {
  return new Promise((resolve, reject) => {
    const parts = [];
    let size = 0;
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY) {
        reject(new HttpError(413, 'body_too_large', 'Слишком большой запрос'));
        req.destroy();
        return;
      }
      parts.push(chunk);
    });
    req.on('end', () => {
      const raw = Buffer.concat(parts).toString('utf8').trim();
      if (!raw) return resolve({});
      try {
        const value = JSON.parse(raw);
        if (!value || typeof value !== 'object' || Array.isArray(value)) {
          throw new Error('not an object');
        }
        resolve(value);
      } catch {
        reject(new HttpError(400, 'bad_json', 'Некорректный JSON'));
      }
    });
    req.on('error', reject);
  });
}

function cleanHistory(value) {
  if (!Array.isArray(value)) return [];
  const cleaned = [];
  for (const item of value.slice(-config.maxHistory)) {
    const role = item?.role === 'assistant' ? 'assistant' : item?.role === 'user' ? 'user' : null;
    const content = typeof item?.content === 'string' ? item.content.trim() : '';
    if (!role || !content) continue;
    cleaned.push({ role, content: content.slice(0, 2000) });
  }
  return cleaned;
}

const PAGE = `<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Бот Ynnochat</title>
<style>
  :root { color-scheme: dark; }
  * { box-sizing: border-box; }
  body {
    margin: 0; min-height: 100vh; background: #0b0d0d; color: #e8f5e9;
    font: 16px/1.5 system-ui, -apple-system, "Segoe UI", sans-serif;
  }
  main { max-width: 760px; margin: 0 auto; padding: 32px 18px 64px; }
  h1 { margin: 0 0 4px; font-size: 26px; color: #00e676; }
  .hint { margin: 0 0 24px; color: #9aa5a0; font-size: 14px; }
  textarea {
    width: 100%; min-height: 96px; resize: vertical; padding: 12px 14px;
    border: 1px solid #24302b; border-radius: 12px; background: #111614;
    color: inherit; font: inherit;
  }
  textarea:focus { outline: 2px solid #00e67655; border-color: #00e676; }
  button {
    margin-top: 10px; padding: 10px 20px; border: 0; border-radius: 10px;
    background: #00e676; color: #041007; font: inherit; font-weight: 600; cursor: pointer;
  }
  button:disabled { opacity: .5; cursor: wait; }
  #status { min-height: 22px; margin: 12px 0; color: #9aa5a0; font-size: 14px; }
  #answer { white-space: pre-wrap; background: #111614; border: 1px solid #24302b;
    border-radius: 12px; padding: 14px 16px; min-height: 0; }
  #answer:empty { display: none; }
  #sources { margin: 14px 0 0; padding-left: 20px; color: #9aa5a0; font-size: 13px; }
  #sources li { margin: 4px 0; }
</style>
</head>
<body>
<main>
  <h1>Бот Ynnochat</h1>
  <p class="hint">Локальный помощник по документации. Ничего не уходит в интернет.</p>
  <form id="form">
    <textarea id="question" placeholder="Например: как подключиться через Tor?" required></textarea>
    <button id="send" type="submit">Спросить</button>
  </form>
  <div id="status"></div>
  <article id="answer"></article>
  <ul id="sources"></ul>
</main>
<script>
  const form = document.getElementById('form');
  const input = document.getElementById('question');
  const button = document.getElementById('send');
  const status = document.getElementById('status');
  const answer = document.getElementById('answer');
  const sources = document.getElementById('sources');

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const question = input.value.trim();
    if (!question) return;
    button.disabled = true;
    status.textContent = 'Думаю…';
    answer.textContent = '';
    sources.replaceChildren();

    try {
      const response = await fetch('/ask', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ question: question }),
      });
      const data = await response.json();
      if (!response.ok) throw new Error((data.error && data.error.message) || 'Ошибка запроса');
      answer.textContent = data.answer;
      status.textContent = data.sources && data.sources.length ? 'Источники:' : '';
      for (const source of data.sources || []) {
        const item = document.createElement('li');
        item.textContent = source.path + ' — ' + source.title;
        sources.appendChild(item);
      }
    } catch (error) {
      status.textContent = '';
      answer.textContent = 'Ошибка: ' + error.message;
    } finally {
      button.disabled = false;
    }
  });
</script>
</body>
</html>`;

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);

  try {
    if (req.method === 'GET' && url.pathname === '/') {
      res.writeHead(200, {
        'Content-Type': 'text/html; charset=utf-8',
        'Content-Security-Policy': "default-src 'self'; style-src 'unsafe-inline'; script-src 'unsafe-inline'",
      });
      res.end(PAGE);
      return;
    }

    if (req.method === 'GET' && url.pathname === '/health') {
      const summary = stats();
      sendJson(res, 200, {
        ok: true,
        docs: summary.docs,
        chunks: summary.chunks,
        indexedAt: summary.indexedAt,
        llm: {
          url: config.llmUrl,
          model: config.llmModel,
          up: await llmHealth(),
        },
      });
      return;
    }

    if (req.method === 'POST' && url.pathname === '/reindex') {
      const { files, chunks } = loadDocuments();
      replaceChunks(chunks, files.length);
      sendJson(res, 200, { ok: true, ...stats() });
      return;
    }

    if (req.method === 'POST' && url.pathname === '/ask') {
      const body = await readJson(req);
      const question = typeof body.question === 'string' ? body.question.trim() : '';
      if (question.length < 3) {
        throw new HttpError(400, 'bad_question', 'Вопрос слишком короткий');
      }
      if (question.length > config.maxQuestion) {
        throw new HttpError(400, 'bad_question', `Вопрос длиннее ${config.maxQuestion} символов`);
      }

      const history = cleanHistory(body.history);
      const started = Date.now();
      const result = await answerQuestion(question, history);
      sendJson(res, 200, { ...result, ms: Date.now() - started });
      return;
    }

    sendJson(res, 404, { error: { code: 'not_found', message: 'Не найдено' } });
  } catch (error) {
    if (error instanceof HttpError) {
      sendJson(res, error.status, { error: { code: error.code, message: error.message } });
      return;
    }
    if (error instanceof LlmUnavailableError) {
      sendJson(res, 503, { error: { code: 'llm_unavailable', message: error.message } });
      return;
    }
    console.error(`[${new Date().toISOString()}]`, error);
    sendJson(res, 500, { error: { code: 'internal', message: 'Внутренняя ошибка' } });
  }
});

const summary = stats();
if (!summary.chunks) {
  const { files, chunks } = loadDocuments();
  replaceChunks(chunks, files.length);
  console.log(`База была пустой — проиндексировано ${files.length} файлов, ${chunks.length} фрагментов.`);
}

server.listen(config.port, config.host, () => {
  console.log(`Бот Ynnochat: http://${config.host}:${config.port}`);
  console.log(`Документация: ${stats().docs} файлов, ${stats().chunks} фрагментов`);
  console.log(`Модель: ${config.llmUrl} (${config.llmModel})`);
});

function shutdown() {
  server.close(() => process.exit(0));
  setTimeout(() => process.exit(0), 3000).unref();
}
process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);
