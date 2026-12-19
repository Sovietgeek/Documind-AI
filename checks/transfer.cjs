// Separate fictional corpus. Kept outside the repeated Atlas diagnostic.
const assert = require('node:assert/strict');
const fs = require('node:fs');

const sample = [
  '# Delivery operations',
  'Delivery receipts are retained for 21 days.',
  'The dispatch worker retries failed deliveries three times.',
  'The status dashboard is refreshed every 15 minutes.',
  'A parcel can be collected using its pickup code.',
  'Customer support is available on weekdays.',
].join('\n');

const cases = [
  ['How long are delivery receipts retained?', '21 days'],
  ['How often is the status dashboard refreshed?', '15 minutes'],
  ['When is customer support available?', 'weekdays'],
  ['How can a parcel be collected?', 'pickup code'],
  ['What is the pickup code length?', null],
  ['Which city hosts the dispatch worker?', null],
  ['What is the support phone number?', null],
  ['How much does delivery cost?', null],
];

module.exports = async function transfer(page, project) {
  const base = 'http://127.0.0.1:8081/api/v1';
  const headers = { 'X-CSRF-TOKEN': (await (await page.request.get(base + '/session')).json()).csrf };
  const url = base + '/projects/' + project;
  const upload = await page.request.post(url + '/imports', {
    headers, multipart: {release:'unseen', files:{name:'delivery.md', mimeType:'text/markdown', buffer:Buffer.from(sample)}},
  });
  assert.equal(upload.status(), 200);
  const { revisionId } = await upload.json();
  const results = [];
  for (const [question, expected] of cases) {
    const reply = await page.request.post(url + '/questions', {
      headers, data: {question, revision:revisionId, documents:[]}, timeout: 250000,
    });
    assert.equal(reply.status(), 200);
    const answer = await reply.json();
    const spans = answer.claims.map(claim => claim.text);
    const correct = expected === null
      ? answer.outcome === 'INSUFFICIENT_EVIDENCE'
      : answer.outcome === 'ANSWERED' && spans.some(s => s.includes(expected));
    results.push({question, expected, outcome:answer.outcome, spans, correct});
  }
  fs.writeFileSync('target/m5-transfer.json', JSON.stringify(results,null,2));
  console.log('Fresh synthetic questions',results.filter(r=>r.correct).length,'/',results.length);
};
