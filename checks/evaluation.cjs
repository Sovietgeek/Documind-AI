// Run against the local accounts edition or the standalone synthetic report.
const { chromium } = require(process.env.PLAYWRIGHT_PATH || 'playwright');
const { randomUUID } = require('node:crypto');
const assert = require('node:assert/strict');

async function verify(page, reportUrl) {
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  if (reportUrl) {
    await page.goto(reportUrl);
  } else {
    await page.goto('http://127.0.0.1:8081/');
    await page.click('#switch');
    await page.fill('[name=username]', 'evaluation-' + randomUUID().slice(0,8) + '@example.invalid');
    await page.fill('[name=password]', randomUUID());
    await page.click('#submit');
    const response = page.waitForResponse(r => r.url() === 'http://127.0.0.1:8081/api/v1/evaluations');
    await page.click('[data-area="evaluation"]');
    const reports = await (await response).json();
    assert.deepEqual(reports.map(r => r.version), ['M4','M5','M8.3']);
    require('node:fs').writeFileSync('target/atlas-public.json', JSON.stringify(reports));
  }
  await page.waitForSelector('#evalScores strong');
  assert.equal(await page.inputValue('#evalRun'), 'M8.3');
  assert.deepEqual(await page.locator('#evalScores strong').allTextContents(), ['7/10','0/10','10/10','14']);
  assert.deepEqual(await page.locator('#evalBars b').allTextContents(), ['95%','95%','100%']);
  assert.equal(await page.locator('#evalQuestions details').count(), 3);
  await page.locator('#evalQuestions summary').first().click();
  assert.match(await page.locator('#evalQuestions details').first().innerText(), /Reference/);
  await page.screenshot({path:'target/evaluation-desktop.png'});
  await page.selectOption('#evalGroup','answerable');
  assert.deepEqual(await page.locator('#evalBars b').allTextContents(), ['100%','100%','100%']);
  for (const [version, misses] of [['M4',4],['M5',2],['M8.3',3]]) {
    await page.selectOption('#evalRun',version);
    assert.equal(await page.locator('#evalQuestions details').count(), misses);
  }
  await page.selectOption('#evalFilter','warnings');
  assert.equal(await page.locator('#evalQuestions details').count(), 9);
  await page.selectOption('#evalFilter','cited');
  await page.locator('#evalQuestions summary').first().click();
  await page.waitForSelector('#evalQuestions cite');
  await page.setViewportSize({ width:360, height:800 });
  assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
  await page.screenshot({path:'target/evaluation-mobile.png'});
  if (!reportUrl) {
    await page.click('#menuToggle');
    await page.click('[data-area="home"]');
    assert.equal(await page.isVisible('#evaluation'), false);
  }
  assert.deepEqual(errors, []);
  console.log('Verified all three runs, recall, misses, warnings, citations and mobile layout.');
}

async function main() {
  const browser = await chromium.launch();
  try {
    const page = await browser.newPage({viewport:{width:1440,height:1000}});
    await verify(page, process.argv[2]);
  } finally {
    await browser.close();
  }
}
main().catch(error => { console.error(error); process.exitCode = 1; });
