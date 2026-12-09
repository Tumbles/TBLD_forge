/**
 * ADDED / CHANGED / NEW tags against the last major patch (Brett, 2026-12-09). The baseline is tbld-pool/baseline/
 * last-major-patch-cards.json (the old site's card list). Nothing here writes the website except `apply`, through the
 * guarded `patch.mjs meta`.
 *
 *   node tbld-pool/patch/majorpatch.mjs review [out.html]   builds the review page (pictures, pre-ticked, Copy answers)
 *                                                           and the proposals file next to it (card-tags-proposals.json)
 *   node tbld-pool/patch/majorpatch.mjs apply <answers.txt> [proposals.json] [--dry-run]
 *                                                           turns Brett's pasted answers into a tags-only changes file
 *                                                           and runs `patch.mjs meta` on it
 */
import fs from "node:fs";
import path from "node:path";
import { createRequire } from "node:module";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { functionalChange, textWords } from "./tagrules.mjs";

const HERE = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(HERE, "..", "..");
const POOL = path.join(ROOT, "forge-gui", "res", "tbld", "pool", "cards.txt");
const PICS = path.join(ROOT, "forge-gui", "res", "tbld", "pics");
const BASE = path.join(ROOT, "tbld-pool", "baseline", "last-major-patch-cards.json");
const WORK = path.resolve(ROOT, "..");
const key = (n) => n.replace(/^TBLD /, "").toLowerCase().replace(/[^a-z0-9]/g, "");
const unesc = (s) => s.replace(/\\(.)/g, (_, c) => (c === "n" ? "\n" : c));
const TAGS3 = ["ADDED", "CHANGED", "NEW"];
const BASIC = /^(Plains|Island|Swamp|Mountain|Forest|Wastes)\d*$/;

function readPool() {
  const m = new Map(); let cur = null;
  for (const l of fs.readFileSync(POOL, "utf8").replace(/^﻿/, "").split(/\r?\n/)) {
    if (!l.trim() || l.startsWith("#")) continue;
    if (l.startsWith("[") && l.endsWith("]")) { cur = { name: l.slice(1, -1), f: {} }; m.set(cur.name, cur); }
    else if (cur) { const i = l.indexOf("="); cur.f[l.slice(0, i)] = unesc(l.slice(i + 1)); }
  }
  return m;
}
const card = (e) => ({ name: e.name, cost: e.f.cost ?? "", type: e.f.type ?? "", pt: e.f.pt ?? "", text: e.f.text ?? "", tags: (e.f.tags ?? "").split(/\s+/).filter(Boolean) });

const lev = (a, b) => { const d = Array.from({ length: a.length + 1 }, (_, i) => [i, ...Array(b.length).fill(0)]); for (let j = 1; j <= b.length; j++) d[0][j] = j; for (let i = 1; i <= a.length; i++) for (let j = 1; j <= b.length; j++) d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1)); return d[a.length][b.length]; };
const jacc = (a, b) => { const A = new Set(a.split(" ")), B = new Set(b.split(" ")); let n = 0; for (const w of A) if (B.has(w)) n++; return n / (A.size + B.size - n || 1); };

/** The groups, from the pool and the baseline. */
export function compute() {
  const pool = [...readPool().values()].filter((e) => !BASIC.test(e.name)).map(card);
  const base = JSON.parse(fs.readFileSync(BASE, "utf8")).filter((c) => c.side !== "back");
  const bm = new Map(base.map((c) => [key(c.name), c])), pm = new Set(pool.map((c) => key(c.name)));
  const gone = base.filter((c) => !pm.has(key(c.name)));
  const out = { added: [], changed: [], wording: [], renames: [], same: 0, baseCount: base.length, pool };
  const claimed = new Set();
  for (const c of pool) {
    let b = bm.get(key(c.name)), renamed = null;
    if (!b) {
      let best = null; // a rename: the same text and cost under another name, or a name a typo away
      for (const g of gone) {
        if (claimed.has(g.name)) continue;
        const same = textWords(g.text) === textWords(c.text) && g.cost === c.cost, dn = lev(key(c.name), key(g.name));
        const sc = (same ? 0 : 100) + dn; if ((same || dn <= 2) && (!best || sc < best.sc)) best = { sc, g, same, dn };
      }
      if (best) { claimed.add(best.g.name); b = best.g; renamed = { from: best.g.name, to: c.name, why: best.dn <= 2 ? "the name differs by a typo" : "same cost and rules text" }; out.renames.push(renamed); }
      else {
        const cand = gone.filter((g) => !claimed.has(g.name) && g.cost === c.cost).map((g) => ({ g, j: jacc(textWords(g.text), textWords(c.text)) })).filter((x) => x.j >= 0.6).sort((a, z) => z.j - a.j)[0];
        out.added.push({ ...c, maybeFrom: cand ? cand.g.name : null });
        continue;
      }
    }
    const fc = functionalChange({ cost: b.cost, type: b.type, pt: b.pt, text: b.text }, c);
    const entry = { ...c, was: { cost: b.cost, type: b.type, pt: b.pt, text: b.text }, why: fc.why, renamedFrom: renamed?.from ?? null };
    if (fc.changed) out.changed.push({ ...entry, unsure: fc.unsure });
    else if (b.text !== c.text) out.wording.push(entry); // reminder text, punctuation or "creature token" wording only
    else out.same++;
  }
  const flagged = new Set([...out.added, ...out.changed].map((c) => c.name));
  out.stale = pool.filter((c) => !flagged.has(c.name) && c.tags.some((t) => TAGS3.includes(t))).map((c) => c.name);
  return out;
}

// ---- word diff for the page -------------------------------------------------------------------------------------
const esc = (s) => String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
function diffHtml(a, b) {
  const words = (s) => s.replace(/\n?---\n?/g, " ¶ ").split(/\s+/).filter(Boolean);
  const A = words(a), B = words(b), n = A.length, m = B.length, d = Array.from({ length: n + 1 }, () => new Int32Array(m + 1));
  for (let i = n - 1; i >= 0; i--) for (let j = m - 1; j >= 0; j--) d[i][j] = A[i] === B[j] ? d[i + 1][j + 1] + 1 : Math.max(d[i + 1][j], d[i][j + 1]);
  const o = []; let i = 0, j = 0;
  while (i < n && j < m) { if (A[i] === B[j]) { o.push(esc(A[i])); i++; j++; } else if (d[i + 1][j] >= d[i][j + 1]) o.push(`<del>${esc(A[i++])}</del>`); else o.push(`<ins>${esc(B[j++])}</ins>`); }
  while (i < n) o.push(`<del>${esc(A[i++])}</del>`);
  while (j < m) o.push(`<ins>${esc(B[j++])}</ins>`);
  return o.join(" ").replace(/\s?¶\s?/g, " &nbsp;|&nbsp; ");
}

async function thumbs(names) {
  const sharp = createRequire(path.join(WORK, "tumbledmtg", "node_modules", ".pnpm", "sharp@0.35.5_@types+node@22.20.7", "node_modules", "sharp", "package.json"))("sharp");
  const out = new Map();
  for (const n of names) {
    const f = path.join(PICS, `TBLD ${n}.jpg`);
    if (!fs.existsSync(f)) continue;
    out.set(n, "data:image/jpeg;base64," + (await sharp(f).resize({ width: 170 }).jpeg({ quality: 55 }).toBuffer()).toString("base64"));
  }
  return out;
}

async function review(outFile) {
  const r = compute();
  const all = [...r.added, ...r.changed, ...r.wording];
  const th = await thumbs(all.map((c) => c.name));
  const img = (n) => (th.has(n) ? `<img src="${th.get(n)}" alt="">` : `<div class="nopic">no picture</div>`);
  const nowTags = (c) => (c.tags.length ? c.tags.map((t) => t.toLowerCase()).join(" ") : "none");
  const fieldDiffs = (c) => {
    const l = [];
    if (c.why.includes("cost")) l.push(`<div><b>Cost</b> <del>${esc(c.was.cost || "none")}</del> <ins>${esc(c.cost || "none")}</ins></div>`);
    if (c.why.includes("type")) l.push(`<div><b>Type</b> <del>${esc(c.was.type)}</del> <ins>${esc(c.type)}</ins></div>`);
    if (c.why.includes("pt")) l.push(`<div><b>P/T</b> <del>${esc(c.was.pt || "none")}</del> <ins>${esc(c.pt || "none")}</ins></div>`);
    if (c.was.text !== c.text) l.push(`<div class="txt"><b>Text</b> ${diffHtml(c.was.text, c.text)}</div>`);
    return l.join("");
  };
  const rowC = (c, group, checked) => `<label class="row${c.unsure ? " unsure" : ""}"><input type="checkbox" data-g="${group}" data-n="${esc(c.name)}"${checked ? " checked" : ""}>${img(c.name)}<div class="body"><div class="nm">${esc(c.name)}${c.renamedFrom ? ` <span class="ren">(was ${esc(c.renamedFrom)})</span>` : ""}${c.unsure ? ' <span class="flag">check this one</span>' : ""}<span class="now">tags now: ${nowTags(c)}</span></div>${fieldDiffs(c)}</div></label>`;
  const rowA = (c) => `<label class="row"><input type="checkbox" data-g="added" data-n="${esc(c.name)}" checked>${img(c.name)}<div class="body"><div class="nm">${esc(c.name)}${c.maybeFrom ? ` <span class="flag">maybe the old "${esc(c.maybeFrom)}"?</span>` : ""}<span class="now">tags now: ${nowTags(c)}</span></div><div class="txt">${esc((c.cost ? c.cost + " · " : "") + c.type + (c.pt ? " · " + c.pt : ""))}<br>${esc(c.text).replace(/\n/g, "<br>")}</div></div></label>`;
  const unsure = r.changed.filter((c) => c.unsure), sure = r.changed.filter((c) => !c.unsure);
  const html = `<!DOCTYPE html><html><head><meta charset="utf-8"><title>ADDED, CHANGED and NEW tags</title><style>
body{font-family:Segoe UI,Arial,sans-serif;max-width:1100px;margin:20px auto;padding:0 14px 90px;background:#15171c;color:#e6e6e6}
h1{font-size:22px}h2{font-size:18px;border-bottom:1px solid #444;padding-bottom:4px;margin-top:34px}.note{color:#aab;font-size:14px}
.row{display:flex;gap:12px;align-items:flex-start;background:#1f2229;border-radius:8px;padding:8px 10px;margin:6px 0;cursor:pointer}
.row.unsure{border-left:4px solid #ffb84d}.row input{margin-top:6px;width:18px;height:18px;flex:none}
.row img{width:130px;border-radius:6px;flex:none}.nopic{width:130px;height:181px;background:#101216;color:#777;display:flex;align-items:center;justify-content:center;border-radius:6px;flex:none;font-size:13px}
.body{font-size:14px;line-height:1.45;min-width:0}.nm{font-weight:600;font-size:15px}.now{color:#8a93a3;font-weight:400;font-size:12px;margin-left:10px}
.ren{color:#8a93a3;font-weight:400}.flag{background:#5a3d10;color:#ffd37a;border-radius:4px;padding:1px 6px;font-size:12px;margin-left:6px;font-weight:400}
del{background:#5a2330;color:#ffb3c0;text-decoration:line-through}ins{background:#1d4a2c;color:#aef0bf;text-decoration:none}
.txt{margin-top:4px;color:#cfd3da}b{color:#ffd37a}
.bar{position:fixed;left:0;right:0;bottom:0;background:#0d0f13;border-top:1px solid #333;padding:10px 16px;display:flex;gap:14px;align-items:center}
button{font-size:16px;padding:10px 18px;border-radius:6px;border:0;background:#3b82f6;color:#fff;cursor:pointer}
.mini{font-size:13px;padding:4px 10px;background:#2c3340}details{margin:8px 0}summary{cursor:pointer}
.grid{columns:3;font-size:13px;color:#b8b8b8}
</style></head><body>
<h1>ADDED, CHANGED and NEW tags</h1>
<p class="note">Nothing has been changed on the site. I compared today's card list with the old site's card list from before the rebuild (${r.baseCount} cards; the last major patch).
<b>ADDED</b> = not in that list. <b>CHANGED</b> = cost, type, power/toughness or rules text is different (not art, flavor, reminder text or punctuation). <b>NEW</b> = ADDED or CHANGED.
Everything is ticked the way I'd tag it; untick what you disagree with. Orange ones are the calls I'm least sure of. Press <i>Copy answers</i> at the bottom and paste it back to me.</p>
<p class="note">Unchanged: ${r.same} cards. Changed: ${r.changed.length} (${unsure.length} flagged). Added: ${r.added.length}. Renamed cards found: ${r.renames.length}.</p>

<h2>1. Changed, but please check (${unsure.length})</h2>
<p class="note">Only a small wording or typo difference, so they may not count as real changes. Ticked = will be CHANGED.</p>
${unsure.map((c) => rowC(c, "changed", true)).join("\n")}

<h2>2. Changed (${sure.length})</h2>
${sure.map((c) => rowC(c, "changed", true)).join("\n")}

<h2>3. Added (${r.added.length})</h2>
<p class="note">Cards that are not in the old site's list. A few may be renamed old cards; those say "maybe the old ...".</p>
${r.added.map(rowA).join("\n")}

<h2>4. Renamed cards (${r.renames.length}): the same card, so not ADDED</h2>
<p class="note">Found by the same cost and rules text, or a name a typo away. Ticked = treat as the same old card (checked for CHANGED, not ADDED). Unticked = count it as ADDED.</p>
${r.renames.map((x) => `<label class="row"><input type="checkbox" data-g="rename" data-n="${esc(x.to)}" checked><div class="body"><div class="nm">${esc(x.from)} &rarr; ${esc(x.to)} <span class="now">${esc(x.why)}</span></div></div></label>`).join("\n")}

<h2>5. Only reminder text or punctuation changed (${r.wording.length})</h2>
<p class="note">These read differently on the site but play the same. Unticked = not CHANGED. Tick the ones you want counted.</p>
${r.wording.map((c) => rowC(c, "wording", false)).join("\n")}

<h2>6. Old tags that no longer fit (${r.stale.length})</h2>
<label class="row"><input type="checkbox" id="stale" checked><div class="body"><div class="nm">Take ADDED / CHANGED / NEW off these ${r.stale.length} cards</div><div class="txt">They carry one of the three tags now, but they are the same as in the old site's list. Untick to leave their tags as they are.</div></div></label>
<details><summary>Show the cards</summary><div class="grid">${r.stale.map(esc).join("<br>")}</div></details>

<div class="bar"><button id="copy">Copy answers</button><span id="msg" class="note"></span>
<button class="mini" id="all" type="button">Tick all</button><button class="mini" id="none" type="button">Untick all</button></div>
<script>
const $=(s)=>[...document.querySelectorAll(s)];
function answers(){
  const g=(grp,v)=>$('input[data-g="'+grp+'"]').filter(i=>i.checked===v).map(i=>i.dataset.n);
  return [
    'CHANGED unticked (not CHANGED): '+(g('changed',false).join('; ')||'none'),
    'ADDED unticked (not ADDED): '+(g('added',false).join('; ')||'none'),
    'Renames unticked (count as ADDED): '+(g('rename',false).join('; ')||'none'),
    'Reminder-text-only ticked (also CHANGED): '+(g('wording',true).join('; ')||'none'),
    'Remove old tags: '+($('#stale')[0].checked?'yes':'no')].join('\\n');
}
$('#copy')[0].onclick=()=>{const t=answers();navigator.clipboard.writeText(t).then(()=>$('#msg')[0].textContent='Copied. Paste it into the chat.',()=>{prompt('Copy this:',t)})};
$('#all')[0].onclick=()=>$('input[type=checkbox]').forEach(i=>i.checked=true);
$('#none')[0].onclick=()=>$('input[type=checkbox]').forEach(i=>i.checked=false);
</script></body></html>`;
  fs.writeFileSync(outFile, html);
  const tagsNow = Object.fromEntries(r.pool.filter((c) => c.tags.some((t) => TAGS3.includes(t)) || r.added.some((a) => a.name === c.name) || r.changed.some((a) => a.name === c.name) || r.wording.some((a) => a.name === c.name)).map((c) => [c.name, c.tags.filter((t) => TAGS3.includes(t))]));
  fs.writeFileSync(path.join(path.dirname(outFile), "card-tags-proposals.json"), JSON.stringify({ made: new Date().toISOString(), added: r.added.map((c) => c.name), changed: r.changed.map((c) => c.name), unsure: unsure.map((c) => c.name), wording: r.wording.map((c) => c.name), renames: r.renames, stale: r.stale, tagsNow }, null, 1));
  console.log(`review page: ${outFile} (${(fs.statSync(outFile).size / 1e6).toFixed(1)} MB). changed ${r.changed.length} (flagged ${unsure.length}), added ${r.added.length}, reminder-only ${r.wording.length}, renames ${r.renames.length}, stale tags ${r.stale.length}, unchanged ${r.same}`);
}

/** Brett's pasted answers -> {name, add, remove} changes for `patch.mjs meta` (ADDED, CHANGED, NEW only). */
function apply(answersFile, propFile, dry) {
  const prop = JSON.parse(fs.readFileSync(propFile, "utf8")), txt = fs.readFileSync(answersFile, "utf8");
  const list = (label) => { const m = new RegExp("^" + label + "[^:\\n]*:[ \\t]*(.*)$", "mi").exec(txt); const v = (m?.[1] ?? "").trim(); return v === "none" || !v ? [] : v.split(/\s*;\s*/).map((s) => s.trim()).filter(Boolean); };
  const notChanged = new Set(list("CHANGED unticked")), notAdded = new Set(list("ADDED unticked")), notRen = new Set(list("Renames unticked")), alsoChanged = list("Reminder-text-only ticked");
  const removeStale = /Remove old tags:\s*yes/i.test(txt);
  const want = new Map();
  for (const n of prop.changed) if (!notChanged.has(n)) want.set(n, ["CHANGED", "NEW"]);
  for (const n of alsoChanged) want.set(n, ["CHANGED", "NEW"]);
  for (const n of prop.added) if (!notAdded.has(n)) want.set(n, ["ADDED", "NEW"]);
  for (const x of prop.renames) if (notRen.has(x.to)) want.set(x.to, ["ADDED", "NEW"]);
  const changes = [];
  for (const [name, nowList] of Object.entries(prop.tagsNow)) {
    let target = want.get(name);
    if (!target) { if (!removeStale || !prop.stale.includes(name)) continue; target = []; }
    const add = target.filter((t) => !nowList.includes(t) && !(t === "CHANGED" && nowList.includes("ADDED"))), remove = []; // Brett, 2026-12-09: the last major patch date is unknown, so no existing ADDED/CHANGED/NEW tag is removed
    if (add.length || remove.length) changes.push({ name, add, remove });
  }
  const f = path.join(path.dirname(propFile), "card-tags-changes.json");
  fs.writeFileSync(f, JSON.stringify(changes, null, 1));
  console.log(`${changes.length} card(s) to change; changes file: ${f}`);
  const r = spawnSync("node", ["tbld-pool/patch/patch.mjs", "meta", f, ...(dry ? ["--dry-run"] : [])], { cwd: ROOT, stdio: "inherit" });
  process.exit(r.status ?? 1);
}

const [cmd, ...rest] = process.argv.slice(2);
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  if (cmd === "review") await review(rest[0] ?? path.join(WORK, "card-tags-review.html"));
  else if (cmd === "apply") apply(rest[0], rest.find((a, i) => i > 0 && a.endsWith(".json")) ?? path.join(WORK, "card-tags-proposals.json"), rest.includes("--dry-run"));
  else console.log(fs.readFileSync(fileURLToPath(import.meta.url), "utf8").split("*/")[0].replace(/^[/ *]+/gm, "").trim());
}
