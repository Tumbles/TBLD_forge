// Two identical permanents must stack even when only one has a last-used ability (Myr Galvanizers, 2026-12-15).
// Run: node tbld-e2e/stack-lastab-test.mjs
import fs from "fs";
import assert from "assert";

const html = fs.readFileSync(new URL("../forge-gui-desktop/src/main/resources/tbld/web/index.html", import.meta.url), "utf8");
const src = html.match(/function permanentStacks\([\s\S]*?\n\}\r?\n/)[0];
const permanentStacks = new Function("bfSeen", "isCreature", "selectingOnBoard", "heldStackKeys", src + "; return permanentStacks;")(new Map(), () => true, () => false, new Map());

const myr = (id, extra) => ({ id, name: "Myr Galvanizer", tapped: false, sick: false, ...extra });
const used = { sa: 11, text: "1, T: Untap each other Myr you control." };
assert.equal(permanentStacks([myr(1, { lastAb: used }), myr(2, {})], new Set()).length, 1, "one used, one not");
assert.equal(permanentStacks([myr(1, { lastAb: used }), myr(2, { lastAb: { ...used, sa: 12 } })], new Set()).length, 1, "both used");
assert.equal(permanentStacks([myr(1, { lastAb: used }), myr(2, { abPick: true })], new Set()).length, 1, "one used, one faded button");
// Art is not a difference (two makers' Myr tokens, 2026-12-29); summoning sickness still is
const token = (id, maker, extra) => myr(id, { img: "/pics/" + maker + ".jpg", set: maker, token: true, ...extra });
assert.equal(permanentStacks([token(3, "a"), token(4, "b")], new Set()).length, 1, "different art");
assert.equal(permanentStacks([token(5, "a"), token(6, "b", { sick: true })], new Set()).length, 2, "one sick");
console.log("stack last-ability: ok");
