// Summarize synthetic results without treating extraction as proof of correctness.
const fs = require('node:fs');
const rows = JSON.parse(fs.readFileSync('target/m5-evaluation.json','utf8'));
if (rows.length !== 40) throw Error('Finish the 40-case evaluation first.');
const percent = n => (100*n).toFixed(1) + '%';
const summary = ['# Local retrieval study', '',
  'Atlas v1 plus both bundled PDFs, one run per prompt. Synthetic diagnostic samples share the same corpus. No held-out production accuracy is implied.', '',
  '| Questions | Count | BM25 Recall@5 | Vector Recall@5 | RRF Recall@5 | Answers returned | Related excerpts |',
  '|---|---:|---:|---:|---:|---:|---:|'];
for (const group of ['answerable','conflicting','ambiguous','absent']) {
  const set = rows.filter(r => r.group === group);
  const recall = key => !set[0].expected.length ? '—' : percent(set.reduce((sum,r) => sum+r.rank[key],0)/set.length);
  summary.push('| '+[group,set.length,recall('lexicalRank'),recall('vectorRank'),recall('fusedRank'),
    set.filter(r=>r.outcome==='ANSWERED').length,set.filter(r=>r.outcome==='RELATED_EXCERPT').length].join(' | ')+' |');
}
const sorted = rows.map(r=>r.elapsedMs).sort((a,b)=>a-b);
summary.push('',
  'Recall is the mean fraction of labelled locations retrieved per question. A conflicting question expects both extracted route records. Only the first two groups have gold locations. Responses on absent questions need review. A saved excerpt can be unrelated even when its location is valid.',
  '', 'Hybrid requests '+rows.filter(r=>r.mode.includes('RRF')).length+'/40. Conflicting prompts with a paired warning '+rows.filter(r=>r.group==='conflicting' && r.conflicts).length+'/10. End-to-end p50 '+sorted[19]+' ms and p95 '+sorted[37]+' ms after browser warm-up.',
  '', '## Per-question results', '',
  '| Group | Question | Outcome | Extracted evidence |','|---|---|---|---|');
for (const r of rows) {
  const claims = r.claims.map(c=>c.text+' ('+c.location+')').join(' • ').replaceAll('|',' / ').replaceAll('\n',' ');
  summary.push('| '+[r.group,r.question,r.outcome,claims || '—'].join(' | ')+' |');
}
fs.writeFileSync('docs/blueprint/M5-evaluation.md',summary.join('\n')+'\n');
console.log(summary.slice(0,13).join('\n'));
