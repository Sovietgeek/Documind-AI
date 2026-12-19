// BM25 ranks original passages. It never writes new claims or invents a page number.
const stopWords = new Set(
  'a an the of as and on in from with my me to when where do did does is it for can could how many what are i we our you your should will about at there please tell'.split(
    ' ',
  ),
);
const aliases = new Map([
  ['vacation', 'leave'],
  ['holiday', 'leave'],
  ['holidays', 'leave'],
  ['pto', 'leave'],
  ['remotely', 'remote'],
  ['wfh', 'remote'],
  ['home', 'remote'],
  ['carryover', 'carry'],
  ['claims', 'expense'],
  ['reimbursement', 'expense'],
  ['expenses', 'expense'],
  ['receipts', 'receipt'],
  ['days', 'day'],
  ['weeks', 'week'],
  ['reviews', 'review'],
]);

function terms(text) {
  return (text.toLowerCase().match(/[\p{L}\p{N}\p{M}]+/gu) || [])
    .filter((word) => !stopWords.has(word))
    .map((word) => aliases.get(word) || word);
}

function passages(text) {
  const parts = [];
  let block = '';
  for (const sentence of text.split(/(?<=[.!?।])\s+|\n+/u)) {
    if (block.length + sentence.length > 440 && block) {
      parts.push(block);
      block = '';
    }
    if (sentence.length > 600) parts.push(...sentence.match(/[\s\S]{1,500}/gu));
    else block = (block + ' ' + sentence).trim();
  }
  if (block) parts.push(block);
  return parts;
}

export function buildIndex(documents) {
  const rows = [];
  const frequency = new Map();
  let total = 0;
  for (const doc of documents) {
    doc.pages.forEach((page, index) => {
      for (const text of passages(page)) {
        const words = terms(text);
        const counts = new Map();
        for (const term of words) counts.set(term, (counts.get(term) || 0) + 1);
        for (const term of counts.keys()) frequency.set(term, (frequency.get(term) || 0) + 1);
        rows.push({ doc, page: index + 1, text, counts, length: words.length });
        total += words.length;
      }
    });
  }
  return { rows, frequency, mean: total / rows.length || 1 };
}

export function search(index, question) {
  const query = [...new Set(terms(question))];
  if (!query.length) return [];
  const { rows, frequency, mean } = index;
  const matches = [];
  for (const row of rows) {
    let score = 0,
      hits = 0;
    const normalization = 1.2 * (0.25 + (0.75 * row.length) / mean);
    for (const word of query) {
      const count = row.counts.get(word);
      if (!count) continue;
      hits++;
      const rarity = Math.log((rows.length + 1) / (frequency.get(word) + 0.5));
      score += (rarity * 2.2 * count) / (count + normalization);
    }
    // A lone common term should not answer a multi-part question.
    if (hits >= Math.ceil(query.length * 0.5)) matches.push({ ...row, score });
  }
  return matches.sort((a, b) => b.score - a.score).slice(0, 3);
}

export function gapKey(question) {
  return [...new Set(terms(question))].sort().join(' ') || question.toLowerCase();
}

export function groupGaps(questions) {
  const groups = new Map();
  for (const question of questions) {
    const key = gapKey(question);
    const group = groups.get(key) || { question, count: 0 };
    group.count++;
    groups.set(key, group);
  }
  return [...groups.values()].sort((a, b) => b.count - a.count);
}

// Recheck only previously unanswered queries. A new match is evidence to review.
export function recheckGaps(history, index, onlyQuestion) {
  const target = onlyQuestion && gapKey(onlyQuestion);
  let matched = 0;
  for (const entry of history) {
    if (!entry.missing || (target && gapKey(entry.question) !== target)) continue;
    const [hit] = search(index, entry.question);
    if (!hit) continue;
    entry.missing = false;
    entry.scope = 'all';
    entry.match = { id: hit.doc.id, page: hit.page };
    matched++;
  }
  return matched;
}
