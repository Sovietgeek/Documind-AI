// Run from the repository root against the local accounts edition.
// Creates a synthetic account and sample project. No real credentials are used.
const { chromium } = require(process.env.PLAYWRIGHT_PATH || 'playwright');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const { readFile } = require('node:fs/promises');

async function verify(page) {
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  page.on('response', response => {
    if (response.status() >= 400) console.error(response.status(), new URL(response.url()).pathname);
  });
  await page.goto('http://127.0.0.1:8081/');
  await page.click('#switch');
  await page.fill('[name=username]', randomUUID() + '@example.invalid');
  await page.fill('[name=password]', randomUUID());
  await page.click('#submit');
  await page.click('#newProject');
  await page.fill('#projectName', 'Atlas API');
  await page.click('#projectForm button:first-of-type');
  await page.click('[data-area="sources"]');
  assert.match(await page.textContent('#breadcrumb'), /Atlas API/);

  const fixtures = 'docs/blueprint/fixtures/';
  async function upload(version, count) {
    if (!await page.isVisible('#release')) await page.click('#toggleImport');
    await page.fill('#release', version);
    const inputs = version !== 'v1'
      ? ['docs/blueprint/Atlas-' + version + '.zip']
      : [fixtures + 'AuthController.java', fixtures + 'README-v1.md'];
    await page.setInputFiles('#snapshot', inputs);
    await page.click('#importSources button');
    await page.waitForSelector('#revisionView:visible');
    await page.waitForSelector('#revision:enabled');
    assert.equal(await page.locator('#revision option').count(), count);
    if (await page.locator('#findings article').count()) await page.click('[data-panel="driftDesk"]');
  }

  async function preview(expected) {
    await page.click('[data-panel="evidencePanel"]');
    await page.selectOption('#guideChoice', { index: 1 });
    await page.selectOption('#codeChoice:enabled', { index: 1 });
    await page.waitForSelector('#revision:enabled');
    const guide = await page.textContent('#guideBody');
    const code = await page.textContent('#codeBody');
    assert.ok(guide.includes('18  POST ' + expected), guide);
    assert.ok(code.includes('POST /api/v1/auth/register'), code);
    assert.ok(code.includes('9  @RequestMapping'), code);
    assert.ok(code.includes('12      @PostMapping'), code);
  }

  async function quality(expected) {
    await page.click('#reviewDashboard > button');
    await page.waitForSelector('#qualityResults:visible');
    assert.deepEqual(await page.locator('#qualityMeters strong').allTextContents(), [expected, expected]);
  }

  await upload('v1', 1);
  await page.focus('[data-panel="evidencePanel"]');
  await page.keyboard.press('End');
  await page.waitForSelector('#fileBody:visible');
  assert.match(await page.textContent('#fileBody'), /AuthController|Atlas API/);
  await page.waitForSelector('#revision:enabled');
  await page.keyboard.press('Home');
  await page.waitForSelector('#evidencePanel:visible');
  await preview('/api/users/register');
  await quality('0%');
  assert.equal(await page.locator('#qualityGaps > div').count(), 2);
  await page.selectOption('#qualityFilter', 'CODE');
  assert.equal(await page.locator('#qualityGaps > div').count(), 1);
  await page.click('#qualityGaps button');
  await page.waitForSelector('#evidencePanel:visible');
  assert.match(await page.textContent('#codeBody'), /auth\/register/);
  await page.click('#bindRoutes');
  await page.waitForSelector('[data-state="NEEDS_REVIEW"]');
  const metric = state => page.locator('[data-filter="' + state + '"] strong').textContent();
  assert.equal(await metric('NEEDS_REVIEW'), '1');
  await page.click('[data-filter="FIXED"]');
  assert.equal(await page.inputValue('#reviewFilter'), 'FIXED');
  assert.equal(await page.locator('#findings article').count(), 0);
  await page.click('[data-filter="FIXED"]');
  assert.equal(await page.inputValue('#reviewFilter'), '');
  await page.fill('#findings input', 'Verified direct application path');
  await page.click('#findings button[value=CONFIRMED]');
  await page.waitForSelector('[data-state="CONFIRMED"]');
  assert.equal(await metric('CONFIRMED'), '1');
  await quality('0%');
  const [qualityFile] = await Promise.all([page.waitForEvent('download'), page.click('#exportQuality')]);
  const saved = JSON.parse(await readFile(await qualityFile.path(), 'utf8'));
  assert.equal(saved.reviews.confirmed, 1);
  assert.equal(saved.gaps.length, 2);
  assert.equal(saved.revision, Number(await page.inputValue('#revision')));
  await page.click('[data-panel="driftDesk"]');
  assert.equal(await metric('NEEDS_REVIEW'), '0');
  await page.click('.draftButton');
  const exportButton = page.getByRole('button', { name: 'Download corrected Markdown' });
  await exportButton.waitFor({ timeout: 90000 });
  assert.match(await page.textContent('.removedLine'), /POST \/api\/users\/register/);
  assert.match(await page.textContent('.addedLine'), /POST \/api\/v1\/auth\/register/);
  assert.match(await page.textContent('.draftOutput'), /README-v1.md · line 18/);
  console.log(await page.textContent('.draftOutput small'));
  const [download] = await Promise.all([page.waitForEvent('download'), exportButton.click()]);
  const original = await readFile(fixtures + 'README-v1.md', 'utf8');
  assert.equal(await readFile(await download.path(), 'utf8'),
    original.replace('POST /api/users/register', 'POST /api/v1/auth/register'));
  await preview('/api/users/register');
  await upload('v1', 1);
  await page.waitForSelector('[data-state="CONFIRMED"]');
  await upload('v2', 2);
  await page.waitForSelector('[data-state="FIXED"]');
  assert.equal(await metric('FIXED'), '1');
  await quality('100%');
  assert.equal(await page.locator('#qualityGaps > div').count(), 0);
  await page.click('[data-panel="driftDesk"]');
  assert.match(await page.textContent('#reviewHistory'), /Verified direct application path/);
  await page.click('#findings button:first-of-type');
  await page.waitForSelector('#revision:enabled');
  assert.match(await page.textContent('#codeBody'), /auth\/register/);
  await preview('/api/v1/auth/register');
  await upload('v3', 3);
  await page.waitForSelector('[data-state="NEEDS_REVIEW"]');
  await page.fill('#findings input', 'Documented gateway alias');
  await page.click('#findings button[value=DISMISSED]');
  await page.waitForSelector('[data-state="DISMISSED"]');
  await quality('0%');
  assert.match(await page.textContent('#qualityReviews'), /Dismissed 1/);
  await page.selectOption('#revision', { index: 2 });
  await preview('/api/users/register');
  await page.click('[data-panel="driftDesk"]');
  await page.click('.draftButton');
  await page.locator('.addedLine').waitFor({ timeout: 90000 });
  assert.equal(await exportButton.count(), 0);
  assert.equal(await page.locator('#bindRoutes').isVisible(), false);
  assert.equal(await page.locator('#findings input').count(), 0);
  assert.match(await page.textContent('#reviewDashboard'), /HISTORICAL/);
  await quality('0%');
  assert.match(await page.textContent('#qualityReviews'), /Confirmed 1/);
  await page.locator('#qualityPanel').screenshot({path:'target/quality-report.png'});
  await page.setViewportSize({ width: 360, height: 800 });
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  await page.setViewportSize({ width: 1280, height: 800 });
  if (process.env.CHECK_PUBLIC_PR === '1') {
    await page.click('#toggleImport');
    const url = 'https://github.com/Sovietgeek/Documind-AI/pull/1';
    await page.fill('#repository', url);
    await page.click('#importGitHub button');
    await page.getByRole('heading', { name: 'Pull request review' }).waitFor({ timeout: 60000 });
    assert.equal(await page.getAttribute('.originLinks a', 'href'), url);
    const commit = await page.getAttribute('.originLinks a + a', 'href');
    assert.match(commit, /\/commit\/[0-9a-f]{40}$/);
    const changes = page.locator('.pullChanges').first();
    assert.ok(await changes.isVisible(), await page.textContent('#reviewDashboard'));
    const head = commit.split('/').pop();
    assert.ok((await changes.locator('a').getAttribute('href')).endsWith('...' + head));
    const search = changes.locator('input');
    await search.fill('no-such-file-fixture');
    assert.match(await changes.textContent(), /No changed sources/);
    await search.fill('README.md');
    await changes.getByRole('button', { name: 'README.md', exact: true }).click();
    assert.equal(await page.locator('#filePicker option:checked').textContent(), 'README.md');
    await page.waitForSelector('#revision:enabled');
    assert.match(await page.textContent('#fileBody'), /DocuMind AI/);
    await search.fill('');
    console.log('Verified imported PR head', commit);
  }
  await page.setViewportSize({ width: 360, height: 800 });
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  await page.click('#menuToggle');
  await page.keyboard.press('Escape');
  assert.equal(await page.getAttribute('#menuToggle', 'aria-expanded'), 'false');
  await page.click('#menuToggle');
  await page.click('[data-area="knowledge"]');
  await page.waitForSelector('#projectQuery:visible');
  await page.click('#menuToggle');
  await page.click('[data-area="documents"]');
  await page.waitForSelector('#title:visible');
  await page.click('#menuToggle');
  await page.click('[data-area="home"]');
  await page.waitForSelector('#overview:visible');
  assert.deepEqual(errors, []);
  console.log('Verified pairing, confirmation, retry, automatic fix, history and 360px layout.');
}

async function main() {
  const browser = await chromium.launch({ headless: true });
  try {
    const page = await browser.newPage();
    page.setDefaultTimeout(15000);
    try {
      await verify(page);
    } catch (error) {
      console.error(new URL(page.url()).pathname);
      console.error(await page.locator('#notice, [role=alert]').first().textContent({ timeout: 1000 }).catch(() => ''));
      throw error;
    }
  } finally {
    await browser.close();
  }
}

main().catch(error => { console.error(error); process.exitCode = 1; });
