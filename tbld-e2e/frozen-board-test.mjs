// The board stays as it was once the game is over (Brett, 2027-01-02): feed the client a board with an attachment, a token with
// its own art and a holder, then the same board as the game ends, and the board's markup must not change.
// Run: node tbld-e2e/frozen-board-test.mjs
import { chromium } from "playwright";
import fs from "fs";
import assert from "assert";

const html = fs.readFileSync(new URL("../forge-gui-desktop/src/main/resources/tbld/web/index.html", import.meta.url), "utf8");
const card = (id, name, extra = {}) => ({ id, name, type: "Creature", cost: "", colors: "", text: "", power: 1, toughness: 1, ...extra });
const mk = (id, name, extra) => ({ id, name, life: 20, library: 30, hand: [], battlefield: [], graveyard: [], exile: [], command: [], mana: {}, counters: {}, ...extra });
const mark = [{ kind: "uploaded", label: "Uploaded: pay 2", holder: "Uploaded Cards", holderImg: "/pics/TBLD%20Uploaded%20Cards.jpg" }];
const state = {
  me: 1, activePlayer: 1, turn: 3, phase: "Main 1", phaseId: "MAIN1", stack: [], log: [], gameOver: false,
  players: [
    mk(1, "A", { battlefield: [card(10, "Elf"), card(11, "Sword", { type: "Artifact - Equipment", attachedTo: 10 }),
      card(12, "Food Token", { type: "Artifact - Food", token: true, img: "/pics/TBLD%20Food3.jpg" })],
      exile: [card(13, "Bear", { exileMarks: mark })] }),
    mk(2, "B", { battlefield: [card(20, "Wolf"), card(21, "Aura", { type: "Enchantment - Aura", attachedTo: 20 })] }),
  ],
};
const b = await chromium.launch();
const pg = await b.newPage({ viewport: { width: 1500, height: 900 } });
await pg.addInitScript(() => { window.WebSocket = class { constructor() { window.__ws = this; } send() {} close() {} }; });
pg.on("pageerror", e => console.log("PAGEERR", e.message));
await pg.route("http://t.test/", r => r.fulfill({ body: html, contentType: "text/html" }));
const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==", "base64");
await pg.route(/\/pics\//, r => r.fulfill({ contentType: "image/png", body: png }));
await pg.goto("http://t.test/");
const feed = m => pg.evaluate(x => ws.onmessage({ data: JSON.stringify(x) }), m);
const board = () => pg.evaluate(() => ["half-opp", "half-me"].map(i => document.getElementById(i).outerHTML).join("").replace(/\s+/g, " "));
await pg.evaluate(() => { connect(); });
await feed({ t: "state", state });
await pg.waitForTimeout(500);
const before = await board();
assert(before.includes("holder-group"), "no holder on the board, so the test says nothing");
await feed({ t: "state", state: { ...state, gameOver: true } });
await feed({ t: "result", winnerSeat: 1, reason: "concede", wins: [1, 0], bestOf: 1, matchOver: true, matchWinnerSeat: 1 });
const after = await board();
if (before !== after) {
  let i = 0; while (before[i] === after[i]) i++;
  console.log("FAIL board changed at", i, "\nbefore:", before.slice(i - 200, i + 300), "\nafter: ", after.slice(i - 200, i + 300));
  process.exitCode = 1;
} else console.log("frozen board: ok");
await b.close();
