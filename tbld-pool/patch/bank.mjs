/**
 * The "next version" bank (Brett, 2026-12-12). A card patch can go to the website now ("Launch as patch") or be banked
 * for the next major update ("Add to next version"). Banking does all the work of a launch (reading, scripting, pictures,
 * checks) in the working tree, saves what changed as a delta (a git diff of the scripts, tests, pictures and edition),
 * then puts the working tree back, so the website and game server see nothing. The major update puts the deltas back,
 * applies the banked cards to the pool and publishes everything in one go.
 *
 * Layout of tbld-pool/banked/: bank.json (the entries), deltas/NNN.diff, pictures/ (the staged pictures of banked cards).
 * Every delta is a diff against "the repository plus every earlier banked delta", so replaying them in order always works.
 * A card patched live later (or re-banked) replaces its banked entry; its script and picture are left out of the older deltas.
 */
import fs from "node:fs";
import path from "node:path";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
export const ROOT = path.resolve(HERE, "..", "..");
export const BANK = path.join(ROOT, "tbld-pool", "banked");
export const PICS = path.join(BANK, "pictures");
const DELTAS = path.join(BANK, "deltas");
const FILE = path.join(BANK, "bank.json");
const POOL_REL = "forge-gui/res/tbld/pool";
/** Everything a launch can change in the repository, besides the pool files themselves. */
const SHARED = ["forge-gui/res/tbld", "forge-gui/res/cardsfolder/tbld", "forge-gui/res/editions", "forge-gui-desktop/src/test/java/forge/tbld",
  "forge-gui-desktop/src/main/java/forge/tbld/server/TbldTestDecks.java", "tbld-pool/verified.txt"];
const DELTA_SPEC = [...SHARED, `:(exclude)${POOL_REL}`];

const git = (args, opts = {}) => spawnSync("git", args, { cwd: ROOT, maxBuffer: 1 << 29, windowsHide: true, ...opts });
const text = (r) => (r.stdout?.toString() ?? "") + (r.stderr?.toString() ?? "");
const key = (n) => String(n ?? "").replace(/^TBLD /, "").toLowerCase().replace(/[^a-z0-9]/g, "");
const scriptRel = (n) => "forge-gui/res/cardsfolder/tbld/tbld_" + n.toLowerCase().replace(/'/g, "").replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "") + ".txt";
const picRel = (n) => `forge-gui/res/tbld/pics/TBLD ${n}.jpg`;
/** The files that belong to one card alone. */
export const cardFiles = (n) => [scriptRel(n), picRel(n)];

export function load() {
  if (!fs.existsSync(FILE)) return { entries: [], deltas: [], live: [] };
  const b = JSON.parse(fs.readFileSync(FILE, "utf8"));
  return { entries: b.entries ?? [], deltas: b.deltas ?? [], live: b.live ?? [] };
}
export function save(b) {
  fs.mkdirSync(BANK, { recursive: true });
  fs.writeFileSync(FILE, JSON.stringify(b, null, 1));
}

/** Lines of `git status` for the paths a launch changes (the pool files included); empty when the working tree is clean there. */
export function dirty() {
  return text(git(["status", "--porcelain", "--", ...SHARED, POOL_REL])).split(/\r?\n/).filter(Boolean);
}

/** Puts the repository's launch paths back to the last commit (the working tree must have been clean there when we started). */
export function restore() {
  git(["reset", "-q", "--", ...SHARED, POOL_REL]);
  git(["checkout", "HEAD", "--", ...SHARED, POOL_REL]);
  git(["clean", "-fdq", "--", ...SHARED, POOL_REL]);
}
let armed = false;
/** Restores the launch paths when the process ends unless disarm() was called (a failed bank or major update leaves nothing behind). */
export function armRestore() {
  if (armed) return; armed = true;
  process.on("exit", () => { if (armed) restore(); });
}
export const disarm = () => { armed = false; };

/** Replays the banked deltas, oldest first. Returns an error text, or null. */
export function applyDeltas(b) {
  for (const d of b.deltas) {
    const f = path.join(DELTAS, d.file);
    const r = git(["apply", "--binary", "-C1", "--whitespace=nowarn", ...(d.exclude ?? []).map((p) => "--exclude=" + p), f]);
    if (r.status !== 0) return `banked change ${d.file} does not fit the current repository: ${text(r).trim().slice(0, 400)}`;
  }
  return null;
}

/** The tree id of the launch paths as they are now (pool files left out). */
export function snapshot() {
  git(["add", "-A", "--", ...DELTA_SPEC]);
  return text(git(["write-tree"])).trim();
}

/** Saves what changed since `base` as the next delta. Returns its file name, or null when nothing changed. */
export function saveDelta(b, base) {
  const now = snapshot();
  const r = git(["diff", "--binary", base, now]);
  if (r.status !== 0) throw new Error("could not save the banked change: " + text(r).slice(0, 300));
  if (!r.stdout?.length) return null;
  fs.mkdirSync(DELTAS, { recursive: true });
  const n = Math.max(0, ...fs.readdirSync(DELTAS).map((f) => parseInt(f, 10) || 0)) + 1, file = String(n).padStart(3, "0") + ".diff";
  fs.writeFileSync(path.join(DELTAS, file), r.stdout);
  b.deltas.push({ file, at: new Date().toISOString(), exclude: [] });
  return file;
}

/** The card an entry currently stands for. */
const nameOf = (e) => e.item.name;

/**
 * Adds one item to the bank, newest wins: an edit of a banked new card stays one new card, an edit of an edit stays one
 * edit, a removal of a banked new card cancels both. Returns a note for the log, or null.
 */
export function addItem(b, it) {
  const live = (e) => !e.live;
  const target = it.kind === "edit" || it.kind === "remove" ? it.oldName : it.name;
  const side = (k) => k === "tags" || k === "tokenart";
  if (side(it.kind)) {
    const old = b.entries.findIndex((e) => live(e) && e.item.kind === it.kind && key(nameOf(e)) === key(it.name));
    const entry = { at: new Date().toISOString(), item: it };
    if (old >= 0) b.entries[old] = entry; else b.entries.push(entry);
    return null;
  }
  const i = b.entries.findIndex((e) => live(e) && !side(e.item.kind) && key(nameOf(e)) === key(target));
  if (i < 0) { b.entries.push({ at: new Date().toISOString(), item: it }); return null; }
  const prev = b.entries[i].item;
  const note = `${it.name}: replaces the banked ${prev.kind === "new" ? "new card" : prev.kind === "edit" ? "edit" : "change"} of the same card`;
  if (it.kind === "remove") {
    if (prev.kind === "new") {
      b.entries.splice(i, 1);
      b.entries = b.entries.filter((e) => !(side(e.item.kind) && key(nameOf(e)) === key(target)));
      excludeEverywhere(b, [prev.name, target]);
      return `${it.oldName}: it was only banked, never live, so the banked card is dropped`;
    }
    b.entries[i] = { at: new Date().toISOString(), item: { ...it, oldName: prev.oldName ?? it.oldName } };
    return note;
  }
  if (prev.kind === "new") b.entries[i] = { at: new Date().toISOString(), item: { ...prev, name: it.name, new: it.new, image: it.image ?? prev.image, dfc: it.dfc ?? prev.dfc, flags: it.flags } };
  else b.entries[i] = { at: new Date().toISOString(), item: { ...it, oldName: prev.oldName ?? it.oldName, old: prev.old ?? it.old } };
  return note;
}

/** Leaves these cards' own files out of every delta banked so far (their newer version replaces them). */
export function excludeEverywhere(b, names) {
  const files = [...new Set(names.filter(Boolean).flatMap(cardFiles))];
  for (const d of b.deltas) d.exclude = [...new Set([...(d.exclude ?? []), ...files])];
}

/** A patch went live: those cards are no longer waiting in the bank, and the bank remembers them as already live. */
export function recordLive(b, done, patchId) {
  const names = new Set(done.flatMap((i) => [i.name, i.oldName]).filter(Boolean).map(key));
  const dropped = b.entries.filter((e) => names.has(key(e.item.name)) || (e.item.oldName && names.has(key(e.item.oldName))));
  b.entries = b.entries.filter((e) => !dropped.includes(e));
  excludeEverywhere(b, dropped.flatMap((e) => [e.item.name, e.item.oldName]));
  const now = new Date().toISOString();
  for (const it of done) b.live.push({ kind: it.kind, name: it.name, oldName: it.oldName, patch: patchId, at: now });
  return dropped.map((e) => e.item.name);
}

/** What the page and the preview show. */
export function summary(b = load()) {
  const waiting = b.entries.map((e) => e.item), n = (k) => waiting.filter((i) => i.kind === k).length;
  return { new: n("new"), edit: n("edit"), remove: n("remove"), tags: n("tags"), tokenart: n("tokenart"), total: waiting.length, live: b.live.length,
    entries: waiting.map((i) => ({ kind: i.kind, name: i.name, oldName: i.oldName, notReady: !!i.notReady })), liveEntries: b.live.map((l) => ({ kind: l.kind, name: l.name, patch: l.patch })) };
}

/** After a major update: the banked deltas and pictures move to the archive folder, and the bank starts empty. */
export function finishMajor(archiveDir) {
  fs.mkdirSync(archiveDir, { recursive: true });
  if (fs.existsSync(FILE)) fs.copyFileSync(FILE, path.join(archiveDir, "bank.json"));
  for (const sub of ["deltas", "pictures"]) { const from = path.join(BANK, sub); if (fs.existsSync(from)) fs.cpSync(from, path.join(archiveDir, sub), { recursive: true }); fs.rmSync(from, { recursive: true, force: true }); }
  save({ entries: [], deltas: [], live: [] });
}

/** Takes a card out of the bank (Brett's "remove from next version"). Returns its items (the card's change and any tag edit), or []. */
export function removeEntry(b, name) {
  const k = key(name);
  const gone = b.entries.filter((e) => key(e.item.name) === k || (e.item.oldName && key(e.item.oldName) === k));
  if (!gone.length) return [];
  b.entries = b.entries.filter((e) => !gone.includes(e));
  excludeEverywhere(b, gone.flatMap((e) => [e.item.name, e.item.oldName]));
  return gone.map((e) => e.item);
}
