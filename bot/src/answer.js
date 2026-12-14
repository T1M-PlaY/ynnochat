import { config } from './config.js';
import { search } from './retrieval.js';
import { buildMessages, buildChatMessages } from './prompt.js';
import { askLlm } from './llm.js';

// Вопросы, для которых стоит искать ответ в документации Ynnochat.
// Всё остальное — обычный разговор с моделью.
const DOCS_HINTS = [
  /ynnochat/i, /инночат/i, /\.onion/i, /\btor\b/i, /\bwsl2?\b/i,
  /\bfedora\b/i, /\bubuntu\b/i, /\bapk\b/i, /\be2ee\b/i, /\bsystemd\b/i,
  /шифр/i, /голосов/i, /медиа/i, /репозитор/i, /резервн/i,
  /llama/i, /qwen/i, /установ/i, /сервер/i, /сообщен/i,
];

export function isDocsQuestion(question) {
  return DOCS_HINTS.some((pattern) => pattern.test(question));
}

export async function answerQuestion(question, history = []) {
  const docsRequested = isDocsQuestion(question);
  // Оставляем только фрагменты, где реально совпал корень слова: иначе
  // FTS-ранжирование подмешивает случайные документы с нулевым совпадением.
  const chunks = docsRequested
    ? search(question, config.topK).filter((chunk) => chunk.matched > 0)
    : [];

  if (docsRequested && chunks.length) {
    const answer = await askLlm(buildMessages(question, chunks, history));
    return {
      answer,
      sources: chunks.map((chunk) => ({
        path: chunk.path,
        title: chunk.title,
        score: chunk.score,
      })),
      model: config.llmModel,
      mode: 'docs',
    };
  }

  const answer = await askLlm(buildChatMessages(question, history));
  return {
    answer,
    sources: [],
    model: config.llmModel,
    mode: 'chat',
  };
}
