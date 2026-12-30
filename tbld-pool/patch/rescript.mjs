/**
 * Launch's scripting step: rewrites the game scripts of the cards a launch changed, through the Claude Code signed in on
 * this PC (Brett's plan, no API bill). Claude edits the scripts in forge-gui/res/cardsfolder/tbld/ (and the tests that
 * play those cards) and runs the pool check; the caller runs the check again and reports what is still wrong.
 */
import fs from "node:fs";
import { spawn } from "node:child_process";
import { findClaude, cliSignedIn } from "./transcribe.mjs";

const MODEL = process.env.TBLD_SCRIPT_MODEL || "opus";

const prompt = (items) => `You are updating TBLD card scripts after a card patch. Brett changed these cards' text, type, cost or P/T on their pictures, and the card pool (forge-gui/res/tbld/pool/cards.txt and tokens.txt) already has the new data. The pool check reports these scripts as out of date:

${items.map((l) => "- " + l).join("\n")}

Read CLAUDE.md (sections "Card pool" and "Decisions") and tbld-pool/VERIFYING.md first. Then, for each card:
1. Run \`java tbld-pool/TbldPool.java show "<name>"\` to see the pool entry, the script's differences and any official reference script.
2. Rewrite forge-gui/res/cardsfolder/tbld/tbld_<name>.txt so Name, ManaCost, Types, PT and Oracle match the pool exactly, and so its abilities do what the new text says. Brett's Oracle text is used word for word. A split, aftermath or fuse card is named like "Render_Dust" in the pool and its script has both halves (see tbld_consign_oblivion.txt and tbld_render_dust.txt: AlternateMode:Split, K:Aftermath on the second half; an adventure card is AlternateMode:Adventure, see tbld_hypnotic_sprite.txt); the pool's cost, type and text are "A // B" and the text has a --- line between the halves. Look at similar TBLD scripts (grep the tbld folder) and the official reference scripts in tbld-pool/reference/cardsfolder for the ability syntax.
2b. A line saying "NEW CARD, no game script exists yet" means the card has no script file at all: create forge-gui/res/cardsfolder/tbld/tbld_<name>.txt (start from the official reference script that show prints when there is one, else a similar TBLD script), and add an in-game test that plays every ability and asserts what the text says (copy the style of the newest forge-gui-desktop/src/test/java/forge/tbld/TbldDeckCards*Test.java; register the name in its VERIFIED list and in tbld-pool/verified.txt), then run java tbld-pool/TbldPool.java edition. java tbld-pool/TbldPool.java verify must then list the card as implemented, not placeholder. A card must never be left without a script.
3. If the check says a script is "not in the pool" (the card was removed or renamed), delete that script file, remove the card from tbld-pool/verified.txt, from the VERIFIED list and the test method of the test class that plays it (grep forge-gui-desktop/src/test/java/forge/tbld for its name) and from any test deck that uses it, then run \`java tbld-pool/TbldPool.java edition\`.
4. If a test in forge-gui-desktop/src/test/java/forge/tbld plays a card whose text changed, update that test so it checks the new text.
Finally run \`java tbld-pool/TbldPool.java check\` and fix every problem it reports for these cards. Do not change any other card, the card XML, pictures, corrections.txt or anything under tbld-pool/patch. Do not commit. If a card truly can't be scripted with this engine, leave its script alone and say why in one line starting "CAN'T SCRIPT <name>:". End with one line per card: "<name>: done" or "<name>: CAN'T SCRIPT (reason)".`;

// small groups: an interrupted run then costs less, and a group fits well inside the time limit
const CHUNK = 4;
const TIMEOUT_MIN = 30;

const runClaude = (claude, root, items, log) => new Promise((resolve) => {
  // for testing what happens at the usage limit, without using any of it up
  if (process.env.TBLD_SIMULATE_LIMIT) return resolve(process.env.TBLD_SIMULATE_LIMIT === "over" ? { code: 0, out: "(simulated: usage is back)" } : { code: 1, out: "Claude AI usage limit reached (simulated)" });
  const child = spawn(claude, ["-p", prompt(items), "--model", MODEL, "--permission-mode", "acceptEdits",
    "--allowedTools", "Read,Edit,Write,Glob,Grep,Bash(java tbld-pool/TbldPool.java:*),Bash(git rm:*),Bash(git diff:*),Bash(git status:*)",
    "--no-session-persistence"], { cwd: root, windowsHide: true });
  let out = "", timedOut = false;
  child.stdout.on("data", (d) => { out += d; }); child.stderr.on("data", (d) => { out += d; });
  const t0 = Date.now();
  const beat = setInterval(() => log("  ...still waiting on Claude to write scripts (" + Math.round((Date.now() - t0) / 60000) + " min in this group)"), 60000);
  const kill = setTimeout(() => { timedOut = true; log("  Claude took over " + TIMEOUT_MIN + " minutes on this group; stopping it. These cards are tried again later."); child.kill(); }, TIMEOUT_MIN * 60e3);
  child.on("close", (code) => { clearInterval(beat); clearTimeout(kill); resolve({ code, out: out.trim(), timedOut }); });
  child.on("error", (e) => { clearInterval(beat); clearTimeout(kill); resolve({ code: 1, out: "Could not start Claude: " + e.message }); });
});

/** Returns { ran, output, limit, unfinished, why }. unfinished: the items of every group Claude did not finish (usage limit,
 *  time limit, or it failed), and of the groups not tried after a limit. ran is false when Claude Code isn't installed or
 *  signed in. Cards go to Claude in small groups so progress shows and little is lost. */
export async function rescript(root, items, logFile, log = () => {}) {
  const claude = findClaude();
  if (!process.env.TBLD_SIMULATE_LIMIT && (!claude || !cliSignedIn())) return { ran: false, limit: false, unfinished: items.slice(), why: "Claude Code is not signed in", output: "Claude Code is not signed in on this PC, so the scripts were not rewritten." };
  const groups = [];
  for (let i = 0; i < items.length; i += CHUNK) groups.push(items.slice(i, i + CHUNK));
  let output = "", limit = false, why = "";
  const unfinished = [];
  for (let g = 0; g < groups.length; g++) {
    if (limit) { unfinished.push(...groups[g]); continue; }
    log("Waiting on: Claude writing card scripts, group " + (g + 1) + " of " + groups.length + " (" + groups[g].map((x) => x.split(": ")[0]).join(", ").slice(0, 200) + ")");
    const r = await runClaude(claude, root, groups[g], log);
    output += r.out + "\n";
    if (logFile) fs.writeFileSync(logFile, output);
    if (r.code === 0 && !r.timedOut) continue;
    unfinished.push(...groups[g]);
    limit = !r.timedOut && /limit|credit balance/i.test(r.out);
    why = limit ? "the Claude usage limit was reached" : r.timedOut ? "script writing took too long" : "script writing stopped with an error";
  }
  return { ran: true, output, limit, unfinished, why };
}
