// Checks the web client's board and popups without a game server: the page is served from the
// source file, its WebSocket is answered by this script with scripted game states and questions,
// and the test reads the page and the messages the page sends back.
// Usage: node ui.mjs
import { chromium } from "playwright";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const html = fs.readFileSync(path.join(here, "../forge-gui-desktop/src/main/resources/tbld/web/index.html"), "utf8");
// A 1x1 PNG stands in for card pictures
const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==", "base64");
fs.mkdirSync(path.join(here, "out"), { recursive: true });

const browser = await chromium.launch();
const context = await browser.newContext({ viewport: { width: 1400, height: 1000 }, reducedMotion: "reduce" });
const page = await context.newPage();
const errors = [];
page.on("pageerror", e => errors.push("page error: " + e.message));
page.on("console", m => { if (m.type() === "error" && !m.text().includes("ERR_FAILED")) errors.push("console error: " + m.text()); });

let server = null;
const received = [];
await page.route("http://tbld.test/**", route => route.fulfill({ contentType: "text/html", body: html }));
await page.route("https://api.scryfall.com/**", route => route.fulfill({ contentType: "image/png", body: png }));
// TBLD pictures come from the repository's picture folder, as the server serves them
await page.route("http://tbld.test/pics/**", route => {
  const file = path.join(here, "../forge-gui/res/tbld/pics", decodeURIComponent(new URL(route.request().url()).pathname.slice("/pics/".length)));
  return fs.existsSync(file) ? route.fulfill({ contentType: file.endsWith(".png") ? "image/png" : "image/jpeg", body: fs.readFileSync(file) }) : route.fulfill({ status: 404, body: "" });
});
await page.routeWebSocket(/^ws:\/\/tbld\.test\/ws\?seat=1(&|$)/, ws => {
  server = ws;
  ws.onMessage(m => received.push(JSON.parse(m)));
});

const failures = [];
function check(ok, what) { if (!ok) failures.push(what); console.log((ok ? "ok   " : "FAIL ") + what); }
const send = obj => server.send(JSON.stringify(obj));
const call = (m, a, rid) => send(rid === undefined ? { t: "call", m, a } : { t: "call", m, a, rid });
const settle = (ms = 120) => page.waitForTimeout(ms);
async function waitFor(pred, what, ms = 3000) {
  const end = Date.now() + ms;
  while (Date.now() < end) { const v = pred(); if (v) return v; await settle(30); }
  failures.push("timed out waiting for " + what);
  console.log("FAIL timed out waiting for " + what);
  return null;
}
const replyFor = rid => waitFor(() => received.find(m => m.t === "reply" && m.rid === rid), "reply " + rid);
const lastPref = () => [...received].reverse().find(m => m.t === "pref");
const visible = sel => page.locator(sel).first().isVisible().catch(() => false);
const count = sel => page.locator(sel).count();

// ------------------------------------------------------------------ a game state

const img = name => "https://api.scryfall.com/cards/named?format=image&version=normal&exact=" + encodeURIComponent(name);
const card = (id, name, type, extra = {}) => ({ id, name, type, cost: "", text: "", colors: "", set: "M21", token: false,
  tapped: false, sick: false, damage: 0, faceDown: false, img: img(name), ...extra });
const mountain = (id, extra = {}) => card(id, "Mountain", "Basic Land - Mountain", { text: "({T}: Add {R}.)", ...extra });
const creature = (id, name, p, t, extra = {}) => card(id, name, "Creature - Giant", { cost: "{2}{R}", colors: "R", power: p, toughness: t, ...extra });
const ref = c => ({ card: c.id, ...c });
const searing = card(22, "Searing Touch", "Flash Sorcery", { cost: "{R}", colors: "R", set: "TBLD", text: "Searing Touch deals 3 damage to any target.", img: undefined });
const shockCard = card(50, "Shock", "Instant", { cost: "{R}", colors: "R", text: "Shock deals 2 damage to any target." });
const emblem = (id, name, sub, text) => card(id, name, "Emblem — " + sub, { set: "TBLD", text, img: "/pics/" + encodeURIComponent("TBLD " + name + ".jpg") });

function makeState(over = {}) {
  return {
    me: 1, turn: 3, phase: "Main phase, precombat", phaseId: "MAIN1", activePlayer: 1, gameOver: false,
    players: [
      { id: 1, name: "Player 1", life: 20, library: 30, mana: { R: 1 }, exile: [], counters: { Energy: 3 },
        hand: [card(20, "Shock", "Instant", { cost: "{R}", colors: "R" }), searing, card(21, "Lava Axe", "Sorcery", { cost: "{4}{R}", colors: "R" })],
        battlefield: [mountain(1), mountain(2), mountain(3), mountain(4, { tapped: true }), mountain(5, { tapped: true }),
          creature(10, "Raging Goblin", 1, 1, { sick: true }), card(11, "Bone Saw", "Artifact - Equipment", { cost: "{0}" }),
          creature(12, "Gray Ogre", 2, 2, { tapped: true, attacking: "Player 2", blockedBy: ["Hill Giant"] })],
        graveyard: [card(30, "Lava Axe", "Sorcery", { cost: "{4}{R}", colors: "R" })],
        command: [emblem(60, "Player One", "Book of Lore", "You skip your first draw step.")] },
      { id: 2, name: "Player 2", life: 18, library: 31, hand: 5, mana: {}, exile: [], graveyard: [],
        command: [emblem(61, "Player Two", "Shard of Mana", "Exile this: Add {C}.")],
        battlefield: [mountain(40), creature(41, "Hill Giant", 3, 3, { blocking: "Gray Ogre", blockingIds: [12], damage: 2 })] },
    ],
    stack: [
      { id: 100, text: "Shock deals 2 damage to target creature.", ability: false, trigger: false, controller: 2, source: ref(shockCard), targets: ["Gray Ogre"], targetCards: [12], targetPlayers: [] },
      { id: 101, text: "Raging Goblin: when it attacks, it deals 1 damage.", ability: true, trigger: true, controller: 1, source: ref(creature(10, "Raging Goblin", 1, 1)) },
    ],
    log: ["Turn 3 (Player 1)", "Player 1 cast Shock targeting Hill Giant"],
    ...over,
  };
}

await page.goto("http://tbld.test/?seat=1");
await waitFor(() => server, "the page to connect");
send({ t: "hello", seat: 1 });
await waitFor(() => lastPref(), "the page to send its preferences");
send({ t: "state", state: makeState() });
await settle(300);

// ---- 2026-12-16: hand count beside the leftmost card, Auto kept clear of floating mana, orange Ok while declaring
const px = async (sel, prop) => parseFloat(await page.locator(sel).first().evaluate((e, p) => getComputedStyle(e)[p], prop));
const hc = page.locator("#handcount");
check((await hc.textContent()) === "3", "the hand count says 3");
const hcBox = await hc.boundingBox(), firstBox = await page.locator("#half-me .hand .card").first().boundingBox();
check(hcBox.x + hcBox.width <= firstBox.x + 1 && firstBox.x - (hcBox.x + hcBox.width) < 20, "the count sits right next to the leftmost card");
check(await px("#handcount", "fontSize") === await px("#half-opp .zones-right .zone-count", "fontSize"), "same font size as the opponent's hand count");

// narrow window with a lot of floating mana: Auto stays clear of the pool's count badges
await page.setViewportSize({ width: 900, height: 800 });
const mana = makeState(); mana.players[0].mana = { R: 12, G: 3, U: 4, W: 5 };
send({ t: "state", state: mana });
call("showPromptMessage", [{ player: 1 }, "Pay Mana Cost: {R}", null]);
call("updateButtons", [{ player: 1 }, "Auto", "Cancel", true, true, true]);
await settle(400);
const poolSyms = await page.locator("#half-me .pool .ms").evaluateAll(xs => xs.map(x => { const r = x.getBoundingClientRect(), n = x.querySelector(".n").getBoundingClientRect(); return Math.max(r.right, n.right); }));
const autoB = await page.locator('#paybtn button:text-is("Auto")').boundingBox();
const poolRight = Math.max(...poolSyms);
check(autoB.x >= poolRight + 12, "Auto is at least 12px clear of the floating mana counts (" + Math.round(autoB.x - poolRight) + "px)");
await page.setViewportSize({ width: 1400, height: 1000 });

// declaring attackers: the Ok button is orange; elsewhere it stays cyan
const decl = makeState({ phaseId: "COMBAT_DECLARE_ATTACKERS" });
send({ t: "state", state: decl });
call("showPromptMessage", [{ player: 1 }, "Declare Attackers", null]);
call("setSelection", [{ cards: [], actionable: [12] }]);
call("updateButtons", [{ player: 1 }, "OK", "Cancel", true, true, true]);
await settle(400);
const bg = sel => page.locator(sel).first().evaluate(e => getComputedStyle(e).backgroundColor);
const orange = await bg("#buttons button.primary");
check(orange === "rgb(255, 159, 67)", "Ok is orange while declaring attackers (" + orange + ")");
send({ t: "state", state: makeState() });
call("setSelection", [{ cards: [], actionable: [20] }]);
call("updateButtons", [{ player: 1 }, "OK", "Cancel", true, true, true]);
await settle(400);
const cyan = await bg("#buttons button.primary");
check(cyan === "rgb(63, 210, 192)", "Ok is cyan otherwise (" + cyan + ")");
await page.screenshot({ path: path.join(here, "out/hand-count.png") });
await browser.close();
console.log(failures.length ? failures.length + " FAILED" : "all ok");
if (errors.length) console.log(errors.join("\n"));
process.exit(failures.length || errors.length ? 1 : 0);
