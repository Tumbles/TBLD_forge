// The Confirm key and the one solid button stay in step (Brett, 2026-12-29): a pile the player opened is closed before
// "Back to the question", and only the button the key would press is solid.
// Run: node tbld-e2e/confirm-key-test.mjs   (loads the client with a stubbed WebSocket)
import { chromium } from "playwright";
import fs from "fs";
import assert from "assert";

const html = fs.readFileSync(new URL("../forge-gui-desktop/src/main/resources/tbld/web/index.html", import.meta.url), "utf8");
const player = (id, name) => ({ id, name, life: 20, library: 30, hand: [], battlefield: [], exile: [], command: [], mana: {}, counters: {},
  graveyard: [{ id: id * 10, name: "Bear", type: "Creature", cost: "", colors: "", text: "" }] });
const state = { me: 1, activePlayer: 1, turn: 3, phase: "Main 1", phaseId: "MAIN1", stack: [], log: [], players: [player(1, "A"), player(2, "B")] };

const b = await chromium.launch();
const pg = await b.newPage({ viewport: { width: 1500, height: 900 } });
await pg.addInitScript(() => { window.WebSocket = class { constructor() { window.__ws = this; } send() {} close() {} }; });
const errors = [];
pg.on("pageerror", e => errors.push(e.message));
await pg.route("http://t.test/", r => r.fulfill({ body: html, contentType: "text/html" }));
await pg.route(/\/pics\/|scryfall/, r => r.fulfill({ status: 404, body: "" }));
await pg.goto("http://t.test/");
await pg.evaluate(s => { connect(); ws.onmessage({ data: JSON.stringify({ t: "state", state: s }) }); }, state);

/** The text of every confirm-type button on screen that is solid cyan, and of every outlined one. */
const look = () => pg.evaluate(async () => {
  await new Promise(r => setTimeout(r, 50));
  const shown = [...document.querySelectorAll(".btn.primary")].filter(x => x.offsetParent || getComputedStyle(x).position === "fixed" && getComputedStyle(x).display !== "none");
  const solid = x => getComputedStyle(x).backgroundColor === "rgb(63, 210, 192)";
  return { solid: shown.filter(solid).map(x => x.textContent), outline: shown.filter(x => !solid(x)).map(x => x.textContent) };
});
const confirm = () => pg.mouse.click(700, 40, { button: "right" });

await pg.evaluate(() => { renderButtons("OK", "End Turn", true, true); });
assert.deepEqual(await look(), { solid: ["OK"], outline: [] });

await pg.evaluate(() => { queueDialog({ kind: "message", title: "Question", text: "?" }); });
assert.deepEqual((await look()).solid, ["OK"]);   // the popup's OK; the decision panel's is outlined
assert.equal((await look()).outline.length, 1);

await pg.evaluate(() => { document.getElementById("dialog").classList.add("collapsed"); });
assert.deepEqual((await look()).solid, ["Back to the question"]);

await pg.evaluate(() => openZones([{ pid: 2, zone: "Graveyard" }], false));
let now = await look();
assert.deepEqual(now.solid, ["Close"]);
assert(now.outline.includes("Back to the question"));
await pg.screenshot({ path: new URL("./out/confirm-key.png", import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, "$1").replace(/%20/g, " ") });

await confirm();   // closes the graveyard only
assert.equal(await pg.evaluate(() => document.getElementById("viewer").style.display), "none");
assert.equal(await pg.evaluate(() => document.getElementById("dialog").classList.contains("collapsed")), true);
assert.deepEqual((await look()).solid, ["Back to the question"]);

await confirm();   // then brings the question back
assert.equal(await pg.evaluate(() => document.getElementById("dialog").classList.contains("collapsed")), false);
assert.deepEqual((await look()).solid, ["OK"]);

// While TumbleBot plays, the key switches it off, so its "Turn off" button is the solid one
await pg.evaluate(() => { toggles = { bot: true, pending: [] }; document.getElementById("decision").classList.add("bot"); markConfirmTarget(); });
assert((await look()).solid.includes("Turn off TumbleBot"));
assert(!(await look()).solid.includes("OK"));

assert.deepEqual(errors, []);
console.log("ok");
await b.close();
