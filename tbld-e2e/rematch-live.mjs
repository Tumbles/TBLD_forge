// Rematch on the live site with LiveTestOne / LiveTestTwo (PW1, PW2): against TumbleBot, then between the two accounts.
// Usage: PW1=... PW2=... node rematch-live.mjs   (SITE_URL defaults to https://tumbledmtg.com)
import { chromium } from "playwright";

const BASE = (process.env.SITE_URL || "https://tumbledmtg.com").replace(/\/$/, "");
const browser = await chromium.launch();
const log = (...a) => console.log(...a);
const fail = (m) => { throw new Error(m); };

async function login(name, pw) {
  const ctx = await browser.newContext({ viewport: { width: 1400, height: 900 } });
  const page = await ctx.newPage();
  await page.goto(`${BASE}/sign-in`);
  await page.getByLabel("Email or username").fill(name);
  await page.getByLabel("Password").fill(pw);
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/sign-in"), { timeout: 15000 });
  return { ctx, page };
}
const api = (page, method, url, body) => page.evaluate(async ([m, u, b]) => {
  const r = await fetch(u, { method: m, headers: b ? { "content-type": "application/json" } : undefined, body: b ? JSON.stringify(b) : undefined });
  return { status: r.status, data: await r.json().catch(() => ({})) };
}, [method, url, body]);
const firstDeck = async (page) => (await api(page, "GET", "/api/play/decks")).data.decks.find((d) => !d.problem).id;
const matchIdOf = (page) => new URL(page.url()).pathname.split("/")[2];
const concedeInClient = (page) => page.evaluate(() => send({ t: "act", m: "concedeMatch" }));

try {
  const one = await login("LiveTestOne", process.env.PW1);
  const two = await login("LiveTestTwo", process.env.PW2);

  // ── Against TumbleBot ──
  let d1;
  if (!process.env.SKIP_BOT) {
  await one.page.goto(`${BASE}/play`);
  d1 = await firstDeck(one.page);
  const ai = await api(one.page, "POST", "/api/play/ai", { deckId: d1, aiMode: "random", bestOf: 1 });
  if (!ai.data.matchId) fail("no ai match " + JSON.stringify(ai));
  await one.page.goto(`${BASE}/matches/${ai.data.matchId}/play`);
  await one.page.waitForURL((u) => u.pathname.startsWith("/match/"), { timeout: 30000 });
  await one.page.waitForTimeout(8000);
  await concedeInClient(one.page);
  await one.page.locator("#notice .pills a.rematch").waitFor({ timeout: 20000 });
  log("bot: Rematch button shown");
  await one.page.screenshot({ path: "out/rematch-bot.png" });
  await one.page.locator("#notice .pills a.rematch").click();
  await one.page.waitForURL((u) => u.pathname.startsWith("/match/") && u.pathname.split("/")[2] !== ai.data.matchId, { timeout: 40000 });
  const botNext = one.page.url();
  log("bot: new game", botNext.split("#")[0]);
  await one.page.waitForTimeout(6000);
  await concedeInClient(one.page);
  await one.page.locator("#notice .pills a.rematch").waitFor({ timeout: 20000 });
  log("bot: second game ended and closed");

  }
  d1 ??= await firstDeck(one.page);
  // ── Between two people ──
  await one.page.goto(`${BASE}/play`);
  await two.page.goto(`${BASE}/play`);
  const d2 = await firstDeck(two.page);
  const g = await api(one.page, "POST", "/api/play/games", { format: "standard", bestOf: 1, clock: "none", deckId: d1 });
  if (g.status !== 200 && !g.data.id && !g.data.gameId) log("create game:", JSON.stringify(g));
  const open = await two.page.evaluate(() => new Promise((res) => { const es = new EventSource("/api/play/events"); es.onmessage = (e) => { res(e.data); es.close(); }; }));
  const gameId = /"games":\[\{"id":"([^"]+)"/.exec(open)?.[1] ?? fail("no open game in " + open.slice(0, 300));
  const j = await api(two.page, "POST", `/api/play/games/${gameId}/join`, { deckId: d2 });
  if (!j.data.matchId) fail("join " + JSON.stringify(j));
  const mid = j.data.matchId;
  await Promise.all([one.page.goto(`${BASE}/matches/${mid}/play`), two.page.goto(`${BASE}/matches/${mid}/play`)]);
  await Promise.all([one, two].map((p) => p.page.waitForURL((u) => u.pathname.startsWith("/match/"), { timeout: 30000 })));
  await one.page.waitForTimeout(6000);
  await concedeInClient(one.page);
  for (const p of [one, two]) await p.page.locator("#notice .pills a.rematch").waitFor({ timeout: 20000 });
  log("human: both see Rematch");
  await one.page.locator("#notice .pills a.rematch").click();
  await two.page.locator("#notice .pills a.rematch.theirs").waitFor({ timeout: 10000 });
  log("human: other popup highlighted and animating:", await two.page.locator("#notice .pills a.rematch.theirs").evaluate((e) => getComputedStyle(e).animationName));
  await two.page.screenshot({ path: "out/rematch-human-theirs.png" });
  await two.page.locator("#notice .pills a.rematch").click({ force: true });
  for (const p of [one, two]) await p.page.waitForURL((u) => u.pathname === `/matches/${mid}/rematch`, { timeout: 15000 });
  log("human: both on the deck selection page");
  await one.page.locator("input[name=deck]:checked").waitFor({ timeout: 15000 });
  await two.page.locator("input[name=deck]:checked").waitFor({ timeout: 15000 });
  await one.page.screenshot({ path: "out/rematch-deck.png" });
  await one.page.getByRole("button", { name: "Play" }).click();
  await one.page.getByText("Waiting for").waitFor({ timeout: 10000 });
  log("human: first player waits");
  await two.page.getByRole("button", { name: "Play" }).click();
  for (const p of [one, two]) await p.page.waitForURL((u) => u.pathname.startsWith("/match/") && u.pathname.split("/")[2] !== mid, { timeout: 40000 });
  log("human: new match started", one.page.url().split("#")[0]);
  await one.page.waitForTimeout(6000);
  await concedeInClient(one.page);
  await one.page.locator("#notice .pills a.rematch").waitFor({ timeout: 20000 });
  log("human: second match closed");
} finally {
  await browser.close();
}
