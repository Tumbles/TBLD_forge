// Creates the two accounts and four decks that online.mjs plays with, on the local site (:3000, dev server, no SMTP):
// TestOne and TestTwo, each with a 60-card Standard red deck and green deck of implemented cards. The site prints
// the verification mails to its log, so the links are read from there. Safe to rerun (existing accounts are kept,
// but a decks pair is added each time).
// Usage: node online-setup.mjs   (SITE_DIR = the tumbledmtg clone, default the folder next to this repo)
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
const BASE = process.env.SITE_URL || "http://localhost:3000";
const SITE_DIR = process.env.SITE_DIR || path.join(path.dirname(fileURLToPath(import.meta.url)), "..", "..", "tumbledmtg");
const LOG = path.join(SITE_DIR, "apps/web/dev.out.log");
const cards = JSON.parse(fs.readFileSync(path.join(SITE_DIR, "data/cards.json"), "utf8")).cards;
const art = (name, n) => cards.find((c) => c.name === name).basicVersions.find((v) => v.pictureFile.match(new RegExp(`${name}${n}\.`))).picture;

function deck(land, landArt, spells, name) {
  const entries = [];
  entries.push({ name: land, count: 26, section: "main", category: 0, position: 0, art: art(land, landArt) });
  spells.forEach(([n, c], i) => entries.push({ name: n, count: c, section: "main", category: 1, position: i, art: null }));
  return { name, format: "standard", visibility: "private", description: "Local online-play test deck", list: { categories: { main: ["Lands", "Stuff"] }, entries } };
}
const red = deck("Mountain", 69, [["Rigging Runner",3],["Goblin Wardriver",4],["Voldaren Epicure",3],["Harsh Mentor",3],["Crackling Cyclops",3],["Hound of Griselbrand",3],["Volley Veteran",2],["Searing Touch",4],["Galvanic Blast",3],["Firebolt",3],["Searing Blood",3]], "Red goblins and burn");
const green = deck("Forest", 11, [["Young Wolf",4],["Deeproot Champion",3],["Servant of the Conduit",3],["Sacred Wolf",4],["Jungleborn Pioneer",3],["Greenweaver Druid",3],["Ironscale Hydra",3],["Stingerfling Spider",2],["Blanchwood Armor",3],["Hunger of the Howlpack",3],["Stand Together",2],["Feed the Clan",1]], "Green wolves and hydras");

const users = [
  { username: "TestOne", email: "testone@example.com", password: "TestOne-play-2026" },
  { username: "TestTwo", email: "testtwo@example.com", password: "TestTwo-play-2026" },
];

const cookieOf = (res) => (res.headers.getSetCookie?.() ?? []).map((c) => c.split(";")[0]).join("; ");

for (const u of users) {
  if (process.env.SKIP_SIGNUP) continue;
  let r = await fetch(`${BASE}/api/auth/sign-up/email`, { method: "POST", headers: { "content-type": "application/json", origin: BASE }, body: JSON.stringify({ email: u.email, password: u.password, name: u.username, username: u.username }) });
  console.log(u.username, "sign-up", r.status, (await r.text()).slice(0, 150));
}
await new Promise((r) => setTimeout(r, 1500));
const log = fs.readFileSync(LOG, "utf8");
for (const u of users) {
  const re = new RegExp(String.raw`to=${u.email}[^\r\n]*\r?\nVerify your email: (\S+)`, "g");
  const all = [...log.matchAll(re)];
  const url = all.at(-1)?.[1];
  console.log(u.username, "verify url", url ? "found" : "NOT FOUND");
  if (!url) continue;
  const v = await fetch(url, { redirect: "manual" });
  console.log(u.username, "verify", v.status);
}
for (const u of users) {
  const s = await fetch(`${BASE}/api/auth/sign-in/email`, { method: "POST", headers: { "content-type": "application/json", origin: BASE }, body: JSON.stringify({ email: u.email, password: u.password }) });
  console.log(u.username, "sign-in", s.status);
  const cookie = cookieOf(s);
  for (const d of [red, green]) {
    const r = await fetch(`${BASE}/api/decks`, { method: "POST", headers: { "content-type": "application/json", origin: BASE, cookie }, body: JSON.stringify(d) });
    console.log(u.username, d.name, r.status, await r.text());
  }
}
