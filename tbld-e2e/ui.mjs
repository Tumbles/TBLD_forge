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
  ws.onMessage(m => { const msg = JSON.parse(m); received.push(msg); serveToggles(msg); });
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
// The server's side of the toggles: it holds them, applies each request and reports them back (BrowserSeat.togglesJson)
const toggles = { autoPass: "off", holdPriority: true, autoStack: true, autoPay: false, yieldAll: false, bot: false, pending: [] };
let toggleSeq = 0;
const reportToggles = () => ({ ...toggles, stops: toggles.stops && { ...toggles.stops }, seq: ++toggleSeq });
function serveToggles(msg) {
  if (msg.t === "pref") {
    if (msg.init && toggles.holdSent === undefined) toggles.holdPriority = false;
    toggles.holdSent = true;
    for (const k of ["autoPass", "holdPriority", "autoStack", "autoPay"]) if (k in msg) toggles[k] = msg[k];
    if (msg.stops) toggles.stops = { own: [...msg.stops.own], opponent: [...msg.stops.opponent] };
    if (msg.stop) {
      const set = new Set(toggles.stops[msg.stop.turn]);
      for (const p of msg.stop.phases) if (msg.stop.on) set.add(p); else set.delete(p);
      toggles.stops[msg.stop.turn] = [...set];
    }
  } else if (msg.t === "act" && (msg.m === "yieldAll" || msg.m === "bot")) {
    toggles[msg.m] = msg.id === 1;
  } else return;
  send({ t: "toggles", toggles: reportToggles() });
}
/** The settings the page has asked for so far (the server's copy), once it has sent any. */
const lastPref = () => received.some(m => m.t === "pref") ? { ...toggles } : null;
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
    toggles: (() => { if ("yieldAll" in over) toggles.yieldAll = over.yieldAll; return reportToggles(); })(),
  };
}

await page.goto("http://tbld.test/?seat=1");
await waitFor(() => server, "the page to connect");
send({ t: "hello", seat: 1 });
await waitFor(() => lastPref(), "the page to send its preferences");
send({ t: "state", state: makeState() });
await settle(300);

// clicking and dragging on the board doesn't select text or elements
check((await page.evaluate(() => getComputedStyle(document.body).userSelect)) === "none" && (await page.locator("#half-me .card").first().evaluate(e => getComputedStyle(e).userSelect)) === "none"
  && (await page.locator("#stack").evaluate(e => getComputedStyle(e).userSelect)) === "none", "text on the board can't be selected by dragging");
await page.mouse.move(300, 600);
await page.mouse.down();
await page.mouse.move(900, 300, { steps: 8 });
await page.mouse.up();
check((await page.evaluate(() => String(window.getSelection()))) === "", "dragging across the board selects nothing");

// ------------------------------------------------------------------ battlefield

check(await count('#half-me [data-row="creatures"] .card[data-id="10"]') === 1, "creatures are in the front row");
check(await count('#half-me [data-row="back"] .card[data-id="11"]') === 1, "a noncreature, nonland permanent is in the back row");
check(await count('#half-me [data-row="back"] .landstack') === 1, "matching lands are stacked, tapped and untapped together");
const fiveBox = await page.locator('#half-me .landstack').first().boundingBox();
const countBox = await page.locator('#half-me .landstack .stackcount').boundingBox();
check((await page.locator('#half-me .landstack .stackcount').textContent()) === "×3 (5)" && countBox.y > fiveBox.y + fiveBox.height - 6
  && Math.abs((countBox.x + countBox.width / 2) - (fiveBox.x + fiveBox.width / 2)) < 2, "a stack of 5 lands, 2 of them tapped, shows its untapped lands and the total in brackets under the stack");
await page.screenshot({ path: path.join(here, "out/ui-land-count.png") });
const fourLands = makeState();
fourLands.players[0].battlefield = fourLands.players[0].battlefield.filter(c => c.id !== 5);
send({ t: "state", state: fourLands });
await settle(300);
check((await page.locator('#half-me .landstack .stackcount').textContent()) === "×3 (4)", "a stack of 4 lands, one tapped, shows 3 untapped and the total of 4");
const untappedFour = makeState();
untappedFour.players[0].battlefield = untappedFour.players[0].battlefield.filter(c => c.id !== 5).map(c => c.id === 4 ? { ...c, tapped: false } : c);
send({ t: "state", state: untappedFour });
await settle(300);
check((await page.locator('#half-me .landstack .stackcount').textContent()) === "×4", "a stack with nothing tapped shows just its count");
const allTapped = makeState();
allTapped.players[0].battlefield = allTapped.players[0].battlefield.filter(c => c.id !== 5).map(c => c.id <= 4 ? { ...c, tapped: true } : c);
send({ t: "state", state: allTapped });
await settle(300);
check((await page.locator('#half-me .landstack .stackcount').textContent()) === "×0 (4)", "a stack with every land tapped shows none untapped");
const threeLands = makeState();
threeLands.players[0].battlefield = threeLands.players[0].battlefield.filter(c => c.id !== 4 && c.id !== 5);
send({ t: "state", state: threeLands });
await settle(300);
check(await count('#half-me .landstack .stackcount') === 0, "a stack of fewer than 4 lands shows no count");
send({ t: "state", state: makeState() });
await settle(300);
const stackIds = await page.locator('#half-me .landstack .card').evaluateAll(xs => xs.map(x => x.dataset.id));
check(JSON.stringify(stackIds) === '["5","4","3","2","1"]', "tapped lands are under the untapped ones, and the leftmost untapped land is on top");
// the stack is an L: upright lands in front on the left, tapped ones behind them with their bottoms level, sticking out to the right
const lUp = await page.locator('#half-me .card[data-id="1"] .face').boundingBox();
const lTap = await page.locator('#half-me .card[data-id="5"] .face').boundingBox();
const lUpMax = await page.locator('#half-me .card[data-id="3"] .face').boundingBox();
check(Math.abs((lTap.y + lTap.height) - (lUp.y + lUp.height)) < 2 && lTap.x + lTap.width > lUpMax.x + lUpMax.width + 8 && lTap.x > lUp.x,
  "tapped lands lie behind the upright ones, bottoms level, sticking out to the right");
await page.screenshot({ path: path.join(here, "out/ui-land-L.png") });

// Symbols in a sentence are level with the words and with each other, whatever is drawn in them (Brett, 2026-12-30)
const symbolLine = await page.evaluate(() => {
  const line = document.createElement("div");
  line.style.cssText = "position: fixed; left: 0; top: 0; font-size: 20px; white-space: nowrap";
  line.append(...richText("Pay {3}{G}{E}{W/U}{G/P}{T}"));
  document.body.append(line);
  const middles = [...line.querySelectorAll(".ms")].map(m => { const b = m.getBoundingClientRect(); return b.top + b.height / 2; });
  line.remove();
  return middles;
});
check(symbolLine.length === 6 && Math.max(...symbolLine) - Math.min(...symbolLine) < 1, `symbols in a sentence are level (${symbolLine.map(y => y.toFixed(1))})`);

// two clicks on the same spot tap two lands: after the first, the next untapped land is under the pointer
const topBox = await page.locator('#half-me .card[data-id="1"] .face').boundingBox();

const spot = { x: topBox.x + topBox.width / 2, y: topBox.y + topBox.height / 2 };
const oneMoreTapped = makeState();
oneMoreTapped.players[0].battlefield.find(c => c.id === 1).tapped = true;
send({ t: "state", state: oneMoreTapped });
await settle(300);
check(await count('#half-me [data-row="back"] .landstack') === 1, "tapping a land keeps it in its stack");
const under = await page.evaluate(({ x, y }) => { const c = document.elementFromPoint(x, y); return c && c.closest(".card") ? c.closest(".card").dataset.id : null; }, spot);
check(under === "2", "after the top land is tapped, the next untapped one is in the same spot (" + under + ")");
send({ t: "state", state: makeState() });
await settle(300);
const tappedBox = await page.locator('#half-me .card[data-id="4"] .face').boundingBox();
check(tappedBox && tappedBox.width > tappedBox.height, "a tapped card is turned sideways");
// a lone tapped land, a tapped stack and a tapped artifact stand on one baseline (the bottom of the back row)
const baseline = makeState();
baseline.players[0].battlefield.push(card(90, "Forest", "Basic Land - Forest", { tapped: true }), card(91, "Bone Saw 2", "Artifact - Equipment", { tapped: true }));
send({ t: "state", state: baseline });
await settle(300);
const bottoms = await Promise.all(["5", "90", "91"].map(async id => { const b = await page.locator('#half-me .card[data-id="' + id + '"] .face').boundingBox(); return b.y + b.height; }));
check(Math.max(...bottoms) - Math.min(...bottoms) < 1.5, "tapped cards in the back row share a baseline: a stacked land, a lone land and an artifact (" + bottoms.map(b => Math.round(b)).join(", ") + ")");
const loneUntapped = await page.locator('#half-me .card[data-id="11"] .face').boundingBox();
check(Math.abs((loneUntapped.y + loneUntapped.height) - Math.max(...bottoms)) < 1.5, "an untapped card in the back row ends on the same baseline");
send({ t: "state", state: makeState() });
await settle(300);
const ogre = await page.locator('#half-me .card[data-id="12"] .face').boundingBox();
check(ogre && ogre.width > ogre.height, "a tapped attacker is sideways too");
check(await count('#half-me .card[data-id="10"].sick .badge.sick') === 1, "a summoning-sick creature is marked");
check(await count('#half-opp .card[data-id="41"].sick') === 0, "a creature that isn't sick is not marked");
check((await page.locator('#half-opp .card[data-id="41"] .tags').textContent()).includes("blocking"), "a blocker is tagged as blocking");
check((await page.locator('#half-opp .card[data-id="41"] .tags .tag.blocking').textContent()) === "blocking"
  && (await page.locator('#half-opp .card[data-id="41"] .tags .tag.blocking').getAttribute("title")) === "blocking Gray Ogre",
  "the blocking tag is short, and names the attacker on hover");
// counters: one chip each, short text ("3 +1/+1") or a symbol with a hover label, never cut off
const withCounters = makeState();
withCounters.players[1].battlefield.find(c => c.id === 41).counters = { "+1/+1": 3, "Flying": 1, "Charge": 2, "-1/-1": 1 };
send({ t: "state", state: withCounters });
await settle(300);
const chip = n => page.locator('#half-opp .card[data-id="41"] .cnt-chip[data-counter="' + n + '"]');
check((await chip("+1/+1").textContent()) === "+3/+3" && (await chip("-1/-1").textContent()) === "-1/-1", "+1/+1 and -1/-1 counters are short text with their count");
check((await chip("Flying").textContent()) === "✈" && (await chip("Flying").getAttribute("data-label")) === "1 Flying counter",
  "a keyword counter is a symbol with its name as the label");
check((await chip("Charge").textContent()) === "2 CH" && (await chip("Charge").getAttribute("data-label")) === "2 Charge counters",
  "another long counter name is its initials with the count, and the full label");
check(await page.locator('#half-opp .card[data-id="41"] .cnt-chip').evaluateAll(cs => cs.every(c => getComputedStyle(c).textOverflow !== "ellipsis" && c.scrollWidth <= c.clientWidth + 1)),
  "no counter chip is cut off");
{
  const cardBox = await page.locator('#half-opp .card[data-id="41"] .face').boundingBox();
  const ptBox = await page.locator('#half-opp .card[data-id="41"] .badge.pt').boundingBox();
  const low = await chip("+1/+1").boundingBox();
  check(low.x + low.width <= ptBox.x && low.x >= cardBox.x - 4, "the +1/+1 chip fits beside the power and toughness");
}
await chip("Flying").hover();
check((await chip("Flying").evaluate(c => getComputedStyle(c, "::after").content)) === '"1 Flying counter"', "hovering a symbol chip shows its label");
await page.screenshot({ path: path.join(here, "out/ui-counters.png"), clip: { x: 300, y: 80, width: 700, height: 300 } });
// keywords an effect has given a card: a chip with a label, and listed on hover with the other statuses
const withMenace = makeState();
withMenace.players[1].battlefield.find(c => c.id === 41).granted = ["Menace", "First Strike"];
send({ t: "state", state: withMenace });
await settle(300);
check(await count('#half-opp .card[data-id="41"] .kws .cnt-chip') === 2 && (await page.locator('#half-opp .card[data-id="41"] .kws .cnt-chip[data-keyword="Menace"]').getAttribute("data-label")) === "Menace",
  "a keyword an effect has given a card is a chip labelled with its name");
await page.hover('#half-opp .card[data-id="41"]');
const hoverInfo = await page.locator("#preview .pv-info").textContent();
check(await visible("#preview") && hoverInfo.includes("Menace") && hoverInfo.includes("First Strike"),
  "hovering the card lists the keywords given to it with its other statuses");
await page.mouse.move(5, 5);
send({ t: "state", state: makeState() });
await settle(300);
check((await page.locator('#half-opp .card[data-id="41"] .badge.pt').textContent()) === "3/3", "a damaged creature shows its toughness unchanged");
check((await page.locator('#half-opp .card[data-id="41"] .badge.dmg').textContent()) === "2 dmg", "a damaged creature shows its damage");
check(await page.locator("#half-me").evaluate(e => e.classList.contains("active")) && !(await page.locator("#half-opp").evaluate(e => e.classList.contains("active"))),
  "the active player's half is highlighted");
check((await page.locator("#turnwho").textContent()) === "Your turn", "the phase bar says whose turn it is");
check(!(await page.locator("#table").evaluate(e => e.classList.contains("combat"))) && !(await page.locator("#combattag").isVisible()),
  "outside combat the table is not marked as in combat");
send({ t: "state", state: makeState({ phase: "Combat, declare attackers", phaseId: "COMBAT_DECLARE_ATTACKERS" }) });
await settle(300);
check(await page.locator("#table").evaluate(e => e.classList.contains("combat")) && await page.locator("#combattag").isVisible()
  && await count("#phases .ph.combat-step") === 5, "in a combat step the table is marked as in combat, with a Combat tag");
await page.screenshot({ path: path.join(here, "out/ui-combat.png") });
send({ t: "state", state: makeState() });
await settle(300);
check(await count('#half-opp .handbacks .card.back') === 5, "the opponent's hand is shown as card backs");
check((await page.locator('#half-me .pbar .pcounter.energy[data-counter="Energy"]').textContent()).includes("3")
  && await count('#half-opp .pcounter') === 0, "a player's energy is shown in their bar, and a player without counters shows none");
const centered = sel => page.locator(sel).evaluate(row => {
  const r = row.getBoundingClientRect();
  const boxes = [...row.children].map(k => k.getBoundingClientRect());
  const left = Math.min(...boxes.map(b => b.left)), right = Math.max(...boxes.map(b => b.right));
  return Math.abs((left - r.left) - (r.right - right)) <= 2;
});
check(await centered('#half-me [data-row="back"]'), "lands and other permanents are centered in their row");
check(await centered('#half-opp [data-row="back"]'), "a lone land is centered too");

// identical permanents are stacked like lands; a stack splits when its copies differ
const groupsIn = row => page.locator('#half-me [data-row="' + row + '"]').evaluate(r => [...r.children]
  .filter(k => k.matches(".card, .landstack, .attach-group"))
  .map(k => [...(k.matches(".card") ? [k] : k.querySelectorAll(":scope > .card"))].map(c => +c.dataset.id).sort((a, b) => a - b)));
const goblin = (id, extra = {}) => creature(id, "Goblin", 1, 1, { token: true, ...extra });
const stacking = makeState();
stacking.players[0].battlefield = [
  goblin(201), goblin(202), goblin(204, { sick: true }),
  goblin(205, { counters: { "+1/+1": 1 } }), goblin(206, { counters: { "+1/+1": 1 } }),
  goblin(207, { attacking: "Player 2" }), goblin(208, { attacking: "Player 2" }), goblin(209, { attacking: "Player 2", blockedBy: ["Hill Giant"] }),
  goblin(210, { power: 3 }), goblin(211, { fx: "abc" }), goblin(212, { damage: 1 }), goblin(213, { tapped: true }),
  goblin(215, { counters: { "+1/+1": 1, Flying: 1 } }), goblin(216, { counters: { Flying: 1, "+1/+1": 1 } }),
  card(301, "Treasure", "Artifact - Treasure", { token: true }), card(302, "Treasure", "Artifact - Treasure", { token: true }),
  card(303, "Treasure", "Artifact - Treasure", { token: true, tapped: true }), card(304, "Clue", "Artifact - Clue", { token: true })];
send({ t: "state", state: stacking });
await settle(300);
check(JSON.stringify(await groupsIn("creatures")) === JSON.stringify([[201, 202, 213], [204], [205, 206], [207, 208], [209], [210], [211], [212], [215, 216]]),
  "identical creatures are stacked, tapped with untapped; a stack splits on summoning sickness, counters, attacking or blocking differently, power and what a card has been given: "
  + JSON.stringify(await groupsIn("creatures")));
check(JSON.stringify(await groupsIn("back")) === JSON.stringify([[301, 302, 303], [304]]), "identical artifacts are stacked too: " + JSON.stringify(await groupsIn("back")));
check(await count('#half-me [data-row="creatures"] .landstack') === 4 && await count('#half-me [data-row="back"] .landstack') === 1, "stacks use the land stack layout");
check(await page.locator('#half-me [data-row="creatures"] .landstack').evaluateAll(sts => sts.every(st => [...st.querySelectorAll(".badge.pt")].filter(b => b.offsetParent !== null).length === 1)),
  "only the top copy of a stack shows its power and toughness");
await page.mouse.move(5, 5);
await page.screenshot({ path: path.join(here, "out/ui-stacked-permanents.png") });
// something attached keeps its host out of the stack
const attachedState = makeState();
attachedState.players[0].battlefield = [goblin(201), goblin(202), goblin(203), card(310, "Bone Saw", "Artifact - Equipment", { attachedTo: 203 })];
send({ t: "state", state: attachedState });
await settle(300);
check(JSON.stringify(await groupsIn("creatures")) === JSON.stringify([[201, 202], [203, 310]]), "a creature with equipment attached is not stacked with its twins: " + JSON.stringify(await groupsIn("creatures")));
send({ t: "state", state: makeState() });
await settle(300);

// pictures
const mountainImg = await page.locator('#half-me .card[data-id="1"] img.art').evaluate(i => i.complete && i.naturalWidth > 0).catch(() => false);
check(mountainImg, "an official card shows its picture");
check(await count('#half-me .hand .card[data-id="22"] img') === 0 && (await page.locator('#half-me .hand .card[data-id="22"] .np-name').textContent()) === "Searing Touch"
  && await count('#half-me .hand .card[data-id="22"] .fr-text, #half-me .hand .card[data-id="22"] .frame') === 0,
  "a TBLD card without a picture is a plain placeholder with its name, not a drawn card");

// hover preview
await page.hover('#half-me .card[data-id="10"]');
check(await visible("#preview"), "hovering a card shows the large preview at once");
check((await page.locator("#preview .np-name").textContent()) === "Raging Goblin", "the preview shows the hovered card");
check((await page.locator("#preview .pv-info").textContent()).includes("Summoning sick"), "the preview lists the card's state");
await page.mouse.move(700, 495);
check(!(await visible("#preview")), "the preview hides when the pointer leaves the card");
// a card cast from the hand goes away under the pointer: its preview goes with it
const handCard = page.locator('#half-me .hand .card').first();
const castId = Number(await handCard.getAttribute("data-id"));
await handCard.hover();
check(await visible("#preview"), "hovering a card in the hand shows the preview");
const cast = makeState();
cast.players[0].hand = cast.players[0].hand.filter(c => c.id !== castId);
send({ t: "state", state: cast });
await settle(300);
check(!(await visible("#preview")), "the preview of a card that leaves the hand under the pointer goes away");
// a popup opening over a hovered card hides its preview
send({ t: "state", state: makeState() });
await settle(300);
await page.hover('#half-me .card[data-id="10"]');
call("message", ["A popup over the hovered card", "Note"]);
await settle(300);
check(!(await visible("#preview")), "a popup opening over a hovered card hides its preview");
await page.mouse.move(5, 5);
await page.locator("#dialog .popup .btn.primary").click();
await settle(300);

// an effect is shown as the art of the card that made it, and hovering it shows what it does
const withEffect = makeState();
withEffect.players[1].command = [...withEffect.players[1].command, card(65, "Searing Touch's Effect", "", { set: "TBLD", effect: true,
  img: "/pics/" + encodeURIComponent("TBLD Searing Touch.jpg"), text: "A player dealt damage this way can't gain life this turn." })];
send({ t: "state", state: withEffect });
await settle(400);
const fx = page.locator('#half-opp .command[data-zone="Effects"] .effect[data-name="Searing Touch\'s Effect"]');
check(await fx.count() === 1 && (await count('#half-opp .command[data-zone="Effects"] .card')) === 0, "an effect is shown as art, not as a card");
check((await fx.evaluate(e => getComputedStyle(e).backgroundImage)).includes("Searing%20Touch"), "the art comes from the card that made it");
const fxBox = await fx.boundingBox();
check(Math.abs(fxBox.width / fxBox.height - 631 / 462) < 0.05, "the effect has the art box's shape");
await fx.hover();
check(await visible("#preview .pv-art") && (await page.locator("#preview .pv-info").textContent()).includes("can't gain life"), "hovering an effect shows its art and what it does");
await page.screenshot({ path: path.join(here, "out/ui-effect.png") });
await page.mouse.move(700, 495);
send({ t: "state", state: makeState() });
await settle();

// known cards in the other player's hand: face up in their places among the backs, shown on hover; a card that has
// just become known turns over and glows, and redrawing the board doesn't restart that
check(await count("#half-opp .handbacks .card.back") === 5 && (await count("#half-opp .handbacks .card.known")) === 0,
  "an unknown hand is all card backs");
const ghoul = card(70, "Sightless Ghoul", "Creature - Zombie Soldier", { set: "TBLD", cost: "{3}{B}", colors: "B", power: 2, toughness: 2,
  img: "/pics/" + encodeURIComponent("TBLD Sightless Ghoul.jpg"), pos: 3 });
const withKnown = makeState();
withKnown.players[1].handKnown = [ghoul];
send({ t: "state", state: withKnown });
await settle(150);
const handOrder = await page.locator("#half-opp .handbacks .card").evaluateAll(cs => cs.map(c => c.classList.contains("known") ? c.dataset.id : "back"));
check(JSON.stringify(handOrder) === JSON.stringify(["back", "back", "back", "70", "back"]), "a known card is face up in its place in the hand " + JSON.stringify(handOrder));
const knownCard = page.locator('#half-opp .handbacks .card.known[data-id="70"]');
check(await knownCard.locator("img").count() === 1, "the known card shows its picture");
check(await knownCard.evaluate(c => c.classList.contains("revealing") && getComputedStyle(c).animationName.includes("reveal-turn")),
  "a card that has just become known is animated");
await page.screenshot({ path: path.join(here, "out/ui-known-hand-reveal.png"), clip: { x: 700, y: 0, width: 700, height: 220 } });
const delayBefore = await knownCard.evaluate(c => parseFloat(c.style.animationDelay));
await settle(300);
send({ t: "state", state: withKnown });
await settle(100);
check(await knownCard.evaluate(c => parseFloat(c.style.animationDelay)) <= delayBefore - 300,
  "redrawing the board continues the reveal animation instead of restarting it");
check((await knownCard.evaluate(c => getComputedStyle(c).animationIterationCount)) === "1, 1", "the card turns over once and glows once");
await settle(1700);
check(!(await knownCard.evaluate(c => c.classList.contains("revealing"))), "the reveal animation ends");
// the hand and the library sit at the right of the bar with their counts under them; a library top this player may see is face up
check((await page.locator("#half-opp .zones-right .zone-box .zone-count").allTextContents()).join() === "5,31", "the hand and library counts are under their zones");
check(await count("#half-opp .libpile .card.back") === 3 && await count("#half-opp .libpile .top-known") === 0, "a library is a stack of card backs");
const withTop = makeState();
withTop.players[1].libraryTop = card(71, "Sightless Ghoul", "Creature - Zombie Soldier", { set: "TBLD", cost: "{3}{B}", colors: "B", power: 2, toughness: 2,
  img: "/pics/" + encodeURIComponent("TBLD Sightless Ghoul.jpg") });
send({ t: "state", state: withTop });
await settle(150);
check(await count("#half-opp .libpile .top-known img") === 1 && await count("#half-opp .libpile .card.back") === 2, "a known top card of the library is face up on the stack");
await page.screenshot({ path: path.join(here, "out/ui-library-top.png"), clip: { x: 0, y: 0, width: 1400, height: 120 } });
send({ t: "state", state: withKnown });
await settle(150);
await knownCard.hover();
check(await visible("#preview") && (await page.locator("#preview img").count()) === 1, "hovering a known card in the other hand shows it large");
// in a small window the preview shrinks so it never covers the card pointed at
await page.setViewportSize({ width: 640, height: 700 });
await settle(200);
await knownCard.hover();
await settle(100);
const overlap = await page.evaluate(() => {
  const a = document.getElementById("preview").getBoundingClientRect(), b = document.querySelector("#half-opp .handbacks .card.known").getBoundingClientRect();
  return !(a.right <= b.left || a.left >= b.right || a.bottom <= b.top || a.top >= b.bottom);
});
check(!overlap, "the preview doesn't cover the card pointed at in a small window");
await page.setViewportSize({ width: 1400, height: 1000 });
await settle(200);
await knownCard.hover();
await page.screenshot({ path: path.join(here, "out/ui-known-hand.png") });
await page.mouse.move(700, 495);
await knownCard.click();
await settle();
check(!received.some(m => m.t === "act" && m.id === 70), "clicking a known card in the other hand does nothing");
send({ t: "state", state: makeState() });
await settle();
check(await count("#half-opp .handbacks .card.known") === 0, "a card that is no longer known turns back over");

// a card in this player's own hand that the other player knows has a small eye at its top, and says so on hover
check(await count("#half-me .hand .seen-eye") === 0, "no eye on cards the other player doesn't know");
const ownKnown = makeState();
ownKnown.players[0].hand = ownKnown.players[0].hand.map(c => c.id === 21 ? { ...c, known: true } : c);
send({ t: "state", state: ownKnown });
await settle();
check(await count("#half-me .hand .seen-eye") === 1 && (await count('#half-me .hand .card[data-id="21"] .seen-eye')) === 1,
  "a card the other player knows has an eye");
const eyeBox = await page.locator('#half-me .hand .card[data-id="21"] .seen-eye').boundingBox();
const eyeCard = await page.locator('#half-me .hand .card[data-id="21"]').boundingBox();
check(eyeBox.y - eyeCard.y < 8 && Math.abs(eyeBox.x + eyeBox.width / 2 - (eyeCard.x + eyeCard.width / 2)) < 2 && eyeBox.width < eyeCard.width / 2,
  "the eye is small, at the top middle of the card");
await page.hover('#half-me .hand .card[data-id="21"]');
check((await page.locator("#preview .pv-info").textContent()).includes("Your opponent knows this card"), "hovering it says the other player knows it");
await page.screenshot({ path: path.join(here, "out/ui-own-known.png"), clip: { x: 300, y: 780, width: 800, height: 220 } });
await page.mouse.move(700, 495);
send({ t: "state", state: makeState() });
await settle();

// stack
check(await count("#stack .stack-item.spell .card") === 1, "a spell on the stack is shown as a card");
check(await count("#stack .stack-item.ability") === 1 && (await page.locator("#stack .stack-item.ability .si-kind").textContent()).startsWith("Triggered ability"),
  "an ability on the stack has its own look");
const spellH = (await page.locator("#stack .stack-item.spell .card").boundingBox()).height;
const abilityH = (await page.locator("#stack .stack-item.ability .card").boundingBox()).height;
check(spellH > abilityH * 1.5, "spells are shown larger than abilities");
check((await page.locator("#stack .stack-item.spell .si-targets").textContent()).includes("Gray Ogre"), "a stack item lists its targets");
// the stack zone is lit up whenever something is on the stack
check(await page.locator("#stack-panel").evaluate(e => e.classList.contains("lit") && getComputedStyle(e).backgroundImage.includes("gradient")), "the stack zone is lit up while it holds something");
send({ t: "state", state: makeState({ stack: [] }) });
await settle();
check(!(await page.locator("#stack-panel").evaluate(e => e.classList.contains("lit"))), "and not while it is empty");
send({ t: "state", state: makeState() });
await settle();

// "Always yield" on a triggered ability: shown on the trigger only, sent with its key, shown at once, listed in the settings
const goblinKey = "Battlefield: Raging Goblin (10): When it attacks, it deals 1 damage.";
const withKey = (on, yields = []) => { const st = makeState({ alwaysYields: yields }); Object.assign(st.stack[1], { yieldKey: goblinKey, alwaysYield: on }); return st; };
send({ t: "state", state: withKey(false) });
await settle();
check(await count("#stack .stack-item .ayield") === 1 && (await count('#stack .stack-item[data-stack="101"] .ayield')) === 1, "only the triggered ability offers Always yield");
check(await page.locator("#yields").isDisabled(), "Cancel always yields is off while no ability is yielded to");
// an activated ability offers it too (Brett, 2026-11-28), a spell does not
const withActivated = withKey(false);
withActivated.stack.push({ id: 102, text: "Flamekin Brawler gets +1/+0 this turn.", ability: true, trigger: false, controller: 1, source: ref(creature(14, "Flamekin Brawler", 0, 2)),
  yieldKey: "Flamekin Brawler: Flamekin Brawler gets +1/+0 this turn.", alwaysYield: false });
send({ t: "state", state: withActivated });
await settle();
check(await count('#stack .stack-item[data-stack="102"] .ayield') === 1 && await count("#stack .stack-item.spell .ayield") === 0, "an activated ability offers Always yield too, a spell does not");
send({ t: "state", state: withKey(false) });
await settle();
let ny = received.length;
await page.click('#stack .stack-item[data-stack="101"] .ayield');
check(!!(await waitFor(() => received.slice(ny).find(m => m.t === "act" && m.m === "alwaysYield" && m.key === goblinKey && m.on === true), "always yield on")),
  "Always yield tells the game, with the ability's key");
check(!received.slice(ny).some(m => m.t === "act" && m.m === "stack"), "clicking Always yield does not select the stack item");
check(await count('#stack .stack-item[data-stack="101"] .ayield.on') === 1, "Always yield shows as on at once");
check(!(await page.locator("#yields").isDisabled()), "Cancel always yields can be used at once");
await page.screenshot({ path: path.join(here, "out/ui-always-yield.png") });
send({ t: "state", state: withKey(true, [{ key: goblinKey, name: "Raging Goblin", text: "When it attacks, it deals 1 damage." }]) });
await settle();
ny = received.length;
await page.click("#yields");
check(!!(await waitFor(() => received.slice(ny).find(m => m.t === "act" && m.m === "alwaysYield" && m.key === goblinKey && m.on === false), "always yield off")),
  "the list switches Always yield off");
check(await page.locator("#yields").isDisabled() && (await count('#stack .stack-item[data-stack="101"] .ayield.on')) === 0, "switched off, the button is off and the stack shows it off");
send({ t: "state", state: makeState() });
await settle();

// the stack takes the sidebar below the decision panel and scrolls; the log is a popup
const box = sel => page.locator(sel).evaluate(e => ({ h: e.clientHeight, sh: e.scrollHeight, top: e.getBoundingClientRect().top }));
const stackArea = await box("#stack");
check(await count("#side #log") === 0, "the log is not in the sidebar");
const bigStack = makeState();
bigStack.stack = Array.from({ length: 6 }, (_, k) => bigStack.stack.map(s => ({ ...s, id: s.id + 10 * k }))).flat();
send({ t: "state", state: bigStack });
await settle();
const bigArea = await box("#stack");
check(bigArea.h === stackArea.h && bigArea.sh > bigArea.h, "a growing stack keeps its area and scrolls");
const longLog = makeState({ log: Array.from({ length: 30 }, (_, i) => "Log line " + (i + 1)) });
send({ t: "state", state: longLog });
await settle();
await page.click("#log-open");
await settle();
check(await visible("#viewer #log") && (await page.locator("#viewer .p-title").textContent()) === "Game log", "the Game log button opens the log as a popup");
check((await page.locator("#log").evaluate(e => getComputedStyle(e).userSelect)) === "text" && (await page.locator("#log div").first().evaluate(e => getComputedStyle(e).userSelect)) === "text",
  "the game log can be selected and copied");
check(await count("#viewer #log div") === 30, "the popup shows the log");
check(await page.locator("#log").evaluate(e => e.scrollTop + e.clientHeight >= e.scrollHeight - 4), "the log opens at the newest line");
send({ t: "state", state: makeState({ log: [...longLog.log, "Log line 31"] }) });
await settle();
check((await page.locator("#log div").last().textContent()) === "Log line 31", "the open log follows the game");
await page.screenshot({ path: path.join(here, "out/ui-log.png") });
await page.click('#viewer button:text-is("Close")');
check(!(await visible("#viewer")), "the log popup closes");
send({ t: "state", state: makeState() });
await settle();

// lines from stack items to their targets, numbered at both ends
const ringAt = end => page.locator(`#arrows circle[data-end="${end}"]`).first().evaluate(c => ({ x: +c.getAttribute("cx"), y: +c.getAttribute("cy") }));
check(await count("#arrows path:not(.block)") === 1, "a stack item with a target has a line to it (and one without has none)");
const ogreBox = await page.locator('#half-me .card[data-id="12"]').boundingBox();
const toCard = await ringAt("target");
check(toCard.x >= ogreBox.x && toCard.x <= ogreBox.x + ogreBox.width && Math.abs(toCard.y - ogreBox.y) < 20, "the line ends at the targeted card");
const shockItem = await page.locator('#stack .stack-item[data-stack="100"]').boundingBox();
const fromItem = await ringAt("stack");
check(Math.abs(fromItem.x - shockItem.x) < 12 && fromItem.y >= shockItem.y && fromItem.y <= shockItem.y + shockItem.height, "the line starts at the stack item");
check((await page.locator("#arrows text").allTextContents()).every(t => t === "1") && (await count("#arrows text")) === 2, "both ends carry the item's number");
await page.screenshot({ path: path.join(here, "out/ui-target-lines.png") });
const atPlayer = makeState();
atPlayer.stack = [{ ...atPlayer.stack[1] }, { ...atPlayer.stack[0], targets: ["Player 2"], targetCards: [], targetPlayers: [2] }];
send({ t: "state", state: atPlayer });
await settle();
const who = await page.locator('.who[data-player-name="2"]').boundingBox();
const toPlayer = await ringAt("target");
check(toPlayer.x >= who.x && toPlayer.x <= who.x + who.width && toPlayer.y >= who.y && toPlayer.y <= who.y + who.height, "a line to a player ends at their name");
check((await page.locator("#arrows text").first().textContent()) === "2", "the number is the item's place on the stack");
send({ t: "state", state: makeState({ stack: [] }) });
await settle();
check(await count("#arrows path:not(.block)") === 0, "the lines go when the stack is empty");
// a line joins each blocker to the attacker it blocks, from facing edge to facing edge
check(await count('#arrows path.block[data-blocker="41"][data-attacker="12"]') === 1 && (await count("#arrows path.block")) === 1, "a line joins the blocker to its attacker");
const blockEnds = await page.locator("#arrows circle.block").evaluateAll(cs => cs.map(c => ({ x: +c.getAttribute("cx"), y: +c.getAttribute("cy") })));
const giantBox = await page.locator('#half-opp .card[data-id="41"]').boundingBox();
const ogreBox2 = await page.locator('#half-me .card[data-id="12"]').boundingBox();
check(blockEnds.length === 2 && Math.abs(blockEnds[0].y - (giantBox.y + giantBox.height)) < 2 && Math.abs(blockEnds[1].y - ogreBox2.y) < 2,
  "the block line runs from the blocker's bottom edge to the attacker's top edge");
await page.screenshot({ path: path.join(here, "out/ui-block-lines.png") });
const noCombat = makeState({ stack: [] });
delete noCombat.players[1].battlefield[1].blockingIds;
send({ t: "state", state: noCombat });
await settle();
check(await count("#arrows path.block") === 0, "no block line without a block");
send({ t: "state", state: makeState() });
await settle();

// zone viewer
await page.click('#half-me .pile[data-zone="Graveyard"]');
check(await visible("#viewer") && (await count('#viewer .card[data-name="Lava Axe"]')) === 1, "clicking the graveyard shows its cards");
await page.click('#viewer button:text-is("Close")');
check(!(await visible("#viewer")), "the zone viewer closes");

// a prompt that offers cards in a graveyard opens it by itself and keeps it open while the choices are clicked
const axe = card(30, "Lava Axe", "Sorcery", { cost: "{4}{R}", colors: "R" }), giant = card(31, "Hill Giant", "Creature - Giant", { power: 3, toughness: 3, colors: "R" });
const gyState = makeState();
gyState.players[0].graveyard = [axe, giant];
const offer = (chosen = []) => ({ cards: [30, 31], min: 0, max: 2, targets: [], chosen: chosen.map(c => ref(c)), actionable: [] });
send({ t: "state", state: gyState });
call("showPromptMessage", [{ player: 1 }, "Choose up to two target creature cards in your graveyard.", null]);
call("updateButtons", [{ player: 1 }, "OK", "Cancel", true, true, false]);
selectionMsg(offer());
await settle();
check(await visible("#viewer") && await count("#viewer .card") === 2 && await page.locator("#viewer").evaluate(e => e.classList.contains("auto")),
  "a prompt that offers graveyard cards opens the graveyard by itself");
check(await count("#viewer .card.selectable") === 2, "the cards it offers are marked");
await page.click('#viewer .card[data-id="30"]');
check(!!(await waitFor(() => received.find(m => m.t === "act" && m.m === "card" && m.id === 30), "a click on a graveyard card")), "a click on a graveyard card is sent");
selectionMsg(offer([axe]));
await settle();
check(await visible("#viewer") && await count("#viewer .card.chosen") === 1, "the graveyard stays open after a choice, showing it");
await page.click('#viewer .card[data-id="31"]');
selectionMsg(offer([axe, giant]));
await settle();
check(await visible("#viewer") && await count("#viewer .card.chosen") === 2, "and after the second choice");
await page.screenshot({ path: path.join(here, "out/ui-graveyard-choice.png") });
// the decision panel is not covered: OK confirms, and the graveyard closes with the prompt
let okReachable = true;
await page.locator("#decision button.dbtn.primary").click({ trial: true, timeout: 2000 }).catch(() => { okReachable = false; });
check(okReachable, "OK can be pressed while the graveyard is open (nothing covers it)");
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [] });
await settle();
check(!(await visible("#viewer")), "the graveyard closes when the prompt is confirmed");
// closing it by hand keeps it closed for that prompt, but not for the next one
selectionMsg(offer());
await settle();
check(await visible("#viewer"), "the next prompt opens it again");
await page.click('#viewer button:text-is("Close")');
selectionMsg(offer([axe]));
await settle();
check(!(await visible("#viewer")), "closed by hand, it stays closed while the prompt goes on");
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [] });
await settle();
selectionMsg(offer());
await settle();
check(await visible("#viewer"), "and opens again for a new prompt");
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [] });
// a card you could cast from the graveyard (not a choice) doesn't open it
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [30] });
await settle();
check(!(await visible("#viewer")), "a castable graveyard card doesn't open the graveyard");
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [] });
send({ t: "state", state: makeState() });
await settle();

// exiled cards that come back or can still be used are marked in the exile zone, with the label on hover; a foretold card shows its real face
const reboundCard = card(120, "Artful Maneuver", "Flash Sorcery", { cost: "{W}", colors: "W", set: "TBLD", img: undefined,
  exileMarks: [{ kind: "delayed", label: "At the beginning of your next upkeep, you may cast Artful Maneuver without paying its mana cost." }] });
const suspendedCard = card(121, "Rift Bolt", "Sorcery", { cost: "{2}{R}", colors: "R", counters: { Time: 2 }, exileMarks: [{ kind: "suspended", label: "Suspended with 2 time counter(s)" }] });
const foretoldCard = card(122, "Face-down card", "", { img: "/pics/" + encodeURIComponent("TBLD Player One.jpg"), faceDown: true,
  exileMarks: [{ kind: "foretold", label: "Foretold: you may cast it for its foretell cost on a later turn" }],
  peek: { name: "Augury Raven", type: "Creature - Bird", cost: "{3}{U}", colors: "U", img: img("Augury Raven") } });
const withExile = makeState();
withExile.players[0].exile = [reboundCard, suspendedCard, foretoldCard, card(123, "Gone", "Sorcery")];
send({ t: "state", state: withExile });
await settle();
await page.click('#half-me .pile[data-zone="Exile"]');
check(await count('#viewer .kws .cnt-chip[data-mark="delayed"]') === 1 && await count('#viewer .kws .cnt-chip[data-mark="suspended"]') === 1
  && await count('#viewer .kws .cnt-chip[data-mark="foretold"]') === 1, "exiled cards that come back or can still be used have a chip");
check(await count('#viewer .card[data-id="123"] .cnt-chip') === 0, "a card that is just gone has none");
check((await page.locator('#viewer .cnt-chip[data-mark="delayed"]').getAttribute("data-label")).includes("next upkeep"), "the chip's label says what will happen");
check(await count('#viewer .card[data-id="121"] .cnt-chip[data-counter="Time"]') === 1, "a suspended card shows its time counters");
await page.hover('#viewer .card[data-id="120"]');
check((await page.locator("#preview .pv-info").textContent()).includes("next upkeep"), "hovering an exiled card lists what will happen to it");
await page.hover('#viewer .card[data-id="122"]');
check(await visible("#preview") && (await page.locator("#preview img").first().getAttribute("src")).includes("Augury"), "hovering a foretold card of yours shows the card, not the foretell token");
await page.mouse.move(5, 5);
await page.click('#viewer button:text-is("Close")');
// the other player's foretold card: face down, marked as foretold, and nothing to see on hover
const theirs = makeState();
theirs.players[1].exile = [{ id: 140, hidden: true, exileMarks: [{ kind: "foretold", label: "Foretold: its owner may cast it for its foretell cost on a later turn" }] }];
send({ t: "state", state: theirs });
await settle();
await page.click('#half-opp .pile[data-zone="Exile"]');
check(await count('#viewer .card[data-id="140"].back') === 1 && await count('#viewer .card[data-id="140"] .cnt-chip[data-mark="foretold"]') === 1,
  "the opponent's foretold card is face down and says it is foretold");
await page.hover('#viewer .card[data-id="140"]');
check(!(await visible("#preview")), "hovering it shows nothing of the card");
await page.mouse.move(5, 5);
await page.click('#viewer button:text-is("Close")');
send({ t: "state", state: makeState() });
await settle();

// casting or playing a card from the exile zone (or a graveyard) closes the window; it is a play (actionable), not a choice
const castable = card(130, "Foretold Thing", "Sorcery", { cost: "{1}{U}", colors: "U" });
const exileCast = makeState();
exileCast.players[0].exile = [castable, card(131, "Gone", "Sorcery")];
send({ t: "state", state: exileCast });
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [130] });
await settle();
await page.click('#half-me .pile[data-zone="Exile"]');
check(await visible("#viewer") && await count("#viewer .card.selectable") === 1, "the exile window marks the card that can be cast");
const beforeCast = received.length;
await page.click('#viewer .card[data-id="130"]');
check(!!(await waitFor(() => received.slice(beforeCast).find(m => m.t === "act" && m.m === "card" && m.id === 130), "a cast from exile")), "clicking it casts it");
check(!(await visible("#viewer")), "and the exile window closes");
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [] });
send({ t: "state", state: makeState() });
await settle();

// cards exiled with a permanent (Lazav's) are shown small behind it, each in full on hover; one exiled with something that is gone isn't
const withExile2 = makeState();
withExile2.players[0].battlefield.push(creature(14, "Lazav, Wearer of Faces", 1, 3, { type: "Legendary Creature - Shapeshifter", cost: "{U}{B}", colors: "UB" }));
withExile2.players[1].exile = [
  card(150, "Woolly Thoctar", "Creature - Beast", { cost: "{R}{G}{W}", exiledWith: 14, exileMarks: [{ kind: "exiledwith", label: "Exiled with Lazav, Wearer of Faces" }] }),
  card(151, "Giant Growth", "Instant", { cost: "{G}", exiledWith: 14, exileMarks: [{ kind: "exiledwith", label: "Exiled with Lazav, Wearer of Faces" }] }),
];
withExile2.players[0].exile = [card(152, "Gone", "Sorcery", { exiledWith: 999 })];
send({ t: "state", state: withExile2 });
await settle();
check(await count('#half-me .card[data-id="14"] .exiled-with .card') === 2, "the cards exiled with Lazav are stacked behind him");
check(await count('.exiled-with') === 1, "a card exiled with something that isn't on the battlefield isn't shown anywhere");
const lazavBox = await page.locator('#half-me .card[data-id="14"]').boundingBox();
const miniBox = await page.locator('#half-me .card[data-id="14"] .exiled-with .card').first().boundingBox();
check(miniBox.height < lazavBox.height * 0.6 && miniBox.height > lazavBox.height * 0.3, "they are small (" + Math.round(miniBox.height) + " against " + Math.round(lazavBox.height) + ")");
check(miniBox.x + miniBox.width > lazavBox.x + lazavBox.width + 4, "and peek out at his side");
check(await page.evaluate(() => {
  const r = document.querySelector('#half-me .card[data-id="14"] .exiled-with .card:last-child').getBoundingClientRect();
  const x = r.right - 3, y = r.top + r.height / 2, at = document.elementFromPoint(x, y);
  return !!at && !!at.closest('.exiled-with');
}), "the small cards can be pointed at, not covered by his neighbours");
// the first small card is partly covered by the next, so the pointer goes to its visible edge
const firstMini = await page.locator('#half-me .card[data-id="14"] .exiled-with .card[data-id="150"]').boundingBox();
await page.hover('#half-me .card[data-id="14"] .exiled-with .card[data-id="150"]', { position: { x: lazavBox.x + lazavBox.width - firstMini.x + 6, y: 20 } });
check(await visible("#preview") && (await page.locator("#preview img").first().getAttribute("src")).includes("Woolly"), "hovering a small card shows it in full");
check((await page.locator("#preview .pv-info").textContent()).includes("Exiled with Lazav"), "and says what it was exiled with");
await page.hover('#half-me .card[data-id="14"] .face');
check(await visible("#preview") && (await page.locator("#preview img").first().getAttribute("src")).includes("Lazav"), "moving back onto Lazav shows Lazav again");
// they stay upright when Lazav taps, and the tapped permanent is still the only one turned
const tappedLazav = makeState();
tappedLazav.players[0].battlefield.push(creature(14, "Lazav, Wearer of Faces", 1, 3, { type: "Legendary Creature - Shapeshifter", tapped: true, clone: "Woolly Thoctar" }));
tappedLazav.players[1].exile = withExile2.players[1].exile;
send({ t: "state", state: tappedLazav });
await settle();
check(await page.locator('#half-me .card[data-id="14"] > .face').evaluate(e => getComputedStyle(e).transform !== "none"), "a tapped Lazav is turned");
check(await page.locator('#half-me .card[data-id="14"] .exiled-with .card .face').evaluateAll(es => es.length === 2 && es.every(e => getComputedStyle(e).transform === "none")),
  "the cards exiled with him stay upright");
const tapBox = await page.locator('#half-me .card[data-id="14"] .exiled-with .card').first().boundingBox();
check(tapBox.height > tapBox.width, "they are taller than wide (" + Math.round(tapBox.width) + " x " + Math.round(tapBox.height) + ")");
// a permanent that is a copy of another card is marked a clone, with what it copies on hover and in its preview
check(await count('#half-me .card[data-id="14"] .cnt-chip[data-mark="clone"]') === 1, "a permanent that is a copy has a clone chip");
check((await page.locator('#half-me .card[data-id="14"] .cnt-chip[data-mark="clone"]').getAttribute("data-label")) === "Copy of Woolly Thoctar", "its label says what it copies");
await page.hover('#half-me .card[data-id="14"] > .face');
check((await page.locator("#preview .pv-info").textContent()).includes("Copy of Woolly Thoctar"), "and so does its preview");
await page.mouse.move(5, 5);
check(await count('#half-me .card[data-id="10"] .cnt-chip[data-mark="clone"]') === 0, "another permanent has none");
send({ t: "state", state: withExile2 });
await settle();
await page.screenshot({ path: path.join(here, "out/ui-lazav.png") });
await page.mouse.move(5, 5);
send({ t: "state", state: makeState() });
await settle();
check(await count('.exiled-with') === 0, "the stack goes when the cards leave exile");

// in a crowded row the next creature never covers the small cards held by a permanent (Emrakul with its attached cards, 2026-12-15)
const crowd = makeState();
for (let i = 0; i < 9; i++) crowd.players[0].battlefield.push(creature(200 + i, "Myr " + i, 1, 1, { type: "Artifact Creature - Myr" }));
crowd.players[0].battlefield.splice(3, 0, creature(14, "Emrakul, Unfathomable", 24, 37, { type: "Legendary Creature - Eldrazi" }));
crowd.players[1].exile = [150, 151, 152].map(i => card(i, "Held " + i, "Sorcery", { exiledWith: 14 }));
send({ t: "state", state: crowd });
await settle(400);
check(await page.evaluate(() => {
  const minis = [...document.querySelectorAll('#half-me .card[data-id="14"] .exiled-with .card')];
  return minis.length === 3 && minis.every(m => {
    const r = m.getBoundingClientRect();
    const at = document.elementFromPoint(r.right - 3, r.top + r.height / 2);
    return !!at && !!at.closest('.exiled-with');
  });
}), "in a crowded row no neighbour covers the small cards");
await page.screenshot({ path: path.join(here, "out/ui-crowd-held.png") });
send({ t: "state", state: makeState() });
await settle();

// a question about a choice names the card and ability it comes from, and an optional one words the button that chooses nothing
const lazavChoice = [card(150, "Woolly Thoctar", "Creature - Beast", { cost: "{R}{G}{W}" }), card(151, "Hill Giant", "Creature - Giant", { cost: "{3}{R}" })];
send({ t: "call", m: "chooseSingleEntityForEffect", rid: 80, a: ["Choose a creature card for Lazav Wearer of Faces to become a copy of", lazavChoice.map(ref), null, true],
  source: { name: "Lazav Wearer of Faces", kind: "Triggered ability", text: "Whenever you sacrifice a Clue, this turn, you may have Lazav become a copy of a creature card exiled by it." },
  decline: "Don't copy" });
await settle();
check((await page.locator("#dialog .p-from").textContent()).includes("Lazav Wearer of Faces") && (await page.locator("#dialog .p-from").textContent()).toLowerCase().includes("triggered ability"),
  "the question names the card and kind of ability it comes from");
check((await page.locator("#dialog .p-title").textContent()).includes("become a copy of") && (await page.locator("#dialog .p-about").textContent()).includes("exiled by it"),
  "and says what the choice is for and what the ability does");
check(await count('#dialog button:text-is("Don\'t copy")') === 1 && await count('#dialog button:text-is("Cancel")') === 0, "declining says \"Don't copy\", not \"Cancel\"");
await page.screenshot({ path: path.join(here, "out/ui-choice-source.png") });
const beforeDecline = received.length;
await page.click('#dialog button:text-is("Don\'t copy")');
check(!!(await waitFor(() => received.slice(beforeDecline).find(m => m.t === "reply" && m.rid === 80 && m.v === null), "the decline")), "it chooses nothing");
send({ t: "call", m: "chooseSingleEntityForEffect", rid: 81, a: ["Choose a card", lazavChoice.map(ref), null, true] });
await settle();
check(await count("#dialog .p-from") === 0 && await count('#dialog button:text-is("Choose none")') === 1, "a question with no source has no label, and Choose none");
await page.click('#dialog button:text-is("Choose none")');
await settle();

// a hand card with several uses: its name, then each use by name and cost, without the card's picture
send({ t: "call", m: "getAbilityToPlay", rid: 82, brief: true, a: [ref(lazavChoice[0]), [{ sa: 1, text: "Cast {R}" }, { sa: 2, text: "Cycling {2}" }], null] });
await settle();
check(await page.locator("#dialog .popup img:visible").count() === 0 && (await page.locator("#dialog .p-title").textContent()) === lazavChoice[0].name, "a hand card's menu is its name, without its picture");
const beforeUse = received.length;
await page.locator("#dialog .opt").nth(1).click();
check(!!(await waitFor(() => received.slice(beforeUse).find(m => m.t === "reply" && m.rid === 82 && m.v === 1), "the use")), "and a click uses it");
await settle();

// the decision panel: the instruction, apart from what the ability says (small and muted, below the buttons); an optional target has Decline
const essence = creature(10, "Essence Capture", 0, 0, { type: "Sorcery", cost: "{1}{U}{U}" });
send({ t: "call", m: "showPromptMessage", a: [{ player: 1 }, "Select target creature you control", ref(essence)],
  about: "Counter target creature spell. Put a +1/+1 counter on up to one target creature you control." });
send({ t: "call", m: "updateButtons", a: [{ player: 1 }, "Decline", "Cancel", true, true, true], reset: false });
await settle();
check((await page.locator("#prompt").textContent()) === "Select target creature you control", "the prompt is just the instruction");
check(!(await page.locator("#prompt").textContent()).includes("Parent Targeted") && !(await page.locator("#prompt").textContent()).includes("Counter target"), "with no engine text and no ability text");
check((await page.locator("#about").textContent()).includes("Put a +1/+1 counter on up to one target creature you control"), "the ability's text is in its own zone");
check(await page.evaluate(() => {
  const about = document.getElementById("about"), prompt = document.getElementById("prompt"), buttons = document.getElementById("buttons");
  return parseFloat(getComputedStyle(about).fontSize) < parseFloat(getComputedStyle(prompt).fontSize)
    && !!(buttons.compareDocumentPosition(about) & Node.DOCUMENT_POSITION_FOLLOWING) && !about.closest(".dbody");
}), "which is smaller, muted and below the buttons");
check((await page.locator("#dsource").textContent()) === "Essence Capture", "the card it is for is named above the instruction");
check(JSON.stringify(await page.locator("#buttons button").allTextContents()) === '["Decline","Reset","Cancel"]' && await count('#buttons button.primary:text-is("Decline")') === 1,
  "an optional target has Decline as the main button, then Reset");
check(await page.locator('#buttons button:text-is("Reset")').isDisabled(), "Reset is greyed out until something is chosen");
await page.screenshot({ path: path.join(here, "out/ui-decision.png") });
// a coin flip or die roll plays in the decision panel's place; what was sent after it shows once it has ended, with no click
send({ t: "chance", rolls: [{ kind: "coin", result: "heads" }] });
send({ t: "call", m: "showPromptMessage", a: [{ player: 1 }, "After the flip", null] });
await settle(300);
check(await page.locator("#chance canvas").isVisible() && !(await page.locator("#decision").innerText()).includes("After the flip"), "a coin flip replaces the decision panel's contents");
await settle(1700);
check(await count("#chance canvas") === 0 && (await page.locator("#prompt").textContent()) === "After the flip", "and the game goes on by itself");
call("updateButtons", [{ player: 1 }, "", "", false, false, false]);
send({ t: "call", m: "awaitNextInput", a: [] });
await settle(400);
check((await page.locator("#about").textContent()) === "", "nothing of it is left once the prompt has gone");
call("showPromptMessage", [{ player: 1 }, "", null]);

// emblems: each player's starting emblem is shown at the end of the battlefield's back row, with its
// picture; this player's can be used
check(await count('#half-me [data-row="back"] [data-zone="Command"] .card[data-name="Player One"]') === 1, "this player's emblem is in the back row");
check(await count('#half-opp [data-row="back"] [data-zone="Command"] .card[data-name="Player Two"]') === 1, "the opponent's emblem is in their back row");
check(await page.locator('#half-me [data-row="back"] > *').last().evaluate(e => e.dataset.zone === "Command"), "the emblem comes after the other permanents");
const emblemH = (await page.locator('#half-me [data-zone="Command"] .card').boundingBox()).height;
const saw = (await page.locator('#half-me .card[data-id="11"]').boundingBox()).height;
check(Math.abs(emblemH - saw) <= 1, "the emblem is as large as a permanent");
check(await count('#half-me .pbar [data-zone="Command"]') === 0, "the emblem is not also in the player bar");
const emblemImg = await page.locator('#half-me [data-zone="Command"] .card img.art').evaluate(i => i.complete && i.naturalWidth > 100).catch(() => false);
check(emblemImg, "an emblem shows its picture");
await page.hover('#half-me [data-zone="Command"] .card[data-id="60"]');
check(await visible("#preview") && (await count("#preview img.art")) === 1, "hovering an emblem shows it large");
await page.mouse.move(700, 495);
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [60] });
await settle();
check(await count('#half-me [data-zone="Command"] .card[data-id="60"].selectable') === 1, "a usable emblem is highlighted");
await page.click('#half-me [data-zone="Command"] .card[data-id="60"]');
check(!!(await waitFor(() => received.find(m => m.t === "act" && m.m === "card" && m.id === 60), "an emblem click")), "clicking this player's emblem uses it");
await page.click('#half-opp [data-zone="Command"] .card[data-id="61"]');
await settle();
check(!received.find(m => m.t === "act" && m.m === "card" && m.id === 61), "clicking the opponent's emblem does nothing");
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [] });
await page.screenshot({ path: path.join(here, "out/ui-emblems.png") });

// targeting a player
selectionMsg({ cards: [], min: 0, max: 0, targets: [{ player: 2, name: "Player 2" }], chosen: [], actionable: [20] });
await settle();
check(await count("#half-opp .who.targetable") === 1, "a player that can be targeted is highlighted");
check(await count('#half-me .hand .card[data-id="20"].selectable') === 1, "a playable card is highlighted");
await page.click('[data-player-name="2"]');
check(!!(await waitFor(() => received.find(m => m.t === "act" && m.m === "player" && m.id === 2), "a player click")), "clicking a player selects them");
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [] });
await settle();
check(!(await page.locator("#half-me .hand").evaluate(e => e.classList.contains("choosing"))), "the hand is not lit up while only casting");
// the hand is lit up for the whole of the mulligans (the snapshot says so), also between the questions, and no longer afterwards
send({ t: "state", state: makeState({ mulligan: true }) });
call("updateButtons", [{ player: 1 }, "Keep", "Mulligan", true, true, false]);
await settle();
check(await page.locator("#half-me .hand").evaluate(e => e.classList.contains("choosing")), "the hand is lit up while deciding on a mulligan");
call("updateButtons", [{ player: 1 }, "", "", false, false, false]);
await settle();
check(await page.locator("#half-me .hand").evaluate(e => e.classList.contains("choosing")), "and between the mulligan questions, when there are no buttons");
call("updateButtons", [{ player: 1 }, "OK", "", true, false, false]);
send({ t: "state", state: makeState({ mulligan: true }) });
await settle();
check(await page.locator("#half-me .hand").evaluate(e => e.classList.contains("choosing")), "and while choosing the cards to put on the bottom");
send({ t: "state", state: makeState() });
await settle();
check(!(await page.locator("#half-me .hand").evaluate(e => e.classList.contains("choosing"))), "and not once the mulligans are over");
call("updateButtons", [{ player: 1 }, "", "", false, false, false]);

// choosing cards from the hand (discard, exile): the whole hand is lit up like the decision panel
selectionMsg({ cards: [20, 21], min: 1, max: 1, targets: [], chosen: [], actionable: [] });
await settle();
const handBg = await page.locator("#half-me .hand").evaluate(e => e.classList.contains("choosing") ? getComputedStyle(e, "::before").backgroundImage : "");
const handTop = await page.locator("#half-me .hand").evaluate(e => e.getBoundingClientRect().top + parseFloat(getComputedStyle(e, "::before").top));
const labelBottom = Math.max(...await page.locator("#half-me .pile-label").evaluateAll(ls => ls.map(l => l.getBoundingClientRect().bottom)));
check(handTop >= labelBottom - 0.5, `the lit-up hand starts below the pile labels (${handTop} vs ${labelBottom})`);
const panelBg = await page.locator("#decision").evaluate(e => {
  const had = e.classList.contains("mine");
  e.classList.add("mine");
  const bg = getComputedStyle(e).backgroundImage;
  if (!had) e.classList.remove("mine");
  return bg;
});
check(handBg.includes("gradient") && handBg === panelBg, "a choice from the hand lights the hand up with the decision panel's gradient");
await page.screenshot({ path: path.join(here, "out/ui-hand-choice.png") });
selectionMsg({ cards: [41], min: 1, max: 1, targets: [], chosen: [], actionable: [] });
await settle();
check(!(await page.locator("#half-me .hand").evaluate(e => e.classList.contains("choosing"))), "a choice of a card on the battlefield leaves the hand as it is");
selectionMsg({ cards: [], min: 0, max: 0, targets: [], chosen: [], actionable: [] });
function selectionMsg(sel) { call("setSelection", [sel]); }

// many cards in hand overlap instead of overflowing
const bigHand = makeState();
bigHand.players[0].hand = Array.from({ length: 14 }, (_, i) => card(200 + i, "Hill Giant", "Creature - Giant", { power: 3, toughness: 3, colors: "R" }));
send({ t: "state", state: bigHand });
await settle(300);
const overflow = await page.locator("#half-me .hand").evaluate(h => {
  const r = h.getBoundingClientRect();
  return [...h.children].every(c => { const b = c.getBoundingClientRect(); return b.left >= r.left - 1 && b.right <= r.right + 1; });
});
check(overflow, "a large hand overlaps to fit");
send({ t: "state", state: makeState() });
await settle(200);
await page.screenshot({ path: path.join(here, "out/ui-board.png") });

// the other player's turn
send({ t: "state", state: makeState({ activePlayer: 2, phaseId: "COMBAT_DECLARE_ATTACKERS", phase: "Declare Attackers Step" }) });
await settle();
check(await page.locator("#half-opp").evaluate(e => e.classList.contains("active")), "the highlight moves to the other player's half on their turn");
check((await page.locator("#turnwho").textContent()) === "Player 2's turn", "the phase bar names the other player's turn");
check(await count('.ph[data-phase="COMBAT_DECLARE_ATTACKERS"].current.theirs') === 1, "the current phase is marked on the phase bar");

// ------------------------------------------------------------------ priority stops

let pref = lastPref();
check(pref.stops && pref.stops.own.includes("MAIN1") && pref.stops.opponent.includes("END_OF_TURN") && !pref.stops.own.includes("UPKEEP"),
  "default stops are sent on connect");
const before = received.length;
await page.click('.stop.own[data-phase="UPKEEP"]');
await page.click('.stop.opp[data-phase="COMBAT_DAMAGE"]');
pref = await waitFor(() => received.slice(before).filter(m => m.t === "pref").length >= 2 && lastPref(), "stop changes");
check(pref && pref.stops.own.includes("UPKEEP"), "turning on a stop sends it");
check(pref && pref.stops.opponent.includes("COMBAT_DAMAGE") && pref.stops.opponent.includes("COMBAT_FIRST_STRIKE_DAMAGE"), "the damage stop covers first-strike damage");
check(await count('.stop.own.on[data-phase="UPKEEP"]') === 1, "a stop that is on is lit");
await page.click('.stop.own[data-phase="MAIN2"]');
pref = await waitFor(() => !lastPref().stops.own.includes("MAIN2") && lastPref(), "turning off a stop");
check(pref && !pref.stops.own.includes("MAIN2"), "turning off a stop sends it");

// ------------------------------------------------------------------ settings: auto-pass, yield all, hold priority

check(pref && pref.autoPass === "manaOnly" && pref.holdPriority === false, "auto-pass defaults to 'if only mana abilities' and hold priority to off");
await page.selectOption("#autopass", "noActions");
pref = await waitFor(() => lastPref().autoPass === "noActions" && lastPref(), "auto-pass change");
check(!!pref, "choosing an auto-pass setting sends it");
await page.click("#hold-label");
pref = await waitFor(() => lastPref().holdPriority === true && lastPref(), "hold priority change");
check(!!pref && pref.autoPass === "noActions" && await page.locator("#holdpriority").isChecked(), "turning hold priority on keeps the other settings and shows it once the server says so");
// Auto stack abilities: on by default, sent with the other settings, switched off and on again, and remembered
check(pref && pref.autoStack === true && await page.locator("#autostack").isChecked(), "auto stack abilities is on by default");
check(await page.locator("#settings #autostack-label").isVisible(), "auto stack abilities is in the permanent settings");
await page.click("#autostack-label");
pref = await waitFor(() => lastPref().autoStack === false && lastPref(), "auto stack change");
check(!!pref && pref.holdPriority === true && pref.autoPass === "noActions", "turning auto stack abilities off keeps the other settings");
check(await page.evaluate(() => localStorage.getItem("tbld.autoStack.seat1")) === "false", "the choice is remembered for the next connection");
await page.click("#autostack-label");
pref = await waitFor(() => lastPref().autoStack === true && lastPref(), "auto stack back on");
check(!!pref, "turning it back on sends it");
send({ t: "state", state: makeState() });
await settle();
const apBox = await page.locator("#autopass-label").boundingBox();
const yBox = await page.locator("#yieldall").boundingBox();
check(apBox && yBox && Math.abs(apBox.y - yBox.y) < 12 && yBox.x > apBox.x, "Yield all sits beside Auto-pass");
check(await page.locator("#settings").evaluate(e => e.scrollWidth <= e.clientWidth + 1), "the settings fit the side panel");
send({ t: "state", state: makeState({ yieldAll: true }) });
await settle();
check(await page.locator("#yieldall.on").count(), "Yield all shows that the game is yielding (End Turn turns it on)");
let n = received.length;
await page.click("#yieldall");
check(!!(await waitFor(() => received.slice(n).find(m => m.t === "act" && m.m === "yieldAll" && m.id === 0), "yield all off")), "switching Yield all off tells the game");
send({ t: "state", state: makeState({ yieldAll: false }) });
await settle();
check(!(await page.locator("#yieldall.on").count()), "Yield all shows when the game stops yielding");
n = received.length;
await page.click("#yieldall");
check(!!(await waitFor(() => received.slice(n).find(m => m.t === "act" && m.m === "yieldAll" && m.id === 1), "yield all on")), "switching Yield all on tells the game");
// TumbleBot and the Confirm key (Brett, 2026-12-17): the button shows only what the server reports, and while TumbleBot plays
// (or is still switching off) the Confirm key only asks for it to switch off
toggles.bot = true;
send({ t: "toggles", toggles: reportToggles() });
await settle();
check(await count("#bot-btn.on") === 1, "the TumbleBot button shows that the server has TumbleBot on");
check(await page.isVisible("#botpanel") && !(await page.isVisible("#prompt")) && !(await page.isVisible("#buttons")),
  "while TumbleBot plays, its panel replaces the decision panel");
call("showPromptMessage", [null, "A prompt behind TumbleBot"]);
call("updateButtons", [null, "OK", "Cancel", true, true]);
await settle();
check(await page.isVisible("#botpanel") && !(await page.isVisible("#prompt")) && !(await page.isVisible("#buttons")),
  "prompts that arrive don't show through TumbleBot's panel");
n = received.length;
await page.click("#bot-off");
await settle();
check(received.slice(n).some(m => m.t === "act" && m.m === "bot" && m.id === 0), "Turn off TumbleBot asks for it to switch off");
check(!(await page.isVisible("#botpanel")) && await page.isVisible("#prompt") && await page.isVisible("#buttons"),
  "switched off, the decision panel returns with the pending decision");
toggles.bot = true;
send({ t: "toggles", toggles: reportToggles() });
await settle();
n = received.length;
await page.mouse.click(700, 420, { button: "right" });
await settle();
check(received.slice(n).some(m => m.t === "act" && m.m === "bot" && m.id === 0) && !received.slice(n).some(m => m.t === "act" && m.m === "ok"),
  "the Confirm key asks only for TumbleBot to switch off");
check(await count("#bot-btn.on") === 0, "the button is off once the server says so");
toggles.bot = false; toggles.pending = ["bot"];   // wanted off, still on until the next step
send({ t: "toggles", toggles: reportToggles() });
await settle();
check(await count("#bot-btn.switching:not(.on)") === 1, "TumbleBot still switching off shows as switching");
n = received.length;
await page.mouse.click(700, 420, { button: "right" });
await settle();
check(received.slice(n).some(m => m.t === "act" && m.m === "bot" && m.id === 0) && !received.slice(n).some(m => m.t === "act" && m.m === "ok"),
  "while it is still switching off, the Confirm key still only switches TumbleBot off");
toggles.pending = [];
send({ t: "toggles", toggles: reportToggles() });
await settle();
await page.locator("#settings").screenshot({ path: path.join(here, "out/ui-settings.png") });
check(await count("#deck") === 0 && await count("#restart") === 0 && await count("#playtest") === 0, "the playtest deck picker and Restart are gone from the client");
send({ t: "state", state: makeState() });
await settle();

// ------------------------------------------------------------------ the decision panel

send({ t: "state", state: makeState() });
call("showPromptMessage", [{ player: 1 }, "Priority: you may cast a spell.", null]);
call("updateButtons", [{ player: 1 }, "OK", "End Turn", true, true, false]);
await settle();
check(await page.locator("#decision").evaluate(e => e.classList.contains("mine")), "the decision panel lights up when it is this player's decision");
check((await page.locator("#dhead-text").textContent()) === "Your decision", "the decision panel says so");
await page.keyboard.press("Space");
check(!!(await waitFor(() => received.find(m => m.t === "act" && m.m === "ok"), "OK")), "the space bar presses OK");
await page.keyboard.press("Space");
await settle(200);
check(received.filter(m => m.t === "act" && m.m === "ok").length === 1, "a second press before the engine answers does nothing");
check(await page.locator('#buttons button:text-is("OK")').isDisabled(), "pressed buttons are spent until new ones arrive");
call("updateButtons", [{ player: 1 }, "OK", "End Turn", true, true, false]);
await settle();
await page.click('#buttons button:text-is("OK")');
check(!!(await waitFor(() => received.filter(m => m.t === "act" && m.m === "ok").length === 2, "a second OK")), "new buttons can be pressed again");
// while an action can be undone, End Turn keeps its place and Undo comes after it
call("updateButtons", [{ player: 1 }, "OK", "Undo (1)", true, true, false]);
await settle();
check(JSON.stringify(await page.locator("#buttons button").allTextContents()) === '["OK","End Turn","Undo (1)"]', "End Turn stays beside OK while Undo is offered");
n = received.length;
await page.click('#buttons button:text-is("End Turn")');
check(!!(await waitFor(() => received.slice(n).find(m => m.t === "act" && m.m === "yieldAll" && m.id === 1), "End Turn")), "End Turn turns on Yield all while Undo is offered");
call("updateButtons", [{ player: 1 }, "OK", "Undo (1)", true, true, false]);
await settle();
n = received.length;
await page.click('#buttons button:text-is("Undo (1)")');
check(!!(await waitFor(() => received.slice(n).find(m => m.t === "act" && m.m === "cancel"), "Undo")), "Undo still undoes");
// paying a cost: Auto sits in the player's bar, between the hand and the lands; Cancel stays in the panel
call("showPromptMessage", [{ player: 1 }, "Pay {R}", null]);
call("updateButtons", [{ player: 1 }, "Auto", "Cancel", true, true, true]);
await settle();
const autoBox = await page.locator('#half-me .pbar #paybtn button:text-is("Auto")').boundingBox();
const handBox = await page.locator('#half-me .hand').boundingBox();
const landsBox = await page.locator('#half-me .landstack').boundingBox();
check(autoBox && autoBox.y > landsBox.y + landsBox.height - 1 && autoBox.y + autoBox.height < handBox.y + handBox.height
  && JSON.stringify(await page.locator("#buttons button").allTextContents()) === '["Cancel"]',
  "while paying, Auto sits between the hand and the lands, and Cancel stays in the decision panel");
check(JSON.stringify(await page.locator("#paybtn button").allTextContents()) === '["Auto","Cancel"]', "a Cancel button sits beside Auto too");
n = received.length;
await page.keyboard.press(" ");
check(!!(await waitFor(() => received.slice(n).find(m => m.t === "act" && m.m === "ok"), "Auto")), "the space bar presses Auto");
call("awaitNextInput", []);
await settle(400);
check(await count("#paybtn button") === 0, "the Auto button goes away when the payment is done");
check(await page.locator("#decision").evaluate(e => e.classList.contains("waiting")) && (await page.locator("#prompt").textContent()) === "Waiting for opponent...",
  "the decision panel goes quiet while the opponent decides");
// a prompt about a card shows the card (Forge's scry 1 asks this way)
call("showPromptMessage", [{ player: 1 }, "Put Hill Giant on the top or bottom of your library?", ref(creature(90, "Hill Giant", 3, 3))]);
call("updateButtons", [{ player: 1 }, "Top", "Bottom", true, true, false]);
await settle();
check(await count('#focus .card[data-name="Hill Giant"]') === 1, "the card a prompt is about is shown with it");
call("awaitNextInput", []);
await settle(400);

// at the end of the game the decision panel says who won
send({ t: "state", state: makeState({ gameOver: true, stack: [], log: ["Player 1 has won because all opponents have lost"] }) });
await settle();
check((await page.locator("#prompt").textContent()).startsWith("Player 1 has won") && (await page.locator("#dhead-text").textContent()) === "Game over",
  "the decision panel says who won when the game is over");
send({ t: "state", state: makeState() });
await settle();

// ------------------------------------------------------------------ popups

const opp = makeState().players[1];
const hand3 = [ref(card(60, "Shock", "Instant", { colors: "R" })), ref(card(61, "Lava Axe", "Sorcery", { colors: "R" })), ref(mountain(62)), ref(creature(63, "Gray Ogre", 2, 2))];

// a revealed hand
call("getChoices", ["Player 2 reveals their hand", -1, -1, hand3, null, null], 1);
await settle();
check(await visible("#dialog .popup") && (await count("#dialog .choices .card")) === 4, "revealed cards are shown as cards in a popup");
await page.screenshot({ path: path.join(here, "out/ui-popup-reveal.png") });
await page.keyboard.press("Space");
check(JSON.stringify((await replyFor(1))?.v) === "[]", "the space bar confirms a popup");
check(!(await visible("#dialog .popup")), "the popup closes after the answer");

// discard-style choice from a revealed hand: only some cards can be chosen
call("chooseSingleEntityForEffect", ["Choose a card to discard", [hand3[0], hand3[1]], { reveal: hand3, message: "" }, false], 2);
await settle();
check(await count("#dialog .choices .card.revealed-only") === 2 && (await count("#dialog .choices .card.opt")) === 2,
  "cards that are only revealed are shown, dimmed, beside the choosable ones");
check(await page.locator("#dialog .primary").isDisabled(), "Confirm waits for a choice");
await page.click('#dialog .card.opt[data-index="1"]');
check(await count("#dialog .card.opt.picked") === 1, "clicking a card picks it");
await page.screenshot({ path: path.join(here, "out/ui-popup-choose.png") });
await page.click("#dialog .primary");
check((await replyFor(2))?.v === 1, "the picked card is answered by its index");

// scry 2: choose the cards to put on the bottom
const top2 = [ref(creature(70, "Hill Giant", 3, 3)), ref(mountain(71))];
call("order", ["Select cards to be put on the bottom of your library", "Cards to put on the bottom", -1, -1, top2, null, null, false, false], 3);
await settle();
check(await count("#dialog .pile-box:not(.dest) .card.opt") === 2, "scry offers both cards");
await page.click('#dialog .pile-box:not(.dest) .card[data-index="1"]');
check(await count('#dialog .pile-box.dest .card[data-index="1"]') === 1, "a clicked card moves to the bottom pile");
await page.screenshot({ path: path.join(here, "out/ui-popup-scry.png") });
await page.click("#dialog .primary");
check(JSON.stringify((await replyFor(3))?.v) === "[1]", "scry answers with the cards put on the bottom");

// put cards in order
const three = [ref(creature(80, "Hill Giant", 3, 3)), ref(mountain(81)), ref(creature(82, "Gray Ogre", 2, 2))];
call("order", ["Arrange cards to be put on top of your library", "Top of library", 0, 0, three, null, null, false, false], 4);
await settle();
await page.click('#dialog .card[data-index="0"] .order-btns button:text-is("▶")');
check((await page.locator("#dialog .pile-box.dest .card").evaluateAll(n => n.map(x => x.dataset.index).join(","))) === "1,0,2", "arrows reorder the cards");
await page.click("#dialog .primary");
check(JSON.stringify((await replyFor(4))?.v) === "[1,0,2]", "the order is answered");

// scry in one step: the cards are divided into the top and the bottom pile and put in order in the same window
const scry3 = [ref(creature(90, "Hill Giant", 3, 3)), ref(mountain(91)), ref(creature(92, "Gray Ogre", 2, 2))];
const pileIds = which => page.locator("#dialog .pile-box[data-pile='" + which + "'] .card").evaluateAll(n => n.map(x => x.dataset.index).join(","));
send({ t: "call", m: "order", a: ["Select cards to be put on the bottom of your library", "Cards to put on the bottom", -1, -1, scry3, null, null, false, false], rid: 14, arrange: true });
await settle();
check(await pileIds("top") === "0,1,2" && await pileIds("bottom") === "", "a scry starts with every card on top, in the order they came");
check(await count("#dialog .pile-box:not(.dest) .ends") === 1 && (await page.locator("#dialog .pile-box:not(.dest) .ends").textContent()).includes("drawn first"), "the top pile says which end is drawn first");
await page.screenshot({ path: path.join(here, "out/ui-popup-scry-one-step.png") });
await page.click('#dialog .pile-box[data-pile="top"] .card[data-index="1"]');
check(await pileIds("top") === "0,2" && await pileIds("bottom") === "1", "clicking a card moves it to the other pile");
{
  const c = await page.locator('#dialog .card[data-index="2"]').boundingBox(), first = await page.locator('#dialog .card[data-index="0"]').boundingBox();
  await page.mouse.move(c.x + c.width / 2, c.y + c.height / 2);
  await page.mouse.down();
  await page.mouse.move(first.x + 10, c.y + c.height / 2, { steps: 10 });
  await page.mouse.up();
  await settle();
}
check(await pileIds("top") === "2,0" && await pileIds("bottom") === "1", "dragging a card in the top pile puts the piles in order while they are divided");
await page.click("#dialog .primary");
const scryReply = await replyFor(14);
check(JSON.stringify(scryReply?.v) === "[1]" && JSON.stringify(scryReply?.top) === "[2,0]", "the answer holds the bottom pile and the order of the top pile: " + JSON.stringify(scryReply));
// dragging a card into the other pile
send({ t: "call", m: "order", a: ["Select cards to be put on the bottom of your library", "Cards to put on the bottom", -1, -1, scry3, null, null, false, false], rid: 15, arrange: true });
await settle();
{
  const c = await page.locator('#dialog .card[data-index="0"]').boundingBox(), bottomBox = await page.locator("#dialog .pile-box.dest").boundingBox();
  await page.mouse.move(c.x + c.width / 2, c.y + c.height / 2);
  await page.mouse.down();
  await page.mouse.move(bottomBox.x + bottomBox.width / 2, bottomBox.y + bottomBox.height / 2, { steps: 12 });
  await page.mouse.up();
  await settle();
}
check(await pileIds("top") === "1,2" && await pileIds("bottom") === "0", "a card can be dragged from one pile into the other");
await page.keyboard.press("Space");
const scryReply2 = await replyFor(15);
check(JSON.stringify(scryReply2?.v) === "[0]" && JSON.stringify(scryReply2?.top) === "[1,2]", "the space bar confirms it: " + JSON.stringify(scryReply2));

// an attacker blocked by two creatures divides its combat damage
const attackerRef = ref(creature(94, "Ogre Brute", 4, 4));
const blockA = ref(creature(95, "Hill Giant", 3, 3)), blockB = ref(creature(96, "Gray Ogre", 3, 3));
const dmgValues = () => page.locator("#dialog .dmg-row .dmg-val").allTextContents();
send({ t: "call", m: "assignCombatDamage", a: [attackerRef, [blockA, blockB], 4, null, true, false], rid: 16 });
await settle();
check(await count("#dialog .dmg-row") === 2 && JSON.stringify(await dmgValues()) === '["3","1"]', "a double block asks how to divide the damage, starting with lethal on the first blocker");
check(!(await page.locator("#dialog .primary").isDisabled()), "the default division can be confirmed");
await page.screenshot({ path: path.join(here, "out/ui-popup-damage.png") });
check(await page.locator('#dialog .dmg-row[data-row="1"] .dmg-step button:text-is("+")').isDisabled(), "no damage is left to assign more");
await page.click('#dialog .dmg-row[data-row="0"] .dmg-step button:text-is("−")');
check(await page.locator("#dialog .primary").isDisabled(), "with damage left over it can't be confirmed");
await page.click('#dialog .dmg-row[data-row="1"] .dmg-step button:text-is("+")');
check(JSON.stringify(await dmgValues()) === '["2","2"]', "damage moves between the blockers");
await page.click("#dialog .primary");
check(JSON.stringify((await replyFor(16))?.v) === "[2,2]", "the division is answered, a number for each blocker");
// trample: the defender takes damage only once every blocker has lethal
const small = [ref(creature(97, "Hill Giant", 2, 2)), ref(creature(98, "Gray Ogre", 2, 2))];
send({ t: "call", m: "assignCombatDamage", a: [attackerRef, small, 6, { player: 2, name: "Player 2" }, true, false], rid: 17 });
await settle();
check(await count("#dialog .dmg-row.defender") === 1 && JSON.stringify(await dmgValues()) === '["2","2","2"]', "trample starts with lethal on each blocker and the rest on the defender");
await page.click('#dialog .dmg-row[data-row="0"] .dmg-step button:text-is("−")');
check(await page.locator('#dialog .dmg-row.defender .dmg-step button:text-is("+")').isDisabled(), "the defender can't be assigned more while a blocker is short of lethal");
await page.click('#dialog .dmg-row[data-row="0"] .dmg-step button:text-is("+")');
await page.click('#dialog .dmg-row.defender .dmg-step button:text-is("−")');
await page.click('#dialog .dmg-row[data-row="0"] .dmg-step button:text-is("+")');
check(JSON.stringify(await dmgValues()) === '["3","2","1"]' && !(await page.locator("#dialog .primary").isDisabled()), "damage can be moved from the defender to a blocker");
await page.keyboard.press("Space");
check(JSON.stringify((await replyFor(17))?.v) === "[3,2,1]", "the answer holds the defender's damage last");

// the button that confirms X while it is paid for as the mana goes in sits in the player's bar, like Auto
call("updateButtons", [{ player: 1 }, "Auto", "Cancel", true, true, false]);
await settle();
check(await count("#paybtn button:text-is('Auto')") === 1, "Auto sits in the player's bar");
call("updateButtons", [{ player: 1 }, "Confirm X = 2", "Cancel", true, true, false]);
await settle();
check(await count("#paybtn button:text-is('Confirm X = 2')") === 1 && await count("#buttons button:text-is('Confirm X = 2')") === 0, "the button that confirms X sits in the player's bar too");
call("updateButtons", [{ player: 1 }, "Auto", "Decline", true, true, false]);
await settle();
check(await count("#buttons button:text-is('Decline')") === 1 && await count("#paybtn button:text-is('Decline')") === 1,
  "a payment for an effect shows a Decline button, in the panel and beside Auto");
n = received.length;
await page.click("#paybtn button:text-is('Decline')");
check(!!(await waitFor(() => received.slice(n).find(m => m.t === "act" && m.m === "cancel"), "Decline beside Auto")), "the button beside Auto cancels the payment");
call("updateButtons", [{ player: 1 }, "", "", false, false, false]);

// ordering simultaneous abilities: a list from the top, the first to resolve; the tiles are dragged into place
const sas = [
  { sa: 301, text: "Crackling Cyclops - Whenever you cast a noncreature spell, Crackling Cyclops gets +3/+0 until end of turn." },
  { sa: 302, text: "Jungleborn Pioneer - When Jungleborn Pioneer enters the battlefield, create a 1/1 Merfolk token." },
  { sa: 303, text: "Servant of the Conduit - When Servant of the Conduit enters the battlefield, you get EE." }];
const tileOrder = () => page.locator("#dialog .sa-col .sa-tile").evaluateAll(n => n.map(x => x.dataset.index).join(","));
const tileBoxes = () => page.locator("#dialog .sa-col .sa-tile").evaluateAll(n => n.map(x => { const r = x.getBoundingClientRect(); return { x: r.x, y: r.y, w: r.width, h: r.height }; }));
call("order", ["Select order for simultaneous abilities", "Resolve first", 0, 0, sas, [], null, false, true], 11);
await settle();
let tiles = await tileBoxes();
check(tiles.length === 3 && tiles.every((t, i) => Math.abs(t.x - tiles[0].x) < 2 && (i === 0 || t.y > tiles[i - 1].y + tiles[i - 1].h - 1)),
  "simultaneous abilities are in one column, from the top down");
const rankTexts = () => page.locator("#dialog .sa-tile .sa-rank").allTextContents();
check(JSON.stringify(await rankTexts()) === JSON.stringify(["Resolves first", "Resolves 2nd", "Resolves last"]), "each ability says when it resolves");
check((await page.locator("#dialog .sa-tile").first().textContent()).includes("goes on the stack last, on top")
  && (await page.locator("#dialog .sa-tile").last().textContent()).includes("goes on the stack first"), "the top and bottom say which goes on the stack last and first");
check((await page.locator("#dialog .hint").textContent()).includes("top one goes on the stack last"), "a hint explains the order");
check((await page.locator("#dialog .sa-tile .order-btns button").allTextContents()).every(t => t === "▲" || t === "▼")
  && await count('#dialog .order-btns button:text-is("◀")') === 0 && await count('#dialog .order-btns button:text-is("▶")') === 0,
  "the arrows point up and down, not left and right");
await page.screenshot({ path: path.join(here, "out/ui-popup-order-abilities.png") });
// a click changes nothing
await page.click('#dialog .sa-tile[data-index="1"] .sa-text');
check(await tileOrder() === "0,1,2", "clicking an ability changes nothing");
// drag the first ability below the last one
{
  const b = tiles[0], last = tiles[2];
  await page.mouse.move(b.x + b.w / 2, b.y + 14);
  await page.mouse.down();
  await page.mouse.move(b.x + b.w / 2, last.y + last.h / 2 + 30, { steps: 10 });
  check(await count("#dialog .sa-tile.dragging") === 1 && await count("#dialog .drop-mark") === 1, "dragging lifts the ability and shows where it will land");
  const dragged = await page.locator("#dialog .sa-tile.dragging").boundingBox();
  check(Math.abs(dragged.y - (b.y + (last.y + last.h / 2 + 30 - (b.y + 14)))) < 3, "the dragged ability follows the pointer");
  await page.mouse.up();
  await settle();
}
check(await tileOrder() === "1,2,0" && await count("#dialog .drop-mark") === 0, "dropping it below the last ability moves it to the end");
check(JSON.stringify(await rankTexts()) === JSON.stringify(["Resolves first", "Resolves 2nd", "Resolves last"])
  && (await page.locator("#dialog .sa-tile").first().getAttribute("data-index")) === "1", "the labels follow the new order");
// and back to the top, from below
tiles = await tileBoxes();
{
  const b = tiles[2], first = tiles[0];
  await page.mouse.move(b.x + b.w / 2, b.y + 14);
  await page.mouse.down();
  await page.mouse.move(b.x + b.w / 2, first.y - 10, { steps: 10 });
  await page.mouse.up();
  await settle();
}
check(await tileOrder() === "0,1,2", "dragging the last ability to the top moves it first");
await page.click('#dialog .sa-tile[data-index="0"] .order-btns button:text-is("▼")');
check(await tileOrder() === "1,0,2", "the arrows still work");
await page.click("#dialog .primary");
check(JSON.stringify((await replyFor(11))?.v) === "[1,0,2]", "the order is answered, first to resolve first");

// the same question when the order was set before: everything arrives in the chosen pile
call("order", ["Reorder simultaneous abilities", "Resolve first", 0, 0, [], sas, null, false, true], 12);
await settle();
tiles = await tileBoxes();
check(tiles.length === 3 && tiles.every(t => Math.abs(t.x - tiles[0].x) < 2) && await count("#dialog .pile-box:not(.dest)") === 0,
  "a reorder question is the same column, with nothing to choose");
{
  const b = tiles[0], last = tiles[2];
  await page.mouse.move(b.x + b.w / 2, b.y + 14);
  await page.mouse.down();
  await page.mouse.move(b.x + b.w / 2, last.y + last.h, { steps: 10 });
  await page.mouse.up();
  await settle();
}
await page.click("#dialog .primary");
check(JSON.stringify((await replyFor(12))?.v) === "[1,2,0]", "a reordered column is answered");

// cards in an order question can be dragged too
call("order", ["Arrange cards to be put on top of your library", "Top of library", 0, 0, three, null, null, false, false], 13);
await settle();
{
  const cards = await page.locator("#dialog .pile-box.dest .card").evaluateAll(n => n.map(x => { const r = x.getBoundingClientRect(); return { x: r.x, y: r.y, w: r.width, h: r.height }; }));
  const b = cards[2];
  await page.mouse.move(b.x + b.w / 2, b.y + b.h / 2);
  await page.mouse.down();
  await page.mouse.move(cards[0].x + 10, b.y + b.h / 2, { steps: 10 });
  await page.mouse.up();
  await settle();
}
check((await page.locator("#dialog .pile-box.dest .card").evaluateAll(n => n.map(x => x.dataset.index).join(","))) === "2,0,1", "a card dragged to the front moves first");
await page.click("#dialog .primary");
check(JSON.stringify((await replyFor(13))?.v) === "[2,0,1]", "the dragged card order is answered");

// choose exactly two of four (e.g. discard two)
call("order", ["Choose 2 cards to discard", "Discarded", 2, 2, hand3, null, null, false, false], 5);
await settle();
check((await page.locator("#dialog").getAttribute("data-need")) === "2" && await page.locator("#dialog .primary").isDisabled(), "a choice of exactly two needs two");
await page.click('#dialog .pile-box:not(.dest) .card[data-index="0"]');
await page.click('#dialog .pile-box:not(.dest) .card[data-index="3"]');
check(!(await page.locator("#dialog .primary").isDisabled()), "after two picks it can be confirmed");
await page.click("#dialog .primary");
check(JSON.stringify((await replyFor(5))?.v) === "[0,3]", "both picks are answered in order");

// a yes/no question about a card, and hiding a popup to look at the board
call("confirm", [ref(creature(85, "Hill Giant", 3, 3)), "Put Hill Giant on top of your library?", true, ["Top", "Bottom"]], 6);
await settle();
check(await count("#dialog .p-ref .card") === 1, "a question about a card shows the card");
await page.click("#dialog .p-hide");
check(!(await visible("#dialog .popup")) && await visible("#dialog .reopen"), "a popup can be hidden to look at the board");
await page.click("#dialog .reopen");
check(await visible("#dialog .popup"), "and brought back");
await page.click('#dialog button:text-is("Bottom")');
check((await replyFor(6))?.v === false, "the second option answers no");

// several questions arrive at once: they are asked one after another
call("showOptionDialog", ["Choose a mode", "Mode", null, ["Deal 2 damage", "Draw a card"], 0], 7);
call("getChoices", ["Choose a number", 1, 1, [0, 1, 2, 3], null, null], 8);
await settle();
await page.click('#dialog .opt:text-is("Draw a card")');
check((await replyFor(7))?.v === 1, "an option button answers its index");
await settle();
await page.click('#dialog .opt:text-is("2")');
await page.click("#dialog .primary");
check(JSON.stringify((await replyFor(8))?.v) === "[2]", "the next question follows");

// buyback: one choice from a list that includes not paying it, and only a Confirm button
call("getChoices", ["Choose optional costs: Searing Touch", 1, 1, ["Buyback – {4}{R}", "No buyback"], null, null], 10);
await settle();
check(await count("#dialog .opt") === 2 && (await count('#dialog button:text-is("Choose none")')) === 0,
  "the buyback question lists 'No buyback' as an option, with no Choose none button");
await page.screenshot({ path: path.join(here, "out/ui-popup-buyback.png") });
await page.click('#dialog .opt:text-is("No buyback")');
await page.click("#dialog .primary");
check(JSON.stringify((await replyFor(10))?.v) === "[1]", "choosing No buyback answers it");

// the colour a mana source makes, and which of its mana abilities to use: a click answers, with no Confirm button
call("getChoices", ["Select Mana to Produce", 1, 1, ["WHITE", "BLUE", "RED"], null, null], 20);
await settle();
check(await count("#dialog .primary") === 0, "choosing a colour of mana has no Confirm button");
await page.click('#dialog .opt:text-is("Blue")');
check(JSON.stringify((await replyFor(20))?.v) === "[1]", "clicking a colour answers it at once");
await settle();
call("getChoices", ["Choose a mana ability:", 1, 1, [{ id: 1, text: "{T}: Add {C}." }, { id: 2, text: "{T}: Add {R} or {G}." }], null, null], 21);
await settle();
check(await count("#dialog .primary") === 0, "choosing a mana ability has no Confirm button");
await page.click('#dialog .opt >> nth=1');
check(JSON.stringify((await replyFor(21))?.v) === "[1]", "clicking a mana ability answers it at once");
await settle();

// typing in a text field: the space bar types a space and confirms nothing
call("showInputDialog", ["Name a card", "Choose", null, "", null, false], 9);
await settle();
await page.locator("#dialog input").pressSequentially("Hill Giant");
await settle();
check(!received.find(m => m.t === "reply" && m.rid === 9), "typing a space in a text field doesn't confirm");
check((await page.locator("#dialog input").evaluate(e => getComputedStyle(e).userSelect)) === "text", "text in a text field can be selected");
await page.click('#dialog .p-actions button:text-is("OK")');
check((await replyFor(9))?.v === "Hill Giant", "the typed text is answered");

check(!errors.length, "no errors on the page " + JSON.stringify(errors));
await browser.close();
if (failures.length) { console.log("UI TEST FAILED:\n  " + failures.join("\n  ")); process.exit(1); }
console.log("UI TEST PASSED");
