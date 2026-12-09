#!/usr/bin/env node
/**
 * Card patch pipeline for the TBLD card pool (HANDOFF-card-patches.md, tbld-pool/patch/HOWTO.md).
 *
 * Brett drops card pictures (and a removal list) into the Drop folder. "stage" sweeps them into the pending patch:
 * pictures that need reading wait for a transcription (TRANSCRIBE.md, done by a Sonnet agent), then each becomes an
 * item (new card, edit of an existing card, removal, or "other") compared with the card XML. "review" serves a local
 * page where Brett ticks the items to approve. "launch" applies the approved ones: card XML, pictures, pool import,
 * site import. Nothing but "launch" changes the card XML, the pool or the site.
 *
 *   node tbld-pool/patch/patch.mjs init | stage | corrections | remove NAME... | status | review [--port N] [--no-open]
 *   node tbld-pool/patch/patch.mjs launch [--dry-run] [--skip-import] [--skip-site]
 *
 * Paths come from tbld-pool/sources.properties (cards=, patches=, optionally site=, java=); TBLD_SOURCES names another file.
 * Dependencies: Node only.
 */
import fs from "node:fs";
import path from "node:path";
import http from "node:http";
import net from "node:net";
import crypto from "node:crypto";
import { spawn, spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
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
const IMG = /\.(png|jpe?g)$/i;
const BASIC = /^(Plains|Island|Swamp|Mountain|Forest|Wastes)(\d*)$/i;
const BASIC_COLOR = { plains: "W", island: "U", swamp: "B", mountain: "R", forest: "G", wastes: "" };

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
const newColor = (oldColor, cost) => {
  const ls = colorLetters(cost);
  return (oldColor ?? "").replace(/[WUBRGM]/g, "") + (ls.length > 1 ? "M" : "") + ls;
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
const loadCards = () => parseCards(read(cfg().xml));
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
function loadPatch() {
  const C = cfg();
  if (exists(C.file)) return JSON.parse(read(C.file));
  return { id: nextArchiveId(), created: today(), nextId: 1, items: [], dropCorrections: [] };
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
const itemKey = (it) => key(it.kind === "edit" || it.kind === "remove" ? it.oldName : it.name);
const changedFields = (it) => {
  if (it.kind !== "edit" || !it.old || !it.new) return [];
  const out = EDIT_FIELDS.filter((f) => norm[f](it.new[f]) !== norm[f](it.old[f]));
  if (it.name !== it.oldName) out.unshift("name");
  return out;
};

/** Adds an item (new id; replaces an item for the same card) and returns it. */
function addItem(patch, it) {
  it.id = "i" + patch.nextId++;
  it.approved = false;
  it.key = itemKey(it);
  const same = patch.items.findIndex((o) => o.key === it.key);
  if (same >= 0) {
    const o = patch.items[same];
    if (o.image) fs.rmSync(path.join(cfg().pending, o.image), { force: true });
    it.flags = [...(it.flags ?? []), `Replaces an earlier staged ${o.source === "corrections" ? "correction" : "item"} for this card.`];
    patch.items.splice(same, 1);
  }
  patch.items.push(it);
  return it;
}
function stageImage(it, img) {
  const ext = path.extname(img).toLowerCase();
  const dest = path.join(cfg().pics, it.id + ext);
  moveFile(img, dest);
  it.image = "pics/" + it.id + ext;
}

// ---------------------------------------------------------------------------------------------------------------
// Staging: Drop -> inbox -> items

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

/** Builds an item from a dropped picture and its transcription (null for a basic land, which needs none). */
function fromImage(file, t, db, hash, mf) {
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
  if (!t || t.kind !== "card") return other(`The transcriber read this as "${t?.kind ?? "unknown"}", which the pipeline doesn't handle yet${t?.notes ? ": " + t.notes : ""}. Ask Claude.`);
  const byTitle = t.name ? db.find(dropPunct(t.name)) : null;
  if (byTitle && !hit && fileName) flags.push(`The picture's title is "${t.name}", an existing card, but the file is called "${file}". If this is an edit of ${byTitle.name}, put its name in "Matched to".`);
  else if (fileName && t.name && lev(key(fileName), key(dropPunct(t.name))) > 2) flags.push(`The picture says "${t.name}" but the file is called "${file}".`);
  if (t.confidence && t.confidence !== "high") flags.push(`Transcription confidence ${t.confidence}${t.notes ? ": " + t.notes : ""}. Check the text against the picture.`);
  else if (t.notes) flags.push(t.notes);
  const nw = { cost: (t.cost ?? "").trim(), type: normType(t.type ?? ""), pt: (t.pt ?? "").trim(), text: normText(t.text ?? ""), rarity: (t.rarity ?? "").trim() };
  if (!nw.type) flags.push("No type line was read.");
  if (hit) {
    if (isMulti(hit)) return other("This card has several faces (split, adventure or double-faced); the pipeline doesn't handle those yet. Ask Claude.");
    const old = pick(hit);
    for (const f of EDIT_FIELDS) if (norm[f](nw[f]) === norm[f](old[f])) nw[f] = old[f]; // formatting-only differences are not edits
    nw.rarity = old.rarity;
    return { ...item, kind: "edit", name: hit.name, oldName: hit.name, old, new: nw };
  }
  const { strong, close } = near(db, name, nw);
  const sameArt = hash && [...mf.values()].filter((v) => v.hash === hash).map((v) => v.target.slice(5, -4));
  if (sameArt?.length && !strong.length) strong.push(...sameArt);
  if (strong.length) {
    flags.push(`Same cost, type, P/T and text as "${strong[0]}", so this is treated as an edit of it (a rename, or new art). If it is a different card, clear "Matched to".`);
    const hitOld = db.find(strong[0]);
    return { ...item, kind: "edit", oldName: hitOld.name, old: pick(hitOld), new: { ...nw, rarity: hitOld.rarity } };
  }
  if (close.length) flags.push(`The name is close to ${close.map((c) => `"${c}"`).join(", ")}. If this is an edit of one of them, put its name in "Matched to".`);
  if (!nw.rarity) { nw.rarity = "Rare"; flags.push('Rarity not read: set to "Rare". Check it.'); }
  return { ...item, kind: "new", oldName: null, old: null, new: nw };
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
const isArtOnly = (it) => it.kind !== "remove" && it.kind !== "other" && !!it.image && !(it.flags ?? []).some((f) => /confidence|^The picture|No type line|is close to|Same cost, type/.test(f))
  && ((it.kind === "edit" && it.source === "image" && it.name === it.oldName && !changedFields(it).length) || (it.kind === "new" && it.basic));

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
  // pictures that need reading are read through the Claude API when a key is saved (transcribe.mjs)
  const toRead = fs.readdirSync(C.inbox).filter((f) => IMG.test(f) && !exists(path.join(C.inbox, f + ".json")) && !BASIC.test(f.replace(/^TBLD /i, "").replace(IMG, ""))).sort();
  if (toRead.length && !backend()) console.log("NEEDS KEY: " + toRead.length + " picture(s) need reading, and Claude Code is not signed in (and no Anthropic API key is saved).");
  else for (const f of toRead) {
    const img = path.join(C.inbox, f);
    try { fs.writeFileSync(img + ".json", JSON.stringify(await transcribe(img), null, 1)); say.push(`${f}: read by Claude`); }
    catch (e) { say.push(`${f}: could not be read (${e.message}); press Stage the drop again to retry`); if (/key|credit|limit|signed in/.test(e.message)) break; }
  }
  const waiting = [], mf = manifest();
  for (const f of fs.readdirSync(C.inbox).filter((f) => IMG.test(f)).sort()) {
    const img = path.join(C.inbox, f), tj = img + ".json";
    const basic = BASIC.test(f.replace(/^TBLD /i, "").replace(IMG, ""));
    let t = null;
    if (exists(tj)) {
      try { t = JSON.parse(read(tj)); } catch (e) { say.push(`${f}.json is not valid JSON (${e.message})`); waiting.push(img); continue; }
    } else if (!basic) { waiting.push(img); continue; }
    const hash = sha16(img), item = fromImage(f, t, db, hash, mf);
    if (item.kind === "edit" && item.name === item.oldName && !changedFields(item).length && mf.get(`tbld ${item.oldName}.jpg`.toLowerCase())?.hash === hash) {
      say.push(`${f}: unchanged (same picture and text as the pool), skipped`);
      fs.rmSync(img); fs.rmSync(tj, { force: true });
      continue;
    }
    const it = addItem(patch, item);
    stageImage(it, img);
    fs.rmSync(tj, { force: true });
    say.push(`${f}: ${it.kind}${it.kind === "edit" ? " of " + it.oldName : ""}`);
  }
  for (const it of patch.items) if (isArtOnly(it) && !it.auto) { it.auto = true; it.approved = true; }
  save(patch);
  say.forEach((s) => console.log(s));
  if (waiting.length) {
    console.log(`\nNEEDS TRANSCRIPTION (${waiting.length}): read each picture and write <picture>.json as described in tbld-pool/patch/TRANSCRIBE.md, then run stage again:`);
    waiting.forEach((w) => console.log("  " + w));
  }
  console.log(`\nPatch ${patch.id}: ${patch.items.length} item(s) staged.`);
  if (patch.items.some((i) => i.auto && i.approved)) {
    console.log("\nPicture-only items need no review; applying them now:");
    await launch(["--auto", ...args.filter((a) => a.startsWith("--skip"))]);
  }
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

function enrich(it, db, trace) {
  const out = { ...it, changed: changedFields(it), problems: [] };
  const other = it.kind === "new" ? db.find(it.name) : it.name !== it.oldName ? db.find(it.name) : null;
  if (it.kind === "new" && other) out.problems.push(`A card called "${other.name}" already exists. If this is an edit of it, put its name in "Matched to".`);
  if (it.kind === "edit" && it.name !== it.oldName && other && other.name !== it.oldName) out.problems.push(`Renaming to "${it.name}" collides with an existing card.`);
  if (it.kind === "new" && !it.new.type) out.problems.push("A new card needs a type line.");
  if (it.oldName && !db.find(it.oldName)) out.problems.push(`"${it.oldName}" is no longer in the card XML.`);
  out.picName = [it.oldName, it.name].find((n) => n && exists(path.join(POOL_PICS, `TBLD ${n}.jpg`))) ?? null; // the picture the pool has now
  out.trace = it.oldName && (it.kind === "remove" || out.changed.length) ? trace(it.oldName) : [];
  return out;
}

function rematch(it, target, db) {
  if (!target) { it.kind = "new"; it.oldName = null; it.old = null; it.new.rarity ||= "Rare"; }
  else {
    const hit = db.find(target);
    if (!hit) throw new Error(`No card called "${target}".`);
    it.kind = "edit"; it.oldName = hit.name; it.name = hit.name; it.old = pick(hit); it.new.rarity = hit.rarity; // renaming is a separate step: edit the name
  }
  it.key = itemKey(it);
}

function discard(patch, id) {
  const i = patch.items.findIndex((o) => o.id === id);
  if (i < 0) throw new Error("No such item.");
  const [it] = patch.items.splice(i, 1);
  if (it.image) fs.rmSync(path.join(cfg().pending, it.image), { force: true });
  if (it.source === "corrections") (patch.dropCorrections ??= []).push(it.oldName); // its line leaves corrections.txt at launch
}

function review(args) {
  const C = cfg();
  const port = Number(args[args.indexOf("--port") + 1]) || 8765;
  const url = `http://localhost:${port}/`;
  let idle;
  const bump = () => { clearTimeout(idle); idle = setTimeout(() => process.exit(0), 4 * 3600e3); };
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
      if (req.method === "GET" && u.pathname === "/api/patch") {
        const patch = loadPatch(), db = loadCards(), trace = traces();
        return send(res, 200, { id: patch.id, items: patch.items.map((i) => enrich(i, db, trace)), names: [...db.cards.values()].map((c) => c.name).sort() });
      }
      if (req.method === "GET" && u.pathname === "/pic") {
        const id = u.searchParams.get("id"), name = u.searchParams.get("old");
        let file = null;
        if (name) file = path.join(POOL_PICS, path.basename(`TBLD ${name}.jpg`));
        else if (/^i\d+$/.test(id ?? "")) { const it = loadPatch().items.find((i) => i.id === id); if (it?.image) file = path.join(C.pending, it.image); }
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
          if (it.kind === "other" || it.kind === "remove") return send(res, 400, { error: "This item can't be matched to another card." });
          rematch(it, b.match || null, db);
        }
        if (typeof b.name === "string" && it.kind !== "remove" && it.kind !== "other") { it.name = dropPunct(b.name); it.key = itemKey(it); }
        if (b.new && it.new) for (const f of [...EDIT_FIELDS, "rarity"]) if (typeof b.new[f] === "string") it.new[f] = f === "text" ? normText(b.new[f]) : f === "type" ? normType(b.new[f]) : b.new[f].trim();
        if ("approved" in b) {
          const e = enrich(it, db, traces());
          if (b.approved && it.kind === "other") return send(res, 400, { error: "This item needs Claude; it can't be approved here." });
          if (b.approved && e.problems.length) return send(res, 400, { error: e.problems[0] });
          it.approved = !!b.approved;
        } else it.approved = false; // an edited item has to be approved again
        save(patch);
        return send(res, 200, enrich(it, db, traces()));
      }
      if (req.method === "POST" && u.pathname === "/api/discard") {
        const b = await body(req), patch = loadPatch();
        discard(patch, b.id); save(patch);
        return send(res, 200, { ok: true });
      }
      if (req.method === "POST" && (u.pathname === "/api/stage" || u.pathname === "/api/launch")) {
        const cmd = u.pathname.slice(5), run = (c, a, cwd) => { const r = spawnSync(c, a, { cwd, encoding: "utf8", maxBuffer: 64e6, windowsHide: true }); return (r.stdout ?? "") + (r.stderr ?? ""); };
        // launch (and a stage that applies picture-only items) rewrites the scripts, commits and pushes, and publishes to the website itself
        const out = [run(process.execPath, [path.join(HERE, "patch.mjs"), cmd], ROOT)];
        const text = out.join("").replace(/\x1b\[[0-9;]*m/g, "");
        return send(res, 200, { output: text, needsKey: /NEEDS KEY/.test(text), needsReading: (/NEEDS TRANSCRIPTION \((\d+)\)/.exec(text) ?? [])[1] ?? 0 });
      }
      send(res, 404, "not found", "text/plain");
    } catch (e) { send(res, 500, { error: e.message }); }
  });
  server.on("error", (e) => { if (e.code === "EADDRINUSE") { console.log(`The review page is already running: ${url}`); openUrl(url, args); setTimeout(() => process.exit(0), 200); } else die(e.message); });
  server.listen(port, "127.0.0.1", () => { console.log(`Review page: ${url} (Ctrl+C to stop; it stops itself after 4 idle hours)`); bump(); openUrl(url, args); });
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
  const color = it.basic ? BASIC_COLOR[/^[A-Za-z]+/.exec(it.name)[0].toLowerCase()] : newColor("", n.cost);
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
      if (colorLetters(tag(b, "color")) === colorLetters(cur.cost)) b = setTag(b, "color", newColor(tag(b, "color"), it.new.cost), eol);
      if (tag(b, "cmc").trim() === String(cmcOf(cur.cost))) b = setTag(b, "cmc", String(cmcOf(it.new.cost)), eol);
    }
  }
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
  for (const f of [...EDIT_FIELDS, ...(it.kind === "new" ? ["rarity"] : [])]) if (norm[f](c[f]) !== norm[f](it.new[f])) return `${f} reads "${c[f]}" after the change`;
  return null;
}

const portOpen = (port) => new Promise((res) => { const s = net.connect(port, "127.0.0.1"); s.on("connect", () => { s.destroy(); res(true); }); s.on("error", () => res(false)); s.setTimeout(1500, () => { s.destroy(); res(false); }); });

function run(cmd, args, opts) {
  const r = spawnSync(cmd, args, { encoding: "utf8", maxBuffer: 1 << 28, ...opts });
  return { code: r.status ?? 1, out: (r.stdout ?? "") + (r.stderr ?? ""), stdout: r.stdout ?? "" };
}

async function launch(args) {
  const C = cfg(), dry = args.includes("--dry-run"), auto = args.includes("--auto"); // --auto: only the picture-only items, outside the patch numbering
  const patch = loadPatch(), db = loadCards();
  const todo = patch.items.filter((i) => i.approved && i.kind !== "other" && (!auto || i.auto));
  const drop = auto ? [] : patch.dropCorrections ?? [];
  if (!todo.length && !drop.length) { if (auto) return console.log("No picture-only items waiting."); die("Nothing is approved in the pending patch."); }
  const livePics = C.pictures.split(";").map((p) => path.resolve(p.trim()).toLowerCase());
  if (!dry && !args.includes("--skip-import") && !livePics.includes(path.resolve(C.live).toLowerCase()))
    die(`The Pictures folder isn't in pictures= of sources.properties, so new pictures would be ignored. Add ";${C.live.replace(/\\/g, "/")}" at the end of the pictures= line.`);
  const eol = db.xml.includes("\r\n") ? "\r\n" : "\n";
  let xml = db.xml;
  const done = [], failed = [];
  for (const it of [...todo].sort((a, b) => ["remove", "edit", "new"].indexOf(a.kind) - ["remove", "edit", "new"].indexOf(b.kind))) {
    try { xml = applyItem(xml, it, eol, parseCards(xml)); done.push(it); } catch (e) { failed.push([it, e.message]); }
  }
  const after = parseCards(xml);
  for (const it of done) { const bad = verifyItem(it, after); if (bad) die(`Stopped before writing anything: ${it.name}: ${bad}.`); }
  const line = (it) => `${it.kind === "new" ? "add   " : it.kind === "remove" ? "remove" : "edit  "} ${it.oldName && it.oldName !== it.name ? `${it.oldName} -> ` : ""}${it.name}${changedFields(it).length ? ` (${changedFields(it).join(", ")})` : ""}`;
  const stamp = new Date().toISOString().slice(0, 19).replace(/[-:]/g, "").replace("T", "-");
  console.log(`${auto ? "Pictures" : "Patch " + patch.id}: ${done.length} item(s) to apply, ${failed.length} that can't be applied, ${patch.items.length - todo.length} left for later.`);
  done.forEach((it) => console.log("  " + line(it)));
  failed.forEach(([it, why]) => console.log(`  CAN'T APPLY ${it.name}: ${why}`));
  if (dry) return console.log("(dry run: nothing written)");

  const dir = path.join(C.archive, auto ? "pictures-" + stamp : "patch-" + pad(patch.id)), replaced = path.join(dir, "replaced");
  mkdir(replaced);
  fs.writeFileSync(path.join(dir, "cards.before.xml"), db.xml);
  if (exists(CORRECTIONS)) fs.copyFileSync(CORRECTIONS, path.join(dir, "corrections.before.txt"));
  fs.writeFileSync(C.xml, xml);

  // pictures: the new ones go to the Pictures folder (the last folder in pictures=, so they win); replaced ones are kept in the archive
  mkdir(C.live);
  const liveOf = (name) => fs.readdirSync(C.live).filter((f) => f.replace(IMG, "").toLowerCase() === `tbld ${name}`.toLowerCase() && IMG.test(f));
  const shelve = (name) => liveOf(name).forEach((f) => moveFile(path.join(C.live, f), path.join(replaced, f)));
  for (const it of done) {
    if (it.kind === "remove") { shelve(it.oldName); continue; }
    if (it.image) {
      if (it.oldName && it.oldName !== it.name) shelve(it.oldName);
      shelve(it.name);
      moveFile(path.join(C.pending, it.image), path.join(C.live, `TBLD ${it.name}${path.extname(it.image)}`));
    }
  }

  // corrections.txt: lines for a card that was applied (or rejected) must go, or they would overrule the XML again
  const keys = new Set([...done.flatMap((i) => [i.oldName, i.name]), ...drop].filter(Boolean).map(key));
  if (exists(CORRECTIONS)) {
    const txt = read(CORRECTIONS), nl = txt.includes("\r\n") ? "\r\n" : "\n";
    const kept = txt.split(/\r?\n/).filter((l) => !l.trim() || l.startsWith("#") || !keys.has(key(l.split("|")[0].trim())));
    fs.writeFileSync(CORRECTIONS, kept.join(nl));
  }

  const followUps = [], unasked = [];
  const trace = traces();
  for (const it of done) { // a corrections item changes nothing in the pool (the correction was already applied), so only removals count here
    const t = it.kind === "remove" ? trace(it.oldName) : [];
    if (t.length) followUps.push(`${it.oldName}: removed, but it ${t.join(", ")}`);
  }

  let importLog = "(import skipped)";
  const scriptItems = []; // "Name: what the check says", one per out-of-date script
  if (!args.includes("--skip-import")) {
    const imp = run(C.java, ["tbld-pool/TbldPool.java", "import"], { cwd: ROOT });
    fs.writeFileSync(path.join(dir, "import.log"), imp.out);
    importLog = imp.out.split(/\r?\n/).filter((l) => /^(Cards:|card changes|token changes|  (added|removed|changed) |Pictures:|Kept )/.test(l)).join("\n");
    if (imp.code !== 0) die("The pool import failed, so nothing was published:\n" + imp.out.slice(-1500));
    const lines = imp.out.split(/\r?\n/), at = lines.findIndex((l) => l.startsWith("Scripts that no longer match"));
    if (at >= 0) for (const l of lines.slice(at + 1)) {
      const m = /^  (.+?): (.*)$/.exec(l);
      if (!m) break;
      scriptItems.push(`${m[1]}: ${m[2]}`);
    }
    const asked = new Set(done.flatMap((i) => [i.name, i.oldName]).filter(Boolean).map(key));
    for (const l of lines) { const m = /^  (added|removed|changed) (.+?)( \(.*)?$/.exec(l); if (m && !asked.has(key(m[2]))) unasked.push(`${m[1]} ${m[2]}${m[3] ?? ""}`); }
  }
  console.log("\n" + importLog);
  if (unasked.length) console.log("\nPool changes no approved item asked for (the XML and the pool disagreed before this launch, or a discarded correction put the XML's text back):\n  " + unasked.join("\n  "));

  // scripts: every card whose text changed gets its game script rewritten by Claude, then the pool check must pass
  let needsClaude = [];
  if (scriptItems.length && !args.includes("--skip-scripts")) {
    const { rescript } = await import("./rescript.mjs");
    const r = rescript(ROOT, scriptItems, path.join(dir, "rescript.log"), console.log);
    if (!r.ran) console.log(r.output);
  }
  if (!args.includes("--skip-import")) {
    const chk = run(C.java, ["tbld-pool/TbldPool.java", "check"], { cwd: ROOT });
    fs.writeFileSync(path.join(dir, "check.log"), chk.out);
    const bad = new Set();
    for (const l of chk.out.split(/\r?\n/)) { const m = /^tbld_(.+?)\.txt: /.exec(l); if (m) bad.add(m[1]); }
    const scriptName = (n) => n.toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "");
    needsClaude = scriptItems.map((s) => s.split(": ")[0]).filter((n) => bad.has(scriptName(n)));
    for (const b of bad) if (!needsClaude.some((n) => scriptName(n) === b)) needsClaude.push(b.replace(/_/g, " "));
  }
  for (const n of needsClaude) followUps.push(`${n}: its game script still doesn't match the new card (needs Claude)`);

  // the standing rule: finished work is committed and pushed (the website's game server pulls it)
  let gitLog = "skipped";
  if (!dry && !args.includes("--skip-site")) {
    const g = (a) => run("git", a, { cwd: ROOT });
    g(["add", "-A", "forge-gui/res/tbld", "forge-gui/res/cardsfolder/tbld", "forge-gui/res/editions", "forge-gui-desktop/src/test/java/forge/tbld", "tbld-pool"]);
    const c = g(["commit", "-m", `Card patch ${auto ? "(pictures)" : patch.id}: ${done.map((i) => i.name).join(", ").slice(0, 300)}`]);
    const p = g(["push", "origin", "HEAD"]);
    gitLog = p.code === 0 ? "committed and pushed" : "push failed: " + p.out.slice(-300);
    if (c.code !== 0 && !/nothing to commit/.test(c.out)) gitLog = "commit failed: " + c.out.slice(-300);
  }

  // the website is the only copy of the site: publish there, changing pictures only for this patch's cards
  let siteLog = "skipped";
  if (!dry && !args.includes("--skip-site")) {
    const renames = Object.fromEntries(done.filter((i) => i.kind === "edit" && i.oldName && i.oldName !== i.name).map((i) => [i.oldName, i.name]));
    fs.writeFileSync(path.join(dir, "site-renames.json"), JSON.stringify(renames));
    const allowPictures = done.flatMap((i) => [i.name, i.oldName]).filter(Boolean).flatMap((n) => {
      const b = BASIC.exec(n);
      return b ? [`${b[1][0].toUpperCase()}${b[1].slice(1).toLowerCase()}|TBLD ${n}.jpg`] : [n];
    });
    try {
      exportSiteCards();
      const { publishSite, checkLive } = await import("./publish-site.mjs");
      await publishSite((l) => console.log("  " + l), { renames, allowPictures });
      const bad = await checkLive(done.filter((i) => i.kind === "new").map((i) => i.name), done.filter((i) => i.kind === "remove").map((i) => i.oldName));
      siteLog = bad.length ? "published, but the website doesn't show: " + bad.join("; ") : "published to tumbledmtg.com and checked";
    } catch (e) { siteLog = "NOT PUBLISHED: " + e.message; }
  }

  const summary = [
    "",
    "=== Result ===",
    `Website: ${siteLog}`,
    `Saved: ${gitLog}`,
    needsClaude.length ? `Cards whose game script still needs Claude (${needsClaude.length}): ${needsClaude.join(", ")}. Until then they show the new text but play the old way.` : scriptItems.length ? `Game scripts rewritten for: ${scriptItems.map((s) => s.split(": ")[0]).join(", ")}.` : "No game scripts needed changing.",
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
    ...(unasked.length ? ["Pool changes no approved item asked for (the XML and the pool disagreed before, or a discarded correction put the XML's text back):", ...unasked.map((f) => "- " + f), ""] : []),
    `Website: ${siteLog}`, `Archive (Dropbox): Card Patches/Archive/patch-${pad(patch.id)}`, ""].join("\n");
  fs.writeFileSync(path.join(RECORDS, `patch-${pad(patch.id)}.md`), rec);
  console.log(`\nPatch ${patch.id} launched.` + summary);
}

/** Writes the site's card list (data/cards.json) from the pool, without touching any database. */
function exportSiteCards() {
  const C = cfg(), web = path.join(C.site || path.resolve(ROOT, "..", "tumbledmtg"), "apps", "web");
  const vf = path.join(C.pending, "verify-list.txt");
  fs.writeFileSync(vf, run(C.java, ["tbld-pool/TbldPool.java", "verify", "--list", ""], { cwd: ROOT }).stdout);
  const ex = run("corepack", ["pnpm", "cards:export", "--forge", '"' + ROOT + '"', "--out", "../../data/cards.json", "--verify-output", '"' + vf + '"'], { cwd: web, shell: true });
  if (ex.code !== 0) throw new Error("the card list export failed:\n" + ex.out.slice(-1200));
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
  case "review": review(rest); break;
  case "publish": {
    const { publishSite } = await import("./publish-site.mjs");
    // publish [--latest-renames] [--allow "Name;Name;Forest|TBLD Forest31.jpg"]: only those cards may change picture
    const ai = rest.indexOf("--allow"), allowPictures = ai >= 0 ? (rest[ai + 1] ?? "").split(";").map((x) => x.trim()).filter(Boolean) : [];
    let renames = {};
    if (rest.includes("--latest-renames")) { const A = cfg().archive; const d = fs.readdirSync(A).filter((n) => /^patch-\d+$/.test(n)).sort().pop(); const f = d && path.join(A, d, "site-renames.json"); if (f && exists(f)) renames = JSON.parse(read(f)); }
    exportSiteCards();
    await publishSite(console.log, { renames, allowPictures });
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
  default: console.log(read(fileURLToPath(import.meta.url)).split("*/")[0].replace(/^[#/ *]+/gm, "").trim());
}
