// Package only the fixed Atlas evaluation. Never export account or project records.
const fs = require('node:fs');
const assert = require('node:assert/strict');
const cases = require('./questions.json');
const references = require('./atlas-references.json');

function atlasRows(rows) {
  assert.equal(rows.length, cases.length, 'Incomplete Atlas run');
  return rows.map((row, index) => {
    const [group, question, expected] = cases[index];
    assert.deepEqual([row.group, row.question, row.expected], cases[index]);
    const reference = references[question] ?? null;
    assert.equal(Boolean(reference), group === 'answerable');
    assert.ok(Number.isInteger(row.elapsedMs) && row.elapsedMs >= 0);
    assert.ok(Number.isInteger(row.conflicts) && row.conflicts >= 0);
    assert.ok(['ANSWERED','RELATED_EXCERPT','INSUFFICIENT_EVIDENCE'].includes(row.outcome));
    const recall = ['lexicalRank','vectorRank','fusedRank'].map(key => row.rank[key]);
    for (const n of recall) {
      assert.ok(expected.length ? Number.isFinite(n) && n >= 0 && n <= 1 : n === null);
    }
    const claims = row.claims.map(({text, location}) => {
      assert.ok(text && location);
      return {text, location: location.replace(/^#\d+ · /, '').replace(/PDF #\d+ /, '')};
    });
    return {group, question, reference, elapsedMs:row.elapsedMs, outcome:row.outcome,
      warning:row.conflicts > 0, hybrid:row.mode.includes('RRF'), claims,
      bm25:recall[0], vector:recall[1], hybridRecall:recall[2]};
  });
}

const input = process.argv[2] || 'target/atlas-evaluation.json';
const rows = atlasRows(JSON.parse(fs.readFileSync(input, 'utf8')));
fs.writeFileSync('target/atlas-report.json', '[\n' + rows.map(r => JSON.stringify(r)).join(',\n') + '\n]\n');
console.log('Prepared', rows.length, 'synthetic questions in target/atlas-report.json');
