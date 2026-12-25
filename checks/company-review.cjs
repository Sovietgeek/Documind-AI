// Validate the citation mechanically. A person must still check meaning and scope.
const fs = require('node:fs');
const { createHash } = require('node:crypto');

const [suite, input, review] = process.argv.slice(2);
if (!['company', 'independent', 'blind', 'transfer', 'holdback', 'spatial', 'unseen', 'reserve'].includes(suite) || !input) {
    throw Error('Expected suite, answers path and optionally a review path');
}
const read = path => fs.readFileSync(path, 'utf8');
const rows = read('checks/' + suite + '-cases.tsv').trim().split(/\r?\n/).slice(1);
const raw = read(input);
const digest = createHash('sha256').update(raw).digest('hex');
const answers = JSON.parse(raw);
const decisions = review ? JSON.parse(read(review)) : { digest, pass: {} };
if (decisions.digest !== digest) throw Error('Responses changed since manual review');
if (Object.keys(answers).length !== rows.length) throw Error('Incomplete run');

let correct = 0;
for (const row of rows) {
    const [id, file, group, question, pages, expected] = row.split('\t');
    const answer = answers[id];
    if (!answer || (!answer.uploadError && answer.question !== question)) throw Error('Wrong case ' + id);
    const cited = (answer.claims || []).map(claim => {
        const source = answer.hits[claim.citation - 1]?.source;
        return source && answer.documents.includes(source.documentId)
            && pages.split(',').includes(String(source.pageNumber))
            && claim.text.trim() && source.text.includes(claim.text);
    });
    const supported = answer.outcome === 'ANSWERED' && cited.length > 0 && cited.every(Boolean);
    if (!review) {
        decisions.pass[id] = supported ? null : false;
        console.log(id, file, group, question, expected, answer.outcome || answer.uploadError,
            (answer.claims || []).map(c => [c.text, c.calculation]));
    } else {
        if (typeof decisions.pass[id] !== 'boolean') throw Error('Missing decision ' + id);
        if (decisions.pass[id] && !supported) throw Error('Invalid citation ' + id);
        if (decisions.pass[id]) correct++;
    }
}
if (review) console.log(suite, correct + '/' + rows.length, (correct * 100 / rows.length).toFixed(1) + '%');
else fs.writeFileSync(input + '.review.json', JSON.stringify(decisions, null, 2), { flag: 'wx' });
