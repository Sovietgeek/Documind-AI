// Local accounts edition only. Uses fictional Atlas and two bundled PDFs.
// Run from repository root with Playwright installed. Stores no session secrets in the report.
const { chromium } = require(process.env.PLAYWRIGHT_PATH || 'playwright');
const { randomUUID } = require('node:crypto');
const { writeFileSync } = require('node:fs');
const assert = require('node:assert/strict');

async function prepare(page) {
  page.setDefaultTimeout(120000);
  await page.goto('http://127.0.0.1:8081/');
  await page.click('#switch');
  await page.fill('[name=username]', randomUUID() + '@example.invalid');
  await page.fill('[name=password]', randomUUID());
  await page.click('#submit');
  await page.click('#newProject');
  await page.fill('#projectName', 'Atlas Knowledge');
  await page.click('#projectForm button:first-of-type');
  await page.click('#sources summary');
  await page.fill('#release', 'v1');
  await page.setInputFiles('#snapshot', 'docs/blueprint/Atlas-v1.zip');
  await page.click('#importSources button');
  await page.waitForSelector('#revisionView:visible', {timeout: 30000});
  await page.selectOption('#guideChoice:enabled', {index: 1});
  await page.selectOption('#codeChoice:enabled', {index: 1});
  await page.click('#bindRoutes');
  await page.waitForSelector('[data-state="NEEDS_REVIEW"]');
  await page.click('.draftButton');
  await page.waitForSelector('.draftOutput pre');
  assert.match(await page.textContent('.draftOutput'), /POST \/api\/v1\/auth\/register/);
  console.log('Draft', await page.textContent('.draftOutput'));
  await page.click('[data-area="knowledge"]');
  for (const [index, file] of ['documind-sample.pdf','documind-phase3-sample.pdf'].entries()) {
    await page.waitForSelector('#upload:enabled');
    await page.setInputFiles('#file', 'samples/' + file);
    await page.locator('#pdfOptions input').nth(index).waitFor();
  }
  for (const box of await page.locator('#pdfOptions input').all()) await box.check();
  await page.fill('#projectQuery', 'Where is the extracted page text stored?');
  const response = page.waitForResponse(r => r.url().endsWith('/questions') && r.request().method() === 'POST');
  await page.click('#askProject button');
  const answer = await (await response).json();
  console.log('Ask', answer.mode, answer.outcome, answer.claims, answer.detail);
  assert.equal(answer.documents.length, 2);
  assert.ok(answer.revision);
  assert.match(answer.mode, /RRF/);
  await page.waitForSelector('#projectAnswer details');
  if (answer.claims.length) {
    await page.locator('#projectAnswer blockquote button').first().click();
    await page.waitForSelector('#projectAnswer details[open]');
  }
  await page.selectOption('#answerHistory', '0');
  if (process.argv.includes('--dashboard')) {
    await page.click('[data-area="home"]');
    await page.screenshot({path:'target/m5-dashboard.png'});
    await page.click('#knowledge summary');
  }
  await page.setViewportSize({width:360, height:800});
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  return {project:await page.inputValue('#projectPicker'), revision:answer.revision, documents:answer.documents};
}

async function evaluate(page, context) {
  const base = 'http://127.0.0.1:8081/api/v1';
  const headers = {'X-CSRF-TOKEN': (await (await page.request.get(base + '/session')).json()).csrf};
  const url = base + '/projects/' + context.project + '/questions';
  const cases = require('./questions.json');
  const results = [];
  for (const [group, question, expected] of cases) {
    const start = Date.now();
    const response = await page.request.post(url, {
      headers, data: {revision: context.revision, documents:context.documents, question}, timeout: 250000,
    });
    assert.equal(response.status(), 200);
    const answer = await response.json();
    for (const claim of answer.claims) {
      assert.ok(answer.hits[claim.citation - 1].source.text.includes(claim.text));
    }
    const rank = {};
    for (const key of ['lexicalRank','vectorRank','fusedRank']) {
      rank[key] = expected.length ? expected.filter(pattern => answer.ranking.some(
        hit => new RegExp(pattern).test(hit.location) && hit[key] && hit[key] <= 5)).length / expected.length : null;
    }
    const result = {group, question, expected, rank, elapsedMs:Date.now()-start,
      mode:answer.mode, outcome:answer.outcome, conflicts:answer.differences.length,
      claims:answer.claims.map(c => ({text:c.text, location:answer.hits[c.citation-1].source.location}))};
    results.push(result);
    const file = process.argv.includes('--benchmark') ? 'target/atlas-evaluation.json' : 'target/m5-evaluation.json';
    writeFileSync(file, JSON.stringify(results,null,2));
    console.log(results.length, group, result.outcome, result.elapsedMs);
  }
  const history = await (await page.request.get(url)).json();
  assert.equal(history.length,10);
  assert.equal(history[0].question,results.at(-1).question);
}

async function measureOperations(page) {
  const endpoint = 'http://127.0.0.1:8081/api/v1/operations';
  const latencies = [];
  for (let i = 0; i < 100; i++) {
    const start = performance.now();
    const response = await page.request.get(endpoint);
    assert.equal(response.status(), 200);
    const summary = await response.json();
    assert.equal(summary.projects, 1);
    assert.equal(summary.documents, 2);
    latencies.push(performance.now() - start);
    await response.dispose();
  }
  latencies.sort((a,b) => a-b);
  console.log('100 serial account activity reads · p50', latencies[49].toFixed(1),
    'ms · p95', latencies[94].toFixed(1), 'ms');
}

async function verifyRemoval(page, context) {
  // Only acts on the synthetic account created in this isolated browser context.
  await page.setViewportSize({width:1280,height:860});
  const base = 'http://127.0.0.1:8081/api/v1';
  const summary = async () => (await page.request.get(base + '/operations')).json();
  const before = await summary();
  assert.equal(before.projects, 1);
  assert.equal(before.documents, 2);
  assert.ok(before.questions > 0);
  await page.click('[data-area="documents"]');
  await page.click('#removeDocument');
  await page.click('#deleteDialog button[value=cancel]');
  assert.equal((await summary()).documents, 2);
  await page.click('#removeDocument');
  await page.click('#deleteForever');
  await page.waitForFunction(() => document.getElementById('pdfTotal')?.textContent === '1');
  assert.equal((await summary()).questions, 0);
  for (let i = 0; i < 20 && (await summary()).cleanup; i++) {
    await new Promise(resolve => setTimeout(resolve, 1000));
  }
  assert.equal((await summary()).cleanup, 0);
  if (process.argv.includes('--evaluate')) await require('./transfer.cjs')(page, context.project);
  if (!(await page.locator('#removeProject').isVisible())) await page.click('#projects summary');
  assert.equal(await page.inputValue('#projectPicker'), context.project);
  await page.click('#removeProject');
  await page.click('#deleteForever');
  await page.waitForFunction(() => document.getElementById('projectTotal')?.textContent === '0');
  assert.equal((await summary()).documents, 1);
  console.log('Verified cancellation, PDF removal, answer purge, cleanup and project removal with independent library.');
}

async function main() {
  const browser = await chromium.launch();
  try {
    const page = await browser.newPage();
    page.on('pageerror', e => console.error(e.message));
    page.on('response', r => { if (r.status() >= 400) console.error(r.status(),new URL(r.url()).pathname); });
    const context = await prepare(page);
    if (process.argv.includes('--evaluate') || process.argv.includes('--benchmark')) await evaluate(page,context);
    if (process.argv.includes('--cleanup')) {
      await measureOperations(page);
      await verifyRemoval(page,context);
    }
  } finally {
    await browser.close();
  }
}
main().catch(error => { console.error(error); process.exitCode = 1; });
