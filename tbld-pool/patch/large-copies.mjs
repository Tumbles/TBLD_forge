/**
 * Large copies of card pictures (Brett, 2027-01-01). The stored card pictures are at most 375 x 523; when a dropped picture is
 * bigger (usually 750 x 1046), the website keeps a large copy NEXT TO the normal picture, in its pictures-large folder, named
 * by the sha256 of the normal picture it belongs to. The site shows it only on the card page and in keystone art; every other
 * place keeps the normal picture. Nothing existing is replaced. Used by publishSite for the new pictures of a launch.
 *
 * A large copy is made only when the source file is provably the one the normal picture was made from: its SHA-1 (first 16
 * hex digits) is the one tbld-pool/pictures.txt recorded when the normal picture was converted. Anything else is skipped.
 * Failing to make or send a large copy never stops a launch; the card simply keeps its normal picture on the site.
 */
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import crypto from "node:crypto";
import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
const POOL = path.resolve(HERE, "..");
const FORGE = path.resolve(POOL, "..");
export const NORMAL_MAX = { w: 375, h: 523 };
export const LARGE_QUALITY = 93;

const sha256 = (b) => crypto.createHash("sha256").update(b).digest("hex");
const sha1of16 = (b) => crypto.createHash("sha1").update(b).digest("hex").slice(0, 16);

/** The folders pictures come from: the patch Pictures folder, the "pictures=" folders and the bank's staged pictures. */
export function pictureRoots(sourcesFile = path.join(POOL, "sources.properties")) {
  const p = {};
  if (fs.existsSync(sourcesFile)) for (const l of fs.readFileSync(sourcesFile, "utf8").split(/\r?\n/)) { const i = l.indexOf("="); if (i > 0 && !l.trimStart().startsWith("#")) p[l.slice(0, i).trim()] = l.slice(i + 1).trim(); }
  const roots = [];
  if (p.patches) roots.push(path.join(p.patches, "Pictures"));
  for (const d of (p.pictures ?? "").split(";").map((s) => s.trim()).filter(Boolean)) roots.push(d);
  roots.push(path.join(POOL, "banked", "pictures"));
  return roots;
}

/** pictures.txt: picture file name -> { src, hash } (the source file's recorded fingerprint). */
export function readManifest(file = path.join(POOL, "pictures.txt")) {
  const m = new Map();
  if (fs.existsSync(file)) for (const l of fs.readFileSync(file, "utf8").split(/\r?\n/)) { const [n, src, h] = l.split("\t"); if (n && src && h) m.set(n, { src, hash: h.split("/")[0] }); }
  return m;
}

/** Where a recorded source file lies now: the manifest names "<folder name>/<file>", the folder is one of the roots. */
function findSource(src, roots) {
  const parts = src.split("/"), base = parts[parts.length - 1];
  const tries = [];
  for (const r of roots) { if (parts.length > 1 && path.basename(r) === parts[0]) tries.push(path.join(r, ...parts.slice(1))); tries.push(path.join(r, base)); }
  return tries.filter((t) => fs.existsSync(t));
}

/**
 * Makes the large copies for these new normal pictures (file names "<sha256>.png" as the site stores them, found in picsDir).
 * Returns { made: [{name, sha, file}], skipped: [{name, why}] } with the copies written into outDir as "<sha256>.jpg".
 */
export async function makeLargeCopies({ newPics, picsDir, forgePics = path.join(FORGE, "forge-gui", "res", "tbld", "pics"), manifest = readManifest(), roots = pictureRoots(), outDir, log = () => {} }) {
  const made = [], skipped = [];
  if (!newPics.length) return { made, skipped };
  const sharp = createRequire(path.join(FORGE, "..", "tumbledmtg", "apps", "web", "package.json"))("sharp");
  // which picture file each new normal picture is: the game's pics folder holds the same bytes (the site's are copied from it)
  const want = new Map(newPics.map((f) => [f.replace(/\.png$/i, ""), f]));
  const nameOf = new Map();
  for (const f of fs.readdirSync(forgePics)) { if (!/\.jpg$/i.test(f)) continue; const h = sha256(fs.readFileSync(path.join(forgePics, f))); if (want.has(h)) nameOf.set(h, f); if (nameOf.size === want.size) break; }
  fs.mkdirSync(outDir, { recursive: true });
  for (const [sha] of want) {
    const name = nameOf.get(sha);
    if (!name) { skipped.push({ name: sha.slice(0, 12), why: "not one of the game's card pictures (a token or basic land version, or not converted from a dropped picture)" }); continue; }
    const rec = manifest.get(name);
    if (!rec) { skipped.push({ name, why: "no recorded source picture" }); continue; }
    const file = findSource(rec.src, roots).find((p) => sha1of16(fs.readFileSync(p)) === rec.hash);
    if (!file) { skipped.push({ name, why: "the source picture recorded for it was not found (or is not the same file)" }); continue; }
    try {
      const buf = fs.readFileSync(file), meta = await sharp(buf).metadata();
      if (!meta.width || !meta.height || meta.width * meta.height <= NORMAL_MAX.w * NORMAL_MAX.h) { skipped.push({ name, why: "the dropped picture is not larger than the normal one" }); continue; }
      const out = await sharp(buf).removeAlpha().jpeg({ quality: LARGE_QUALITY, chromaSubsampling: "4:4:4" }).toBuffer();
      const dest = path.join(outDir, sha + ".jpg"); fs.writeFileSync(dest, out);
      made.push({ name, sha, file: dest });
    } catch (e) { skipped.push({ name, why: "could not convert: " + String(e.message ?? e).slice(0, 120) }); }
  }
  for (const s of skipped) log(`  No large copy for ${s.name}: ${s.why}.`);
  return { made, skipped };
}

/** Sends the large copies next to the site's pictures. `send(files)` does the transfer (publishSite passes one that uses ssh and tar). */
export async function sendLargeCopies(made, send, log = () => {}) {
  if (!made.length) return { sent: 0 };
  try { await send(made.map((m) => m.file)); log(`Sent ${made.length} large picture cop${made.length === 1 ? "y" : "ies"}.`); return { sent: made.length }; }
  catch (e) { log(`NOTE: the large picture copies were not sent (${String(e.message ?? e).slice(0, 200)}). The launch is not affected: these cards show their normal picture everywhere until the large copy is sent.`); return { sent: 0, failed: String(e.message ?? e) }; }
}

export const tempDir = () => fs.mkdtempSync(path.join(os.tmpdir(), "tbld-large-"));
