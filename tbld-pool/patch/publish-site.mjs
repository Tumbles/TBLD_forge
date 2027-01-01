/**
 * Publishes the current card pool to the live website: new pictures, the card list, the site's card versions, and the
 * game server's copy of the pool. Run as `node tbld-pool/patch/patch.mjs publish` (the review page's Launch does it).
 * Needs the SSH key ~/.ssh/tumbledmtg (deploy@185.249.96.54) and the site's repository next to TBLD_forge.
 */
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import net from "node:net";
import crypto from "node:crypto";
import { spawn, spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));
const FORGE = path.resolve(HERE, "..", "..");
const SITE_REPO = path.resolve(FORGE, "..", "tumbledmtg");
const WEB = path.join(SITE_REPO, "apps", "web");
const HOST = "deploy@185.249.96.54";
const KEY = path.join(os.homedir(), ".ssh", "tumbledmtg");
const SSH = ["-i", KEY, "-o", "IdentitiesOnly=yes", "-o", "BatchMode=yes", "-o", "ConnectTimeout=15"];
const REMOTE = "/opt/tumbledmtg/deploy";
export const LIVE_URL = "https://tumbledmtg.com";

const ssh = (cmd, input) => {
  const r = spawnSync("ssh", [...SSH, HOST, cmd], { encoding: "utf8", maxBuffer: 64e6, windowsHide: true, ...(input === undefined ? {} : { input }) });
  if (r.status !== 0) throw new Error(`ssh failed: ${(r.stderr || r.stdout || "").trim().slice(0, 400)}`);
  return (r.stdout ?? "").trim();
};
const run = (cmd, args, opts = {}) => new Promise((res, rej) => {
  const sh = process.platform === "win32" && cmd === "npx";
  // one command string under a shell: passing args together with shell:true raises Node's DEP0190 warning
  const p = sh ? spawn([cmd, ...args.map((a) => (/\s/.test(a) ? `"${a}"` : a))].join(" "), { windowsHide: true, shell: true, ...opts }) : spawn(cmd, args, { windowsHide: true, ...opts });
  let out = ""; p.stdout?.on("data", (d) => (out += d)); p.stderr?.on("data", (d) => (out += d));
  p.on("error", rej); p.on("close", (c) => (c === 0 ? res(out) : rej(new Error(`${cmd} exited ${c}\n${out.slice(-800)}`))));
});
const freePort = () => new Promise((res) => { const s = net.createServer().listen(0, "127.0.0.1", () => { const p = s.address().port; s.close(() => res(p)); }); });

/** Every picture a card list names, keyed "card name|part" (front, back, each basic version by file, each token). */
export function pictureMap(cardsFile) {
  const cl = Array.isArray(cardsFile) ? cardsFile : cardsFile.cards, m = new Map();
  for (const c of cl) {
    if (c.basicVersions?.length) { for (const v of c.basicVersions) m.set(`${c.name}|${v.pictureFile}`, v.picture); continue; }
    m.set(`${c.name}|front`, c.picture ?? null);
    if (c.backFace) m.set(`${c.name}|back`, c.backFace.picture ?? null);
    for (const t of c.tokens ?? []) m.set(`${c.name}|token ${t.name}`, t.picture ?? null);
  }
  return m;
}

/**
 * The website's server is the master copy of card pictures. Compares the card list about to be published with the
 * one the website has now and returns every card whose picture would change or go, other than the allowed ones
 * (the cards of the patch being launched). Cards that are new, or have left the pool, are not counted.
 */
export function unaskedPictureChanges(liveFile, nextFile, allowed) {
  const live = pictureMap(liveFile), next = pictureMap(nextFile), ok = new Set([...allowed].map((n) => n.toLowerCase()));
  const nextNames = new Set([...next.keys()].map((k) => k.split("|")[0]));
  const out = [];
  for (const [k, pic] of live) {
    const name = k.split("|")[0];
    if (!nextNames.has(name) || ok.has(name.toLowerCase()) || ok.has(k.toLowerCase())) continue; // an allowed entry is a card name, or "Forest|TBLD Forest31.jpg" for one basic land version
    if (!next.has(k)) { if (pic) out.push(`${k.replace("|", ": ")} would lose its picture`); continue; }
    if (next.get(k) !== pic) out.push(`${k.replace("|", ": ")} would change picture`);
  }
  return out;
}

const stable = (v) => Array.isArray(v) ? "[" + v.map(stable).join(",") + "]"
  : v && typeof v === "object" ? "{" + Object.keys(v).filter((k) => v[k] !== undefined).sort().map((k) => JSON.stringify(k) + ":" + stable(v[k])).join(",") + "}"
  : JSON.stringify(v ?? null);
/** Everything the website shows about a card except its pictures (checked by unaskedPictureChanges) and its online status
 *  (which follows the game scripts in the repository, not any file of Brett's). */
const textOf = (c) => {
  const { status, picture, pictureFile, basicVersions, backFace, tokens, ...rest } = c;
  const face = (f) => f && { ...f, picture: undefined, pictureFile: undefined };
  return { ...rest, backFace: face(backFace), tokens: (tokens ?? []).map(face) };
};

/**
 * The website's card list is the master copy (Brett, 2026-12-09: no file on his PC may change the website unless he handed
 * it over through the card patch). Compares the list about to be published with the website's and returns every change to a
 * card outside `allowed` (the patch's card names, and "Forest|TBLD Forest31.jpg" for one basic land picture): a card
 * added or removed, any change to its name, cost, type, P/T, text, rarity, colours, tags, faces or tokens, or its picture.
 */
export function unaskedChanges(liveFile, nextFile, allowed) {
  const list = (f) => (Array.isArray(f) ? f : f.cards);
  const live = new Map(list(liveFile).map((c) => [c.name.toLowerCase(), c])), next = new Map(list(nextFile).map((c) => [c.name.toLowerCase(), c]));
  const ok = new Set([...allowed].map((n) => n.toLowerCase().split("|")[0]));
  const out = [];
  for (const [k, c] of next) if (!live.has(k) && !ok.has(k)) out.push(`${c.name} would be added`);
  for (const [k, c] of live) {
    if (ok.has(k)) continue;
    const n = next.get(k);
    if (!n) { out.push(`${c.name} would be removed`); continue; }
    const a = textOf(c), b = textOf(n);
    const fields = [...new Set([...Object.keys(a), ...Object.keys(b)])].filter((f) => stable(a[f]) !== stable(b[f]));
    const show = (v) => (typeof v === "string" ? v : stable(v)).replace(/\n/g, " / ").slice(0, 70);
    if (fields.length) out.push(`${c.name}: ${fields.map((f) => `${f} "${show(a[f])}" would become "${show(b[f])}"`).join("; ")}`);
  }
  // pictures: only the patch's cards (or the one basic land version named) may change or lose a picture
  return [...out, ...unaskedPictureChanges(liveFile, nextFile, allowed)];
}

/** The card list the website shows now (read from its server). */
export function fetchLiveCards() {
  if (!fs.existsSync(KEY)) throw new Error(`SSH key not found at ${KEY}`);
  return JSON.parse(ssh(`cat ${REMOTE}/data/cards.json`));
}

/** Off until the game re-reads tokens.txt on its own (restart-policy.json); then only a launch of token art alone (and tags) may skip the restart. */
export function skipsRestart({ artOnly, changedRes, policy } = {}) {
  try { policy ??= JSON.parse(fs.readFileSync(path.join(HERE, "restart-policy.json"), "utf8")); } catch { return false; }
  if (!policy.skipRestartForTokenArtOnly || !artOnly || !changedRes) return false;
  // what the server's checkout really changed under forge-gui/res must be the token list (and the card list, for tags) and nothing else
  return changedRes.every((f) => f === "forge-gui/res/tbld/pool/tokens.txt" || f === "forge-gui/res/tbld/pool/cards.txt" || (f.startsWith("forge-gui/res/tbld/pics/") && !f.slice(24).includes("/")));
}

const sha = (buf) => crypto.createHash("sha256").update(buf).digest("hex");

/**
 * Asks the live game for what the launch changed: the token list on its disk must be the one just launched, and the game's own
 * /pics/ answer for each picture of the patch must be the launched file, byte for byte. A picture it has not seen yet is looked
 * for again after 5 s (TbldPictures.MISS_MILLIS), so a mismatch is retried for about 30 s. The pictures are fetched inside the
 * website's container from the game's port, where players' browsers keep a picture for an hour (max-age=3600): that is the
 * browsers', the answer here is never cached. Returns {ok, what, why}. `io` is for tests.
 */
export async function gameHasChange({ pictureFiles = [] } = {}, log = () => {}, io = {}) {
  const run = io.ssh ?? ssh, wait = io.wait ?? ((ms) => new Promise((r) => setTimeout(r, ms))), tries = io.tries ?? 6;
  const picDir = path.join(FORGE, "forge-gui", "res", "tbld", "pics"), want = {};
  const tok = path.join(FORGE, "forge-gui", "res", "tbld", "pool", "tokens.txt");
  if (!fs.existsSync(tok)) return { ok: false, why: "the token list is not in this checkout" };
  // the committed bytes: this PC's working copy may have Windows line endings, the server's has not
  const blob = spawnSync("git", ["show", "HEAD:forge-gui/res/tbld/pool/tokens.txt"], { cwd: FORGE, maxBuffer: 1 << 28, windowsHide: true });
  const tokSha = io.tokSha ?? (blob.status === 0 ? sha(blob.stdout) : null);
  if (!tokSha) return { ok: false, why: "could not read the committed token list" };
  for (const f of pictureFiles) {
    const fp = path.join(picDir, f);
    if (!fs.existsSync(fp)) return { ok: false, why: "the launched picture " + f + " is not in this checkout" };
    want[f] = sha(fs.readFileSync(fp));
  }
  const fetchJs = "const c=require('crypto');const fs=JSON.parse(process.argv[1]);(async()=>{const o={};for(const f of fs){try{const r=await fetch('http://game:8091/pics/'+encodeURIComponent(f).replace(/%20/g,'%20'));o[f]=r.ok?c.createHash('sha256').update(Buffer.from(await r.arrayBuffer())).digest('hex'):'HTTP '+r.status}catch(e){o[f]='down'}}console.log(JSON.stringify(o))})()";
  let why = "";
  for (let i = 0; i < tries; i++) {
    why = "";
    try {
      const remote = run("sha256sum /opt/tbld-forge/forge-gui/res/tbld/pool/tokens.txt").split(/\s+/)[0];
      if (remote !== tokSha) why = "the game server's token list is not the launched one";
      const names = Object.keys(want);
      if (!why && names.length) {
        const got = JSON.parse(run("docker exec deploy-web-1 node -e " + JSON.stringify(fetchJs) + " " + JSON.stringify(JSON.stringify(names))).split(/\r?\n/).pop());
        const bad = names.filter((f) => got[f] !== want[f]);
        if (bad.length) why = "the live game does not serve " + bad.slice(0, 3).join(", ") + " as launched (" + got[bad[0]] + ")";
      }
    } catch (e) { why = "could not ask the live game: " + e.message.slice(0, 120); }
    if (!why) return { ok: true, what: `Its token list matches${Object.keys(want).length ? ` and it serves ${Object.keys(want).length} launched picture(s) unchanged` : ""}.` };
    if (i < tries - 1) await wait(5500);
  }
  return { ok: false, why };
}

/** Brings the live website up to date. Calls log(line) as it goes; throws if it could not.
 *  allow: the names of the cards this publish may change (the launched patch's cards, both names of a renamed card, and
 *  "Forest|TBLD Forest31.jpg" for one basic land picture). Any other change to the website's card list stops the publish
 *  before anything is sent, and the database import refuses it again on its own. */
export async function publishSite(log = () => {}, { renames = {}, allow = [], restart = true, artOnly = false, pictureFiles = [] } = {}) {
  if (!fs.existsSync(KEY)) throw new Error(`SSH key not found at ${KEY}`);
  const cardsJson = path.join(SITE_REPO, "data", "cards.json");
  const picsDir = path.join(WEB, "pictures");
  if (!fs.existsSync(cardsJson)) throw new Error("data/cards.json is missing; the card list export has not run");

  log("Connecting to the website's server...");
  ssh("test -d " + REMOTE);

  log("Checking that only the patch's cards change (text, pictures, added, removed)...");
  const allowed = [...allow, ...Object.keys(renames), ...Object.values(renames)];
  const unasked = unaskedChanges(fetchLiveCards(), JSON.parse(fs.readFileSync(cardsJson, "utf8")), allowed);
  if (unasked.length) throw new Error(`STOPPED, nothing was sent: ${unasked.length} change(s) to cards not in this patch: ${unasked.slice(0, 12).join("; ")}${unasked.length > 12 ? "; ..." : ""}`);

  log("Updating the website's card versions...");
  const pw = ssh(`grep ^POSTGRES_PASSWORD= ${REMOTE}/.env | cut -d= -f2-`);
  if (!pw) throw new Error("could not read the database password on the server");
  const port = await freePort();
  const tunnel = spawn("ssh", [...SSH, "-N", "-L", `${port}:localhost:5432`, HOST], { windowsHide: true, stdio: "ignore" });
  try {
    await new Promise((r) => setTimeout(r, 3000));
    const rf = path.join(os.tmpdir(), `tbld-renames-${Date.now()}.json`); fs.writeFileSync(rf, JSON.stringify(renames));
    const af = path.join(os.tmpdir(), `tbld-allow-${Date.now()}.txt`); fs.writeFileSync(af, allowed.map((n) => n.split("|")[0]).join("\n"));
    const out = await run("npx", ["tsx", "--env-file-if-exists=.env", "scripts/import-cards.ts", "--cards", cardsJson, "--allow", af, ...(Object.keys(renames).length ? ["--renames", rf] : []), "--pictures", path.join(FORGE, "forge-gui", "res", "tbld", "pics")], {
      cwd: WEB, env: { ...process.env, DATABASE_URL: `postgres://tumbledmtg:${encodeURIComponent(pw)}@localhost:${port}/tumbledmtg`, PICTURES_DIR: picsDir },
    });
    log(out.trim().split(/\r?\n/).pop());
  } finally { tunnel.kill(); }

  // Pictures go up after the import: the import is what copies pictures that are new in this launch into picsDir.
  const have = new Set(ssh(`ls ${REMOTE}/pictures`).split(/\r?\n/).filter(Boolean));
  const missing = fs.readdirSync(picsDir).filter((f) => !have.has(f));
  if (missing.length) {
    log(`Sending ${missing.length} new picture(s)...`);
    const list = path.join(os.tmpdir(), `tbld-pics-${Date.now()}.txt`);
    fs.writeFileSync(list, missing.join("\n"));
    try {
      await new Promise((res, rej) => {
        const tar = spawn("tar", ["-C", picsDir, "-cf", "-", "-T", list], { windowsHide: true, cwd: os.tmpdir() });
        const rem = spawn("ssh", [...SSH, HOST, `tar -C ${REMOTE}/pictures -xf -`], { windowsHide: true });
        let err = ""; rem.stderr.on("data", (d) => (err += d)); tar.stderr.on("data", (d) => (err += d));
        tar.stdout.pipe(rem.stdin); tar.on("error", rej);
        rem.on("close", (c) => (c === 0 ? res() : rej(new Error("picture upload failed: " + err.slice(0, 300)))));
      });
    } finally { fs.rmSync(list, { force: true }); }
  }

  // Large copies of this launch's new pictures, next to (never instead of) the normal ones; a failure here never stops the launch
  if (missing.length) {
    const tmp = path.join(os.tmpdir(), `tbld-large-${Date.now()}`);
    try {
      const { makeLargeCopies, sendLargeCopies } = await import("./large-copies.mjs");
      const { made } = await makeLargeCopies({ newPics: missing, picsDir, outDir: tmp, log });
      await sendLargeCopies(made, (files) => new Promise((res, rej) => {
        const list = path.join(tmp, "list.txt"); fs.writeFileSync(list, files.map((f) => path.basename(f)).join("\n"));
        const tar = spawn("tar", ["-C", tmp, "-cf", "-", "-T", list], { windowsHide: true });
        const rem = spawn("ssh", [...SSH, HOST, `mkdir -p ${REMOTE}/pictures-large && tar -C ${REMOTE}/pictures-large -xf -`], { windowsHide: true });
        let err = ""; rem.stderr.on("data", (d) => (err += d)); tar.stderr.on("data", (d) => (err += d));
        tar.stdout.pipe(rem.stdin); tar.on("error", rej); rem.on("error", rej);
        rem.on("close", (c) => (c === 0 ? res() : rej(new Error("upload failed: " + err.slice(0, 300)))));
      }), log);
    } catch (e) { log(`NOTE: no large picture copies this time (${String(e.message ?? e).slice(0, 200)}). The launch is not affected.`); }
    finally { fs.rmSync(tmp, { recursive: true, force: true }); }
  }

  log("Sending the card list...");
  ssh(`cp -n ${REMOTE}/data/cards.json ${REMOTE}/data/cards.json.bak-$(date +%Y%m%d) || true`);
  const r = spawnSync("scp", [...SSH, cardsJson, `${HOST}:${REMOTE}/data/cards.json.new`], { encoding: "utf8", windowsHide: true });
  if (r.status !== 0) throw new Error("card list upload failed: " + (r.stderr ?? "").slice(0, 300));
  ssh(`mv ${REMOTE}/data/cards.json.new ${REMOTE}/data/cards.json`);

  const cards = JSON.parse(fs.readFileSync(cardsJson, "utf8")), cl = Array.isArray(cards) ? cards : cards.cards;
  const wantHashes = new Set(cl.flatMap((c) => [c.picture, c.backFace?.picture, ...(c.basicVersions ?? []).map((v) => v.picture), ...(c.tokens ?? []).map((t) => t.picture)]).filter(Boolean));
  const onServer = new Set(ssh(`ls ${REMOTE}/pictures`).split(/\r?\n/).filter(Boolean));
  const gone = [...wantHashes].filter((h) => !onServer.has(h + ".png"));
  if (gone.length) throw new Error(`${gone.length} picture(s) in the card list are not on the server: ${gone.slice(0, 5).join(", ")}`);

  log("Updating the game server's card pool...");
  // tokens.txt is replaced in one step (temp file + rename) and after every picture, because a running game may read it (pull-pool.sh)
  let changedRes = null;
  try {
    const out = ssh("bash -s -- /opt/tbld-forge forge-gui/res/tbld/pool/tokens.txt", fs.readFileSync(path.join(HERE, "pull-pool.sh"), "utf8").replace(/\r/g, ""));
    changedRes = out.split(/\r?\n/).filter((l) => l.startsWith("changed-res: ")).map((l) => l.slice(13));
    if (!/pulled|up to date/.test(out)) throw new Error(out.split(/\r?\n/).pop());
  } catch (e) { changedRes = null; log("The game server's pool was not updated: " + e.message); }
  let fellBack = false;
  if (restart && skipsRestart({ artOnly, changedRes })) {
    // the game re-reads tokens.txt and looks again for a missing picture (TbldPictures); it must show it has the change before the launch is done
    const proof = await gameHasChange({ pictureFiles }, log);
    if (proof.ok) { log("Pictures and token art only: the live game has the change, so it is not restarted. " + proof.what); restart = false; }
    else { log("Could not confirm that the live game has the change (" + proof.why + "), so it is restarted the normal way."); fellBack = true; }
  }
  if (restart && !(await restartGame(log)) && fellBack) throw new Error("NOT COMPLETE: the website is updated, but the live game could not be restarted (games are still running) and does not show the change yet. Run publish again when no game is running."); // a tags-only publish needs no restart: tags don't affect play
  return missing.length;
}

/** The website pauses new games while this file exists (apps/web/src/lib/maintenance.ts). `until` ends it on its own if it is never lifted. */
const PAUSE_FILE = REMOTE + "/data/maintenance.json";
const pauseGames = (minutes = 15) => ssh(`printf '%s' '{"until":'$(( ($(date +%s) + ${minutes * 60}) * 1000 ))'}' > ${PAUSE_FILE}`);
let launchPause = false; // a whole launch holds the pause; restartGame then leaves it to the launch
/** Pauses new games for a whole launch (banner on the Play Online page); lifted on exit, even if the launch stops early. */
export function holdPauseForLaunch(log = () => {}) {
  if (!fs.existsSync(KEY)) return;
  try {
    pauseGames(90); launchPause = true;
    log("New games are paused on the website for the whole launch (banner on).");
    process.on("exit", () => { const bad = resumeGames(); console.log(bad ? "WARNING: could not lift the pause (it ends by itself within 90 minutes): " + bad : "New games allowed again."); });
  } catch (e) { log("Could not pause new games on the website: " + e.message); }
}
const resumeGames = () => { try { ssh(`rm -f ${PAUSE_FILE}`); } catch (e) { return e.message; } };

/**
 * Restarts the online game server so it loads the new pool. From the moment this starts waiting, the website lets no new
 * game start (queues, custom games, league, tournaments) and the play page shows a card update banner; both end once the
 * game server is back. Waits (up to 3 minutes) until no match is in progress.
 */
export async function restartGame(log = () => {}) {
  const health = "docker exec deploy-web-1 node -e " + JSON.stringify('fetch("http://game:8091/internal/health",{headers:{authorization:"Bearer "+process.env.GAME_SERVER_SECRET}}).then(async r=>console.log(await r.text())).catch(()=>console.log("down"))');
  log("Pausing new games on the website (card update banner on)...");
  if (!launchPause) pauseGames();
  try {
    for (let i = 0; i < 18; i++) {
      const h = ssh(health);
      const m = /"matches":(\d+)/.exec(h);
      if (m ? m[1] === "0" : /down/.test(h)) { // the regex once lacked its backslash, so it never matched and games in progress were ended
        log("Restarting the game server so it uses the new cards...");
        ssh("cd /opt/tumbledmtg/deploy && docker compose restart game");
        for (let j = 0; j < 48; j++) { // back when it answers its health check (startup loads every card: a minute or two)
          await new Promise((r) => setTimeout(r, 5000));
          if (/"matches":\d+/.test(ssh(health))) break;
        }
        return true;
      }
      if (i === 0) log("Waiting for " + m[1] + " game(s) in progress to end before restarting the game server...");
      await new Promise((r) => setTimeout(r, 10000));
    }
    log("The game server was NOT restarted: games are still in progress. It loads the new cards at its next restart.");
    return false;
  } finally {
    if (!launchPause) {
      const bad = resumeGames();
      log(bad ? "WARNING: could not lift the pause (it ends by itself within 15 minutes): " + bad : "New games allowed again.");
    }
  }
}

/** Fetches the website's card list and returns what is missing or still listed. */
export async function checkLive(added, removed) {
  const j = await (await fetch(LIVE_URL + "/cards.json", { signal: AbortSignal.timeout(30000) })).json();
  const names = new Set(j.cards.map((c) => c.name.toLowerCase()));
  // A new basic land picture ("Wastes4", "Swamp37") is a version of its basic land card, not a card of its own: it shows when
  // that card lists the picture file.
  const files = new Set(j.cards.flatMap((c) => (c.basicVersions ?? []).map((v) => (c.name + "|" + v.pictureFile).toLowerCase())));
  const shown = (n) => {
    const m = /^(Plains|Island|Swamp|Mountain|Forest|Wastes)(\d*)$/i.exec(n);
    if (!m) return names.has(n.toLowerCase());
    const base = m[1][0].toUpperCase() + m[1].slice(1).toLowerCase();
    return files.has((base + "|TBLD " + n + ".jpg").toLowerCase()) || files.has((base + "|TBLD " + n + ".png").toLowerCase());
  };
  return [...added.filter((n) => !shown(n)).map((n) => n + " is missing"), ...removed.filter((n) => shown(n)).map((n) => n + " is still listed")];
}
