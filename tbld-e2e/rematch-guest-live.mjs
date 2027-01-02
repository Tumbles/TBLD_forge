// A visitor's TumbleBot game on the live site: Rematch in the end window starts another game. Usage: node rematch-guest-live.mjs
import { chromium } from "playwright";
const BASE = (process.env.SITE_URL || "https://tumbledmtg.com").replace(/\/$/, "");
const browser = await chromium.launch();
try {
  const page = await (await browser.newContext({ viewport: { width: 1400, height: 900 } })).newPage();
  await page.goto(`${BASE}/play/tumblebot`);
  await page.getByRole("button", { name: /^Play/ }).first().click();
  await page.waitForURL((u) => u.pathname.startsWith("/match/"), { timeout: 40000 });
  const first = page.url().split("#")[0];
  console.log("game 1", first);
  await page.waitForTimeout(8000);
  await page.evaluate(() => send({ t: "act", m: "concedeMatch" }));
  await page.locator("a.guest-rematch").waitFor({ timeout: 20000 });
  await page.screenshot({ path: "out/rematch-guest.png" });
  await page.locator("a.guest-rematch").click();
  await page.waitForURL((u) => u.pathname.startsWith("/match/") && !first.endsWith(u.pathname), { timeout: 40000 });
  console.log("rematch started", page.url().split("#")[0]);
  await page.waitForTimeout(6000);
  await page.evaluate(() => send({ t: "act", m: "concedeMatch" }));
  await page.locator("a.guest-rematch").waitFor({ timeout: 20000 });
  console.log("closed");
} finally { await browser.close(); }
