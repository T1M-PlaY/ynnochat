import { db } from './db.js';

// Служебные слова, которые только шумят в полнотекстовом поиске.
const STOPWORDS = new Set([
  'как', 'что', 'где', 'когда', 'зачем', 'почему', 'это', 'этот', 'эта', 'эти',
  'для', 'или', 'при', 'про', 'без', 'над', 'под', 'из', 'от', 'до', 'по',
  'на', 'в', 'во', 'не', 'ни', 'да', 'нет', 'так', 'там', 'тут', 'его', 'её',
  'их', 'они', 'она', 'оно', 'я', 'мы', 'вы', 'ты', 'мне', 'нам', 'вам',
  'можно', 'нужно', 'надо', 'есть', 'был', 'была', 'было', 'быть', 'будет',
  'если', 'чтобы', 'чем', 'кто', 'какой', 'какая', 'какие', 'каких', 'всё',
  'все', 'весь', 'ещё', 'уже', 'только', 'ли', 'же', 'бы', 'работает',
  'работают', 'работать', 'работа', 'делает', 'сделать', 'расскажи',
  'объясни', 'значит', 'понять', 'отправить', 'отправлять', 'подскажи',
  'хочу', 'хотел', 'такое', 'такой', 'такие', 'является', 'использовать',
  'используется', 'the', 'and', 'for', 'with', 'from', 'this', 'that',
  'what', 'how', 'why', 'where',
]);

// Окончания, которые можно отбросить, чтобы «локальной» нашло «локальная».
// Список отсортирован от длинных к коротким. Это не полноценная морфология,
// но для русской документации работает заметно лучше точного совпадения.
const ENDINGS = [
  'иями', 'ями', 'ами', 'ого', 'его', 'ому', 'ему', 'ыми', 'ими', 'ться',
  'ить', 'ать', 'ять', 'ешь', 'ишь', 'ует', 'ают', 'яют', 'ой', 'ый', 'ая',
  'ое', 'ые', 'их', 'ых', 'ую', 'юю', 'ей', 'ий', 'ия', 'ие', 'ию', 'ом',
  'ем', 'ах', 'ях', 'ов', 'ев', 'ам', 'ям', 'ии', 'ью', 'а', 'я', 'ы', 'и',
  'е', 'у', 'ю', 'о',
];

const MAX_TERMS = 24;

function stem(word) {
  let result = word;
  for (const ending of ENDINGS) {
    if (result.length - ending.length >= 3 && result.endsWith(ending)) {
      result = result.slice(0, -ending.length);
      break;
    }
  }
  // «подключиться» → «подключи» → «подключ»: тогда находится и «подключение».
  if (result.length >= 5 && /[аяыиуеюо]$/.test(result)) {
    result = result.slice(0, -1);
  }
  return result;
}

export function queryTerms(question) {
  const words = String(question ?? '')
    .toLowerCase()
    .normalize('NFKC')
    .match(/[\p{L}\p{N}]{3,}/gu) ?? [];

  return [...new Set(words.filter((word) => !STOPWORDS.has(word)))].slice(0, MAX_TERMS);
}

export function queryRoots(question) {
  return [...new Set(queryTerms(question).map(stem))].filter((root) => root.length >= 3);
}

function ftsQuery(roots) {
  return roots.map((root) => `"${root.replaceAll('"', '""')}"*`).join(' OR ');
}

const searchFts = db.prepare(`
  SELECT
    c.id,
    c.path,
    c.title,
    c.text,
    bm25(chunks_fts, 1.0, 3.0, 1.0) AS rank
  FROM chunks_fts
  JOIN chunks c ON c.id = chunks_fts.rowid
  WHERE chunks_fts MATCH ?
  ORDER BY rank
  LIMIT ?
`);

function searchLike(roots, limit) {
  const where = roots.map(() => '(text LIKE ? OR title LIKE ?)').join(' OR ');
  const params = roots.flatMap((root) => [`%${root}%`, `%${root}%`]);
  return db.prepare(`
    SELECT id, path, title, text, 0 AS rank
    FROM chunks
    WHERE ${where}
    LIMIT ?
  `).all(...params, limit);
}

export function search(question, limit = 4) {
  const roots = queryRoots(question);
  if (!roots.length) return [];

  let rows;
  try {
    // Берём с запасом, чтобы потом отсортировать по числу совпавших корней.
    rows = searchFts.all(ftsQuery(roots), Math.max(limit * 10, 40));
  } catch {
    // На случай необычной токенизации/старой сборки SQLite — простой LIKE.
    rows = searchLike(roots, Math.max(limit * 4, 20));
  }

  const matchesRoot = (value, root) => value.includes(root);

  const scored = rows.map((row) => {
    const title = row.title.toLowerCase();
    const text = row.text.toLowerCase();
    let score = 0;
    for (const root of roots) {
      if (matchesRoot(title, root)) score += 2;
      if (matchesRoot(text, root)) score += 1;
    }
    return { row, score };
  });

  scored.sort((a, b) => b.score - a.score || a.row.rank - b.row.rank);

  return scored.slice(0, limit).map(({ row, score }) => ({
    id: row.id,
    path: row.path,
    title: row.title,
    text: row.text,
    score: Number((-row.rank).toFixed(6)),
    matched: score,
  }));
}
