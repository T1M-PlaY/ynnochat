import { loadDocuments } from './docs.js';
import { replaceChunks, stats } from './db.js';

const { files, chunks } = loadDocuments();
replaceChunks(chunks, files.length);

const summary = stats();
console.log(`Проиндексировано: ${summary.docs} файлов, ${summary.chunks} фрагментов.`);
for (const file of files) {
  console.log(`  ${file.path} — ${file.chunks}`);
}
