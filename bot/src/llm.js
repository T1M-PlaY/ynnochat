import { config } from './config.js';

export class LlmUnavailableError extends Error {
  constructor(message) {
    super(message);
    this.name = 'LlmUnavailableError';
  }
}

export async function llmHealth() {
  try {
    const response = await fetch(`${config.llmUrl}/health`, {
      signal: AbortSignal.timeout(2000),
    });
    return response.ok;
  } catch {
    return false;
  }
}

export async function askLlm(messages) {
  let response;
  try {
    response = await fetch(`${config.llmUrl}/v1/chat/completions`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        model: config.llmModel,
        messages,
        temperature: 0.2,
        max_tokens: config.maxAnswerTokens,
        stream: false,
        // Qwen3.5 по умолчанию тратит токены на «размышления» — для ответов
        // по документации это лишняя задержка и пустой content при лимите.
        chat_template_kwargs: { enable_thinking: false },
      }),
      signal: AbortSignal.timeout(config.llmTimeoutMs),
    });
  } catch {
    throw new LlmUnavailableError(
      'Модель не отвечает. Запустите её командой: ai <модель.gguf>',
    );
  }

  if (!response.ok) {
    const details = await response.text().catch(() => '');
    throw new LlmUnavailableError(
      `Модель вернула ошибку ${response.status}${details ? `: ${details.slice(0, 200)}` : ''}`,
    );
  }

  const data = await response.json().catch(() => null);
  const content = data?.choices?.[0]?.message?.content;
  if (typeof content !== 'string' || !content.trim()) {
    throw new LlmUnavailableError('Модель вернула пустой ответ');
  }
  return content.trim();
}
