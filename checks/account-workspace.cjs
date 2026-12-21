// Local end-to-end test. Only synthetic accounts and the bundled sample PDF are used.
const { chromium } = require(process.env.PLAYWRIGHT_PATH || "playwright");
const { randomUUID } = require("node:crypto");
const assert = require("node:assert/strict");

async function check() {
  const browser = await chromium.launch();
  const page = await browser.newPage({ baseURL: "http://127.0.0.1:5187" });
  const user = randomUUID() + "@example.org";
  const password = randomUUID();
  const click = (text) =>
    page.getByRole("button", { name: text, exact: true }).first().click();
  page.on("pageerror", (error) => console.error(error.message));
  page.on("response", (res) => {
    if (res.status() >= 400)
      console.error(new URL(res.url()).pathname, res.status());
  });
  async function signIn(email, create) {
    if (create) await click("Get started");
    await page.fill("#email", email);
    await page.fill("#password", password);
    await page.locator("form .primary").click();
    await page.waitForSelector(".connected");
    await page.waitForSelector(".progress", { state: "hidden" });
  }
  try {
    await page.goto("http://127.0.0.1:5187/");
    await signIn(user, true);
    await click("Dark mode");
    await page.setInputFiles("input[type=file]", "samples/documind-sample.pdf");
    await page.waitForSelector(".filename", { timeout: 120000 });
    await page.setInputFiles(
      "input[type=file]",
      "samples/documind-phase3-sample.pdf",
    );
    await page.locator(".filename").nth(1).waitFor({ timeout: 120000 });
    await page.click(".scope");
    await page.locator(".modal input[type=checkbox]").last().check();
    await click("Done");
    await page.fill("textarea", "Where is the extracted page text stored?");
    const pending = page.waitForResponse(
      (r) => r.url().endsWith("/questions") && r.request().method() === "POST",
      { timeout: 180000 },
    );
    await click("Send question");
    const result = await (await pending).json();
    console.log("Retrieval:", result.mode, "Outcome:", result.outcome);
    assert.equal(result.outcome, "ANSWERED");
    assert.ok(result.claims.length);
    assert.equal(result.documents.length, 2);
    const source = result.hits[result.claims[0].citation - 1].source;
    assert.ok(source.pageNumber > 0 && source.documentId > 0);
    await page.locator(".cite").first().click();
    await page.waitForSelector(".paper canvas");
    await click("Close preview");
    assert.equal(result.turnNumber, 1);
    // Resume from MySQL so the browser cannot supply hidden in-memory context.
    await page.reload();
    await page.locator(".history button").first().click();
    await page.waitForSelector(".turn .question");
    const followUp = "Which database stores it?";
    await page.fill("textarea", followUp);
    const reply = page.waitForResponse(
      (r) => r.url().endsWith("/questions") && r.request().method() === "POST",
      { timeout: 180000 },
    );
    await click("Send question");
    const response = await reply;
    const second = await response.json();
    console.log(
      "Follow-up",
      second.resolvedQuestion,
      second.outcome,
      second.claims,
    );
    assert.equal(second.threadId, result.threadId);
    assert.equal(second.turnNumber, 2);
    assert.equal(second.question, followUp);
    assert.match(second.resolvedQuestion, /text/i);
    assert.equal(second.outcome, "ANSWERED");
    assert.match(second.claims[0].text, /mysql/i);
    assert.ok(second.hits[second.claims[0].citation - 1].source.pageNumber > 0);

    // Simulate a stale tab and an attempt to replace the source set.
    const headers = {
      "X-CSRF-TOKEN": await response.request().headerValue("x-csrf-token"),
    };
    const data = response.request().postDataJSON();
    const retry = (changes) =>
      page.request.post(response.url(), {
        headers,
        data: { ...data, ...changes },
      });
    assert.equal((await retry({})).status(), 409);
    assert.equal(
      (
        await retry({ afterTurn: 2, documents: result.documents.slice(0, 1) })
      ).status(),
      400,
    );
    const threadUrl = response
      .url()
      .replace("/questions", "/threads/" + result.threadId);
    await page.reload();
    await page.waitForSelector(".connected.dark .history button");
    await page.locator(".history button").first().click();
    await page.waitForSelector(".cite");
    assert.equal(await page.locator(".history button").count(), 1);
    assert.deepEqual(await page.locator(".turn .question").allTextContents(), [
      result.question,
      followUp,
    ]);
    await page.click(".scope");
    await page.locator(".modal input[type=checkbox]").last().uncheck();
    await click("Done");
    await page
      .getByText("Different PDFs selected.", { exact: false })
      .waitFor();
    await click("New chat");
    assert.equal(await page.locator(".turn").count(), 0);
    await checkComparison(browser, page, click);
    await click("Sign out");
    await page.waitForSelector("#email");
    await signIn(randomUUID() + "@example.org", true);
    assert.equal(await page.locator(".filename").count(), 0);
    assert.equal((await page.request.get(threadUrl)).status(), 404);
    assert.equal(await page.locator(".history button").count(), 0);
    assert.equal(
      (
        await page.request.get(
          "/api/v1/documents/" + source.documentId + "/original",
        )
      ).status(),
      404,
    );
    await click("Sign out");
    await signIn(user, false);
    await page.waitForSelector(".filename");
    await page.setViewportSize({ width: 375, height: 812 });
    assert.ok(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
    );
    await click("Menu");
    await click("Sign out");
    console.log(
      "Verified private library, PDF citations, history, theme, sign-in and owner isolation.",
    );
  } catch (error) {
    console.error(await page.locator("[role=alert]").allTextContents());
    throw error;
  } finally {
    await browser.close();
  }
}
async function checkComparison(browser, page, click) {
  // Real two-page PDFs with the same clause on different pages and one changed value.
  const printer = await browser.newPage();
  const common = "Employees receive health insurance.";
  for (const days of [20, 25]) {
    const leave = "Annual leave is " + days + " days.";
    const permission =
      days === 20 ? "Pets are permitted." : "Pets are allowed.";
    const lines = days === 20 ? [common, leave] : [leave, common];
    lines[1] += " " + permission;
    await printer.setContent(
      "<p>" +
        lines[0] +
        "</p><p style='break-before:page'>" +
        lines[1] +
        "</p>",
    );
    await page.setInputFiles("input[type=file]", {
      name: "Policy-" + days + ".pdf",
      mimeType: "application/pdf",
      buffer: await printer.pdf(),
    });
    await page
      .locator(".filename")
      .filter({ hasText: "Policy-" + days })
      .waitFor({ timeout: 120000 });
  }
  await printer.close();
  await click("Compare PDFs");
  await page
    .locator(".modal label")
    .filter({ hasText: "Policy-20" })
    .locator("input")
    .check();
  await click("Done");
  const pending = page.waitForResponse((r) => r.url().endsWith("/questions"), {
    timeout: 180000,
  });
  await click("Run comparison");
  const comparisonResponse = await pending;
  const result = await comparisonResponse.json();
  assert.equal(result.outcome, "COMPARED");
  assert.deepEqual(result.comparison.rows.map((row) => row.kind).sort(), [
    "DIFFERENCE",
    "EQUIVALENT",
    "SIMILARITY",
  ]);
  const findings = result.comparison.rows.flatMap((row) => row.conflicts);
  assert.equal(findings.length, 1);
  assert.equal(findings[0].reason, "FIXED_AMOUNT");
  const tables = page.locator(".comparison table");
  await tables.nth(1).waitFor();
  assert.match(await tables.first().innerText(), /20 days/);
  assert.match(await tables.first().innerText(), /25 days/);
  assert.ok((await tables.nth(1).innerText()).includes(common));
  assert.match(await tables.last().innerText(), /Pets are permitted/);
  assert.equal(await page.locator(".conflict").count(), 1);
  assert.equal(await page.locator(".conflict .cite").count(), 2);
  for (const [days, number] of [
    [20, 2],
    [25, 1],
  ]) {
    await tables
      .first()
      .getByRole("button", { name: "Policy-" + days + ".pdf page " + number })
      .click();
    await page.waitForSelector(".paper canvas");
    assert.ok(
      (await page.locator(".reader").innerText()).includes(number + " / 2"),
    );
    await click("Close preview");
  }
  await page.reload();
  await page.locator(".history button").first().click();
  await tables.nth(1).waitFor();
  assert.equal(await page.locator(".conflict .cite").count(), 2);
  await page.setViewportSize({ width: 375, height: 812 });
  assert.ok(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  );
  await page.setViewportSize({ width: 1280, height: 720 });
  // A focused comparison must leave out the unrelated insurance clause.
  const headers = {
    "X-CSRF-TOKEN": await comparisonResponse
      .request()
      .headerValue("x-csrf-token"),
  };
  const compare = (question, documents) =>
    page.request.post(comparisonResponse.url(), {
      headers,
      data: { question, documents, compare: true },
      timeout: 120000,
    });
  assert.equal(
    (await compare("annual leave", result.documents.slice(0, 1))).status(),
    400,
  );
  const focused = await (
    await compare("annual leave", result.documents)
  ).json();
  assert.equal(focused.comparison.rows.length, 1);
  assert.equal(focused.comparison.rows[0].kind, "DIFFERENCE");
  const missing = await (
    await compare("reimbursement", result.documents)
  ).json();
  assert.equal(missing.outcome, "INSUFFICIENT_EVIDENCE");
  assert.deepEqual(missing.comparison.rows, []);
  console.log(
    "Verified comparison, changed values, shared text, both PDF pages and saved results.",
  );
}
check();
