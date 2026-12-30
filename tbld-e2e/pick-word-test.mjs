// The word on cards being chosen must come from the instruction, not the ability's text.
// Skittering Infestor (2026-12-14): its "return a land" choice showed SACRIFICE, from "Sacrifice this: Add C." in its text.
// Run: node tbld-e2e/pick-word-test.mjs
import fs from "fs";
import assert from "assert";

const html = fs.readFileSync(new URL("../forge-gui-desktop/src/main/resources/tbld/web/index.html", import.meta.url), "utf8");
const src = html.match(/function pickWordFor\([\s\S]*?\n\}\r?\n/)[0];
const pickWordFor = new Function(src + "; return pickWordFor;")();

assert.equal(pickWordFor("Select a card from your battlefield", "Skittering Infestor"), "CHOOSE");
assert.equal(pickWordFor("Select a creature to sacrifice (1 left)"), "SACRIFICE");
assert.equal(pickWordFor("Discard 2 cards"), "DISCARD");
assert.equal(pickWordFor("Return to Dust - Choose target artifact", "Return to Dust"), "TARGET");
// A cost with a choice: the word says what clicking this card does (Radioactive Decay, 2026-12-30); delve
assert.equal(pickWordFor("Discard a card or sacrifice a permanent", "Radioactive Decay", true), "DISCARD");
assert.equal(pickWordFor("Discard a card or sacrifice a permanent", "Radioactive Decay", false), "SACRIFICE");
assert.equal(pickWordFor("Sacrifice a creature or discard a card", "Bone Shards", true), "DISCARD");
assert.equal(pickWordFor("Discard a card or pay {5}", "Lightning Axe", true), "DISCARD");
assert.equal(pickWordFor("Pay {5}{G}, or exile cards from your graveyard", "Become Immense"), "EXILE");
console.log("pick word: ok");
