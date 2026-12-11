// Play vs AI on the live site: signs in as LiveTestOne (PW1), starts a game against the AI from the play menu,
// watches the AI play for a while in the game client, concedes, and prints what the match page records.
// Usage: PW1=... node online-ai.mjs   (SITE_URL defaults to https://tumbledmtg.com)
import { chromium } from "playwright";

const BASE = (process.env.SITE_URL || "https://tumbledmtg.com").replace(/\/$/, "");
const OUT = process.env.OUT_DIR || ".";
const browser = await chromium.launch();
const ctx = await browser.newContext({ viewport: { width: 1400, height: 900 } });
const page = await ctx.newPage();
try {
  await page.goto(`${BASE}/sign-in`);
  await page.getByLabel("Email or username").fill("LiveTestOne");
  await page.getByLabel("Password").fill(process.env.PW1);
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/sign-in"), { timeout: 15000 });

  await page.goto(`${BASE}/play`);
  await page.locator(".vs-ai").screenshot({ path: `${OUT}/ai-panel.png` });
  await page.locator(".vs-ai").getByRole("button", { name: "Play vs AI" }).click();
  const dialog = page.getByRole("dialog", { name: "Play vs AI" });
  await dialog.waitFor();
  await dialog.locator("input[name=deck]:checked").waitFor({ timeout: 15000 });
  await page.screenshot({ path: `${OUT}/ai-dialog.png` });
  await dialog.getByRole("button", { name: "Start game" }).click();
  await page.waitForURL((u) => u.pathname.startsWith("/match/"), { timeout: 30000 });
  const matchId = new URL(page.url()).pathname.split("/")[2];
  console.log("match", matchId);

  // Let the AI play a few turns; answer the person's prompts by pressing the main button
  const deadline = Date.now() + 90000;
  while (Date.now() < deadline) {
    const btn = page.locator(".dbtn.primary:not([disabled])").first();
    if (await btn.isVisible().catch(() => false)) await btn.click().catch(() => {});
    await page.waitForTimeout(1500);
  }
  await page.screenshot({ path: `${OUT}/ai-game.png` });
  const oppPermanents = await page.locator("[data-zone=Battlefield]").count();
  console.log("battlefield zones", oppPermanents);

  const site = await ctx.newPage();
  await site.goto(`${BASE}/play`);
  const res = await site.evaluate(async (id) => (await fetch(`/api/matches/${id}/concede`, { method: "POST" })).status, matchId);
  console.log("concede", res);
  await site.waitForTimeout(3000);
  await site.goto(`${BASE}/matches/${matchId}`);
  console.log((await site.locator("main").innerText()).slice(0, 600));
} finally {
  await browser.close();
}
