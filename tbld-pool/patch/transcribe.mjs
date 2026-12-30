/**
 * Reads card pictures into card text through the Claude API, so the card patch app needs no Claude chat.
 * Writes <picture>.json in the shape TRANSCRIBE.md describes; "stage" then compares it with the pool.
 *
 * The API key is never part of the repo: it comes from ANTHROPIC_API_KEY or from the file
 * %APPDATA%\TumbledMTG\anthropic-key.txt (written by the review page's key form, see saveKey).
 * Plain fetch, no npm packages, so the app runs from a fresh clone with Node alone.
 */
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { spawn, spawnSync } from "node:child_process";

const HERE = path.dirname(fileURLToPath(import.meta.url));
export const MODEL = process.env.TBLD_MODEL || "claude-opus-5-5";
const BASE = (process.env.ANTHROPIC_BASE_URL || "https://api.anthropic.com").replace(/\/$/, "");
const KEY_FILE = process.env.TBLD_KEY_FILE || path.join(process.env.APPDATA || path.join(os.homedir(), ".config"), "TumbledMTG", "anthropic-key.txt");

/** Claude Code on this PC, signed in with Brett's plan: reading pictures through it uses his subscription, not API credit. */
export function findClaude() {
  const home = os.homedir();
  for (const c of [process.env.CLAUDE_BIN, path.join(home, ".local", "bin", "claude.exe"), path.join(home, ".local", "bin", "claude"), path.join(process.env.APPDATA || "", "npm", "claude.cmd")]) if (c && fs.existsSync(c)) return c;
  const r = spawnSync(process.platform === "win32" ? "where" : "which", ["claude"], { encoding: "utf8", windowsHide: true });
  return r.status === 0 ? r.stdout.split(/\r?\n/)[0].trim() || null : null;
}
/** True when Claude Code is installed and signed in to a Claude plan (checked once a minute at most). */
let signed = { at: 0, v: false };
export function cliSignedIn() {
  const c = findClaude();
  if (!c) return false;
  if (Date.now() - signed.at < 30e3) return signed.v;
  const r = spawnSync(c, ["auth", "status"], { encoding: "utf8", windowsHide: true, timeout: 20e3 });
  let v = false; try { v = !!JSON.parse(r.stdout).loggedIn; } catch {}
  signed = { at: Date.now(), v };
  return v;
}
/** Opens the browser sign-in of Claude Code (started by a click on the review page). */
export function startSignIn() { const c = findClaude(); if (!c) throw new Error("Claude Code is not installed on this PC"); spawn(c, ["auth", "login"], { detached: true, stdio: "ignore", windowsHide: true }).unref(); signed.at = 0; }
/** The reader in use: the subscription through Claude Code when it is installed, else an API key. */
export function backend() { return process.env.TBLD_BACKEND === "api" ? (loadKey() ? "api" : null) : cliSignedIn() ? "cli" : loadKey() ? "api" : null; }

/** Enlarged crops of the title bar and the rules box (Windows PowerShell + System.Drawing); [] when they can't be made. */
export function makeCrops(file) {
  if (process.platform !== "win32") return [];
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "tbld-crops-"));
  const r = spawnSync("powershell.exe", ["-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", path.join(HERE, "crops.ps1"), file, out], { encoding: "utf8", windowsHide: true, timeout: 60e3 });
  const files = ["title.png", "rules.png"].map((f) => path.join(out, f)).filter((f) => fs.existsSync(f));
  return r.status === 0 ? files : [];
}
const CROP_NOTE = "The next pictures are enlarged crops of the same card: the title bar with the mana cost, then the type line and rules box. Read every mana, tap, untap and energy symbol from these crops, by the symbol sheet's colours, not from the small full picture.";

function viaCli(file) {
  if (process.env.TBLD_SIMULATE_LIMIT) throw new Error("the Claude plan's usage limit is reached; try again later");
  const crops = makeCrops(file);
  const out = spawnSync(findClaude(), ["-p", "--model", process.env.TBLD_CLI_MODEL || "sonnet", "--tools", "Read", "--allowedTools", "Read", "--add-dir", path.dirname(file), ...crops.flatMap((c) => ["--add-dir", path.dirname(c)]),
    "--no-session-persistence", "--output-format", "json", "--json-schema", JSON.stringify(SCHEMA), "--append-system-prompt", instructions()],
    { input: `Read the card picture at ${file} with the Read tool.` + (crops.length ? ` ${CROP_NOTE} Read each of these with the Read tool too: ${crops.join(", ")}.` : "") + " Then transcribe the card.", encoding: "utf8", maxBuffer: 1 << 26, windowsHide: true, timeout: 5 * 60e3, cwd: path.dirname(file) });
  if (out.error) throw new Error("Claude Code did not run (" + out.error.message + ")");
  let j; try { j = JSON.parse(out.stdout); } catch { throw new Error("Claude Code gave no answer" + (out.stderr ? ": " + out.stderr.trim().slice(0, 200) : "")); }
  if (j.is_error) throw new Error(/limit|usage/i.test(j.result ?? "") ? "the Claude plan's usage limit is reached; try again later" : /log ?in|auth/i.test(j.result ?? "") ? "Claude Code is not signed in" : String(j.result).slice(0, 200));
  if (j.structured_output) return j.structured_output;
  try { return JSON.parse(String(j.result).replace(/^```(?:json)?\s*|```\s*$/g, "")); } catch { throw new Error("Claude's answer was not readable as JSON"); }
}

export function loadKey() {
  if (process.env.ANTHROPIC_API_KEY?.trim()) return process.env.ANTHROPIC_API_KEY.trim();
  try { return fs.readFileSync(KEY_FILE, "utf8").trim() || null; } catch { return null; }
}

/** Checks the key against the API, then stores it. Throws an error with a plain message when it is no good. */
export async function saveKey(key) {
  key = String(key ?? "").trim();
  if (!/^sk-ant-[\w-]{20,}$/.test(key)) throw new Error("That does not look like an Anthropic API key (it starts with sk-ant-).");
  let r;
  try { r = await fetch(`${BASE}/v1/models?limit=1`, { headers: { "x-api-key": key, "anthropic-version": "2023-06-01" } }); }
  catch (e) { throw new Error(`Could not reach Anthropic to check the key (${e.cause?.code ?? e.message}). Check the internet connection.`); }
  if (r.status === 401 || r.status === 403) throw new Error("Anthropic says this key is not valid. Copy it again from the Console.");
  fs.mkdirSync(path.dirname(KEY_FILE), { recursive: true });
  fs.writeFileSync(KEY_FILE, key + "\n", { mode: 0o600 });
}

const SCHEMA = {
  type: "object",
  additionalProperties: false,
  required: ["kind", "layout", "faces", "name", "cost", "type", "pt", "text", "color", "flavor", "tab", "confidence", "notes"],
  properties: {
    kind: { type: "string", enum: ["card", "multiface", "token", "emblem", "unreadable"] },
    layout: { type: "string", enum: ["", "split", "aftermath", "fuse", "adventure", "double-faced"] },
    faces: { type: "array", items: { type: "object", additionalProperties: false, required: ["name", "cost", "type", "pt", "text"],
      properties: { name: { type: "string" }, cost: { type: "string" }, type: { type: "string" }, pt: { type: "string" }, text: { type: "string" } } } },
    name: { type: "string" }, cost: { type: "string" }, type: { type: "string" }, pt: { type: "string" },
    text: { type: "string" }, color: { type: "string" }, flavor: { type: "string" },
    tab: { type: "object", additionalProperties: false, required: ["cost", "type", "text"], properties: { cost: { type: "string" }, type: { type: "string" }, text: { type: "string" } } },
    confidence: { type: "string", enum: ["high", "medium", "low"] }, notes: { type: "string" },
  },
};

/** TRANSCRIBE.md is the one source of the rules; only its lines addressed to a chat agent are replaced. */
function instructions() {
  const md = fs.readFileSync(path.join(HERE, "TRANSCRIBE.md"), "utf8");
  const rules = md.slice(md.indexOf("## Fields"));
  return "You read one picture of a Magic card from a custom card set and report its printed text as JSON.\n"
    + "Reply with the single JSON object only (fields: kind, layout, faces, name, cost, type, pt, text, color, flavor, tab, confidence, notes). Do not compare with other cards, look anything up, or correct the wording.\n"
    + "For kind \"card\", layout is \"\" and faces is []. For kind \"multiface\" give layout and faces (see below); the top-level name, cost, type, pt and text may stay empty. For kind \"token\" and \"emblem\" give name, type, pt, text and color (see below). For kind \"unreadable\" only kind and notes matter. color is \"\" for everything that is not a token or emblem.\n\n" + rules;
}

async function call(key, body, withFallback) {
  const headers = { "x-api-key": key, "anthropic-version": "2023-06-01", "content-type": "application/json" };
  if (withFallback) { headers["anthropic-beta"] = "server-side-fallback-2026-07-01"; body = { ...body, fallbacks: "default" }; }
  const r = await fetch(`${BASE}/v1/messages`, { method: "POST", headers, body: JSON.stringify(body) });
  const j = await r.json().catch(() => ({}));
  return { r, j };
}

/** Reads one picture; returns the transcription object. Throws with a plain message on failure. */
export async function transcribe(file, key = loadKey()) {
  if (backend() === "cli") return viaCli(file);
  if (!key) throw new Error("no API key");
  const media = /\.png$/i.test(file) ? "image/png" : "image/jpeg";
  const body = {
    model: MODEL,
    max_tokens: 4096,
    system: instructions(),
    output_config: { effort: "high", format: { type: "json_schema", schema: SCHEMA } },
    messages: [{ role: "user", content: [
      { type: "image", source: { type: "base64", media_type: media, data: fs.readFileSync(file).toString("base64") } },
      ...makeCrops(file).flatMap((c) => [{ type: "image", source: { type: "base64", media_type: "image/png", data: fs.readFileSync(c).toString("base64") } }]),
      { type: "text", text: "The first picture is the whole card" + (makeCrops === null ? "" : "; any further pictures are enlarged crops of its title bar (mana cost) and rules box. Read the symbols from those crops by the symbol sheet's colours.") + " Transcribe this card." },
    ] }],
  };
  let out;
  for (let attempt = 0; attempt < 4; attempt++) {
    let withFallback = attempt === 0;
    out = await call(key, body, withFallback).catch((e) => { throw new Error(`could not reach Anthropic (${e.cause?.code ?? e.message})`); });
    // an API that does not know the fallback option is retried without it
    if (out.r.status === 400 && /fallback|beta/i.test(JSON.stringify(out.j))) out = await call(key, body, false);
    if (out.r.status === 429 || out.r.status >= 500 || out.r.status === 529) { await new Promise((s) => setTimeout(s, 2000 * (attempt + 1))); continue; }
    break;
  }
  const { r, j } = out;
  if (r.status === 401 || r.status === 403) throw new Error("the API key was refused; enter it again on the review page");
  if (r.status === 402 || /credit balance|billing/i.test(j?.error?.message ?? "")) throw new Error("the Anthropic account is out of credit; add some in the Console");
  if (!r.ok) throw new Error(`Anthropic error ${r.status}: ${j?.error?.message ?? "unknown"}`);
  if (j.stop_reason === "refusal") throw new Error("Claude declined to read this picture");
  const text = (j.content ?? []).filter((b) => b.type === "text").map((b) => b.text).join("");
  try { return JSON.parse(text); } catch { throw new Error("Claude's answer was not readable as JSON"); }
}
