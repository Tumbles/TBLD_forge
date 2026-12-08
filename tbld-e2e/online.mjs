// End to end of online play: two site accounts (made by online-setup.mjs) start a match from the site's play menu
// (a custom game or the ranked queue) and play it in the game client; then it prints what the site recorded on the
// match page and the two profiles. Needs the site (:3000) and the game server it points at (:8095) running.
// Usage: node online.mjs custom|ranked [bots|concede] [bestOf]
//   bots     both seats played by the bot until the match ends or 9 minutes pass (BOTH_AGGRESSIVE=1: both attack
//            every turn, which ends a game in a couple of minutes; otherwise seat 2 only blocks and games run long)
//   concede  seat 2 concedes every game once turn 2 is reached (a best of 3 ends in about 20 seconds)
// Output: screenshots in out/online-<mode>-<how><bestOf>/.
import fs from "node:fs";
import { chromium } from "playwright";
import { makeSeat, step } from "./online-bot.mjs";

const BASE = process.env.SITE_URL || "https://185.249.96.54.sslip.io";
const USERS = process.env.PW1 ? {
  one: { username: "LiveTestOne", email: "livetest1@tumbledmtg.invalid", password: process.env.PW1 },
  two: { username: "LiveTestTwo", email: "livetest2@tumbledmtg.invalid", password: process.env.PW2 },
} : {
  one: { username: "TestOne", email: "testone@example.com", password: "TestOne-play-2026" },
  two: { username: "TestTwo", email: "testtwo@example.com", password: "TestTwo-play-2026" },
};
async function login(page, u) {
  await page.goto(`${BASE}/sign-in`);
  await page.getByLabel("Email or username").fill(u.email);
  await page.getByLabel("Password").fill(u.password);
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await page.waitForURL((url) => !url.pathname.startsWith("/sign-in"), { timeout: 15000 });
}

const [mode = "custom", how = "bots", bestOfArg = "1"] = process.argv.slice(2);
const bestOf = Number(bestOfArg);
const OUT = "out/online-" + mode + "-" + how + bestOf;
fs.mkdirSync(OUT, { recursive: true });
const log = (...a) => console.log(new Date().toISOString().slice(11, 19), ...a);

const browser = await chromium.launch();
const seats = [];
for (const [i, u] of [USERS.one, USERS.two].entries()) {
  const ctx = await browser.newContext({ viewport: { width: 1400, height: 1000 } });
  const page = await ctx.newPage();
  const s = makeSeat(i + 1);
  s.page = page; s.user = u;
  if (process.env.BOTH_AGGRESSIVE) s.aggressive = true;
  if (process.env.WS_LOG) page.on("websocket", (ws) => ws.on("framereceived", (f) => { const t = String(f.payload).match(/"t":"([a-z_]+)"/)?.[1]; if (t && !["state","call","clock"].includes(t)) log("seat", i + 1, "got", t, String(f.payload).slice(0, 120)); }));
  page.on("pageerror", (e) => s.errors.push("page error: " + e.message));
  page.on("console", (m) => { if (m.type() === "error") s.errors.push("console error: " + m.text()); });
  await login(page, u);
  seats.push(s);
}
const [A, B] = seats;
const deckOf = { A: "Red goblins and burn", B: "Green wolves and hydras" };
const pickDeck = async (page, name) => { await page.locator(".deck-choice label", { hasText: name }).click(); };

async function openPlay(s) { await s.page.goto(`${BASE}/play`); await s.page.waitForTimeout(1200); }
await openPlay(A); await openPlay(B);

if (mode === "custom") {
  await A.page.getByRole("button", { name: "Create custom game" }).click();
  if (bestOf === 3) await A.page.locator(".play-dialog select").first().selectOption("3");
  await pickDeck(A.page, deckOf.A);
  await A.page.getByRole("button", { name: "Create game" }).click();
  log("A created a custom game");
  await B.page.locator(".custom-games, main").first().waitFor();
  await B.page.getByRole("button", { name: "Join", exact: true }).first().waitFor({ timeout: 10000 });
  await B.page.screenshot({ path: `${OUT}/play-b-open-game.png` });
  await B.page.getByRole("button", { name: "Join", exact: true }).first().click();
  await pickDeck(B.page, deckOf.B);
  await B.page.getByRole("button", { name: "Join game" }).click();
} else {
  await A.page.getByRole("button", { name: /Play Ranked Game/ }).click();
  await pickDeck(A.page, deckOf.A);
  await A.page.getByRole("button", { name: "Find an opponent" }).click();
  await A.page.waitForTimeout(1000);
  await A.page.screenshot({ path: `${OUT}/play-a-waiting.png` });
  log("A waiting in the ranked queue:", (await A.page.innerText("main")).match(/Finding an opponent[^\n]*/)?.[0]);
  await B.page.getByRole("button", { name: /Play Ranked Game/ }).click();
  await pickDeck(B.page, deckOf.B);
  await B.page.getByRole("button", { name: "Find an opponent" }).click();
}
await B.page.waitForURL(/\/matches\/[\w-]+$/, { timeout: 15000 });
const matchId = B.page.url().split("/").pop();
log("match", matchId);
// A reaches the match from the notice on the play menu (or has been sent to the match page already)
await A.page.waitForSelector('a:has-text("Go to match")', { timeout: 15000 });
await A.page.screenshot({ path: `${OUT}/play-a-go-to-match.png` });
await B.page.screenshot({ path: `${OUT}/match-page-b-before.png` });
log("match page before play:", (await B.page.innerText("main")).replace(/\s+/g, " ").slice(0, 400));

for (const s of seats) {
  await s.page.goto(`${BASE}/matches/${matchId}/play`);
  await s.page.waitForURL(/\/match\//, { timeout: 15000 });
}
log("game client URLs:", seats.map((s) => s.page.url().replace(/#.*/, "#<removed>")));
await A.page.waitForTimeout(2500);
for (const s of seats) await s.page.screenshot({ path: `${OUT}/client-${s.seat}-start.png` });
log("fragment left in address bar?", seats.map((s) => s.page.url().includes("#")));
log("clocks at start:", await Promise.all(seats.map((s) => s.page.$$eval(".pbar .clock", (e) => e.map((c) => c.textContent)))));

const start = Date.now();
const LIMIT = how === "bots" ? 9 * 60 * 1000 : 3 * 60 * 1000;
let failure = null;
let clockSamples = [];
let lastSample = 0;
let conceded = 0;
const matchDone = async (s) => /Match over/.test(await s.page.locator("#notice").innerText().catch(() => ""));

while (true) {
  for (const s of seats) { try { await step(s); } catch (e) { s.errors.push("bot error: " + e.message); } }
  if (Date.now() - lastSample > 15000) {
    lastSample = Date.now();
    clockSamples.push(await Promise.all(seats.map((s) => s.page.$$eval(".pbar .clock", (e) => e.map((c) => c.textContent + (c.classList.contains("running") ? "*" : ""))).catch(() => []))));
  }
  if (how === "concede") {
    // Seat 2 concedes each game once a few turns are under way
    const t = Number(B.last?.status.match(/Turn (\d+)/)?.[1] || 0);
    if (t >= 2 && !B.last?.status.startsWith("Game over") && Date.now() - conceded > 12000) {
      conceded = Date.now();
      log("seat 2 concedes at", B.last.status);
      await B.page.locator("#settings-btn, #settings, .gear, button[title*='ettings']").first().click({ timeout: 1000 }).catch(() => {});
      B.page.once("dialog", (d) => d.accept());
      await B.page.locator("#concede").evaluate((b) => b.click());
    }
  }
  // Sideboarding panel between games: screenshot it; SB=confirm confirms the deck on the seats in SB_SEATS (default both)
  for (const s of seats) {
    const shown = await s.page.locator("#prematch.shown").count().catch(() => 0);
    if (shown && !s.sbSeen) {
      s.sbSeen = true;
      log("seat", s.seat, "sees the sideboarding panel:", (await s.page.locator("#prematch h2").innerText().catch(() => "?")));
      await s.page.screenshot({ path: `${OUT}/sideboard-${s.seat}-${Date.now()}.png` }).catch(() => {});
      if (process.env.SB === "confirm" && (process.env.SB_SEATS || "12").includes(String(s.seat))) {
        await s.page.getByRole("button", { name: "Confirm deck" }).click().catch((e) => log("confirm failed", e.message));
      }
    } else if (!shown) s.sbSeen = false;
  }
  if ((await matchDone(A)) && (await matchDone(B))) break;
  if (Date.now() - start > LIMIT) { failure = "time limit"; break; }
  if (seats.every((s) => Date.now() - s.lastChange > 40000) && how === "bots") { failure = "no change for 40 s"; break; }
  if (seats.some((s) => s.errors.length)) { failure = "page errors"; break; }
  await new Promise((r) => setTimeout(r, 150));
}
log("play ended after", Math.round((Date.now() - start) / 1000), "s", failure ?? "(match over on both pages)");
for (const s of seats) {
  await s.page.screenshot({ path: `${OUT}/client-${s.seat}-end.png` }).catch(() => {});
  log(`seat ${s.seat}: status="${s.last?.status}" notice="${(await s.page.locator("#notice").innerText().catch(() => "")).replace(/\s+/g, " ")}" life=${s.last?.me?.life}/${s.last?.opp?.life} errors=${JSON.stringify(s.errors)}`);
  log(`  seen`, JSON.stringify(s.seen));
  if (failure) log(`  prompt="${s.last?.prompt?.replace(/\s+/g, " ")}" buttons=${JSON.stringify(s.last?.buttons)} last actions: ${s.actions.slice(-10).join(" | ")}`);
}
log("clock samples (per 15 s, [seat1 page, seat2 page]):", JSON.stringify(clockSamples));

// What the site recorded
await new Promise((r) => setTimeout(r, 2500));
for (const p of [`/matches/${matchId}`]) {
  await A.page.goto(BASE + p);
  await A.page.screenshot({ path: `${OUT}/site-match.png`, fullPage: true });
  log("site", p, ":", (await A.page.innerText("main")).replace(/\s+/g, " ").slice(0, 900));
}
await A.page.goto(`${BASE}/players/${A.user.username}`);
await A.page.screenshot({ path: `${OUT}/site-profile-a.png`, fullPage: true });
log("profile A:", (await A.page.innerText("main")).replace(/\s+/g, " ").slice(0, 600));
await B.page.goto(`${BASE}/players/${B.user.username}`);
log("profile B:", (await B.page.innerText("main")).replace(/\s+/g, " ").slice(0, 600));
await browser.close();
if (failure) { log("FAILED:", failure); process.exit(1); }
log("DONE");
