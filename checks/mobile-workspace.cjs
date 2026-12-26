const { chromium } = require(process.env.PLAYWRIGHT_PATH || "playwright");
const { randomUUID } = require("node:crypto");
const assert = require("node:assert/strict");

async function checkMobile() {
  const browser = await chromium.launch();
  try {
    const page = await browser.newPage({
      baseURL: "http://127.0.0.1:5187",
      viewport: { width: 320, height: 680 },
      isMobile: true,
      hasTouch: true,
    });
    const button = (name) => page.getByRole("button", { name, exact: true });
    async function checkWidth() {
      assert.ok(await page.evaluate(() =>
        document.documentElement.scrollWidth === document.documentElement.clientWidth));
    }

    await page.goto("/");
    await button("Get started").click();
    await page.getByLabel("Email").fill(randomUUID() + "@example.org");
    await page.getByLabel("Password").fill(randomUUID());
    await page.locator("form").getByRole("button", { name: "Create account" }).click();
    await page.getByRole("heading", { name: "Ask your PDFs" }).waitFor();
    await checkWidth();
    await button("Menu").click();
    await button("Library").waitFor();
    await page.keyboard.press("Escape");
    await button("Library").waitFor({ state: "hidden" });
    assert.ok(await button("Menu").evaluate((anchor) => document.activeElement === anchor));

    await page.locator("input[type=file]").setInputFiles("samples/documind-sample.pdf");
    await page.locator(".filename").waitFor({ timeout: 120000 });
    await page.getByRole("button", { name: "1 selected" }).click();
    const sources = page.getByRole("dialog", { name: "Sources" });
    await sources.waitFor();
    assert.equal(await sources.getByRole("checkbox").count(), 1);
    await page.keyboard.press("Escape");
    await sources.waitFor({ state: "hidden" });
    await page.getByLabel("Question about your PDFs").fill("Where is the extracted page text stored?");
    await button("Send question").click();
    await page.locator(".cite").first().waitFor({ timeout: 120000 });
    await checkWidth();
    await page.locator(".cite").first().click();
    await page.locator(".paper canvas").waitFor();
    const preview = page.getByRole("complementary", { name: "PDF preview" });
    assert.equal(Math.round((await preview.boundingBox()).width), 320);
    await page.keyboard.press("Escape");
    await preview.waitFor({ state: "hidden" });
    await button("Dark mode").click();
    await checkWidth();
    console.log("320px mobile workspace passed upload, navigation, sources, chat, PDF preview and theme checks.");
  } finally {
    await browser.close();
  }
}

checkMobile().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
