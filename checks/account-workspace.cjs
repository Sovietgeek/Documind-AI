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
    // Truncation is rejected before queueing. A malformed body still exercises worker recovery.
    const rejected = page.waitForResponse(
      (r) => r.url().endsWith("/pdf-tasks") && r.request().method() === "POST",
    );
    await page.setInputFiles("input[type=file]", {
      name: "Incomplete.pdf",
      mimeType: "application/pdf",
      buffer: Buffer.from("%PDF-1.7\n"),
    });
    assert.equal((await rejected).status(), 422);
    await page.getByRole("alert").filter({ hasText: /incomplete/i }).waitFor();
    await click("Dismiss");
    await page.setInputFiles("input[type=file]", {
      name: "Unreadable.pdf",
      mimeType: "application/pdf",
      buffer: Buffer.from("%PDF-1.7\ninvalid body\n%%EOF\n"),
    });
    await click("Notifications");
    await page
      .locator('.task[data-state="FAILED"]')
      .filter({ hasText: "Unreadable.pdf" })
      .waitFor({ timeout: 60000 });
    assert.equal(await page.locator(".filename").count(), 0);
    await click("Close notifications");
    const accepted = page.waitForResponse(
      (r) => r.url().endsWith("/pdf-tasks") && r.request().method() === "POST",
    );
    await page.setInputFiles("input[type=file]", "samples/documind-sample.pdf");
    const submission = await accepted;
    assert.equal(submission.status(), 202);
    assert.equal((await submission.json()).state, "QUEUED");
    await click("Library");
    await click("Home");
    await click("Notifications");
    const firstTask = page
      .locator(".task")
      .filter({ hasText: "documind-sample.pdf" });
    await firstTask
      .locator("small")
      .filter({ hasText: /Ready|failed|could not/i })
      .waitFor({ timeout: 120000 });
    assert.equal(
      await firstTask.getAttribute("data-state"),
      "DONE",
      await firstTask.innerText(),
    );
    await firstTask.getByLabel("Mark as read").click();
    await page.locator(".task[data-seen=true]").waitFor();
    await click("Close notifications");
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
    const reportUrl = await checkVersion(browser, page, click);
    // Unresolved references should ask for scope without inventing a source.
    for (const [question, expected] of [
      ["Who pays for it?", "Which payment"],
      ["दर कितनी है?", "आप किस"],
      ["¿Cuánto me pagan?", "¿A qué pago"],
    ]) {
      await click("New chat");
      await page.fill("textarea", question);
      await click("Send question");
      await page.locator(".turn .answer").filter({ hasText: expected }).waitFor();
      assert.equal(await page.locator(".turn .cite").count(), 0);
    }
    await click("Sign out");
    await page.waitForSelector("#email");
    await signIn(randomUUID() + "@example.org", true);
    assert.equal(await page.locator(".filename").count(), 0);
    assert.equal((await page.request.get(threadUrl)).status(), 404);
    assert.equal((await page.request.get(reportUrl)).status(), 404);
    assert.equal((await page.request.get(submission.url())).status(), 404);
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
async function checkVersion(browser, page, click) {
  await click("Library");
  const policy = page.locator(".file").filter({ hasText: "Policy-20.pdf" });
  await policy.locator('[title="Ask about this PDF"]').click();
  await page.fill("textarea", "What is the annual leave?");
  const pending = page.waitForResponse((r) => r.url().endsWith("/questions"), {
    timeout: 120000,
  });
  await click("Send question");
  const response = await pending;
  const old = await response.json();
  assert.equal(old.outcome, "ANSWERED");
  await click("Library");
  await policy.locator('[title="Version history"]').click();

  const printer = await browser.newPage();
  await printer.setContent(
    "<p>Annual leave is 30 days.</p><p style='break-before:page'>Employees receive health insurance. Pets are permitted.</p>",
  );
  const chooser = page.waitForEvent("filechooser");
  await click("Upload new version");
  const publication = page.waitForResponse(
    (r) => r.url().endsWith("/pdf-tasks") && r.request().method() === "POST",
    { timeout: 240000 },
  );
  await (
    await chooser
  ).setFiles({
    name: "Revised.pdf",
    mimeType: "application/pdf",
    buffer: await printer.pdf(),
  });
  await printer.close();
  const queued = await publication;
  assert.equal(queued.status(), 202);
  assert.equal((await queued.json()).state, "QUEUED");
  await click("Home");
  await page.fill("textarea", "Draft while rechecking");
  await click("Notifications");
  const completed = page
    .locator('.task[data-state="DONE"]')
    .filter({ hasText: "Revised.pdf" });
  await completed.waitFor({ timeout: 240000 });
  assert.match(await completed.innerText(), /4 rechecked/);
  assert.equal(await page.inputValue("textarea"), "Draft while rechecking");
  await page.reload();
  await page.waitForSelector(".filename");
  await click("Notifications");
  await completed.waitFor();
  assert.equal(await completed.getAttribute("data-seen"), "false");
  const reportReady = page.waitForResponse((r) =>
    r.url().includes("/versions/"),
  );
  await completed.getByRole("button", { name: "Changes" }).click();
  const published = await reportReady;
  const reports = await published.json();
  assert.ok(published.ok(), JSON.stringify(reports).slice(0, 300));
  // Only three comparisons and the new policy question used this file.
  assert.equal(reports.length, 4);
  const updated = reports.find((r) => r.after.threadId === old.threadId);
  assert.equal(updated.verdict, "CHANGED");
  assert.equal(updated.after.turnNumber, old.turnNumber);
  const article = page
    .locator(".report article")
    .filter({ hasText: old.question });
  await article.waitFor();
  assert.match(await article.innerText(), /20 days/);
  assert.match(await article.innerText(), /30 days/);
  for (const [index, number] of [
    [0, 2],
    [1, 1],
  ]) {
    await article.locator(".cite").nth(index).click();
    await page.waitForSelector(".paper canvas");
    assert.ok(
      (await page.locator(".reader").innerText()).includes(number + " / 2"),
    );
    await click("Close preview");
  }
  await page.reload();
  await page
    .locator(".file")
    .filter({ hasText: "Revised.pdf" })
    .locator('[title="Version history"]')
    .click();
  await article.waitFor();
  await page
    .locator(".history button")
    .filter({ hasText: old.question })
    .first()
    .click();
  await page.locator(".conversation .answer").first().waitFor();
  assert.match(await page.locator(".conversation").innerText(), /30 days/);
  console.log(
    "Verified automatic rechecks, scope isolation, old and new pages, saved report and updated chat.",
  );
  return published.url();
}
check();
