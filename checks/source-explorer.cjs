// Run from the repository root against the local accounts edition.
// Creates a synthetic account and sample project. No real credentials are used.
const { chromium } = require(process.env.PLAYWRIGHT_PATH || 'playwright');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');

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
  await page.click('#sources summary');

  const fixtures = 'docs/blueprint/fixtures/';
  async function upload(version, count) {
    await page.fill('#release', version);
    const inputs = version !== 'v1'
      ? ['docs/blueprint/Atlas-' + version + '.zip']
      : [fixtures + 'AuthController.java', fixtures + 'README-v1.md'];
    await page.setInputFiles('#snapshot', inputs);
    await page.click('#importSources button');
    await page.waitForSelector('#revisionView:visible');
    await page.waitForSelector('#snapshot:enabled');
    assert.equal(await page.locator('#revision option').count(), count);
  }

  async function preview(expected) {
    await page.selectOption('#guideChoice', { index: 1 });
    await page.selectOption('#codeChoice:enabled', { index: 1 });
    await page.waitForSelector('#snapshot:enabled');
    const guide = await page.textContent('#guideBody');
    const code = await page.textContent('#codeBody');
    assert.ok(guide.includes('18  POST ' + expected), guide);
    assert.ok(code.includes('POST /api/v1/auth/register'), code);
    assert.ok(code.includes('9  @RequestMapping'), code);
    assert.ok(code.includes('12      @PostMapping'), code);
  }

  await upload('v1', 1);
  await preview('/api/users/register');
  assert.match(await page.textContent('#coverageCount'), /2/);
  await page.click('#bindRoutes');
  await page.waitForSelector('[data-state="NEEDS_REVIEW"]');
  await page.fill('#findings input', 'Verified direct application path');
  await page.click('#findings button[value=CONFIRMED]');
  await page.waitForSelector('[data-state="CONFIRMED"]');
  await upload('v1', 1);
  await page.waitForSelector('[data-state="CONFIRMED"]');
  await upload('v2', 2);
  await page.waitForSelector('[data-state="FIXED"]');
  assert.match(await page.textContent('#reviewHistory'), /Verified direct application path/);
  await page.click('#findings button:first-of-type');
  await page.waitForSelector('#snapshot:enabled');
  assert.match(await page.textContent('#codeBody'), /auth\/register/);
  await preview('/api/v1/auth/register');
  await upload('v3', 3);
  await page.waitForSelector('[data-state="NEEDS_REVIEW"]');
  await page.fill('#findings input', 'Documented gateway alias');
  await page.click('#findings button[value=DISMISSED]');
  await page.waitForSelector('[data-state="DISMISSED"]');
  await page.selectOption('#revision', { index: 2 });
  await preview('/api/users/register');
  assert.equal(await page.locator('#bindRoutes').isVisible(), false);
  assert.equal(await page.locator('#findings input').count(), 0);
  await page.setViewportSize({ width: 360, height: 800 });
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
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
