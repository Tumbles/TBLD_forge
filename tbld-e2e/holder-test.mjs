// Holders (Uploaded Cards and the like) are effect markers in the Effects bar, with their cards beside them (Brett, 2026-12-15).
// Run: node tbld-e2e/holder-test.mjs   (loads the client with a stubbed WebSocket and feeds it one state)
import { chromium } from "playwright";
import fs from "fs";
import assert from "assert";

const html = fs.readFileSync(new URL("../forge-gui-desktop/src/main/resources/tbld/web/index.html", import.meta.url), "utf8");
const card = (id, name, extra = {}) => ({ id, name, type: "Creature", cost: "", colors: "", text: "", ...extra });
const mk = (id, name, exile) => ({ id, name, life: 20, library: 30, hand: [], battlefield: [], graveyard: [], exile, command: [], mana: {}, counters: {} });
const mark = (holder, holderImg, holderPlain, holderArtist) => [{ kind: "uploaded", label: "Uploaded: pay 2", holder, ...(holderImg ? { holderImg } : {}), ...(holderPlain ? { holderPlain: true } : {}), ...(holderArtist ? { holderArtist } : {}) }];
const state = {
  me: 1, activePlayer: 1, turn: 3, phase: "Main 1", phaseId: "MAIN1", stack: [], log: [],
  players: [
    mk(1, "A", [card(10, "Bear", { exileMarks: mark("Uploaded Cards", "/pics/TBLD%20Uploaded%20Cards.jpg", false) }), card(11, "Elk", { exileMarks: mark("Uploaded Cards", "/pics/TBLD%20Uploaded%20Cards.jpg", false) })]),
    mk(2, "B", [card(12, "Wolf", { exileMarks: mark("Temporarily Exiled", "/pics/x.png", true, "Scott Uminga") })]),
  ],
};
const b = await chromium.launch();
const pg = await b.newPage({ viewport: { width: 1500, height: 900 } });
await pg.addInitScript(() => { window.WebSocket = class { constructor() { window.__ws = this; } send() {} close() {} }; });
pg.on("pageerror", e => console.log("PAGEERR", e.message));
await pg.route("http://t.test/", r => r.fulfill({ body: html, contentType: "text/html" }));
await pg.route(/\/pics\//, r => r.fulfill({ status: 404, body: "" }));
await pg.goto("http://t.test/");
await pg.evaluate(s => { connect(); ws.onmessage({ data: JSON.stringify({ t: "state", state: s }) }); }, state);
const r = await pg.evaluate(() => [...document.querySelectorAll(".holder-group")].map(g => {
  const e = g.querySelector(".effect"), box = e.getBoundingClientRect();
  return { holder: g.dataset.holder, ratio: +(box.width / box.height).toFixed(3), plain: e.classList.contains("plain-art"), cards: g.querySelectorAll(".holder-cards .card").length,
    inEffects: !!g.closest('[data-zone="Effects"]'), count: (g.querySelector(".effect-count") || {}).textContent, inBack: !!g.closest('[data-row="back"]') };
}));
console.log(JSON.stringify(r));
assert.equal(r.length, 2);
const up = r.find(x => x.holder === "Uploaded Cards"), te = r.find(x => x.holder === "Temporarily Exiled");
assert(up.inEffects && te.inEffects && !up.inBack);
assert.equal(up.cards, 2); assert.equal(up.count, "2"); assert(!up.plain); assert(te.plain);
assert.equal(await pg.evaluate(() => holderEffect({ name: "Temporarily Exiled", exiledCards: [] }).text), "");
assert(Math.abs(up.ratio - 631 / 462) < 0.02);
await pg.hover('[data-holder="Temporarily Exiled"] .effect');
assert.equal(await pg.textContent("#preview .artist-credit"), "Scott Uminga");
await pg.hover('[data-holder="Uploaded Cards"] .effect');
assert.equal(await pg.locator("#preview .artist-credit").count(), 0);
await pg.hover('[data-holder="Temporarily Exiled"] .effect');
assert(await pg.evaluate(async () => { await document.fonts.load("600 12px Beleren"); return document.fonts.check("600 12px Beleren"); }));
// "Additional lands": only on the active player's turn once an effect has granted a second drop, counting the normal one,
// kept until none are left (even if the grant goes away) or the turn ends
const drops = async (maxLandPlays, landsPlayed, turn = 3, activePlayer = 1) => pg.evaluate(([m, l, t, a]) => {
  const st = JSON.parse(JSON.stringify(window.__st)); st.turn = t; st.activePlayer = a;
  st.players[0].maxLandPlays = m; st.players[0].landsPlayed = l;
  ws.onmessage({ data: JSON.stringify({ t: "state", state: st }) });
  const e = [...document.querySelectorAll('[data-zone="Effects"] .effect')].find(x => /Additional lands/.test(x.textContent + x.dataset.name + (x.title || "")) || x.dataset.name === "Additional lands");
  return e ? { count: (e.querySelector(".effect-count") || {}).textContent || "1" } : null;
}, [maxLandPlays, landsPlayed, turn, activePlayer]);
await pg.evaluate(s => { window.__st = s; }, state);
assert.equal(await drops(1, 0), null, "a normal land drop alone shows nothing");
assert.equal((await drops(2, 1)).count, "1", "Explore after the normal land: one more");
assert.equal((await drops(3, 1)).count, "2", "plural count");
assert.equal((await drops(1, 0)).count, "1", "the grant went away, the marker stays");
assert.equal(await drops(1, 1), null, "no drops left: gone");
assert.equal(await drops(1, 2), null, "none left: gone");
assert.equal(await drops(3, 0, 4, 2), null, "not their turn");
await pg.screenshot({ path: "out/holder.png" });
await b.close();
console.log("holder markers: ok");
