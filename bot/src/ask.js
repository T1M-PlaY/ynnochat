import { config } from './config.js';
import { stats, replaceChunks } from './db.js';
import { loadDocuments } from './docs.js';
import { answerQuestion } from './answer.js';
import { search } from './retrieval.js';
import { LlmUnavailableError } from './llm.js';

const args = process.argv.slice(2);

if (!args.length || args[0] === '-h' || args[0] === '--help') {
  console.log('Использование:');
  console.log('  node bot/src/ask.js "вопрос"');
  console.log('  node bot/src/ask.js --search "слова для поиска"');
  process.exit(0);
}

// Если база пустая — сразу индексируем документацию.
if (stats().chunks === 0) {
  const { files, chunks } = loadDocuments();
  replaceChunks(chunks, files.length);
}

if (args[0] === '--search') {
  const query = args.slice(1).join(' ').trim();
  if (!query) {
    console.error('Укажите поисковый запрос.');
    process.exit(1);
  }
  const found = search(query, 8);
  if (!found.length) {
    console.log('Ничего не найдено.');
    process.exit(0);
  }
  for (const [index, chunk] of found.entries()) {
    console.log(`\n[${index + 1}] ${chunk.path} — ${chunk.title}`);
    console.log(chunk.text.slice(0, 500).replace(/\n{3,}/g, '\n\n'));
  }
  process.exit(0);
}

const question = args.join(' ').trim();
if (question.length < 3) {
  console.error('Вопрос слишком короткий.');
  process.exit(1);
}
if (question.length > config.maxQuestion) {
  console.error(`Вопрос слишком длинный (максимум ${config.maxQuestion} символов).`);
  process.exit(1);
}

try {
  const started = Date.now();
  const result = await answerQuestion(question);
  console.log(result.answer);
  if (result.sources.length) {
    console.log('\nИсточники:');
    for (const [index, source] of result.sources.entries()) {
      console.log(`  [${index + 1}] ${source.path} — ${source.title}`);
    }
  }
  console.log(`\n(${((Date.now() - started) / 1000).toFixed(1)} с)`);
} catch (error) {
  if (error instanceof LlmUnavailableError) {
    console.error(`Модель недоступна: ${error.message}`);
    process.exit(2);
  }
  throw error;
}
