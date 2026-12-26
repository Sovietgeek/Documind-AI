const { chromium } = require(process.env.PLAYWRIGHT_PATH || 'playwright');
const assert = require('node:assert/strict');

async function check() {
  const browser = await chromium.launch();
  try {
    const page = await browser.newPage({ viewport: { width: 360, height: 800 } });
    const base = process.argv[2] || 'http://127.0.0.1:8093';
    assert.equal(await (await page.request.get(base + '/health')).text(), 'UP');
    await page.goto(base);
    await page.getByText('Only in guide').waitFor();
    assert.match(await page.textContent('#status'), /1 matched/);
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);

    const compare = page.getByText('Compare routes');
    await page.fill('[name=guide]', 'GET /api/v1/orders\nPOST /api/v1/orders\nPOST /api/v1/orders');
    await compare.click();
    await page.getByText('2 matched', { exact: false }).waitFor();
    assert.equal(await page.locator('.match').count(), 2);
    await page.fill('[name=controller]', 'not java');
    await compare.click();
    await page.getByText('Check Java syntax', { exact: false }).waitFor();
    await page.getByText('Restore sample').click();
    await page.getByText('Only in guide').waitFor();
    const large = await page.request.post(base + '/review', {
      form: { controller: 'x'.repeat(12001), guide: 'GET /test' }
    });
    assert.equal(large.status(), 413);
    console.log('Health, 360px layout, mismatch, duplicate, correction, syntax, reset and size checks passed.');
  } finally {
    await browser.close();
  }
}
check();
