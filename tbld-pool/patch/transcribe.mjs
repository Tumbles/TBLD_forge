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

const HERE = path.dirname(fileURLToPath(import.meta.url));
export const MODEL = process.env.TBLD_MODEL || "claude-opus-5-5";
const BASE = (process.env.ANTHROPIC_BASE_URL || "https://api.anthropic.com").replace(/\/$/, "");
const KEY_FILE = process.env.TBLD_KEY_FILE || path.join(process.env.APPDATA || path.join(os.homedir(), ".config"), "TumbledMTG", "anthropic-key.txt");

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
  required: ["kind", "name", "cost", "type", "pt", "text", "rarity", "confidence", "notes"],
  properties: {
    kind: { type: "string", enum: ["card", "multiface", "token", "emblem", "unreadable"] },
    name: { type: "string" }, cost: { type: "string" }, type: { type: "string" }, pt: { type: "string" },
    text: { type: "string" }, rarity: { type: "string", enum: ["Common", "Uncommon", "Rare", ""] },
    confidence: { type: "string", enum: ["high", "medium", "low"] }, notes: { type: "string" },
  },
};

/** TRANSCRIBE.md is the one source of the rules; only its lines addressed to a chat agent are replaced. */
function instructions() {
  const md = fs.readFileSync(path.join(HERE, "TRANSCRIBE.md"), "utf8");
  const rules = md.slice(md.indexOf("## Fields"));
  return "You read one picture of a Magic card from a custom card set and report its printed text as JSON.\n"
    + "Reply with the single JSON object only (fields: kind, name, cost, type, pt, text, rarity, confidence, notes). Do not compare with other cards, look anything up, or correct the wording.\n"
    + "For kind other than \"card\", only kind and notes matter; leave the other fields empty strings.\n\n" + rules;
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
  if (!key) throw new Error("no API key");
  const media = /\.png$/i.test(file) ? "image/png" : "image/jpeg";
  const body = {
    model: MODEL,
    max_tokens: 4096,
    system: instructions(),
    output_config: { effort: "high", format: { type: "json_schema", schema: SCHEMA } },
    messages: [{ role: "user", content: [
      { type: "image", source: { type: "base64", media_type: media, data: fs.readFileSync(file).toString("base64") } },
      { type: "text", text: "Transcribe this card." },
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
