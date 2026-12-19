import test from 'node:test';
import assert from 'node:assert/strict';
import { samples, parseFile } from './dist/library.mjs';
import { buildIndex, search, groupGaps } from './dist/search.mjs';

const index = buildIndex(samples);
for (const doc of samples) {
  test(doc.name + ' returns the right source', () => {
    const [hit] = search(index, doc.example);
    assert.equal(hit.doc.id, doc.id);
    assert.ok(doc.pages[hit.page - 1].includes(hit.text));
  });
}

test('unknown and empty queries have no evidence', () => {
  for (const query of ['How much is the dental allowance?', 'the', '']) {
    assert.deepEqual(search(index, query), []);
  }
});

test('document selection limits results', () => {
  assert.deepEqual(search(buildIndex([samples[0]]), samples[1].example), []);
});

test('groups equivalent word order', () => {
  assert.equal(groupGaps(['Dental benefits?', 'Benefits dental'])[0].count, 2);
});

test('retains multilingual text in TXT files', async () => {
  const doc = await parseFile(new File(['हमारी छुट्टी नीति'], 'test.txt'));
  assert.equal(search(buildIndex([doc]), 'छुट्टी')[0].page, 1);
});

test('rechecks missing answers when a new document arrives and keeps its page', async () => {
  const { recheckGaps } = await import('./dist/search.mjs');
  const history = [
    { question: 'Are dental benefits included?', missing: true },
    { question: 'Meal budget', missing: true },
  ];
  assert.equal(recheckGaps(history, index), 0);
  const updated = buildIndex([
    ...samples,
    { id: 'dental', pages: ['Overview', 'Dental benefits are included after 90 days.'] },
  ]);
  assert.equal(recheckGaps(history, updated), 1);
  assert.deepEqual(history[0].match, { id: 'dental', page: 2 });
  assert.equal(history[1].missing, true);
  assert.equal(recheckGaps(history, updated), 0);
});
