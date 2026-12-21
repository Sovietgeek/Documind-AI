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
    await page.reload();
    await page.waitForSelector(".connected.dark .history button");
    await page.locator(".history button").first().click();
    await page.waitForSelector(".cite");
    await click("Sign out");
    await page.waitForSelector("#email");
    await signIn(randomUUID() + "@example.org", true);
    assert.equal(await page.locator(".filename").count(), 0);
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
check();
