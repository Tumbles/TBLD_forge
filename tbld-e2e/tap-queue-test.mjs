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

// ---- 2026-12-16: mana taps are queued, and the highlights stay while the game catches up
const landsWithMana = makeState();
landsWithMana.players[0].mana = {};
landsWithMana.players[0].battlefield = [1, 2, 3].map(i => mountain(i, { mana: [{ key: "mana-" + i, c: "R", cost: "{T}" }] }));
send({ t: "state", state: landsWithMana });
call("setSelection", [{ cards: [], actionable: [20], manaOk: true, paying: false }]);
call("showPromptMessage", [{ player: 1 }, "Main phase: you have priority", null]);
call("updateButtons", [{ player: 1 }, "OK", "End Turn", true, true, true]);
await settle(400);
check(await count('#half-me .hand .card[data-id="20"].selectable') === 1, "a castable card is highlighted before the tap");
const taps = () => received.filter(m => m.t === "act" && m.m === "tap").map(m => m.id);
await page.locator('#half-me .card[data-id="1"] .face').click();
await settle(150);
check(JSON.stringify(taps()) === "[1]", "a click on a mana source is sent as a tap");
check(await count('#half-me .card[data-id="1"].tap-queued') === 1, "and the source shows it is waiting");
// the engine ends the prompt: its selection is empty until the next prompt is worked out
call("setSelection", [{ cards: [], actionable: [], manaOk: true, paying: false }]);
await settle(250);
check(await count('#half-me .hand .card[data-id="20"].selectable') === 1, "the highlights stay while the game works out the tap");
// a second click before the game has answered is not lost
await page.locator('#half-me .card[data-id="2"] .face').click();
await settle(150);
check(JSON.stringify(taps()) === "[1,2]", "a second click in the gap is sent too");
// the next prompt arrives: the highlights are the new ones, and the taps are over
call("setSelection", [{ cards: [], actionable: [], manaOk: true, paying: false }]);
call("updateButtons", [{ player: 1 }, "OK", "End Turn", true, true, true]);
send({ t: "tapped", ids: [1, 2] });
await settle(200);
check(await count('#half-me .card.tap-queued') === 2, "a played tap still shows as waiting until the next prompt (the source is tapped a moment later)");
call("updateButtons", [{ player: 1 }, "OK", "End Turn", true, true, true]);
await settle(300);
check(await count('#half-me .hand .card[data-id="20"].selectable') === 0, "the new prompt's own highlights replace the old ones");
check(await count('#half-me .card.tap-queued') === 0, "no source shows as waiting once the next prompt is up");
send({ t: "tapped", ids: [3], dropped: true });
await settle(100);
await browser.close();
console.log(failures.length ? failures.length + " FAILED" : "all ok");
if (errors.length) console.log(errors.join("\n"));
process.exit(failures.length || errors.length ? 1 : 0);
