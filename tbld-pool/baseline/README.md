# Last major patch baseline

`last-major-patch-cards.json` is the card list of the old tumbledmtg.com (Firebase site, last updated 2022), saved
2026-11-27 (2,960 entries, basic lands left out; a double-faced card is its front entry with both faces' text joined by
`---`, back entries have `side: "back"`). It is the reference for the search tags ADDED, CHANGED and NEW (Brett, 2026-12-09):

- ADDED: the card is not in this list.
- CHANGED: its cost, type, power/toughness or rules text differs functionally (not art, flavor, reminder text, punctuation).
- NEW: ADDED or CHANGED.

`node tbld-pool/patch/majorpatch.mjs review` builds the review page that compares the current pool with it. At the next major
patch ("the grand reopening") replace this file with the pool as released and clear the three tags.
