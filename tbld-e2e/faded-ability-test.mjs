// The faded "Ability" button of a permanent whose ability was never used opens the list of abilities (Brett, 2026-12-21).
// Starts its own server from the built jar on a spare port. Run: node tbld-e2e/faded-ability-test.mjs
import { chromium } from "playwright";
import { spawn } from "child_process";
import { createHmac } from "crypto";
import http from "http";
import assert from "assert";
import { fileURLToPath } from "url";

const port = 8197, secret = "test-secret";
const cwd = fileURLToPath(new URL("../forge-gui/", import.meta.url));
const server = spawn("java", ["-Xmx2048m", "-Dio.netty.tryReflectionSetAccessible=true", "-Dfile.encoding=UTF-8", "-jar",
  "../forge-gui-desktop/target/forge-gui-desktop-2.0.17-SNAPSHOT-jar-with-dependencies.jar", "tbld", String(port)],
  { cwd, env: { ...process.env, GAME_SERVER_SECRET: secret } });
let log = "";
server.stdout.on("data", d => log += d);
server.stderr.on("data", d => log += d);
const sink = http.createServer((q, r) => r.end("{}")).listen(0);
let browser;
try {
  for (let i = 0; i < 240 && !log.includes("TBLD server running"); i++) await new Promise(r => setTimeout(r, 500));
  const deck = { main: [{ name: "Mountain", count: 25 }, { name: "Myr Galvanizer", count: 35 }], sideboard: [] };
  const res = await fetch(`http://localhost:${port}/internal/matches`, { method: "POST", headers: { Authorization: "Bearer " + secret },
    body: JSON.stringify({ matchId: "fa", format: "standard", bestOf: 1, clock: null, disconnectSeconds: 180,
      players: [{ seat: 1, userId: "u1", name: "Ann", deck }, { seat: 2, ai: true, name: "Forge AI", deck: { main: [{ name: "Mountain", count: 60 }], sideboard: [] } }],
      eventsUrl: `http://localhost:${sink.address().port}/`, returnUrl: "https://site.test/" }) });
  assert.equal(res.status, 201, await res.text());
  const b64 = o => Buffer.from(JSON.stringify(o)).toString("base64url");
  const now = Math.floor(Date.now() / 1000);
  const body = b64({ alg: "HS256", typ: "JWT" }) + "." + b64({ sub: "u1", match: "fa", seat: 1, name: "u1", iat: now, exp: now + 3600 });
  const token = body + "." + createHmac("sha256", secret).update(body).digest("base64url");
  browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1500, height: 950 } });
  const errors = [];
  page.on("pageerror", e => errors.push(e.message));
  await page.goto(`http://localhost:${port}/match/fa#token=${token}`);
  const mine = '[data-zone="Battlefield"] .card[data-name="Myr Galvanizer"]';
  const deadline = Date.now() + 150000;
  while (Date.now() < deadline && !(await page.$(mine + " .ability-pick") && /priority/i.test(await page.textContent("#prompt")))) {
    await page.waitForTimeout(350);
    await page.evaluate(() => {
      const dlg = document.getElementById("dialog");
      if (dlg.style.display === "block") { dlg.querySelector(".popup .btn.primary:not(:disabled), .popup .opt")?.click(); return; }
      const prompt = document.getElementById("prompt")?.textContent || "";
      const cards = (z, n) => [...document.querySelectorAll(`[data-zone="${z}"] .card[data-name="${n}"]`)];
      if (/pay/i.test(prompt)) { const auto = [...document.querySelectorAll("button.dbtn")].find(b => !b.disabled && /^auto/i.test(b.textContent.trim())); if (auto) { auto.click(); return; } cards("Battlefield", "Mountain").find(c => !c.classList.contains("tapped"))?.click(); return; }
      const onBoard = cards("Battlefield", "Myr Galvanizer").length;
      const land = cards("Hand", "Mountain").find(c => c.classList.contains("selectable"));
      if (land && !window.__landed?.[document.getElementById("status")?.textContent]) { land.click(); return; }
      if (!onBoard && cards("Battlefield", "Mountain").length >= 3 && /priority/i.test(prompt)) { cards("Hand", "Myr Galvanizer")[0]?.click(); return; }
      [...document.querySelectorAll("button.dbtn")].find(b => !b.disabled && /^(ok|keep|pass|end turn|yes|play)/i.test(b.textContent.trim()))?.click();
    });
  }
  const btn = await page.$(mine + " .ability-pick");
  if (!btn) await page.screenshot({ path: "out/faded-stuck.png" });
  assert(btn, "no button; prompt: " + await page.textContent("#prompt"));
  assert(await btn.evaluate(b => b.classList.contains("faded")), "the button should be faded");
  await page.hover(mine);
  await page.screenshot({ path: "out/faded-button.png" });
  console.log("prompt at click:", await page.textContent("#prompt"));
  await page.click(mine + " .ability-pick");
  await page.waitForSelector("#dialog .popup .list .opt", { timeout: 10000 });
  const title = await page.textContent("#dialog .p-title");
  const opts = await page.$$eval("#dialog .popup .list .opt", l => l.map(o => o.textContent));
  await page.screenshot({ path: "out/faded-popup.png" });
  console.log(title, opts);
  assert(/Choose an ability/.test(title) && opts.length === 1);
  await page.click("#dialog .p-actions button");   // Cancel: nothing is used, the button stays faded
  await page.waitForSelector(mine + " .ability-pick.faded", { state: "attached", timeout: 10000 });
  assert.deepEqual(errors, []);
  console.log("faded ability button: ok");
} finally {
  await browser?.close();
  server.kill();
  sink.close();
}
