import { config } from './config.js';
import { HttpError } from './util.js';

/**
 * Прокси к локальному боту (bot/server.sh). Сам бот живёт отдельно,
 * со своей базой знаний, и общается с llama.cpp.
 */
export async function askLocalBot(question, history = []) {
  let response;
  try {
    response = await fetch(`${config.botUrl}/ask`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ question, history }),
      signal: AbortSignal.timeout(config.botTimeoutMs),
    });
  } catch {
    throw new HttpError(503, 'bot_unavailable',
      'ИИ-помощник не запущен. Запустите: bot start');
  }

  const data = await response.json().catch(() => null);

  if (!response.ok) {
    const message = data?.error?.message || `ИИ-помощник вернул ошибку ${response.status}`;
    throw new HttpError(response.status === 503 ? 503 : 502, 'bot_error', message);
  }

  if (!data || typeof data.answer !== 'string') {
    throw new HttpError(502, 'bot_error', 'ИИ-помощник вернул некорректный ответ');
  }

  return data;
}
