#!/usr/bin/env node
/**
 * Card patch pipeline for the TBLD card pool (HANDOFF-card-patches.md, tbld-pool/patch/HOWTO.md).
 *
 * Brett drops card pictures (and a removal list) into the Drop folder. "stage" sweeps them into the pending patch:
 * pictures that need reading wait for a transcription (TRANSCRIBE.md, done by a Sonnet agent), then each becomes an
 * item (new card, edit of an existing card, removal, or "other") compared with the card list. "review" serves a local
 * page where Brett ticks the items to approve. "launch" applies the approved ones to the card list and publishes them.
 *
 * The website's card list is the master copy (Brett, 2026-12-09: no file on his PC changes the website unless he handed
 * it over through the Drop folder). The repository's pool (forge-gui/res/tbld/pool) is that list; launch changes only the
 * patch's cards in it and stops before writing anything if the result would change any other card on the website (text,
 * picture, added or removed). Brett's card XML is no longer read: launch writes the patch's changes into it so it stays
 * a usable Cockatrice file, and that is all it is for.
 *
 *   node tbld-pool/patch/patch.mjs init | stage | corrections | remove NAME... | status | review [--port N] [--no-open]
 *   node tbld-pool/patch/patch.mjs launch [--dry-run] [--skip-import] [--skip-site]
 *
 * Paths come from tbld-pool/sources.properties (cards=, patches=, optionally site=, java=); TBLD_SOURCES names another file.
 * Dependencies: Node only.
 */
import fs from "node:fs";
import path from "node:path";
import os from "node:os";
import http from "node:http";
import net from "node:net";
import crypto from "node:crypto";
import { spawn, spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { objectiveTags, judgmentTags, landColors, colorField, markNewChanged } from "./tagrules.mjs";
import * as Bank from "./bank.mjs";
import { transcribe, backend, saveKey, startSignIn, findClaude, MODEL } from "./transcribe.mjs";

const HERE = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(HERE, "..", "..");
const POOL_PICS = path.join(ROOT, "forge-gui/res/tbld/pics");
const SCRIPTS = path.join(ROOT, "forge-gui/res/cardsfolder/tbld");
const VERIFIED = path.join(ROOT, "tbld-pool/verified.txt");
const DECKS = path.join(ROOT, "forge-gui-desktop/src/main/java/forge/tbld/server/TbldTestDecks.java");
const CORRECTIONS = process.env.TBLD_CORRECTIONS || path.join(ROOT, "tbld-pool/corrections.txt"); // the env overrides are for tests
const RECORDS = process.env.TBLD_RECORDS || path.join(ROOT, "tbld-pool/patches");
const EDIT_FIELDS = ["cost", "type", "pt", "text"];
const RARITIES = ["Common", "Uncommon", "Rare"];
const IMG = /\.(png|jpe?g)$/i;
const BASIC = /^(Plains|Island|Swamp|Mountain|Forest|Wastes)(\d*)$/i;
const BASIC_COLOR = { plains: "W", island: "U", swamp: "B", mountain: "R", forest: "G", wastes: "C" }; // the pool stores Wastes as color=C

const die = (m) => { console.error(m); process.exit(1); };
const read = (f) => fs.readFileSync(f, "utf8").replace(/^﻿/, "");
const exists = (f) => fs.existsSync(f);
const mkdir = (d) => fs.mkdirSync(d, { recursive: true });
const pad = (n) => String(n).padStart(3, "0");
const today = () => new Date().toISOString().slice(0, 10);

// ---------------------------------------------------------------------------------------------------------------
// Config and card text helpers

let CFG;
function cfg() {
  if (CFG) return CFG;
  const file = process.env.TBLD_SOURCES || path.join(ROOT, "tbld-pool/sources.properties");
  if (!exists(file)) die(`${file} is missing (see CLAUDE.md, "Card pool").`);
  const p = {};
  for (const l of read(file).split(/\r?\n/)) {
    const m = /^\s*([\w.]+)\s*=\s*(.*)$/.exec(l);
    if (m && !l.trim().startsWith("#")) p[m[1]] = m[2].trim();
  }
  if (!p.cards || !p.patches) die(`${file} needs two more lines: cards=<the card XML> and patches=<the Card Patches folder in Dropbox>`);
  const P = p.patches;
  CFG = {
    xml: p.cards, site: p.site, java: p.java || "java", pictures: p.pictures || "", patches: P,
    drop: path.join(P, "Drop"), pending: path.join(P, "Pending"), inbox: path.join(P, "Pending", "inbox"),
    pics: path.join(P, "Pending", "pics"), live: path.join(P, "Pictures"), archive: path.join(P, "Archive"),
  };
  CFG.file = path.join(CFG.pending, "patch.json");
  return CFG;
}

const key = (n) => n.normalize("NFD").toLowerCase().replace(/[^a-z0-9]/g, "");
const decode = (s) => s.replace(/&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos);/g, (_, g) =>
  ({ amp: "&", lt: "<", gt: ">", quot: '"', apos: "'" })[g] ?? String.fromCodePoint(g[1] === "x" ? parseInt(g.slice(2), 16) : parseInt(g.slice(1))));
const encode = (s) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
/** One apostrophe and one pair of quote marks everywhere (the pool's dominant forms), so straight versus curly never shows as a change. */
const curly = (s) => (s ?? "").replace(/['`´‘]/g, "’").replace(/"([^"\n]*)"/g, "“$1”").replace(/"/g, "”");
const normType = (t) => t.replace(/\t/g, " ").replace(/\s+[-—–]\s+/g, " - ").replace(/\s+/g, " ").trim();
const normText = (t) => t.replace(/\r\n?/g, "\n").split("\n").map((l) => l.trimEnd()).join("\n").trim();
const dropPunct = (n) => n.replace(/['’‘,]/g, "").replace(/\s+/g, " ").trim();
const cmpText = (s) => s.normalize("NFC").replace(/[’‘`´]/g, "'").replace(/[“”]/g, '"').replace(/\s*[–—]\s*/g, " - ").replace(/[ \t]+/g, " ").replace(/ ?\n ?/g, "\n").trim();
/** Compares two values of a field ignoring formatting (quote style, dashes, spacing, braces in costs). */
const norm = {
  cost: (s) => (s ?? "").replace(/[{}\s]/g, "").toUpperCase(),
  pt: (s) => (s ?? "").replace(/\s/g, ""),
  type: (s) => cmpText(normType(s ?? "")),
  text: (s) => cmpText(normText(s ?? "")),
  rarity: (s) => (s ?? "").trim().toLowerCase(),
};
const unescapeJava = (s) => s.replace(/\\(.)/g, (_, c) => (c === "n" ? "\n" : c));
const lev = (a, b) => {
  const d = Array.from({ length: a.length + 1 }, (_, i) => [i, ...Array(b.length).fill(0)]);
  for (let j = 1; j <= b.length; j++) d[0][j] = j;
  for (let i = 1; i <= a.length; i++) for (let j = 1; j <= b.length; j++)
    d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
  return d[a.length][b.length];
};
const colorLetters = (s) => [..."WUBRG"].filter((c) => (s ?? "").includes(c)).join("");
function cmcOf(cost) {
  let n = 0;
  for (const m of (cost ?? "").matchAll(/(\d+)\/[A-Z]|[A-Z]\/[A-Z]|(\d+)|([WUBRGCHS])|[XYZ]/g)) {
    if (m[1]) n += +m[1]; else if (m[2]) n += +m[2]; else n += m[0].startsWith("X") || m[0] === "Y" || m[0] === "Z" ? 0 : 1;
  }
  return n;
}
/** The color field for a cost. A split or aftermath card ("A // B") is H plus the colors of both halves (M for a fuse card), an adventure card has its creature's colors only. */
const newColor = (oldColor, cost, type = "", text = "") => {
  const adventure = /Adventure/.test(String(type).split(" // ")[1] ?? ""), split = String(cost).includes("//") && !adventure;
  const ls = colorLetters(adventure ? String(cost).split("//")[0] : cost);
  const lead = ls.length < 2 ? "" : split ? (/\bFuse\b/.test(text) ? "M" : "H") : ls.length === 5 ? "H" : "M";
  return (oldColor ?? "").replace(/[WUBRGMH]/g, "") + lead + ls;
};
const tablerow = (type) => (/Land/.test(type) ? 0 : /Creature/.test(type) ? 2 : /Instant|Sorcery/.test(type) ? 3 : 1);

const tag = (body, t) => {
  const m = new RegExp(`<${t}(?:\\s[^>]*)?>([\\s\\S]*?)</${t}>`).exec(body);
  return m ? decode(m[1]) : "";
};

/** The card XML as cards by lowercase name; a card is {name, cost, type, pt, text, rarity, color, layout}. */
function parseCards(xml) {
  const cards = new Map(), byKey = new Map();
  for (const m of xml.matchAll(/<card>([\s\S]*?)<\/card>/g)) {
    const b = m[1], n = tag(b, "name").trim();
    if (!n.startsWith("TBLD ")) continue;
    const name = n.slice(5).trim();
    if (cards.has(name.toLowerCase())) continue; // the pool tool keeps the first of a duplicate
    cards.set(name.toLowerCase(), {
      name, cost: tag(b, "manacost").trim(), type: normType(tag(b, "type")), pt: tag(b, "pt").trim(),
      text: normText(tag(b, "text")), rarity: tag(b, "rarity").trim(), color: tag(b, "color").trim(), layout: tag(b, "layout").trim(),
    });
    if (!byKey.has(key(name))) byKey.set(key(name), name.toLowerCase());
  }
  return { xml, cards, find: (n) => cards.get(n.toLowerCase()) ?? cards.get(byKey.get(key(n))) };
}
// ---------------------------------------------------------------------------------------------------------------
// The pool: the website's card list as the repository keeps it (forge-gui/res/tbld/pool/cards.txt and tokens.txt)

const POOL_DIR = path.join(ROOT, "forge-gui/res/tbld/pool");
const POOL_FIELDS = ["cost", "type", "pt", "text", "rarity", "color", "tags", "layout", "back", "related", "backface"];
/** A pool file as a Map of lowercase name -> {name, f: {field: value}}, as TbldPool.readPool reads it. */
function readPool(file) {
  const m = new Map();
  let cur = null;
  for (const l of read(file).split(/\r?\n/)) {
    if (!l.trim() || l.startsWith("#")) continue;
    if (l.startsWith("[") && l.endsWith("]")) { cur = { name: l.slice(1, -1), f: {} }; m.set(cur.name.toLowerCase(), cur); }
    else if (cur) { const i = l.indexOf("="); cur.f[l.slice(0, i)] = unescapeJava(l.slice(i + 1)); }
  }
  return m;
}
const ciChar = (c) => String.fromCharCode(c).toUpperCase().charCodeAt(0);
const ciCmp = (a, b) => { // Java's String.CASE_INSENSITIVE_ORDER, as TbldPool sorts the pool
  for (let i = 0; i < Math.min(a.length, b.length); i++) {
    let x = a.charCodeAt(i), y = b.charCodeAt(i);
    if (x === y) continue;
    x = ciChar(x); y = ciChar(y);
    if (x === y) continue;
    x = String.fromCharCode(x).toLowerCase().charCodeAt(0); y = String.fromCharCode(y).toLowerCase().charCodeAt(0);
    if (x !== y) return x - y;
  }
  return a.length - b.length;
};
/** Writes a pool file exactly as TbldPool.writePool does. */
function poolText(what, m) {
  const out = [`# TBLD ${what}: the website's card list (the master copy). Only a card patch changes it`, "# (node tbld-pool/patch/patch.mjs launch); Brett's card XML is not read."];
  for (const e of [...m.values()].sort((a, b) => ciCmp(a.name, b.name))) {
    out.push("", `[${e.name}]`);
    for (const k of POOL_FIELDS) if (e.f[k]) out.push(`${k}=${e.f[k].replace(/\\n/g, "\n").replace(/\\/g, "\\\\").replace(/\n/g, "\\n")}`);
  }
  return out.join("\n") + "\n";
}
const CARDS_POOL = path.join(POOL_DIR, "cards.txt"), TOKENS_POOL = path.join(POOL_DIR, "tokens.txt");
const POOL_WHAT = { cards: "card pool", tokens: "tokens, emblems and back faces" };
/** The card list in the shape stage and review use: {cards: Map lowercase name -> card, find(name)}. */
function poolDb(m) {
  const cards = new Map(), byKey = new Map();
  for (const e of m.values()) {
    const g = (k) => e.f[k] ?? "";
    cards.set(e.name.toLowerCase(), { name: e.name, cost: g("cost"), type: g("type"), pt: g("pt"), text: g("text"), rarity: g("rarity"), color: g("color"), layout: g("layout"), tags: g("tags"), back: g("back") });
    if (!byKey.has(key(e.name))) byKey.set(key(e.name), e.name.toLowerCase());
  }
  return { cards, find: (n) => cards.get(n.toLowerCase()) ?? cards.get(byKey.get(key(n))) };
}
const loadCards = () => poolDb(readPool(CARDS_POOL));

/** Search tags from the confirmed rules (tagrules.mjs): only ever added, never WEEB, POKEMON, UTILITY or TRON; a new land also gets its search color from the mana it makes. */
function autoTag(e, isNew) {
  const card = { name: e.name, cost: e.f.cost ?? "", type: e.f.type ?? "", text: e.f.text ?? "" };
  const set = new Set((e.f.tags ?? "").split(/\s+/).filter(Boolean));
  for (const t of [...objectiveTags(card), ...judgmentTags(card)]) set.add(t.toUpperCase());
  e.f.tags = [...set].sort().join(" ");
  if (isNew && /Land/.test(card.type)) e.f.color = colorField(landColors(card));
}
// ---------------------------------------------------------------------------------------------------------------
// Token art (Brett, 2026-12-12): a token with several pictures (Food, Food2, ...) is one of "variants"; a variant's "related"
// field lists the cards that use it. Which variant a card's token shows is therefore which variant lists the card.
const tokBase = (n) => n.replace(/\d+$/, "");
const pendingPics = new Map(); // token pictures staged but not launched yet: name -> file
const tokPic = (n) => ["jpg", "png"].map((e) => path.join(POOL_PICS, `TBLD ${n}.${e}`)).find(exists) ?? pendingPics.get(n.toLowerCase()) ?? null;
/** The review page's token list: the pool's, plus new token pictures still waiting in the patch, so a card can be given one before it is launched. */
function reviewTokens(items) {
  const m = readPool(TOKENS_POOL);
  pendingPics.clear();
  for (const i of items.filter((x) => x.kind === "token" && x.image && !m.has(x.name.toLowerCase()))) {
    pendingPics.set(i.name.toLowerCase(), path.join(cfg().pending, i.image));
    m.set(i.name.toLowerCase(), { name: i.name, f: { type: i.new.type, pt: i.new.pt, color: i.new.color } });
  }
  return m;
}
const relatedOf = (e) => (e.f.related ?? "").split("|").filter(Boolean);
/** The token kinds (more than one picture) a card makes: [{base, variants:[{name, pt, color, uses}], current, suggested}].
 *  current = the variant that lists the card now; suggested = when none does, a variant no card uses yet (new art is nearly always for the new card). */
function tokenArtBases(tokens, cardName, text) {
  const groups = new Map();
  for (const e of tokens.values()) {
    if (!/^Token\b/.test(e.f.type ?? "") || !tokPic(e.name)) continue;
    const b = tokBase(e.name);
    if (!groups.has(b)) groups.set(b, []);
    groups.get(b).push(e);
  }
  const out = [], ck = key(cardName ?? "");
  for (const [base, list] of groups) {
    if (list.length < 2) continue;
    const mine = list.find((e) => relatedOf(e).some((r) => key(r) === ck));
    const says = new RegExp("\\b" + base.replace(/[.*+?^${}()|[\]\\]/g, "\\$&") + "\\b[^.\\n]{0,25}\\btokens?\\b", "i").test(text ?? "") || (base === "Weapon" && /\barm(s|ed)?\b/i.test(text ?? "")); // "arm target creature" makes a Weapon without naming it
    const names = new RegExp("\\b" + base.replace(/[.*+?^${}()|[\]\\]/g, "\\$&") + "\\b", "i").test(text ?? "");
    if (!says && !(mine && names)) continue; // a stale "related" entry for a card whose text no longer mentions the token is not a question (Classy Theater, 2026-12-13)
    list.sort((a, b) => (+/\d*$/.exec(a.name)[0] || 0) - (+/\d*$/.exec(b.name)[0] || 0));
    out.push({ base, variants: list.map((e) => ({ name: e.name, pt: e.f.pt ?? "", color: e.f.color ?? "", uses: relatedOf(e) })),
      current: mine?.name ?? null, suggested: mine ? null : list.find((e) => !relatedOf(e).length)?.name ?? null });
  }
  return out;
}
/** Applies one item to the pool (cards and tokens Maps, changed in place); throws if it can't be. A double-faced item (it.dfc) also
 *  writes its back face: layout=double-faced and back=NAME on the front's entry, and the back face's own entry (backface=1) in the tokens file. */
function applyToPool(cards, tokens, it) {
  applyToPool1(cards, tokens, it);
  if (!it.dfc || (it.kind !== "new" && it.kind !== "edit")) return;
  const lc = (n) => n.toLowerCase(), d = it.dfc, front = cards.get(lc(it.name)), ex = tokens.get(lc(d.name));
  if (cards.has(lc(d.name))) throw new Error(`the back face's name "${d.name}" is already a card in the card list`);
  if (ex && !ex.f.backface) throw new Error(`the back face's name "${d.name}" is already a token or emblem`);
  front.f.layout = "double-faced"; front.f.back = d.name;
  const isLand = /\bLand\b/.test(d.type ?? "");
  const color = ex?.f.color || (isLand ? colorField(landColors({ name: d.name, cost: "", type: d.type, text: d.text })) : newColor("", d.cost, d.type, d.text));
  tokens.set(lc(d.name), { name: d.name, f: { ...(ex?.f ?? {}), type: normType(d.type ?? ""), pt: (d.pt ?? "").trim(), text: normText(d.text ?? ""), color, backface: "1" } });
}
function applyToPool1(cards, tokens, it) {
  const lc = (n) => n.toLowerCase();
  if (it.kind === "token") { // a token or emblem picture: a new one, or new art (and maybe text) for one the list has
    const ex = tokens.get(lc(it.name)), n = it.new;
    if (ex?.f.backface || (!ex && cards.has(lc(it.name)))) throw new Error("this name already belongs to a card or a back face");
    tokens.set(lc(it.name), { name: ex?.name ?? it.name, f: { ...(ex?.f ?? {}), type: normType(n.type ?? ""), pt: (n.pt ?? "").trim(), text: normText(n.text ?? ""), color: n.color ?? "" } });
    return;
  }
  if (it.kind === "new") {
    if (cards.has(lc(it.name))) throw new Error("a card with this name is already in the card list");
    const n = it.new;
    cards.set(lc(it.name), { name: it.name, f: {
      cost: (n.cost ?? "").trim(), type: normType(n.type ?? ""), pt: (n.pt ?? "").trim(), text: normText(n.text ?? ""), rarity: (n.rarity || "Rare").trim(),
      color: it.basic ? BASIC_COLOR[/^[A-Za-z]+/.exec(it.name)[0].toLowerCase()] : newColor("", n.cost, n.type, n.text), tags: it.basic ? "" : "NEW",
    } });
    if (!it.basic) { const e = cards.get(lc(it.name)); autoTag(e, true); e.f.tags = markNewChanged(e.f.tags, null, null); }
    return;
  }
  if (it.kind === "tokenart") { // token art for a card: {choices: {Food: "Food3"}} makes the card use that picture of the token, and no other
    if (!cards.has(lc(it.name))) throw new Error(`"${it.name}" is not in the card list`);
    for (const [base, pick] of Object.entries(it.choices ?? {})) {
      const chosen = tokens.get(lc(pick));
      if (!chosen || tokBase(chosen.name) !== base) throw new Error(`there is no token picture "${pick}"`);
      for (const e of tokens.values()) if (tokBase(e.name) === base && /^Token\b/.test(e.f.type ?? "")) e.f.related = relatedOf(e).filter((r) => key(r) !== key(it.name)).join("|");
      chosen.f.related = [...relatedOf(chosen), it.name].join("|");
    }
    return;
  }
  if (it.kind === "tags") { // Brett's own tag edit (review page): the tags and search color he set replace the card's (applied after the other items, so they win over the automatic ones)
    const e = cards.get(lc(it.name));
    if (!e) throw new Error(`"${it.name}" is not in the card list`);
    e.f.tags = tagList((it.tagsNew ?? []).join(" ")).join(" ");
    if (typeof it.colorNew === "string") e.f.color = it.colorNew;
    return;
  }
  const cur = cards.get(lc(it.oldName));
  if (!cur) throw new Error(`"${it.oldName}" is not in the card list any more`);
  if (it.kind === "remove") { cards.delete(lc(it.oldName)); return; }
  const before = { cost: cur.f.cost ?? "", type: cur.f.type ?? "", pt: cur.f.pt ?? "", text: cur.f.text ?? "" };
  for (const f of EDIT_FIELDS) {
    if (norm[f](it.new[f]) === norm[f](cur.f[f] ?? "")) continue;
    if (f === "cost" && colorLetters(cur.f.color) === colorLetters(cur.f.cost)) cur.f.color = newColor(cur.f.color, it.new.cost, it.new.type, it.new.text);
    cur.f[f] = f === "type" ? normType(it.new.type ?? "") : f === "text" ? normText(it.new.text ?? "") : (it.new[f] ?? "").trim();
  }
  if (changedFields(it).some((f) => f !== "rarity")) { autoTag(cur, false); cur.f.tags = markNewChanged(cur.f.tags, before, { cost: cur.f.cost ?? "", type: cur.f.type ?? "", pt: cur.f.pt ?? "", text: cur.f.text ?? "" }); }
  if (it.new.rarity && norm.rarity(it.new.rarity) !== norm.rarity(cur.f.rarity ?? "")) cur.f.rarity = it.new.rarity.trim();
  if (it.name !== it.oldName) {
    if (cards.has(lc(it.name)) && lc(it.name) !== lc(it.oldName)) throw new Error(`renaming to "${it.name}" collides with an existing card`);
    cards.delete(lc(cur.name));
    const old = cur.name;
    cur.name = it.name;
    cards.set(lc(it.name), cur);
    for (const e of [...cards.values(), ...tokens.values()]) { // other entries that name it (related tokens, back faces)
      if (e.f.back === old) e.f.back = it.name;
      if (e.f.related) e.f.related = e.f.related.split("|").map((r) => (r === old ? it.name : r)).join("|");
    }
  }
}

function verifyPoolItem(it, cards, tokens) {
  if (it.kind === "token") { const t = tokens.get(it.name.toLowerCase()); return t && ["type", "pt", "text"].every((f) => norm[f](t.f[f] ?? "") === norm[f](it.new[f] ?? "")) ? null : "token not as set"; }
  if (it.kind === "tokenart") return Object.entries(it.choices ?? {}).every(([, p]) => relatedOf(tokens.get(p.toLowerCase())).some((r) => key(r) === key(it.name))) ? null : "token art not as set";
  if (it.kind === "tags") { const e = cards.get(it.name.toLowerCase()); return e && tagList(e.f.tags).join(" ") === tagList(it.tagsNew.join(" ")).join(" ") ? null : "tags not as set"; }
  if (it.kind === "remove") return cards.has(it.oldName.toLowerCase()) ? "still in the card list" : null;
  const e = cards.get(it.name.toLowerCase());
  if (!e) return "not found after the change";
  if (it.dfc) { const b = tokens.get(it.dfc.name.toLowerCase()); if (!b || e.f.back !== it.dfc.name || e.f.layout !== "double-faced") return "back face not linked"; for (const f of ["type", "pt", "text"]) if (norm[f](b.f[f] ?? "") !== norm[f](it.dfc[f] ?? "")) return `back face ${f} reads "${b.f[f] ?? ""}" after the change`; }
  for (const f of [...EDIT_FIELDS, ...(it.kind === "new" || it.new.rarity ? ["rarity"] : [])]) if (norm[f](e.f[f] ?? "") !== norm[f](it.new[f])) return `${f} reads "${e.f[f] ?? ""}" after the change`;
  return null;
}

/** The names a launch may change on the website: each item's card (both names when renamed); a basic land version is
 *  "Forest|TBLD Forest31.jpg", so only that version's picture may change. */
function allowedNames(done) {
  return [...tokenUsers(done.filter((i) => i.kind === "token")), ...done.flatMap((i) => [i.name, i.oldName]).filter(Boolean)].flatMap((n) => {
    const b = BASIC.exec(n);
    return b && b[2] ? [`${b[1][0].toUpperCase()}${b[1].slice(1).toLowerCase()}|TBLD ${n}.jpg`] : [n];
  });
}
/** "Card|token Weapon" for every card the website shows one of these tokens' pictures on: replacing that picture changes those cards too. */
function tokenUsers(items) {
  const file = path.join(cfg().site || path.resolve(ROOT, "..", "tumbledmtg"), "data", "cards.json");
  if (!items.length || !exists(file)) return [];
  const j = JSON.parse(read(file)), pics = new Set(items.map((i) => `tbld ${i.name}.jpg`.toLowerCase()));
  return (Array.isArray(j) ? j : j.cards).flatMap((c) => (c.tokens ?? []).filter((t) => pics.has((t.pictureFile ?? "").toLowerCase())).map((t) => `${c.name}|token ${t.name}`));
}
const pick = (c) => ({ cost: c.cost, type: c.type, pt: c.pt, text: c.text, rarity: c.rarity });
const isMulti = (c) => c.type.includes(" // ") || !!c.layout || /_/.test(c.name);

// ---------------------------------------------------------------------------------------------------------------
// The pending patch

const scriptFile = (n) => "tbld_" + n.toLowerCase().replace(/'/g, "").replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "") + ".txt";

function nextArchiveId() {
  const dir = cfg().archive;
  const ids = exists(dir) ? fs.readdirSync(dir).map((f) => /^patch-(\d+)$/.exec(f)).filter(Boolean).map((m) => +m[1]) : [];
  return Math.max(0, ...ids) + 1;
}
/** A basic land has one rarity, "Basic", whatever the gear on its picture looks like (Brett, 2026-12-11: some Swamps were turned into Commons and Uncommons). */
const isBasicLand = (it) => BASIC.test(it.name ?? "") || /^Basic Land/i.test(it.new?.type ?? "") || /^Basic Land/i.test(it.old?.type ?? "");
function basicRarity(it) { if (isBasicLand(it) && it.new) it.new.rarity = it.old?.rarity || "Basic"; return it; }
function loadPatch() {
  const C = cfg();
  if (exists(C.file)) {
    const patch = JSON.parse(read(C.file));
    patch.items.forEach(basicRarity);
    backfillGear(patch, C);
    return patch;
  }
  return { id: nextArchiveId(), created: today(), nextId: 1, items: [], dropCorrections: [] };
}
/** Items staged before the gear was read into the item get it now (once): the gear sets the rarity, and a card whose rarity changes needs approving again. */
function backfillGear(patch, C) {
  let dirty = false;
  for (const it of patch.items) {
    if (it.gear !== undefined || !it.image || (it.kind !== "edit" && it.kind !== "new") || it.basic || isBasicLand(it) || !it.new) continue;
    const img = path.join(C.pending, it.image);
    if (!exists(img)) continue;
    it.gear = gearRarity(img); dirty = true;
    if (!it.gear) { it.flags = [...(it.flags ?? []), it.kind === "new" ? "Couldn't read the rarity from the gear on the picture. Check the rarity." : "Couldn't read the rarity from the gear on the picture, so the rarity stays as the site has it. Check it."]; continue; }
    if (norm.rarity(it.new.rarity) !== norm.rarity(it.gear)) { it.new.rarity = it.gear; it.approved = false; }
  }
  if (dirty) save(patch);
}
function save(patch) {
  mkdir(cfg().pending);
  fs.writeFileSync(cfg().file, JSON.stringify(patch, null, 1));
}
function ensureDirs() {
  const C = cfg();
  for (const d of [C.drop, C.inbox, C.pics, C.live, C.archive]) mkdir(d);
}
function moveFile(from, to) {
  try { fs.renameSync(from, to); } catch { fs.copyFileSync(from, to); fs.unlinkSync(from); }
}
const itemKey = (it) => it.kind === "tags" || it.kind === "tokenart" || it.kind === "token" ? it.kind + ":" + key(it.name) : key(it.kind === "edit" || it.kind === "remove" ? it.oldName : it.name);
const tagList = (t) => [...new Set((t ?? "").split(/\s+/).filter(Boolean).map((x) => x.toUpperCase()))].sort();
/** The tags and search color a pending new/edit item gives its card (autoTag included), or null if it can't be applied. */
function predicted(it, c) {
  try {
    const cards = new Map();
    if (it.kind === "edit") { if (!c) return null; cards.set(it.oldName.toLowerCase(), { name: c.name, f: { cost: c.cost, type: c.type, pt: c.pt, text: c.text, rarity: c.rarity, color: c.color, tags: c.tags } }); }
    applyToPool(cards, new Map(), JSON.parse(JSON.stringify(it)));
    const e = cards.get(it.name.toLowerCase());
    return e ? { tags: tagList(e.f.tags), color: e.f.color ?? "" } : null;
  } catch { return null; }
}
const changedFields = (it) => {
  if (it.kind !== "edit" || !it.old || !it.new) return [];
  const out = EDIT_FIELDS.filter((f) => norm[f](it.new[f]) !== norm[f](it.old[f]));
  if (it.new.rarity && norm.rarity(it.new.rarity) !== norm.rarity(it.old.rarity)) out.push("rarity"); // from the gear on the picture, or Brett's pick
  if (it.dfc && (!it.dfc.old || ["type", "pt", "text"].some((k) => norm[k](it.dfc[k] ?? "") !== norm[k](it.dfc.old[k] ?? "")))) out.push("back face");
  if (it.name !== it.oldName) out.unshift("name");
  return out;
};

/** The pictures an item holds in Pending: its own, and a double-faced item's back face. */
const imagesOf = (it) => [it.image, it.dfc?.image].filter(Boolean);
/** The faces of an item as [card name, rules text] (a double-faced card makes its tokens from either face). */
const faceTexts = (it) => (it.dfc ? [[it.name, it.dfc.frontText ?? it.new?.text], [it.dfc.name, it.dfc.text]] : [[it.name, it.new?.text]]);
/** Adds an item (new id; replaces an item for the same card) and returns it. */
function addItem(patch, it) {
  it.id = "i" + patch.nextId++;
  it.approved = false;
  it.key = itemKey(it);
  const same = patch.items.findIndex((o) => o.key === it.key);
  if (same >= 0) {
    const o = patch.items[same];
    for (const im of imagesOf(o)) fs.rmSync(path.join(cfg().pending, im), { force: true });
    it.flags = [...(it.flags ?? []), `Replaces an earlier staged ${o.source === "corrections" ? "correction" : "item"} for this card.`];
    patch.items.splice(same, 1);
  }
  patch.items.push(it);
  return it;
}
function stageBackImage(it, img) {
  const ext = path.extname(img).toLowerCase(), dest = path.join(cfg().pics, it.id + "b" + ext);
  moveFile(img, dest);
  it.dfc.image = "pics/" + it.id + "b" + ext;
}
function stageImage(it, img) {
  const ext = path.extname(img).toLowerCase();
  const dest = path.join(cfg().pics, it.id + ext);
  moveFile(img, dest);
  it.image = "pics/" + it.id + ext;
}

// ---------------------------------------------------------------------------------------------------------------
// Staging: Drop -> inbox -> items

/** Turns a literal backslash-n in every string of a transcription into a real line break. */
function unescapeNewlines(v) {
  if (typeof v === "string") return v.split(String.fromCharCode(92) + "n").join(String.fromCharCode(10));
  if (Array.isArray(v)) return v.map(unescapeNewlines);
  if (v && typeof v === "object") return Object.fromEntries(Object.entries(v).map(([k, x]) => [k, unescapeNewlines(x)]));
  return v;
}

function near(db, name, nw) {
  const strong = [], close = [];
  for (const c of db.cards.values()) {
    if (isMulti(c)) continue;
    const same = nw && EDIT_FIELDS.every((f) => norm[f](c[f]) === norm[f](nw[f])) && (c.text || c.cost);
    const d = lev(key(name), key(c.name));
    if (same) strong.push(c.name); else if (d <= Math.max(2, Math.floor(key(name).length * 0.15))) close.push([d, c.name]);
  }
  return { strong, close: close.sort((a, b) => a[0] - b[0]).map((x) => x[1]).slice(0, 5) };
}

/** The pool's picture manifest: lowercase "tbld <name>.jpg" -> hash of the source picture (the first 16 hex of its SHA-1). */
function manifest() {
  const m = new Map(), f = path.join(ROOT, "tbld-pool/pictures.txt");
  if (exists(f)) for (const l of read(f).split(/\r?\n/)) { const p = l.split("\t"); if (p.length === 3) m.set(p[0].toLowerCase(), { target: p[0], hash: p[2].split("/")[0] }); }
  return m;
}
const sha16 = (f) => crypto.createHash("sha1").update(fs.readFileSync(f)).digest("hex").slice(0, 16);

/** Rarity from the picture's gear set symbol (black Common, silver Uncommon, gold Rare), or "" when it can't be read. */
function gearRarity(img) {
  const r = spawnSync("java", [path.join(HERE, "GearRarity.java"), img], { encoding: "utf8", windowsHide: true });
  const v = (r.stdout ?? "").trim().split("	")[1];
  return v === "Common" || v === "Uncommon" || v === "Rare" ? v : "";
}

/**
 * A split, aftermath, fuse or adventure card is one picture and one entry in the pool (as for Consign // Oblivion):
 * cost "A // B", type "A // B", text "A's text\n---\nB's text", named "A_B" (an adventure card is named for its creature).
 * The transcriber gives the two faces separately; this turns them into the one card the rest of the pipeline works on.
 * Double-faced cards (two pictures, the back face in tokens.txt) are still handled by Claude.
 */
const COMBINED_LAYOUTS = ["split", "aftermath", "fuse", "adventure"];
function combineFaces(t) {
  if (!t || t.kind !== "multiface" || !COMBINED_LAYOUTS.includes(t.layout) || !Array.isArray(t.faces) || t.faces.length !== 2) return t;
  const [a, b] = t.faces, f = (x, k) => (x?.[k] ?? "").trim();
  return { ...t, kind: "card", multi: true,
    name: t.layout === "adventure" ? f(a, "name") : `${f(a, "name")}_${f(b, "name")}`,
    cost: f(a, "cost") || f(b, "cost") ? `${f(a, "cost")} // ${f(b, "cost")}` : "",
    type: `${f(a, "type")} // ${f(b, "type")}`, pt: f(a, "pt") || f(b, "pt"),
    text: `${f(a, "text")}\n---\n${f(b, "text")}` };
}

/**
 * A side-by-side picture of the two faces of a double-faced card (MSE's export) is cut at the empty strip between them into two
 * pictures, named "TBLD ~half1 ..." and "TBLD ~half2 ..." until they are read (renamed to their card names then). Returns true when it was split.
 */
function splitCombined(dir, f) {
  if (process.platform !== "win32") return false;
  const stem = f.replace(IMG, ""), img = path.join(dir, f), a = path.join(dir, `TBLD ~half1 ${stem}.png`), b = path.join(dir, `TBLD ~half2 ${stem}.png`);
  const r = spawnSync("powershell.exe", ["-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", path.join(HERE, "split.ps1"), img, a, b], { encoding: "utf8", windowsHide: true, timeout: 60e3 });
  if (r.status !== 0 || !/^split /m.test(r.stdout ?? "") || !exists(a) || !exists(b)) return false;
  fs.rmSync(img); fs.rmSync(img + ".json", { force: true });
  return true;
}
/** Gives a picture cut from a combined one the name of the card it shows, once it has been read. */
function nameHalves(dir) {
  for (const f of fs.readdirSync(dir).filter((x) => /^TBLD ~half\d /.test(x) && IMG.test(x))) {
    const tj = path.join(dir, f + ".json");
    if (!exists(tj)) continue;
    let n = ""; try { n = dropPunct(String(JSON.parse(read(tj)).name ?? "").replace(/\*/g, "")).replace(/[\\/:?"<>|]/g, ""); } catch {}
    if (!n) continue;
    const to = path.join(dir, `TBLD ${n}${path.extname(f)}`);
    fs.rmSync(to, { force: true }); fs.rmSync(to + ".json", { force: true });
    fs.renameSync(path.join(dir, f), to); fs.renameSync(tj, to + ".json");
  }
}

/**
 * A dropped token or emblem picture. The file name is its entry in tokens.txt ("Weapon10"). Another picture of a token the
 * list already has takes that token's type, P/T, text and colour (reminder text printed on the picture doesn't count as a
 * difference). Which cards show the picture is never chosen here: that is Brett's pick in the Token art row.
 */
function fromToken(item, t, db) {
  const name = item.name, flags = item.flags, tokens = readPool(TOKENS_POOL), cur = tokens.get(name.toLowerCase());
  if (cur?.f.backface || (!cur && db.find(name))) return { ...item, kind: "other", oldName: null, old: null, new: null, flags: [...flags, `This is a ${t.kind} picture, but "${name}" is already the name of a card or a card's back face. Give the file its own name, or ask Claude.`] };
  const head = t.kind === "emblem" ? "Emblem" : "Token";
  let type = normType(t.type ?? "");
  if (!new RegExp(`^${head}\\b`, "i").test(type)) type = type ? `${head} ${type}` : head;
  const got = { type, pt: (t.pt ?? "").trim(), text: curly(normText(t.text ?? "")), color: colorField(["W", "U", "B", "R", "G"].filter((c) => (t.color ?? "").toUpperCase().includes(c))) };
  const plain = (s) => norm.text((s ?? "").replace(/\s*\([^)]*\)/g, "")).toLowerCase();
  const fits = (e) => norm.type(e.f.type ?? "").toLowerCase() === norm.type(got.type).toLowerCase() && norm.pt(e.f.pt ?? "") === norm.pt(got.pt) && plain(e.f.text) === plain(got.text);
  const entry = (e) => ({ type: e.f.type ?? "", pt: e.f.pt ?? "", text: e.f.text ?? "", color: e.f.color ?? "" });
  const siblings = [...tokens.values()].filter((e) => tokBase(e.name) === tokBase(name) && e.name !== cur?.name && new RegExp(`^${head}\\b`).test(e.f.type ?? ""));
  const twin = cur ? (fits(cur) ? cur : null) : siblings.find(fits);
  const nw = twin ? entry(twin) : got;
  if (t.confidence && t.confidence !== "high") flags.push(`Transcription confidence ${t.confidence}${t.notes ? ": " + t.notes : ""}. Check the text against the picture.`);
  if (cur && !twin) flags.push(`"${cur.name}" is already in the list and this picture reads differently. Approving replaces its picture and text.`);
  else if (cur) flags.push(`Replaces the picture "${cur.name}" has now.`);
  else if (!twin && siblings.length) flags.push(`This reads differently from the other "${tokBase(name)}" pictures. Check it against the picture.`);
  return { ...item, kind: "token", name: cur?.name ?? name, oldName: null, old: cur ? entry(cur) : null, new: nw };
}

/** Builds an item from a dropped picture and its transcription (null for a basic land, which needs none). */
function fromImage(file, t, db, hash, mf) {
  if (t && typeof t.name === "string" && t.name.includes("*")) t = { ...t, name: t.name.replace(/\s*\*+\s*/g, " ").trim() }; // the stored name never has the asterisk; it says nothing about rarity (commons can have one)
  const base = file.replace(IMG, "");
  const fileName = /^TBLD (.+)$/i.exec(base)?.[1]?.trim() ?? null;
  const flags = [];
  const bm = BASIC.exec(fileName ?? "");
  const name = bm ? bm[1][0].toUpperCase() + bm[1].slice(1).toLowerCase() + bm[2] : fileName ?? dropPunct(t?.name ?? base);
  const item = { source: "image", file, name, flags };
  const other = (why) => ({ ...item, kind: "other", oldName: null, old: null, new: null, flags: [...flags, why] });
  const hit = db.find(name);
  if (bm) {
    if (hit) return { ...item, kind: "edit", name: hit.name, oldName: hit.name, old: pick(hit), new: pick(hit), flags: [...flags, "Picture only (a basic land)."] };
    const kind = bm[1][0].toUpperCase() + bm[1].slice(1).toLowerCase();
    return { ...item, kind: "new", oldName: null, old: null, basic: true, new: { cost: "", type: "Basic Land - " + kind, pt: "", text: "", rarity: "Basic" } };
  }
  if (t?.kind === "token" || t?.kind === "emblem") return fromToken(item, t, db);
  if (!t || t.kind !== "card") return other(`The transcriber read this as "${t?.kind ?? "unknown"}", which the pipeline doesn't handle yet${t?.notes ? ": " + t.notes : ""}. Ask Claude.`);
  const byTitle = t.name ? db.find(dropPunct(t.name)) : null;
  if (byTitle && !hit && fileName) flags.push(`The picture's title is "${t.name}", an existing card, but the file is called "${file}". If this is an edit of ${byTitle.name}, put its name in "Matched to".`);
  else if (fileName && t.name && lev(key(fileName), key(dropPunct(t.name))) > 2) flags.push(`The picture says "${t.name}" but the file is called "${file}".`);
  if (t.confidence && t.confidence !== "high") flags.push(`Transcription confidence ${t.confidence}${t.notes && !/flavou?r|instruction|omit/i.test(t.notes) ? ": " + t.notes : ""}. Check the text against the picture.`);
  else if (t.notes && !/flavou?r|instruction|omit/i.test(t.notes)) flags.push(t.notes); // a note about flavor text or the reader's own instructions is noise, not a warning
  if (t.flavor && t.text) { const fl = String(t.flavor).replace(/\s+/g, " ").trim().replace(/^\(|\)$/g, ""); t = { ...t, text: String(t.text).split("\n").filter((l) => !fl || l.replace(/\s+/g, " ").trim().replace(/^\(|\)$/g, "") !== fl).join("\n") }; } // flavor text never enters rules text
  const nw = { cost: (t.cost ?? "").trim(), type: normType(t.type ?? ""), pt: (t.pt ?? "").trim(), text: curly(normText(t.text ?? "")), rarity: "" };
  if (!nw.type) flags.push("No type line was read.");
  if (t.multi && hit && nw.cost.includes("//")) { // a half's small cost symbol is the part the transcriber misses most: keep the pool's cost for a half it left blank
    const was = hit.cost.split("//").map((x) => x.trim()), got = nw.cost.split("//").map((x) => x.trim());
    const fixed = got.map((c, i) => c || was[i] || "");
    if (fixed.join(" // ") !== got.join(" // ")) { flags.push(`The mana cost of half ${got.findIndex((c, i) => !c && was[i]) + 1} was not read from the picture; kept the pool's "${was.filter((w, i) => !got[i]).join(", ")}". Check it on the picture.`); nw.cost = fixed.join(" // "); }
  }
  if (hit) {
    if (isMulti(hit) && (!t.multi || hit.layout)) return other("This card has a second picture or a back face (double-faced); the pipeline doesn't handle those yet. Ask Claude.");
    if (t.multi && !isMulti(hit)) flags.push("The pool has this card as a single-faced card, but the picture has two halves. Check that it is the right card.");
    const old = pick(hit);
    for (const f of EDIT_FIELDS) if (norm[f](nw[f]) === norm[f](old[f])) nw[f] = old[f]; // formatting-only differences are not edits
    nw.rarity = t.gear || old.rarity; // the gear alone decides; unreadable gear leaves the card's rarity as it is
    if (!t.gear) flags.push(`Couldn't read the rarity from the gear on the picture, so the rarity stays ${old.rarity || "as it is"}. Check it against the picture.`);
    return { ...item, kind: "edit", name: hit.name, oldName: hit.name, old, gear: t.gear || "", new: nw };
  }
  const { strong, close } = near(db, name, nw);
  const sameArt = hash && [...mf.values()].filter((v) => v.hash === hash).map((v) => v.target.slice(5, -4));
  if (sameArt?.length && !strong.length) strong.push(...sameArt);
  if (strong.length) {
    flags.push(`Same cost, type, P/T and text as "${strong[0]}", so this is treated as an edit of it (a rename, or new art). If it is a different card, clear "Matched to".`);
    const hitOld = db.find(strong[0]);
    if (!t.gear) flags.push(`Couldn't read the rarity from the gear on the picture, so the rarity stays ${hitOld.rarity || "as it is"}. Check it against the picture.`);
    return { ...item, kind: "edit", oldName: hitOld.name, old: pick(hitOld), gear: t.gear || "", new: { ...nw, rarity: t.gear || hitOld.rarity } };
  }
  if (close.length) flags.push(`The name is close to ${close.map((c) => `"${c}"`).join(", ")}. If this is an edit of one of them, put its name in "Matched to".`);
  // Rarity comes only from the colour of the gear (set symbol) on the picture; the transcriber is not asked for it.
  if (t.gear) nw.rarity = t.gear;
  else flags.push("Couldn't read the rarity from the gear on the picture. Pick the rarity on this card before approving it.");
  return { ...item, kind: "new", oldName: null, old: null, gear: t.gear || "", new: nw };
}

// ---------------------------------------------------------------------------------------------------------------
// Double-faced cards (2026-12-13): the two faces are dropped as two pictures. Each picture's bottom tab shows the OTHER face's
// type, cost and first ability (the transcriber reports it as "tab"), so two pictures whose tabs describe each other are one card.

const costKey = (c) => (c ?? "").toUpperCase().replace(/[{}\s]/g, "");
const typeWords = (t) => (t ?? "").toLowerCase().split(/[^a-z]+/).filter(Boolean);
const hasTab = (t) => !!t && !!(t.tab?.type || t.tab?.cost);
/** Does a picture's tab ("tab") describe the card shown by the other picture ("o")? The type words must all be on the other face's type line; costs must agree when both were read. */
function tabFits(tab, o) {
  const tw = typeWords(tab?.type), ow = typeWords(o?.type);
  if (!tw.length || !tw.every((w) => ow.includes(w))) return false;
  return !(tab.cost && o.cost && costKey(tab.cost) !== costKey(o.cost));
}
const faceName = (f, t) => { const base = f.replace(IMG, ""); return /^TBLD (.+)$/i.exec(base)?.[1]?.trim() ?? dropPunct(t?.name ?? base); };
/** Pairs the staged pictures that are the two faces of one card: [{front, back, why}]. entries: [{f, t, name}]. */
function pairFaces(entries, db) {
  const free = entries.filter((e) => e.t?.kind === "card"), pairs = [], used = new Set();
  const poolFront = (a, b) => { const c = db.find(a.name); return !!c?.back && key(c.back) === key(b.name); };
  for (const a of free) {
    if (used.has(a)) continue;
    for (const b of free) {
      if (b === a || used.has(b)) continue;
      const pool = poolFront(a, b) || poolFront(b, a), tabs = hasTab(a.t) && hasTab(b.t) && tabFits(a.t.tab, b.t) && tabFits(b.t.tab, a.t);
      if (!pool && !tabs) continue;
      let front = a, back = b, why = "the first picture dropped is taken as the front";
      if (poolFront(b, a)) { front = b; back = a; why = "the pool already has it as the front"; }
      else if (poolFront(a, b)) why = "the pool already has it as the front";
      else if (/\bLand\b/.test(b.t.type ?? "") && !/\bLand\b/.test(a.t.type ?? "")) { front = b; back = a; why = "the land face is the front of a modal double-faced card"; }
      else if (/\bLand\b/.test(a.t.type ?? "") && !/\bLand\b/.test(b.t.type ?? "")) why = "the land face is the front of a modal double-faced card";
      pairs.push({ front, back, why }); used.add(a); used.add(b);
      break;
    }
  }
  return pairs;
}
/** One double-faced item from the two pictures: the front's pool entry gets "A // B" as its type for a modal card (a transforming creature keeps its front type), both texts joined by "---", and the back face gets its own entry (item.dfc). */
function fromPair(P, db, mf) {
  const { front: F, back: B } = P, flags = [];
  const clean = (t) => {
    let text = t.text ?? "";
    if (t.flavor && text) { const fl = String(t.flavor).replace(/\s+/g, " ").trim().replace(/^\(|\)$/g, ""); text = text.split("\n").filter((l) => !fl || l.replace(/\s+/g, " ").trim().replace(/^\(|\)$/g, "") !== fl).join("\n"); }
    return { cost: (t.cost ?? "").trim(), type: normType(t.type ?? ""), pt: (t.pt ?? "").trim(), text: curly(normText(text)) };
  };
  const item = { source: "image", file: F.f, backFile: B.f, name: F.name, flags };
  const other = (why) => ({ ...item, kind: "other", oldName: null, old: null, new: null, flags: [...flags, why] });
  for (const E of [F, B]) {
    if (E.t.confidence && E.t.confidence !== "high") flags.push(`Transcription of "${E.name}" confidence ${E.t.confidence}${E.t.notes && !/flavou?r|instruction|omit/i.test(E.t.notes) ? ": " + E.t.notes : ""}. Check the text against the picture.`);
    else if (E.t.notes && !/flavou?r|instruction|omit|tab/i.test(E.t.notes)) flags.push(E.t.notes);
    if (E.t.name && lev(key(E.name), key(dropPunct(E.t.name))) > 2) flags.push(`The picture says "${E.t.name}" but the file is called "${E.f}".`);
  }
  const fa = clean(F.t), ba = clean(B.t);
  if (!fa.type || !ba.type) flags.push("No type line was read for one of the faces.");
  const modal = !(/Creature/.test(fa.type) && /Creature/.test(ba.type) && !/Land/.test(fa.type + ba.type)); // two creatures: a transforming card, whose front keeps its own type; anything else is modal (Land // Sorcery)
  const nw = { cost: fa.cost, type: modal ? `${fa.type} // ${ba.type}` : fa.type, pt: fa.pt, text: `${fa.text}\n---\n${ba.text}`, rarity: "" };
  const dfc = { name: B.name, cost: ba.cost, type: ba.type, pt: ba.pt, text: ba.text, frontText: fa.text, old: null };
  const tk = readPool(TOKENS_POOL).get(B.name.toLowerCase());
  if (tk?.f.backface) dfc.old = { type: tk.f.type ?? "", pt: tk.f.pt ?? "", text: tk.f.text ?? "" };
  if (dfc.old) for (const k of ["type", "pt", "text"]) if (norm[k](dfc[k]) === norm[k](dfc.old[k])) dfc[k] = dfc.old[k]; // formatting-only differences are not edits
  const bf = db.find(B.name);
  if (bf) return other(`A card called "${bf.name}" is already in the card pool, but it is the back face of this card. Ask Claude.`);
  flags.push(`Double-faced card: "${F.name}" is the front and "${B.name}" the back (${P.why}). If that is the wrong way round, tell Claude.`);
  const hit = db.find(F.name);
  if (hit) {
    if (hit.back && key(hit.back) !== key(B.name)) return other(`The pool has "${hit.name}" with the back face "${hit.back}", but these pictures say the back face is "${B.name}". Ask Claude.`);
    if (!isMulti(hit)) flags.push("The pool has this card as a single-faced card, but there are two pictures now. Check that it is the right card.");
    const old = pick(hit);
    for (const f of EDIT_FIELDS) if (norm[f](nw[f]) === norm[f](old[f])) nw[f] = old[f];
    const gear = F.t.gear || B.t.gear || "";
    nw.rarity = gear || old.rarity;
    if (!gear) flags.push(`Couldn't read the rarity from the gear on the picture, so the rarity stays ${old.rarity || "as it is"}. Check it against the picture.`);
    return { ...item, kind: "edit", name: hit.name, oldName: hit.name, old, gear, new: nw, dfc };
  }
  const { close } = near(db, F.name, null);
  if (close.length) flags.push(`The name is close to ${close.map((c) => `"${c}"`).join(", ")}. If this is an edit of one of them, put its name in "Matched to".`);
  const gear = F.t.gear || B.t.gear || "";
  if (gear) nw.rarity = gear; else flags.push("Couldn't read the rarity from the gear on the picture. Pick the rarity on this card before approving it.");
  return { ...item, kind: "new", oldName: null, old: null, gear, new: nw, dfc };
}

function stageRemovals(patch, db, names) {
  const missing = [];
  for (const raw of names) {
    const n = raw.replace(/^TBLD\s+/i, "").trim();
    const c = db.find(n);
    if (!c) { missing.push(raw); continue; }
    const it = addItem(patch, { kind: "remove", source: "remove-list", name: c.name, oldName: c.name, old: pick(c), new: null, flags: [] });
    if (isMulti(c)) it.flags.push("This card has several faces: check its back face in tokens.xml too.");
  }
  return missing;
}

/**
 * A picture with no text change needs no review (Brett, 2026-11-29): new art for a card whose text is unchanged, or a new
 * basic land version. "stage" applies these straight away. Anything the transcriber was unsure of still goes to review.
 */
const sameToken = (it) => ["type", "pt", "text"].every((f) => norm[f](it.new[f] ?? "") === norm[f](it.old[f] ?? ""));
const isArtOnly = (it) => it.kind !== "remove" && it.kind !== "other" && !!it.image && !(it.flags ?? []).some((f) => /confidence|^The picture|No type line|is close to|Same cost, type/.test(f))
  && ((it.kind === "token" && !!it.old && sameToken(it)) || (it.kind === "edit" && it.source === "image" && it.name === it.oldName && !changedFields(it).length) || (it.kind === "new" && it.basic));

async function stage(args = []) {
  const C = cfg();
  ensureDirs();
  const patch = loadPatch(), db = loadCards();
  const say = [];
  for (const f of fs.readdirSync(C.drop)) {
    const p = path.join(C.drop, f);
    if (!fs.statSync(p).isFile()) continue;
    if (/\.txt$/i.test(f)) { // a removal list: one card name per line
      const names = read(p).split(/\r?\n/).map((l) => l.trim()).filter((l) => l && !l.startsWith("#"));
      const missing = stageRemovals(patch, db, names);
      say.push(`${f}: ${names.length - missing.length} removal(s) staged${missing.length ? `; not in the pool, so not staged: ${missing.join(", ")}` : ""}`);
      fs.unlinkSync(p); // the Drop folder is emptied; names that matched no card are reported once, here
    } else if (IMG.test(f)) {
      try { moveFile(p, path.join(C.inbox, f)); fs.rmSync(path.join(C.inbox, f + ".json"), { force: true }); } catch (e) { say.push(`could not move ${f} (${e.code}); run stage again`); }
    }
  }
  for (const f of fs.readdirSync(C.inbox).filter((f) => IMG.test(f) && !exists(path.join(C.inbox, f + ".json")) && !/^TBLD ~half/.test(f) && !BASIC.test(f.replace(/^TBLD /i, "").replace(IMG, "")))) {
    if (splitCombined(C.inbox, f)) say.push(`${f}: two card faces side by side, cut into two pictures`);
  }
  // pictures that need reading are read through the Claude API when a key is saved (transcribe.mjs)
  const toRead = fs.readdirSync(C.inbox).filter((f) => IMG.test(f) && !exists(path.join(C.inbox, f + ".json")) && !BASIC.test(f.replace(/^TBLD /i, "").replace(IMG, ""))).sort();
  if (toRead.length && !backend()) console.log("NEEDS KEY: " + toRead.length + " picture(s) need reading, and Claude Code is not signed in (and no Anthropic API key is saved).");
  else for (const f of toRead) {
    const w = loadWaiting(); delete w.pictures; saveWaiting(w);
    const img = path.join(C.inbox, f);
    try { fs.writeFileSync(img + ".json", JSON.stringify(await transcribe(img), null, 1)); say.push(`${f}: read by Claude`); }
    catch (e) {
      const limited = /limit|credit/.test(e.message);
      say.push(`${f}: could not be read (${e.message}); ${limited ? "Card Patches tries again by itself" : "press Stage the drop again to retry"}`);
      if (limited) saveWaiting({ ...loadWaiting(), pictures: { why: e.message, since: new Date().toISOString() } });
      if (/key|credit|limit|signed in/.test(e.message)) break;
    }
  }
  if (!fs.readdirSync(C.inbox).some((f) => IMG.test(f))) { const w = loadWaiting(); delete w.pictures; saveWaiting(w); }
  nameHalves(C.inbox);
  const waiting = [], mf = manifest(), entries = [];
  for (const f of fs.readdirSync(C.inbox).filter((f) => IMG.test(f)).sort()) {
    const img = path.join(C.inbox, f), tj = img + ".json";
    const basic = BASIC.test(f.replace(/^TBLD /i, "").replace(IMG, ""));
    let t = null;
    if (exists(tj)) {
      try { t = JSON.parse(read(tj)); } catch (e) { say.push(`${f}.json is not valid JSON (${e.message})`); waiting.push(img); continue; }
    } else if (!basic) { waiting.push(img); continue; }
    t = unescapeNewlines(combineFaces(t)); // the reader sometimes double-escapes line breaks: a literal backslash-n must become a real line break
    if (t && t.kind === "card") t.gear = gearRarity(img); // the set symbol's colour, read from the pixels, beats what the transcriber thought
    entries.push({ f, img, tj, t, name: faceName(f, t), hash: sha16(img) });
  }
  // two pictures whose bottom tabs describe each other are the two faces of one double-faced card
  const pairs = pairFaces(entries, db), second = new Set(pairs.map((p) => p.back));
  for (const e of entries) {
    if (second.has(e)) continue;
    const { f, img, tj, t, hash } = e, pair = pairs.find((p) => p.front === e);
    let item;
    if (pair) item = fromPair(pair, db, mf);
    else if (hasTab(t) && t.kind === "card") item = { source: "image", file: f, name: e.name, kind: "other", oldName: null, old: null, new: null,
      flags: [`This looks like one face of a double-faced card (its tab shows "${[t.tab.type, t.tab.cost].filter(Boolean).join(" ")}"), but the picture of the other face isn't in this drop. Drop both pictures together.`] };
    else item = fromImage(f, t, db, hash, mf);
    const same = (x) => mf.get(`tbld ${x.name}.jpg`.toLowerCase())?.hash === x.hash;
    if (((item.kind === "edit" && item.name === item.oldName && !changedFields(item).length) || (item.kind === "token" && item.old && sameToken(item))) && same(e) && (!pair || same(pair.back))) {
      say.push(`${f}: unchanged (same picture and text as the pool), skipped`);
      for (const x of pair ? [e, pair.back] : [e]) { fs.rmSync(x.img); fs.rmSync(x.tj, { force: true }); }
      continue;
    }
    const it = addItem(patch, item);
    stageImage(it, img); // before isArtOnly, which needs it.image (until 2026-12-12 new basic versions such as Wastes4 were never ticked)
    if (pair) { it.dfc ??= { name: pair.back.name }; stageBackImage(it, pair.back.img); } // an item that needs Claude still keeps both pictures
    if (isArtOnly(it)) it.approved = true; // picture-only items come ticked (no review needed); they still go out only when Launch is pressed
    for (const x of pair ? [e, pair.back] : [e]) fs.rmSync(x.tj, { force: true });
    say.push(`${f}${pair ? " + " + pair.back.f : ""}: ${it.kind}${it.kind === "edit" ? " of " + it.oldName : ""}${pair ? " (double-faced)" : ""}`);
  }
  save(patch);
  say.forEach((s) => console.log(s));
  if (waiting.length) {
    console.log(`\nNEEDS TRANSCRIPTION (${waiting.length}): read each picture and write <picture>.json as described in tbld-pool/patch/TRANSCRIBE.md, then run stage again:`);
    waiting.forEach((w) => console.log("  " + w));
  }
  console.log(`\nPatch ${patch.id}: ${patch.items.length} item(s) staged.`);
  // Nothing is applied or published here: only the Launch button (or Brett asking Claude to launch) does that.
}

/** The 72 lines of tbld-pool/corrections.txt as items: the picture is right, the XML text is what changes. */
function stageCorrections() {
  const patch = loadPatch(), db = loadCards();
  const items = new Map(), renamed = new Map();
  const warn = (m) => console.log("  skipped: " + m);
  for (const line of read(CORRECTIONS).split(/\r?\n/)) {
    if (!line.trim() || line.startsWith("#")) continue;
    const m = /^([^|]+)\|\s*(\w+)\s*=(.*)$/.exec(line);
    if (!m) { warn(`can't read "${line}"`); continue; }
    const n = m[1].trim(), f = m[2], v = unescapeJava(m[3].trim());
    const card = db.find(renamed.get(n.toLowerCase()) ?? n);
    if (!card) { warn(`${n} is not in the card XML (already fixed there?)`); continue; }
    let it = items.get(card.name.toLowerCase());
    if (!it) items.set(card.name.toLowerCase(), it = { kind: "edit", source: "corrections", name: card.name, oldName: card.name, old: pick(card), new: pick(card), flags: [] });
    if (f === "name") { it.name = v; renamed.set(v.toLowerCase(), card.name); }
    else if (EDIT_FIELDS.includes(f)) it.new[f] = v;
    else warn(`${n}: field ${f} isn't handled by patches`);
  }
  let added = 0;
  for (const it of items.values()) {
    if (!changedFields(it).length) { warn(`${it.oldName} is already corrected in the XML`); continue; }
    if (patch.items.some((o) => o.key === key(it.oldName))) continue;
    addItem(patch, it); added++;
  }
  save(patch);
  console.log(`Patch ${patch.id}: ${added} correction item(s) added, ${patch.items.length} item(s) in all.`);
}

// ---------------------------------------------------------------------------------------------------------------
// Review: what the page shows and how items change

function traces() {
  const verified = new Set(exists(VERIFIED) ? read(VERIFIED).split(/\r?\n/).filter((l) => l && !l.startsWith("#")).map((l) => l.trim()) : []);
  const decks = exists(DECKS) ? read(DECKS) : "";
  return (name) => {
    const t = [];
    if (exists(path.join(SCRIPTS, scriptFile(name)))) t.push("has a script");
    if (verified.has(name)) t.push("verified by a test");
    if (decks.includes(`"${name}"`)) t.push("in a test deck");
    return t;
  };
}

function enrich(it, db, trace, items = []) {
  const out = { ...it, changed: changedFields(it), problems: [] };
  if (it.kind === "tags") { // base = what the card will have without this edit (the pool, or what a pending new/edit item gives it)
    const c = db.find(it.name), p = items.find((i) => (i.kind === "new" && i.name.toLowerCase() === it.name.toLowerCase()) || (i.kind === "edit" && (i.oldName === c?.name || i.name === it.name)));
    const pr = p ? predicted(p, c) : null, base = pr ?? (c ? { tags: tagList(c.tags), color: c.color ?? "" } : null);
    out.picName = c && exists(path.join(POOL_PICS, `TBLD ${c.name}.jpg`)) ? c.name : null;
    out.trace = []; out.changed = [];
    out.isLand = /\bLand\b/.test(p?.new?.type ?? c?.type ?? "");
    if (!base) { out.problems.push(`"${it.name}" is not in the card list.`); return out; }
    out.baseTags = base.tags; out.poolTags = c ? tagList(c.tags) : []; out.baseColor = base.color;
    out.addedTags = it.tagsNew.filter((t) => !base.tags.includes(t)); out.removedTags = base.tags.filter((t) => !it.tagsNew.includes(t));
    out.colorChanged = out.isLand && (it.colorNew ?? "") !== base.color;
    return out;
  }
  if (it.kind === "tokenart") {
    const c = db.find(it.name), p = items.find((i) => (i.kind === "new" || i.kind === "edit") && (i.name.toLowerCase() === it.name.toLowerCase()));
    out.picName = c && exists(path.join(POOL_PICS, `TBLD ${c.name}.jpg`)) ? c.name : null;
    out.trace = []; out.changed = [];
    if (!c && !p) { out.problems.push(`"${it.name}" is not in the card list.`); return out; }
    out.bases = tokenArtBases(reviewTokens(items), p?.oldName ?? it.name, p?.new?.text ?? c?.text);
    return out;
  }
  if (it.dfc) out.dfcPicName = exists(path.join(POOL_PICS, `TBLD ${it.dfc.name}.jpg`)) ? it.dfc.name : null;
  if (it.kind === "new" || it.kind === "edit") { out.tokenBases = it.dfc ? faceTexts(it).flatMap(([n, t], i) => tokenArtBases(reviewTokens(items), i ? n : it.oldName ?? n, t)) : tokenArtBases(reviewTokens(items), it.oldName ?? it.name, it.new?.text); const c = db.find(it.oldName ?? it.name), pr = predicted(it, c); if (pr) { out.autoTags = pr.tags; out.autoColor = pr.color; out.poolTags = c && it.kind === "edit" ? tagList(c.tags) : []; } }
  const other = it.kind === "new" ? db.find(it.name) : it.name !== it.oldName ? db.find(it.name) : null;
  if (it.kind === "new" && other) out.problems.push(`A card called "${other.name}" already exists. If this is an edit of it, put its name in "Matched to".`);
  if (it.kind === "edit" && it.name !== it.oldName && other && other.name !== it.oldName) out.problems.push(`Renaming to "${it.name}" collides with an existing card.`);
  if (it.kind === "new" && !it.new.type) out.problems.push("A new card needs a type line.");
  if ((it.kind === "new" || it.kind === "edit") && !it.basic && !it.new.rarity) out.problems.push("Pick a rarity.");
  if (it.oldName && !db.find(it.oldName)) out.problems.push(`"${it.oldName}" is no longer in the card list.`);
  out.picName = [it.oldName, it.name].find((n) => n && exists(path.join(POOL_PICS, `TBLD ${n}.jpg`))) ?? null; // the picture the pool has now
  out.trace = it.oldName && (it.kind === "remove" || out.changed.length) ? trace(it.oldName) : [];
  return out;
}

function rematch(it, target, db) {
  if (!target) { it.kind = "new"; it.oldName = null; it.old = null; it.new.rarity = it.gear || it.new.rarity || ""; }
  else {
    const hit = db.find(target);
    if (!hit) throw new Error(`No card called "${target}".`);
    // Matching a new card (a picture) to an existing card with another name replaces it: the card is renamed to the picture's name
    // (Brett, 2026-12-10: Quest Key replaces Key of Quests). Matching an item already matched keeps the old behaviour.
    const wasNew = it.kind === "new";
    it.kind = "edit"; it.oldName = hit.name; if (!wasNew || !it.name) it.name = hit.name; it.old = pick(hit); it.new.rarity = it.gear || hit.rarity;
  }
  basicRarity(it);
  it.key = itemKey(it);
}

function discard(patch, id) {
  const i = patch.items.findIndex((o) => o.id === id);
  if (i < 0) throw new Error("No such item.");
  const [it] = patch.items.splice(i, 1);
  for (const im of imagesOf(it)) fs.rmSync(path.join(cfg().pending, im), { force: true });
  if (it.source === "corrections") (patch.dropCorrections ??= []).push(it.oldName); // its line leaves corrections.txt at launch
}

/** What the usage limit (or a cut-off) left to be done: {scripts: {cards: [{name, item, tries}], bank, why, since}, pictures: {why, since}}. */
const waitingFile = () => path.join(cfg().pending, "waiting.json");
function loadWaiting() { try { return JSON.parse(read(waitingFile())); } catch { return {}; } }
function saveWaiting(w) {
  if (!w.scripts?.cards.length) delete w.scripts;
  if (!Object.keys(w).length) return fs.rmSync(waitingFile(), { force: true });
  mkdir(cfg().pending);
  fs.writeFileSync(waitingFile(), JSON.stringify(w, null, 1));
}
/** Records a scripting run: `done` names leave the waiting list, `left` items (`Name: what is wrong`) stay on it or join it. */
function noteWaiting(done, left, why, bank) {
  const w = loadWaiting(), had = w.scripts?.cards ?? [], name = (i) => i.split(": ")[0];
  const gone = new Set([...done, ...left.map(name)].map(key));
  const cards = [...had.filter((c) => !gone.has(key(c.name))), ...left.map((item) => ({ name: name(item), item, tries: had.find((c) => key(c.name) === key(name(item)))?.tries ?? 0 }))];
  w.scripts = { cards, bank: !!bank, why: why || w.scripts?.why, since: w.scripts?.since ?? new Date().toISOString() };
  saveWaiting(w);
}
const scriptProblems = () => {
  const chk = run(cfg().java, ["tbld-pool/TbldPool.java", "check"], { cwd: ROOT }), bad = new Set();
  for (const l of chk.out.split(/\r?\n/)) { const m = /^tbld_(.+?)\.txt: /.exec(l); if (m) bad.add("tbld_" + m[1] + ".txt"); }
  const v = run(cfg().java, ["tbld-pool/TbldPool.java", "verify", "--list", "placeholder"], { cwd: ROOT });
  for (const l of v.out.split(/\r?\n/)) { const c = l.split("\t"); if (c[0] === "placeholder-no-script" && c[1]) bad.add(scriptFile(c[1].trim())); }
  return bad;
};

/** Finishes the scripts a launch could not write (the review page runs this by itself), then publishes those cards. */
async function finishScripts() {
  const w = loadWaiting().scripts;
  if (!w) return console.log("No card is waiting for a game script.");
  const names = w.cards.map((c) => c.name);
  if (w.bank) { // cards meant for the next version are still on the review page, ticked: bank them now
    return launch(["--bank", "--only", names.join(";")]);
  }
  console.log(`Finishing the game scripts of ${names.length} card(s): ${names.join(", ")}`);
  const C = cfg(), log = path.join(C.pending, "rescript.log");
  const { rescript } = await import("./rescript.mjs");
  const r = await rescript(ROOT, w.cards.map((c) => c.item + " (an earlier run was cut off, so the script or its test may be partly done: check both and finish them)"), log, console.log);
  const left = new Set(r.unfinished.map((i) => key(i.split(": ")[0]))), bad = scriptProblems();
  const done = names.filter((n) => !left.has(key(n)) && !bad.has(scriptFile(n)));
  // a card Claude finished its run on but could not script, or that keeps failing for a reason other than the limit, needs a person
  const stuck = w.cards.filter((c) => (!left.has(key(c.name)) && bad.has(scriptFile(c.name))) || (left.has(key(c.name)) && !r.limit && r.ran && c.tries >= 2)).map((c) => c.name);
  if (done.length) {
    const g = (a) => run("git", a, { cwd: ROOT });
    g(["add", "-A", "forge-gui/res/cardsfolder/tbld", "forge-gui/res/editions", "forge-gui-desktop/src/test/java/forge/tbld", "tbld-pool/verified.txt"]);
    g(["commit", "-m", `Card scripts finished after waiting: ${done.join(", ").slice(0, 300)}`]);
    g(["pull", "--rebase", "--autostash"]);
    const p = g(["push", "origin", "HEAD"]);
    if (p.code !== 0) die("The scripts are written, but saving them failed, so they are not on the website yet: " + p.out.slice(-300));
    if (!process.env.TBLD_SKIP_SITE) {
      exportSiteCards();
      const { publishSite } = await import("./publish-site.mjs");
      await publishSite((l) => console.log("  " + l), { allow: done, restart: true });
    }
    console.log(`Game scripts finished and live: ${done.join(", ")}.`);
  }
  const now = loadWaiting();
  if (now.scripts) {
    now.scripts.cards = now.scripts.cards.filter((c) => !done.includes(c.name) && !stuck.includes(c.name));
    for (const c of now.scripts.cards) if (!r.limit) c.tries = (c.tries ?? 0) + 1;
    if (r.why) now.scripts.why = r.why;
    saveWaiting(now);
  }
  if (stuck.length) console.log(`These need Claude; they could not be scripted automatically: ${stuck.join(", ")}.`);
  const still = loadWaiting().scripts?.cards.length ?? 0;
  if (still) console.log(`NOT COMPLETE: ${still} card(s) still waiting for game scripts (${r.why || "not finished"}). Card Patches tries again by itself.`);
}

let job = null;
const lastRunFile = () => path.join(cfg().pending, "last-run.json");
function saveLastRun() { try { fs.writeFileSync(lastRunFile(), JSON.stringify({ cmd: job.cmd, at: new Date(job.started).toISOString(), seconds: Math.round((job.ended - job.started) / 1000), code: job.code, output: job.out.replace(/\x1b\[[0-9;]*m/g, "").slice(-6000) })); } catch {} }
function lastRun() { try { return JSON.parse(read(lastRunFile())); } catch { return null; } }
function jobView() {
  if (!job) return { running: false, none: true };
  const text = job.out.replace(/[[0-9;]*m/g, "");
  return { cmd: job.cmd, code: job.code, running: job.running, seconds: Math.round(((job.ended ?? Date.now()) - job.started) / 1000), quietSeconds: Math.round((Date.now() - job.last) / 1000),
    output: text, needsKey: /NEEDS KEY/.test(text), needsReading: (/NEEDS TRANSCRIPTION \((\d+)\)/.exec(text) ?? [])[1] ?? 0 };
}

function review(args) {
  const C = cfg();
  const port = Number(args[args.indexOf("--port") + 1]) || 8765;
  const url = `http://localhost:${port}/`;
  let idle;
  // it stays running while something is waiting for the usage limit to pass
  const bump = () => { clearTimeout(idle); idle = setTimeout(() => (Object.keys(loadWaiting()).length ? bump() : process.exit(0)), 4 * 3600e3); };
  const startJob = (cmd) => {
    const t0 = Date.now(), args = cmd === "bank" ? ["launch", "--bank"] : [cmd];
    job = { cmd, running: true, out: "", started: t0, last: t0 };
    const child = spawn(process.execPath, [path.join(HERE, "patch.mjs"), ...args], { cwd: ROOT, windowsHide: true });
    const add = (d) => { job.out += d; job.last = Date.now(); };
    child.stdout.on("data", add); child.stderr.on("data", add);
    child.on("error", (e) => { add("Could not start: " + e.message); job.running = false; });
    child.on("close", (code) => { job.running = false; job.code = code; job.ended = Date.now(); saveLastRun(); });
  };
  /** Takes up what the usage limit left: scripts first, then unread pictures. */
  const retry = () => {
    if (job?.running) return false;
    const w = loadWaiting();
    if (!w.scripts && !w.pictures) return false;
    startJob(w.scripts ? "scripts" : "stage");
    return true;
  };
  const every = Number(process.env.TBLD_RETRY_MS) || 30 * 60e3;
  const body = (req) => new Promise((res) => { let s = ""; req.on("data", (d) => (s += d)); req.on("end", () => res(s ? JSON.parse(s) : {})); });
  const send = (res, code, data, type = "application/json") => { res.writeHead(code, { "Content-Type": type, "Cache-Control": "no-store" }); res.end(typeof data === "string" || Buffer.isBuffer(data) ? data : JSON.stringify(data)); };
  const server = http.createServer(async (req, res) => {
    bump();
    const u = new URL(req.url, url);
    // only this PC's own page may talk to it: no other host name (DNS rebinding), and a POST must be JSON (no cross-site forms)
    if (!/^(localhost|127\.0\.0\.1):\d+$/.test(req.headers.host ?? "")) return send(res, 403, "forbidden", "text/plain");
    if (req.method === "POST" && !/^application\/json/.test(req.headers["content-type"] ?? "")) return send(res, 415, "JSON only", "text/plain");
    try {
      if (req.method === "GET" && u.pathname === "/") return send(res, 200, fs.readFileSync(path.join(HERE, "review.html")), "text/html; charset=utf-8");
      if (req.method === "GET" && u.pathname === "/api/drop") { // how many files wait in the Drop folder (the page polls this so pictures dropped while it is open are picked up)
        let n = 0; try { n = fs.readdirSync(C.drop).filter((f) => !f.startsWith(".") && !/^desktop.ini$/i.test(f)).length; } catch {}
        return send(res, 200, { waiting: n, busy: !!job?.running });
      }
      if (req.method === "GET" && u.pathname === "/api/patch") {
        const patch = loadPatch(), db = loadCards(), trace = traces();
        const freq = new Map(); for (const c of db.cards.values()) for (const t of tagList(c.tags)) freq.set(t, (freq.get(t) ?? 0) + 1);
        return send(res, 200, { lastRun: lastRun(), waiting: loadWaiting(), id: patch.id, items: patch.items.map((i) => enrich(i, db, trace, patch.items)), names: [...db.cards.values()].map((c) => c.name).sort(), tagNames: [...freq].sort((a, b) => b[1] - a[1]).map(([t]) => t) });
      }
      if (req.method === "GET" && u.pathname === "/pic") {
        const id = u.searchParams.get("id"), name = u.searchParams.get("old");
        let file = null;
        if (name) file = path.join(POOL_PICS, path.basename(`TBLD ${name}.jpg`));
        else if (/^i\d+$/.test(id ?? "")) { const it = loadPatch().items.find((i) => i.id === id); if (u.searchParams.get("back")) { if (it?.dfc?.image) file = path.join(C.pending, it.dfc.image); } else if (it?.image) file = path.join(C.pending, it.image); }
        if (u.searchParams.get("token")) { reviewTokens(loadPatch().items); file = tokPic(path.basename(u.searchParams.get("token"))); }
        if (!file || !exists(file)) return send(res, 404, "no picture", "text/plain");
        return send(res, 200, fs.readFileSync(file), /\.png$/i.test(file) ? "image/png" : "image/jpeg");
      }
      if (req.method === "GET" && u.pathname === "/api/key") return send(res, 200, { set: !!backend(), via: backend(), hasClaude: !!findClaude(), model: MODEL });
      if (req.method === "POST" && u.pathname === "/api/signin") { try { startSignIn(); return send(res, 200, { ok: true }); } catch (e) { return send(res, 400, { error: e.message }); } }
      if (req.method === "POST" && u.pathname === "/api/key") {
        const b = await body(req);
        try { await saveKey(b.key); return send(res, 200, { set: true }); } catch (e) { return send(res, 400, { error: e.message }); }
      }
      if (req.method === "POST" && u.pathname === "/api/item") {
        const b = await body(req), patch = loadPatch(), db = loadCards();
        const it = patch.items.find((i) => i.id === b.id);
        if (!it) return send(res, 404, { error: "No such item." });
        if ("match" in b) {
          if (it.kind === "other" || it.kind === "remove" || it.kind === "tags" || it.kind === "tokenart") return send(res, 400, { error: "This item can't be matched to another card." });
          rematch(it, b.match || null, db);
        }
        if (typeof b.name === "string" && it.kind !== "remove" && it.kind !== "other" && it.kind !== "tags") { it.name = dropPunct(b.name); it.key = itemKey(it); }
        if (b.new && it.new) for (const f of [...EDIT_FIELDS, "rarity"]) if (typeof b.new[f] === "string") it.new[f] = f === "text" ? normText(b.new[f]) : f === "type" ? normType(b.new[f]) : b.new[f].trim();
        if (b.new && it.dfc && typeof b.new.text === "string") { const [a, ...r] = it.new.text.split("\n---\n"); it.dfc.frontText = a; if (r.length) it.dfc.text = r.join("\n---\n"); }
        if ("approved" in b) {
          const e = enrich(it, db, traces(), patch.items);
          if (b.approved && it.kind === "other") return send(res, 400, { error: "This item needs Claude; it can't be approved here." });
          if (b.approved && e.problems.length) return send(res, 400, { error: e.problems[0] });
          it.approved = !!b.approved;
        } else it.approved = false; // an edited item has to be approved again
        save(patch);
        return send(res, 200, enrich(it, db, traces(), patch.items));
      }
      if (req.method === "POST" && u.pathname === "/api/tags") { // Brett's tag editor: {name} opens one for a card, {id, tags, colors} saves it; a real change is approved by being made
        const b = await body(req), patch = loadPatch(), db = loadCards();
        let it;
        if (b.id) {
          it = patch.items.find((i) => i.id === b.id && i.kind === "tags");
          if (!it) return send(res, 404, { error: "No such tag edit." });
          if (Array.isArray(b.tags)) it.tagsNew = tagList(b.tags.map((t) => String(t).replace(/[^A-Za-z0-9_]/g, "")).join(" "));
          if (typeof b.colors === "string") it.colorNew = colorField(["W", "U", "B", "R", "G"].filter((c) => b.colors.includes(c)));
        } else {
          const name = String(b.name ?? "").replace(/^TBLD\s+/i, "").trim(), c = db.find(name);
          const p = patch.items.find((i) => (i.kind === "new" && key(i.name) === key(name)) || (i.kind === "edit" && (key(i.oldName) === key(name) || key(i.name) === key(name))));
          const target = p?.kind === "new" ? p.name : c?.name;
          if (!target) return send(res, 404, { error: `No card called "${name}" in the pool or the patch.` });
          const old = patch.items.find((i) => i.kind === "tags" && i.name === target);
          if (old) return send(res, 200, enrich(old, db, traces(), patch.items));
          const pr = p ? predicted(p, c) : null, base = pr ?? { tags: tagList(c.tags), color: c.color ?? "" };
          it = addItem(patch, { kind: "tags", source: "tag-edit", name: target, tagsNew: base.tags, colorNew: base.color, flags: [] });
        }
        const e = enrich(it, db, traces(), patch.items);
        it.approved = !e.problems.length && (e.addedTags.length > 0 || e.removedTags.length > 0 || e.colorChanged);
        save(patch);
        return send(res, 200, enrich(it, db, traces(), patch.items));
      }
      if (req.method === "POST" && u.pathname === "/api/tokenart") { // {name} opens the token art of a card; {name, base, variant} picks the picture for one token (picking is approving)
        const b = await body(req), patch = loadPatch(), db = loadCards();
        const name = String(b.name ?? "").replace(/^TBLD\s+/i, "").trim(), c = db.find(name);
        const p = patch.items.find((i) => (i.kind === "new" && key(i.name) === key(name)) || (i.kind === "edit" && (key(i.oldName) === key(name) || key(i.name) === key(name))));
        const target = p?.kind === "new" ? p.name : p?.name ?? c?.name;
        if (!target) return send(res, 404, { error: `No card called "${name}" in the pool or the patch.` });
        let it = patch.items.find((i) => i.kind === "tokenart" && key(i.name) === key(target));
        if (!it) it = addItem(patch, { kind: "tokenart", source: "token-edit", name: target, choices: {}, flags: [] });
        if (b.base) {
          const bases = tokenArtBases(reviewTokens(patch.items), p?.oldName ?? target, p?.new?.text ?? c?.text), hit = bases.find((x) => x.base === b.base);
          if (!hit || !hit.variants.some((v) => v.name === b.variant)) return send(res, 400, { error: "That token picture doesn't exist." });
          it.choices[b.base] = b.variant; it.approved = true;
        }
        save(patch);
        return send(res, 200, enrich(it, db, traces(), patch.items));
      }
      if (req.method === "POST" && u.pathname === "/api/remove") { // the review page's "Remove a card" box: stages the removal, already approved (pressing Remove is the approval)
        const b = await body(req), patch = loadPatch(), db = loadCards(), c = db.find(String(b.name ?? "").replace(/^TBLD\s+/i, "").trim());
        if (!c) return send(res, 404, { error: `No card called "${b.name}" in the pool.` });
        if (patch.items.some((i) => i.kind === "remove" && i.oldName === c.name)) return send(res, 400, { error: `"${c.name}" is already marked for removal below.` });
        // a pending edit of the same card is replaced by the removal
        patch.items = patch.items.filter((i) => !(i.oldName === c.name && i.kind === "edit") && !(i.kind === "tags" && i.name === c.name));
        stageRemovals(patch, db, [c.name]);
        patch.items.find((i) => i.kind === "remove" && i.oldName === c.name).approved = true;
        save(patch);
        return send(res, 200, { ok: true });
      }
      if (req.method === "POST" && u.pathname === "/api/discard") {
        const b = await body(req), patch = loadPatch();
        discard(patch, b.id); save(patch);
        return send(res, 200, { ok: true });
      }
      if (req.method === "GET" && u.pathname === "/api/job") return send(res, 200, jobView());
      if (req.method === "POST" && u.pathname === "/api/retry") return retry() ? send(res, 200, jobView()) : send(res, 409, { error: job?.running ? "Busy with " + job.cmd + "; try again when it finishes." : "Nothing is waiting." });
      if (req.method === "GET" && u.pathname === "/api/banked") return send(res, 200, Bank.summary());
      if (req.method === "POST" && u.pathname === "/api/unbank") {
        if (job?.running) return send(res, 409, { error: "Busy with " + job.cmd + "; try again when it finishes." });
        const b = await body(req), r = spawnSync(process.execPath, [path.join(HERE, "patch.mjs"), "unbank", String(b.name ?? "")], { cwd: ROOT, encoding: "utf8", windowsHide: true });
        return send(res, r.status === 0 ? 200 : 400, r.status === 0 ? { ok: true } : { error: (r.stdout + r.stderr).trim() });
      }
      if (req.method === "POST" && ["/api/stage", "/api/launch", "/api/bank", "/api/major"].includes(u.pathname)) {
        // runs in the background so the page can show progress: the page polls /api/job for the output so far
        const cmd = u.pathname.slice(5);
        if (job?.running && job.cmd === cmd) return send(res, 409, { error: "Already running: " + job.cmd + "." });
        // pressing Launch while the page's automatic stage is still running waits for it instead of being refused
        for (let w = 0; job?.running && w < 600; w++) await new Promise((r) => setTimeout(r, 500));
        if (job?.running) return send(res, 409, { error: "Still busy with " + job.cmd + "; try again in a minute." });
        startJob(cmd);
        return send(res, 200, jobView());
      }
      send(res, 404, "not found", "text/plain");
    } catch (e) { send(res, 500, { error: e.message }); }
  });
  server.on("error", (e) => { if (e.code === "EADDRINUSE") { console.log(`The review page is already running: ${url}`); openUrl(url, args); setTimeout(() => process.exit(0), 200); } else die(e.message); });
  server.listen(port, "127.0.0.1", () => { setInterval(retry, every); setTimeout(retry, Math.min(every, 20e3)); console.log(`Review page: ${url} (Ctrl+C to stop; it stops itself after 4 idle hours)`); bump(); openUrl(url, args); });
}
function openUrl(url, args) {
  if (args.includes("--no-open")) return;
  const cmd = process.platform === "win32" ? ["cmd", ["/c", "start", "", url]] : process.platform === "darwin" ? ["open", [url]] : ["xdg-open", [url]];
  spawn(cmd[0], cmd[1], { detached: true, stdio: "ignore" }).unref();
}

// ---------------------------------------------------------------------------------------------------------------
// Launch: apply the approved items

const blockRanges = (xml) => [...xml.matchAll(/<card>[\s\S]*?<\/card>/g)].map((m) => ({ start: m.index, end: m.index + m[0].length, text: m[0] }));

function setTag(b, t, value, eol) {
  const enc = encode(value).replace(/\n/g, eol);
  const re = new RegExp(`<${t}(?:\\s[^>]*)?>[\\s\\S]*?</${t}>|<${t}\\s*/>`);
  if (re.test(b)) {
    if (t === "pt" && value === "") return b.replace(/\r?\n[ \t]*<pt>[\s\S]*?<\/pt>/, "");
    return b.replace(re, () => (value === "" ? `<${t} />` : `<${t}>${t === "type" ? enc + "\t" : enc}</${t}>`));
  }
  if (t === "pt" && value) return b.replace(/<\/type>/, (m) => `${m}${eol}\t<pt>${enc}</pt>`);
  if (value === "") return b;
  throw new Error(`the card has no <${t}> to change`);
}

function newBlock(it, eol) {
  const n = it.new, enc = (s) => encode(s).replace(/\n/g, eol);
  const color = it.basic ? BASIC_COLOR[/^[A-Za-z]+/.exec(it.name)[0].toLowerCase()] : newColor("", n.cost, n.type, n.text);
  return [
    "<card>",
    `\t<name>TBLD ${encode(it.name)}</name>`,
    `\t<set picURL="/TBLD ${encode(it.name)}.full.jpg" picURLHq="" picURLSt="">TBLD</set>`,
    `\t<color>${color}</color>`,
    it.basic ? null : "\t<tags>NEW</tags>",
    n.cost ? `\t<manacost>${enc(n.cost)}</manacost>` : "\t<manacost />",
    `\t\t<cmc>${cmcOf(n.cost)}</cmc>`,
    `\t<type>${enc(n.type)}\t</type>`,
    n.pt ? `\t<pt>${enc(n.pt)}</pt>` : null,
    `\t<tablerow>${it.basic ? 0 : tablerow(n.type)}</tablerow>`,
    n.text ? `\t<text>${enc(n.text)}</text>` : "\t<text />",
    `\t<rarity>${enc(n.rarity || "Rare")}</rarity></card>`,
  ].filter((l) => l !== null).join(eol);
}

/** Returns the XML with one item applied; throws if it can't be. Edits change only the fields that differ from the XML now. */
function applyItem(xml, it, eol, db) {
  if (it.kind === "new") {
    if (db.find(it.name)) throw new Error("a card with this name is already in the XML");
    const end = xml.lastIndexOf("</card>") + "</card>".length;
    if (end < 7) throw new Error("the XML has no cards");
    return xml.slice(0, end) + eol + newBlock(it, eol) + xml.slice(end);
  }
  const want = `TBLD ${it.oldName}`.toLowerCase();
  const ranges = blockRanges(xml).filter((r) => decode(tag(r.text, "name")).trim().toLowerCase() === want);
  if (!ranges.length) throw new Error(`"${it.oldName}" is not in the XML any more`);
  if (it.kind === "remove") {
    for (const r of ranges.reverse()) {
      const lead = /\r?\n$/.exec(xml.slice(Math.max(0, r.start - 2), r.start))?.[0].length ?? 0;
      xml = xml.slice(0, r.start - lead) + xml.slice(r.end);
    }
    return xml;
  }
  const cur = db.find(it.oldName);
  const r = ranges[0];
  let b = r.text;
  for (const f of EDIT_FIELDS.filter((f) => norm[f](it.new[f]) !== norm[f](cur[f]))) {
    b = setTag(b, f === "cost" ? "manacost" : f, it.new[f], eol);
    if (f === "cost") { // keep colour and mana value in step, unless Brett set them by hand
      if (colorLetters(tag(b, "color")) === colorLetters(cur.cost)) b = setTag(b, "color", newColor(tag(b, "color"), it.new.cost, it.new.type, it.new.text), eol);
      if (tag(b, "cmc").trim() === String(cmcOf(cur.cost))) b = setTag(b, "cmc", String(cmcOf(it.new.cost)), eol);
    }
  }
  if (it.new.rarity && norm.rarity(it.new.rarity) !== norm.rarity(cur.rarity)) b = setTag(b, "rarity", it.new.rarity.trim(), eol);
  if (it.name !== it.oldName) {
    b = b.replace(/<name>[\s\S]*?<\/name>/, () => `<name>TBLD ${encode(it.name)}</name>`)
      .replace(/picURL="\/TBLD [^"]*\.full\.jpg"/, () => `picURL="/TBLD ${encode(it.name)}.full.jpg"`);
  }
  return xml.slice(0, r.start) + b + xml.slice(r.end);
}

function verifyItem(it, after) {
  if (it.kind === "remove") return after.find(it.oldName) ? "still in the XML" : null;
  const c = after.find(it.name);
  if (!c) return "not found after the change";
  for (const f of [...EDIT_FIELDS, ...(it.kind === "new" || it.new.rarity ? ["rarity"] : [])]) if (norm[f](c[f]) !== norm[f](it.new[f])) return `${f} reads "${c[f]}" after the change`;
  return null;
}

/**
 * Commits only the given paths (a thread working on the engine in this checkout may have other files staged: those must not
 * ride along) and pushes. If origin has moved on, the commit is put on top of it: by rebasing when the checkout has no
 * uncommitted tracked changes, otherwise in a scratch worktree (the checkout is never stashed or touched). Returns the
 * line for the launch result ("committed and pushed" or what went wrong).
 */
function commitAndPush(message, paths) {
  const g = (a, o = {}) => run("git", a, { cwd: ROOT, ...o });
  g(["add", "-A", "--", ...paths]);
  const c = g(["commit", "-m", message, "--", ...paths]);
  if (c.code !== 0 && !/nothing (added )?to commit/.test(c.out)) return "commit failed: " + c.out.slice(-300);
  let p = g(["push", "origin", "HEAD"]);
  if (p.code === 0) return "committed and pushed";
  g(["fetch", "-q", "origin"]);
  const dirty = g(["status", "--porcelain", "--untracked-files=no"]).stdout.trim();
  if (!dirty) {
    if (g(["pull", "--rebase", "-q"]).code !== 0) { g(["rebase", "--abort"]); return "NOT SAVED: push failed and the rebase onto origin did not apply: " + p.out.slice(-200); }
    p = g(["push", "origin", "HEAD"]);
    return p.code === 0 ? "committed and pushed" : "NOT SAVED: push failed: " + p.out.slice(-300);
  }
  const up = g(["rev-parse", "--abbrev-ref", "@{u}"]).stdout.trim(), sha = g(["rev-parse", "HEAD"]).stdout.trim(); // e.g. origin/master
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), "tbld-push-"));
  try {
    if (!up || g(["worktree", "add", "-q", "--detach", tmp, up]).code !== 0) return "NOT SAVED: push failed and the checkout has other uncommitted changes: " + p.out.slice(-200);
    const w = (a) => run("git", a, { cwd: tmp });
    if (w(["cherry-pick", sha]).code !== 0) { w(["cherry-pick", "--abort"]); return "NOT SAVED: push failed and the commit does not apply on top of origin: " + p.out.slice(-200); }
    const q = w(["push", "origin", "HEAD:" + up.split("/").slice(1).join("/")]);
    return q.code === 0 ? "committed and pushed (on top of newer commits from elsewhere; this checkout is behind until its next pull)" : "NOT SAVED: push failed: " + q.out.slice(-300);
  } finally { g(["worktree", "remove", "--force", tmp]); fs.rmSync(tmp, { recursive: true, force: true }); }
}

const portOpen = (port) => new Promise((res) => { const s = net.connect(port, "127.0.0.1"); s.on("connect", () => { s.destroy(); res(true); }); s.on("error", () => res(false)); s.setTimeout(1500, () => { s.destroy(); res(false); }); });

function run(cmd, args, opts) {
  // with shell:true, join into one command string (args plus shell raises Node's DEP0190 warning)
  const r = opts?.shell ? spawnSync([cmd, ...args].join(" "), { encoding: "utf8", maxBuffer: 1 << 28, ...opts }) : spawnSync(cmd, args, { encoding: "utf8", maxBuffer: 1 << 28, ...opts });
  return { code: r.status ?? 1, out: (r.stdout ?? "") + (r.stderr ?? ""), stdout: r.stdout ?? "" };
}

/** Items that change only token pictures, a card's picture or its tags: the live game can pick them up without a restart (restart-policy.json decides). */
const isArtItem = (it) => it.kind === "tokenart" || it.kind === "tags" || it.kind === "token" || (it.kind === "edit" && !!it.old && !!it.new && it.name === it.oldName && !changedFields(it).length);

async function launch(args, ctx = {}) {
  const bankMode = args.includes("--bank"), major = !!ctx.major;
  const C = cfg(), dry = args.includes("--dry-run"), auto = false; // the picture-only shortcut (launch --auto, run by stage) is gone: launching is only ever started by Brett
  if (args.includes("--auto")) die("launch --auto no longer exists: stage never launches anything.");
  const patch = major ? { id: "major", items: ctx.items, dropCorrections: [] } : loadPatch();
  const only = args.includes("--only") ? new Set(args[args.indexOf("--only") + 1].split(";").map(key)) : null;
  const todo = major ? patch.items.slice() : patch.items.filter((i) => i.approved && i.kind !== "other" && (!auto || i.auto) && (!only || only.has(key(i.name))));
  if (only && !todo.length) { noteWaiting([...only], [], "", true); return console.log("The waiting cards are no longer ticked, so there is nothing to finish."); }
  for (const t of todo.filter((i) => i.kind === "tags" || i.kind === "tokenart")) { const ed = todo.find((e) => e.kind === "edit" && e.oldName === t.name && e.name !== e.oldName); if (ed) t.name = ed.name; } // a tag edit follows its card's rename
  const drop = auto ? [] : patch.dropCorrections ?? [];
  if (!todo.length && !drop.length) { if (auto) return console.log("No picture-only items waiting."); die("Nothing is approved in the pending patch."); }
  // the card list the website has (the repository's pool), changed by the approved items only; Brett's XML is not read
  let bankBase = null;
  if (bankMode || major) {
    // the working tree must be clean where a launch writes: it is put back to the last commit when the run ends (or fails)
    const d = Bank.dirty();
    if (d.length) die("STOPPED, nothing was changed: these files have uncommitted changes, so the " + (major ? "major update" : "bank") + " can't run safely:\n  " + d.slice(0, 15).join("\n  "));
    Bank.armRestore();
    const b = Bank.load();
    if (bankMode) { // work on top of everything already banked: its pool changes, then its scripts, tests and pictures
      const bc = readPool(CARDS_POOL), bt = readPool(TOKENS_POOL), order = ["token", "remove", "edit", "new", "tags", "tokenart"];
      for (const it of b.entries.map((e) => e.item).sort((x, y) => order.indexOf(x.kind) - order.indexOf(y.kind))) { try { applyToPool(bc, bt, it); } catch (e) { die(`STOPPED, nothing was changed: banked ${it.name}: ${e.message}`); } }
      fs.writeFileSync(CARDS_POOL, poolText(POOL_WHAT.cards, bc)); fs.writeFileSync(TOKENS_POOL, poolText(POOL_WHAT.tokens, bt));
    }
    const bad = Bank.applyDeltas(b);
    if (bad) die("STOPPED, nothing was changed: " + bad);
    if (bankMode) bankBase = Bank.snapshot();
  }
  const beforeCards = read(CARDS_POOL), beforeTokens = read(TOKENS_POOL);
  const cards = readPool(CARDS_POOL), tokens = readPool(TOKENS_POOL);
  if (bankMode) for (const it of todo) { // a card already banked as new is an edit of it now
    if (it.kind === "new" && cards.has(it.name.toLowerCase())) { it.kind = "edit"; it.oldName = it.name; it.old = it.old ?? pick(poolDb(cards).find(it.name)); }
  }
  let done = [];
  const failed = [];
  for (const it of [...todo].sort((a, b) => ["token", "remove", "edit", "new", "tags", "tokenart"].indexOf(a.kind) - ["token", "remove", "edit", "new", "tags", "tokenart"].indexOf(b.kind))) {
    try { applyToPool(cards, tokens, it); done.push(it); } catch (e) { failed.push([it, e.message]); }
  }
  // token art is never chosen automatically (Brett, 2026-12-12): a card that makes a token with several pictures needs one picked
  reviewTokens(done); // a token picture in this same launch counts, though the pool folder does not have it yet
  const noArt = [];
  for (const it of done.filter((i) => (i.kind === "new" || i.kind === "edit") && i.new))
    for (const [nm, tx] of faceTexts(it)) for (const bs of tokenArtBases(tokens, nm, tx)) if (!bs.current) noArt.push(`${nm}: ${bs.base} token`);
  if (noArt.length) die(`STOPPED, nothing was changed: no token art is picked for these cards (open each on the review page and click the picture it should use in its Token art row):\n  ${noArt.join("\n  ")}`);
  for (const it of done) { const bad = verifyPoolItem(it, cards, tokens); if (bad) die(`Stopped before writing anything: ${it.name}: ${bad}.`); }
  // a major update starts the ADDED / CHANGED / NEW tags afresh (Brett, 2026-12-12): only cards added or changed in this version keep them
  // (the banked cards and the patches launched since the last major update); every other card loses them
  const cleared = [];
  if (major) {
    const keep = new Set([...done.flatMap((i) => [i.name, i.oldName]), ...Bank.load().live.flatMap((l) => [l.name, l.oldName])].filter(Boolean).map(key));
    for (const e of cards.values()) {
      if (keep.has(key(e.name))) continue;
      const t = (e.f.tags ?? "").split(/\s+/).filter(Boolean), n = t.filter((x) => !["ADDED", "CHANGED", "NEW"].includes(x));
      if (n.length !== t.length) { e.f.tags = n.join(" "); cleared.push(e.name); }
    }
  }
  const allow = [...allowedNames(done), ...cleared];
  const line = (it) => `${it.kind === "new" ? "add   " : it.kind === "remove" ? "remove" : it.kind === "tags" ? "tags  " : it.kind === "tokenart" ? "tokens" : it.kind === "token" ? "token " : "edit  "} ${it.oldName && it.oldName !== it.name ? `${it.oldName} -> ` : ""}${it.name}${changedFields(it).length ? ` (${changedFields(it).join(", ")})` : ""}`;
  const stamp = new Date().toISOString().slice(0, 19).replace(/[-:]/g, "").replace("T", "-");
  console.log(`${auto ? "Pictures" : "Patch " + patch.id}: ${done.length} item(s) to apply, ${failed.length} that can't be applied, ${patch.items.length - todo.length} left for later.`);
  done.forEach((it) => console.log("  " + line(it)));
  failed.forEach(([it, why]) => console.log(`  CAN'T APPLY ${it.name}: ${why}`));
  if (cleared.length) console.log(`  New version: ADDED / CHANGED / NEW taken off ${cleared.length} other card(s).`);

  // the guard (Brett, 2026-12-09): before anything is written, the new card list is compared with the website's; any change
  // to a card outside this patch stops the launch
  if (!args.includes("--skip-site") && !bankMode) {
    console.log("\nComparing with the website's card list...");
    let unasked;
    try { unasked = await simulate(cards, tokens, allow); } catch (e) { die("STOPPED, nothing was changed: could not compare with the website's card list: " + e.message); }
    if (unasked.length) die(`STOPPED, nothing was changed: ${unasked.length} change(s) to cards that are not in this patch would reach the website:\n  ${unasked.slice(0, 40).join("\n  ")}${unasked.length > 40 ? "\n  ..." : ""}`);
    console.log("  Only this patch's cards would change on the website.");
  }
  if (dry) return console.log("(dry run: nothing written)");

  // new games stay blocked (banner on the Play Online page) from here until the launch ends, script rewriting included
  if (!args.includes("--skip-site") && !bankMode && done.some((i) => i.kind !== "tags")) (await import("./publish-site.mjs")).holdPauseForLaunch((l) => console.log("  " + l));

  const dir = path.join(C.archive, auto ? "pictures-" + stamp : bankMode ? "bank-" + stamp : major ? "major-" + stamp : "patch-" + pad(patch.id)), replaced = path.join(dir, "replaced");
  mkdir(replaced);
  fs.writeFileSync(path.join(dir, "pool-cards.before.txt"), beforeCards);
  fs.writeFileSync(path.join(dir, "pool-tokens.before.txt"), beforeTokens);
  if (exists(CORRECTIONS)) fs.copyFileSync(CORRECTIONS, path.join(dir, "corrections.before.txt"));
  fs.writeFileSync(CARDS_POOL, poolText(POOL_WHAT.cards, cards));
  fs.writeFileSync(TOKENS_POOL, poolText(POOL_WHAT.tokens, tokens));

  // Brett's card XML is only a Cockatrice copy now: the patch's changes are written into it so it stays usable, nothing is read back
  const xmlNotes = [];
  if (C.xml && exists(C.xml) && !bankMode) {
    const xml0 = read(C.xml), eol = xml0.includes("\r\n") ? "\r\n" : "\n";
    let xml = xml0;
    for (const it of done) {
      if (it.source === "corrections" || it.kind === "tags" || it.kind === "tokenart" || it.kind === "token") continue;
      try { const next = applyItem(xml, it, eol, parseCards(xml)); const bad = verifyItem(it, parseCards(next)); if (bad) throw new Error(bad); xml = next; }
      catch (e) { xmlNotes.push(`${it.name}: ${e.message}`); }
    }
    fs.writeFileSync(path.join(dir, "cards.before.xml"), xml0);
    if (xml !== xml0) fs.writeFileSync(C.xml, xml);
  }

  // pictures: the new ones go to the Pictures folder (the last folder in pictures=, so they win); replaced ones are kept in the archive
  mkdir(C.live);
  const liveOf = (name) => fs.readdirSync(C.live).filter((f) => f.replace(IMG, "").toLowerCase() === `tbld ${name}`.toLowerCase() && IMG.test(f));
  const shelve = (name) => liveOf(name).forEach((f) => moveFile(path.join(C.live, f), path.join(replaced, f)));
  const imgDir = major ? Bank.PICS : C.pending, tempLive = [];
  const restoreLive = () => { // banking only borrows the Pictures folder for the import; put it back as it was
    while (tempLive.length) { const t = tempLive.pop(); try { fs.rmSync(t.dest, { force: true }); for (const [f, b] of t.had) fs.copyFileSync(b, path.join(C.live, f)); } catch {} }
  };
  if (bankMode) process.on("exit", restoreLive);
  for (const it of done) {
    if (it.kind === "remove") { if (!bankMode) shelve(it.oldName); continue; }
    for (const [nm, im] of [it.image && [it.name, it.image], it.dfc?.image && [it.dfc.name, it.dfc.image]].filter(Boolean)) { // a double-faced card has a picture for each face
      const dest = path.join(C.live, `TBLD ${nm}${path.extname(im)}`);
      if (bankMode) {
        mkdir(replaced);
        const had = liveOf(nm).map((f) => { const b = path.join(replaced, "live-" + f); fs.copyFileSync(path.join(C.live, f), b); fs.rmSync(path.join(C.live, f)); return [f, b]; });
        fs.copyFileSync(path.join(imgDir, im), dest); tempLive.push({ dest, had });
        continue;
      }
      if (nm === it.name && it.oldName && it.oldName !== it.name) shelve(it.oldName);
      shelve(nm);
      if (major) fs.copyFileSync(path.join(imgDir, im), dest); else moveFile(path.join(imgDir, im), dest);
    }
  }

  // corrections.txt: lines for a card that was applied (or rejected) must go, or they would overrule the XML again
  const keys = new Set([...done.flatMap((i) => [i.oldName, i.name]), ...drop].filter(Boolean).map(key));
  if (exists(CORRECTIONS) && !bankMode && !major) {
    const txt = read(CORRECTIONS), nl = txt.includes("\r\n") ? "\r\n" : "\n";
    const kept = txt.split(/\r?\n/).filter((l) => !l.trim() || l.startsWith("#") || !keys.has(key(l.split("|")[0].trim())));
    fs.writeFileSync(CORRECTIONS, kept.join(nl));
  }

  const followUps = [...xmlNotes.map((n) => `Cockatrice card XML not updated for ${n}`)];
  const trace = traces();
  for (const it of done) { // a corrections item changes nothing in the pool (the correction was already applied), so only removals count here
    const t = it.kind === "remove" ? trace(it.oldName) : [];
    if (t.length) followUps.push(`${it.oldName}: removed, but it ${t.join(", ")}`);
  }

  let importLog = "(import skipped)";
  const scriptItems = []; // "Name: what the check says", one per out-of-date script
  if (!args.includes("--skip-import")) {
    // the pool files are written; the import takes this patch's pictures (from Card Patches/Pictures only), lists stale scripts, rewrites the edition
    const pf = path.join(dir, "pictures-of.txt");
    fs.writeFileSync(pf, done.filter((i) => i.kind !== "remove" && i.kind !== "tags" && i.kind !== "tokenart").flatMap((i) => [i.name, i.dfc?.name]).filter(Boolean).join("\n") + "\n");
    const imp = run(C.java, ["tbld-pool/TbldPool.java", "import", "--pool", "--pictures-of", pf], { cwd: ROOT });
    fs.writeFileSync(path.join(dir, "import.log"), imp.out);
    restoreLive();
    importLog = imp.out.split(/\r?\n/).filter((l) => /^(Cards:|Pictures:|Kept )/.test(l)).join("\n");
    if (imp.code !== 0) {
      fs.writeFileSync(CARDS_POOL, beforeCards); fs.writeFileSync(TOKENS_POOL, beforeTokens);
      die("The pool import failed, so the card list was put back and nothing was published:\n" + imp.out.slice(-1500));
    }
    const lines = imp.out.split(/\r?\n/), at = lines.findIndex((l) => l.startsWith("Scripts that no longer match"));
    if (at >= 0) for (const l of lines.slice(at + 1)) {
      const m = /^  (.+?): (.*)$/.exec(l);
      if (!m) break;
      scriptItems.push(`${m[1]}: ${m[2]}`);
    }
  }
  console.log("\n" + importLog);

  // A card with no game script at all (new, or left unscripted by an earlier launch) shows "Not yet scripted" on the site.
  // Launch must never leave one behind: every such card is scripted here too.
  const unscripted = () => {
    const v = run(C.java, ["tbld-pool/TbldPool.java", "verify", "--list", "placeholder"], { cwd: ROOT });
    return v.out.split(String.fromCharCode(10)).map((l) => l.replace(String.fromCharCode(13), "").split(String.fromCharCode(9))).filter((c) => c[0] === "placeholder-no-script" && c[1]).map((c) => c[1].trim());
  };
  if (!args.includes("--skip-import")) {
    for (const n of unscripted()) if (!scriptItems.some((x) => x.startsWith(n + ": "))) scriptItems.push(n + ": NEW CARD, no game script exists yet; create it");
  }

  // the major update does no scripting: everything was prepared when the cards were banked
  if (major && scriptItems.length) die(`STOPPED, nothing was sent: ${scriptItems.length} banked card(s) don't have a matching game script (they were changed after banking, or banking didn't finish): ${scriptItems.map((s) => s.split(": ")[0]).join(", ")}. Tell Claude.`);

  // scripts: every card whose text changed gets its game script rewritten by Claude, then the pool check must pass
  let needsClaude = [];
  let waiting = [], waitingWhy = "";
  if (scriptItems.length && !args.includes("--skip-scripts")) {
    const { rescript } = await import("./rescript.mjs");
    const r = await rescript(ROOT, scriptItems, path.join(dir, "rescript.log"), console.log);
    if (!r.ran) console.log(r.output);
    waiting = r.unfinished; waitingWhy = r.why;
  }
  if (!args.includes("--skip-import")) {
    const chk = run(C.java, ["tbld-pool/TbldPool.java", "check"], { cwd: ROOT });
    fs.writeFileSync(path.join(dir, "check.log"), chk.out);
    const bad = new Set();
    for (const l of chk.out.split(/\r?\n/)) { const m = /^tbld_(.+?)\.txt: /.exec(l); if (m) bad.add(m[1]); }
    const scriptName = (n) => n.toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "");
    needsClaude = scriptItems.map((s) => s.split(": ")[0]).filter((n) => bad.has(scriptName(n)));
    for (const b of bad) if (!needsClaude.some((n) => scriptName(n) === b)) needsClaude.push(b.replace(/_/g, " "));
    for (const n of unscripted()) if (!needsClaude.includes(n)) needsClaude.push(n); // still no script after the scripting step
  }
  // cards Claude did not get to are waiting, not failed: Card Patches finishes them by itself
  const waitingNames = waiting.map((s) => s.split(": ")[0]), isWaiting = (n) => waitingNames.some((w) => key(w) === key(n));
  needsClaude = needsClaude.filter((n) => !isWaiting(n));
  if (scriptItems.length && !args.includes("--skip-scripts") && !dry && !major) noteWaiting(scriptItems.map((s) => s.split(": ")[0]).filter((n) => !isWaiting(n)), waiting, waitingWhy, bankMode);
  const notComplete = waitingNames.length ? `NOT COMPLETE: ${waitingNames.length} card(s) are waiting for game scripts because ${waitingWhy}: ${waitingNames.join(", ")}. Card Patches finishes them by itself; nothing for you to do.` : "";
  for (const n of needsClaude) followUps.push(`${n}: its game script still doesn't match the new card (needs Claude)`);
  for (const n of waitingNames) followUps.push(`${n}: waiting for its game script (${waitingWhy})`);
  if (major && needsClaude.length) die(`STOPPED, nothing was sent: these banked cards' game scripts don't pass the check: ${needsClaude.join(", ")}. Tell Claude.`);

  // Add to next version: nothing goes to the website or the game. What this run changed in scripts, tests and pictures is kept
  // as a banked change, and the repository is put back as it was.
  if (bankMode) {
    if (waitingNames.length) {
      for (const n of waitingNames) { // their half-written scripts are not banked
        const f = "forge-gui/res/cardsfolder/tbld/" + scriptFile(n);
        if (run("git", ["checkout", bankBase, "--", f], { cwd: ROOT }).code !== 0) fs.rmSync(path.join(ROOT, f), { force: true });
      }
      done = done.filter((i) => !isWaiting(i.name));
    }
    const b = Bank.load(), notes = [];
    for (const it of done) if (needsClaude.some((n) => key(n) === key(it.name))) it.notReady = true;
    const file = Bank.saveDelta(b, bankBase);
    mkdir(Bank.PICS);
    for (const it of done) {
      for (const im of imagesOf(it)) if (exists(path.join(C.pending, im))) { mkdir(path.dirname(path.join(Bank.PICS, im))); moveFile(path.join(C.pending, im), path.join(Bank.PICS, im)); }
      const n = Bank.addItem(b, { ...it, applied: undefined }); if (n) notes.push(n);
    }
    Bank.save(b);
    Bank.restore(); Bank.disarm();
    patch.items = patch.items.map((i) => (done.includes(i) ? { ...i, applied: true } : i));
    const left = patch.items.filter((i) => !i.applied);
    for (const [it, why] of failed) { const l = left.find((x) => x.id === it.id); if (l) { l.approved = false; l.flags = [...(l.flags ?? []), `Not banked: ${why}.`]; } }
    save({ ...patch, items: left });
    const g = (a) => run("git", a, { cwd: ROOT });
    let c = { code: 0, out: "" }, p = { code: 0, out: "" };
    if (!args.includes("--skip-site")) { // (--skip-site is for tests: nothing is committed or pushed)
      g(["add", "-A", "tbld-pool/banked"]);
      c = g(["commit", "-m", `Banked for the next version: ${done.map((i) => i.name).join(", ").slice(0, 300)}`]);
      p = g(["push", "origin", "HEAD"]);
    }
    console.log(`\nBanked ${done.length} item(s) for the next version${file ? "" : " (no script or picture changes were needed)"}.`);
    notes.forEach((n) => console.log("  Note: " + n));
    failed.forEach(([it, why]) => console.log(`  NOT BANKED ${it.name}: ${why}`));
    followUps.forEach((f) => console.log("  Follow-up: " + f));
    const waiting = Bank.summary(b);
    console.log("\n=== Result ===\nWebsite: unchanged (banked for the next version)");
    console.log(`Saved: ${args.includes("--skip-site") ? "not committed (test run)" : p.code === 0 ? "committed and pushed" : c.code !== 0 && !/nothing to commit/.test(c.out) ? "commit failed: " + c.out.slice(-300) : "push failed: " + p.out.slice(-300)}`);
    console.log(`Waiting for the next major update: ${waiting.total} card change(s).`);
    if (needsClaude.length) console.log(`Cards whose game script still needs Claude (${needsClaude.length}): ${needsClaude.join(", ")}. The major update will stop until they are done.`);
    if (notComplete) console.log(notComplete);
    return;
  }

  // a patch that goes live now replaces any banked version of the same card, and is remembered in the bank as already live
  if (!major && !dry) { const b = Bank.load(), replaced = Bank.recordLive(b, done, patch.id); Bank.save(b); if (replaced.length) console.log(`Replaced the banked version of: ${replaced.join(", ")}.`); }

  // the standing rule: finished work is committed and pushed (the website's game server pulls it)
  let gitLog = "skipped";
  if (!dry && !args.includes("--skip-site")) {
    gitLog = commitAndPush(major ? `Major update: ${done.map((i) => i.name).join(", ").slice(0, 300)}` : `Card patch ${auto ? "(pictures)" : patch.id}: ${done.map((i) => i.name).join(", ").slice(0, 300)}`,
      ["forge-gui/res/tbld", "forge-gui/res/cardsfolder/tbld", "forge-gui/res/editions", "forge-gui-desktop/src/test/java/forge/tbld", "tbld-pool"]);
  }

  // the website is the only copy of the site: publish there, changing pictures only for this patch's cards
  let siteLog = "skipped";
  if (!dry && !args.includes("--skip-site")) {
    const renames = Object.fromEntries(done.filter((i) => i.kind === "edit" && i.oldName && i.oldName !== i.name).map((i) => [i.oldName, i.name]));
    fs.writeFileSync(path.join(dir, "site-renames.json"), JSON.stringify(renames));
    try {
      exportSiteCards();
      const { publishSite, checkLive } = await import("./publish-site.mjs");
      await publishSite((l) => console.log("  " + l), { renames, allow, restart: done.some((i) => i.kind !== "tags"), artOnly: done.every(isArtItem), pictureFiles: done.filter((i) => i.kind !== "remove").flatMap((i) => [i.image && `TBLD ${i.name}.jpg`, i.dfc?.image && `TBLD ${i.dfc.name}.jpg`]).filter(Boolean) }); // tags don't affect play: no game restart for a tags-only launch
      const bad = await checkLive(done.filter((i) => i.kind === "new").map((i) => i.name), done.filter((i) => i.kind === "remove").map((i) => i.oldName));
      siteLog = bad.length ? "published, but the website doesn't show: " + bad.join("; ") : "published to tumbledmtg.com and checked";
    } catch (e) { siteLog = "NOT PUBLISHED: " + e.message; }
  }

  const summary = [
    "",
    "=== Result ===",
    `Website: ${siteLog}`,
    `Saved: ${gitLog}`,
    needsClaude.length ? `Cards whose game script still needs Claude (${needsClaude.length}): ${needsClaude.join(", ")}. Until then they show the new text but play the old way. After their scripts are written, run: node tbld-pool/patch/patch.mjs publish --allow "${needsClaude.join(";")}" (the website still marks them unplayable in the deckbuilder until then).` : scriptItems.length ? `Game scripts rewritten for: ${scriptItems.map((s) => s.split(": ")[0]).filter((n) => !isWaiting(n)).join(", ") || "none yet"}.` : "No game scripts needed changing.",
    ...(notComplete ? [notComplete] : []),
    ...(/^(NOT SAVED|commit failed)/.test(gitLog) ? ["NOT COMPLETE: the change is on the website but was not saved to the repository, so the live game does not have it. Tell Claude."] : []),
  ].join("\n");

  if (auto) { // the pending patch keeps its number and everything that was not a picture-only item
    patch.items = patch.items.map((i) => (done.includes(i) ? { ...i, applied: true } : i));
    fs.writeFileSync(path.join(dir, "items.json"), JSON.stringify(patch.items.filter((i) => i.applied), null, 1));
    const left = patch.items.filter((i) => !i.applied);
    for (const [it, why] of failed) { const l = left.find((x) => x.id === it.id); if (l) { l.approved = false; l.auto = false; l.flags = [...(l.flags ?? []), `Not applied: ${why}.`]; } }
    save({ ...patch, items: left });
    mkdir(RECORDS);
    const art = path.join(RECORDS, "pictures.md");
    fs.appendFileSync(art, `${exists(art) ? "" : "# Picture-only changes, applied without review\n"}\n## ${stamp}\n${done.map((it) => "- " + line(it).replace(/^edit  /, "new art  ").replace(/^add   /, "new basic ")).join("\n")}\n${failed.map(([it, w]) => `- NOT APPLIED ${it.name}: ${w}`).join("\n")}${followUps.length ? "\nFollow-ups:\n" + followUps.map((f) => "- " + f).join("\n") : ""}\nWebsite: ${siteLog}\n`);
    console.log(`\nPicture-only changes applied.` + summary);
    return;
  }

  if (major) { // the banked list is used up once the repository holds its cards; a site that didn't update is re-sent with `publish`
    const committed = /^committed and pushed/.test(gitLog), siteOk = /^published to tumbledmtg.com and checked/.test(siteLog);
    if (committed) {
      Bank.finishMajor(path.join(C.archive, "major-" + stamp));
      mkdir(RECORDS);
      fs.writeFileSync(path.join(RECORDS, `major-${stamp}.md`), [`# Major update, launched ${today()}`, "", ...done.map((it) => "- " + line(it)), "", `Website: ${siteLog}`, `Archive (Dropbox): Card Patches/Archive/major-${stamp}`, ""].join("\n"));
      const g = (a) => run("git", a, { cwd: ROOT });
      g(["add", "-A", "tbld-pool/banked", "tbld-pool/patches"]); g(["commit", "-m", "Major update: banked list archived"]); g(["push", "origin", "HEAD"]);
      Bank.disarm();
    }
    console.log(committed && siteOk ? `\nMajor update launched. ${done.length} card change(s).` + summary : `\nMajor update NOT finished: ${committed ? "the cards are saved but the website did not update; run publish" : "nothing was saved"}.` + summary);
    if (!(committed && siteOk)) process.exitCode = 1;
    return;
  }

  // archive this patch, start the next one with what is left
  patch.launched = today();
  patch.items = patch.items.map((i) => (done.includes(i) ? { ...i, applied: true } : i));
  fs.writeFileSync(path.join(dir, "patch.json"), JSON.stringify(patch, null, 1));
  const left = patch.items.filter((i) => !i.applied);
  for (const [it, why] of failed) { const l = left.find((x) => x.id === it.id); if (l) { l.approved = false; l.flags = [...(l.flags ?? []), `Not applied in patch ${patch.id}: ${why}.`]; } }
  save({ id: patch.id + 1, created: today(), nextId: patch.nextId, items: left, dropCorrections: [] });

  mkdir(RECORDS);
  const rec = [`# Patch ${patch.id}, launched ${today()}`, "", ...done.map((it) => "- " + line(it)),
    ...failed.map(([it, w]) => `- NOT APPLIED ${it.name}: ${w}`), "", followUps.length ? "Follow-ups:" : "No follow-ups.", ...followUps.map((f) => "- " + f), "",
    `Website: ${siteLog}`, `Archive (Dropbox): Card Patches/Archive/patch-${pad(patch.id)}`, ""].join("\n");
  fs.writeFileSync(path.join(RECORDS, `patch-${pad(patch.id)}.md`), rec);
  console.log(`\nPatch ${patch.id} launched.` + summary);
}

/**
 * Tags and search colors only (Brett's tag sweep, 2026-12-09): changes is [{name, add:[TAG], remove:[TAG], rename:[OLD,NEW], color:["B","G"], rarity:"Uncommon", cost:"1W"}].
 * The same guard as a launch: only these cards may change on the website. Tags are written uppercase, sorted, as the pool keeps them.
 * `node patch.mjs meta <changes.json> [--dry-run]`.
 */
async function meta(args) {
  const file = args.find((a) => !a.startsWith("--")); if (!file) die("meta needs a changes file.");
  const changes = JSON.parse(read(file)), dry = args.includes("--dry-run");
  const beforeCards = read(CARDS_POOL), cards = readPool(CARDS_POOL), tokens = readPool(TOKENS_POOL);
  const lines = [], names = [];
  for (const ch of changes) {
    const e = cards.get(ch.name.toLowerCase());
    if (!e) die(`"${ch.name}" is not in the card list.`);
    const set = new Set((e.f.tags ?? "").split(/\s+/).filter(Boolean)), was = [...set].sort().join(" ");
    for (const t of ch.remove ?? []) set.delete(t.toUpperCase());
    if (ch.rename) { set.delete(ch.rename[0]); set.add(ch.rename[1]); }
    for (const t of ch.add ?? []) set.add(t.toUpperCase());
    const now = [...set].sort().join(" ");
    let colorNote = "";
    if (ch.color) {
      const ls = ["W", "U", "B", "R", "G"].filter((c) => ch.color.includes(c)), nc = ls.length > 1 ? (ls.length === 5 ? "H" : "M") + ls.join("") : ls.join("");
      if ((e.f.color ?? "") !== nc) { colorNote = ` color ${e.f.color ?? ""} -> ${nc}`; e.f.color = nc; }
    }
    let rarNote = "";
    if (ch.rarity) {
      if (!["Common", "Uncommon", "Rare"].includes(ch.rarity)) die(`"${ch.name}": rarity must be Common, Uncommon or Rare.`);
      if (e.f.rarity !== ch.rarity) { rarNote = ` rarity ${e.f.rarity} -> ${ch.rarity}`; e.f.rarity = ch.rarity; }
    }
    let costNote = "";
    if (ch.cost) { if (e.f.cost !== ch.cost) { costNote = ` cost ${e.f.cost} -> ${ch.cost}`; e.f.cost = ch.cost; } }
    if (now !== was || colorNote || rarNote || costNote) { e.f.tags = now; names.push(e.name); lines.push(`${e.name}: ${was || "(none)"} -> ${now || "(none)"}${colorNote}${rarNote}${costNote}`); }
  }
  lines.forEach((l) => console.log("  " + l));
  console.log(`${names.length} card(s) change.`);
  if (!names.length) return;
  console.log("Comparing with the website's card list...");
  const unasked = await simulate(cards, tokens, names);
  if (unasked.length) die(`STOPPED, nothing was changed: ${unasked.length} change(s) to other cards would reach the website:\n  ${unasked.slice(0, 40).join("\n  ")}`);
  console.log("  Only these cards would change on the website.");
  if (dry) return console.log("(dry run: nothing written)");
  fs.writeFileSync(CARDS_POOL, poolText(POOL_WHAT.cards, cards));
  const g = (a) => run("git", a, { cwd: ROOT });
  g(["add", "-A", "forge-gui/res/tbld/pool", "tbld-pool"]);
  g(["commit", "-m", `Tag sweep: tags and search colors of ${names.length} cards\n\nCo-Authored-By: Claude Sonnet 5.6 <noreply@anthropic.com>`]);
  const p = g(["push", "origin", "HEAD"]);
  console.log(p.code === 0 ? "Saved: committed and pushed" : "push failed: " + p.out.slice(-300));
  try {
    exportSiteCards();
    const { publishSite } = await import("./publish-site.mjs");
    await publishSite((l) => console.log("  " + l), { allow: names, restart: false });
  } catch (e) { fs.writeFileSync(CARDS_POOL, beforeCards); die("NOT PUBLISHED (pool put back locally, the push above may need undoing): " + e.message); }
  const live = (await import("./publish-site.mjs")).fetchLiveCards();
  const lc = new Map((Array.isArray(live) ? live : live.cards).map((c) => [c.name.toLowerCase(), c]));
  const bad = [];
  for (const ch of changes) { const c = lc.get(ch.name.toLowerCase()), e = cards.get(ch.name.toLowerCase()); const want = (e.f.tags ?? "").toLowerCase().split(/\s+/).filter(Boolean).sort().join(" "); if (!c || [...(c.tags ?? [])].sort().join(" ") !== want) bad.push(ch.name); }
  console.log(bad.length ? "Website does not show the tags for: " + bad.join(", ") : "Website checked: every changed card shows its new tags.");
}

/** Writes the site's card list (data/cards.json, or `out`) from the pool (or the pool files in `poolDir`), without touching any database. */
function exportSiteCards(poolDir = null, out = null) {
  const C = cfg(), web = path.join(C.site || path.resolve(ROOT, "..", "tumbledmtg"), "apps", "web");
  const vf = path.join(C.pending, "verify-list.txt");
  fs.writeFileSync(vf, run(C.java, ["tbld-pool/TbldPool.java", "verify", "--list", ""], { cwd: ROOT }).stdout);
  const q = (s) => '"' + s + '"';
  const ex = run("corepack", ["pnpm", "cards:export", "--forge", q(ROOT), "--out", out ? q(out) : "../../data/cards.json", "--verify-output", q(vf), ...(poolDir ? ["--pool", q(poolDir)] : [])], { cwd: web, shell: true });
  if (ex.code !== 0) throw new Error("the card list export failed:\n" + ex.out.slice(-1200));
}

/**
 * The guard: writes the changed pool to a scratch folder, makes the card list the website would get from it (with the
 * repository's pictures) and compares it with the card list the website has now. Returns every change to a card outside
 * `allow`; nothing in the repository or on the website is touched.
 */
async function simulate(cards, tokens, allow) {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), "tbld-guard-"));
  try {
    fs.writeFileSync(path.join(tmp, "cards.txt"), poolText(POOL_WHAT.cards, cards));
    fs.writeFileSync(path.join(tmp, "tokens.txt"), poolText(POOL_WHAT.tokens, tokens));
    const out = path.join(tmp, "cards.json");
    exportSiteCards(tmp, out);
    const { fetchLiveCards, unaskedChanges } = await import("./publish-site.mjs");
    return unaskedChanges(fetchLiveCards(), JSON.parse(read(out)), allow);
  } finally { fs.rmSync(tmp, { recursive: true, force: true }); }
}
// ---------------------------------------------------------------------------------------------------------------

function status() {
  const C = cfg(), patch = loadPatch();
  const n = (k) => patch.items.filter((i) => i.kind === k).length;
  console.log(`Pending patch ${patch.id}: ${patch.items.length} item(s): ${n("new")} new, ${n("edit")} edit, ${n("remove")} removal, ${n("other")} need Claude.`);
  console.log(`Approved: ${patch.items.filter((i) => i.approved).length}. Corrections to drop at launch: ${(patch.dropCorrections ?? []).length}.`);
  const inbox = exists(C.inbox) ? fs.readdirSync(C.inbox).filter((f) => IMG.test(f)) : [];
  const drop = exists(C.drop) ? fs.readdirSync(C.drop) : [];
  console.log(`In the Drop folder: ${drop.length} file(s). Waiting in the inbox: ${inbox.length}${inbox.length ? " (run stage; the ones without a .json need transcribing)" : ""}.`);
}

function init() {
  const C = cfg();
  ensureDirs();
  const how = path.join(HERE, "HOWTO.md");
  if (exists(how)) fs.writeFileSync(path.join(C.patches, "HOW TO.txt"), read(how).replace(/\r?\n/g, "\r\n"));
  console.log(`Folders ready in ${C.patches}: Drop, Pending, Pictures, Archive.`);
  if (!C.pictures.split(";").some((p) => path.resolve(p.trim()).toLowerCase() === path.resolve(C.live).toLowerCase()))
    console.log(`Add the Pictures folder to pictures= in sources.properties, last: ;${C.live.replace(/\\/g, "/")}`);
}

const [cmd, ...rest] = process.argv.slice(2);
switch (cmd) {
  case "init": init(); break;
  case "stage": await stage(rest); break;
  case "corrections": stageCorrections(); break;
  case "remove": {
    const patch = loadPatch(), missing = stageRemovals(patch, loadCards(), rest);
    save(patch);
    console.log(`${rest.length - missing.length} removal(s) staged${missing.length ? `; not in the pool: ${missing.join(", ")}` : ""}.`);
    break;
  }
  case "status": status(); break;
  case "guard": { // read-only: does the repository's card list match the website's? (what a launch with no items would send)
    const cards = readPool(CARDS_POOL), tokens = readPool(TOKENS_POOL);
    for (const [f, m, w] of [[CARDS_POOL, cards, POOL_WHAT.cards], [TOKENS_POOL, tokens, POOL_WHAT.tokens]])
      if (poolText(w, m).replace(/^#.*\n/gm, "") !== read(f).replace(/\r\n/g, "\n").replace(/^#.*\n/gm, "")) die(`${path.basename(f)} does not read back unchanged; the pool writer needs fixing before any launch.`);
    const bad = await simulate(cards, tokens, rest);
    console.log(bad.length ? `${bad.length} difference(s) between the repository's card list and the website's:\n  ${bad.join("\n  ")}` : "The repository's card list matches the website's (text, pictures, cards present).");
    if (bad.length) process.exit(1);
    break;
  }
  case "review": review(rest); break;
  case "publish": {
    const { publishSite } = await import("./publish-site.mjs");
    // publish [--latest-renames] [--allow "Name;Name;Forest|TBLD Forest31.jpg"]: only those cards may change on the website
    // (without --allow, no card may change: it only re-sends what the website already has, plus online status)
    const ai = rest.indexOf("--allow"), allow = ai >= 0 ? (rest[ai + 1] ?? "").split(";").map((x) => x.trim()).filter(Boolean) : [];
    let renames = {};
    if (rest.includes("--latest-renames")) { const A = cfg().archive; const d = fs.readdirSync(A).filter((n) => /^patch-\d+$/.test(n)).sort().pop(); const f = d && path.join(A, d, "site-renames.json"); if (f && exists(f)) renames = JSON.parse(read(f)); }
    exportSiteCards();
    await publishSite(console.log, { renames, allow });
    const { checkLive } = await import("./publish-site.mjs");
    const recs = fs.readdirSync(path.join(ROOT, "tbld-pool", "patches")).filter((n) => /^patch-\d+\.md$/.test(n)).sort();
    const md = recs.length ? read(path.join(ROOT, "tbld-pool", "patches", recs.pop())) : "";
    const added = [...md.matchAll(/^- add\s+(.+)$/gm)].map((m) => m[1].trim()), gone = [...md.matchAll(/^- remove\s+(.+)$/gm)].map((m) => m[1].trim());
    const bad = await checkLive(added, gone);
    if (bad.length) throw new Error("the website does not show the changes yet: " + bad.join("; "));
    console.log("The website is updated and shows the changes (" + added.length + " added, " + gone.length + " removed).");
    break;
  }
  case "launch": await launch(rest); break;
  case "scripts": await finishScripts(); break;
  case "major": { // Launch Major Update: sends every banked change to the website (--dry-run: everything but writing and sending)
    const b = Bank.load();
    if (!b.entries.length) die("Nothing is banked for the next version.");
    await launch(rest, { major: true, items: b.entries.map((e) => ({ ...e.item })) });
    break;
  }
  case "unbank": { // unbank NAME: takes the card out of the next version and puts its change back on the review page, unticked
    const b = Bank.load(), items = Bank.removeEntry(b, rest.filter((x) => !x.startsWith("--")).join(" ").replace(/^TBLD\s+/i, "").trim());
    if (!items.length) die("That card isn't banked.");
    const patch = loadPatch();
    for (const it of items) {
      for (const im of imagesOf(it)) if (exists(path.join(Bank.PICS, im))) { mkdir(path.dirname(path.join(cfg().pending, im))); moveFile(path.join(Bank.PICS, im), path.join(cfg().pending, im)); }
      addItem(patch, { ...it, approved: false, notReady: undefined });
    }
    save(patch); Bank.save(b);
    const g = (a) => run("git", a, { cwd: ROOT });
    if (!rest.includes("--skip-site")) { g(["add", "-A", "tbld-pool/banked"]); g(["commit", "-m", `Taken out of the next version: ${items.map((i) => i.name).join(", ")}`]); g(["push", "origin", "HEAD"]); }
    console.log(`Taken out of the next version: ${items.map((i) => i.name).join(", ")}. It is back on the review page, unticked.`);
    break;
  }
  case "banked": console.log(JSON.stringify(Bank.summary(), null, 1)); break;
  case "meta": await meta(rest); break;
  default: console.log(read(fileURLToPath(import.meta.url)).split("*/")[0].replace(/^[#/ *]+/gm, "").trim());
}
