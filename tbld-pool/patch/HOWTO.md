HOW CARD CHANGES WORK (for Brett)

OPEN THE APP: double-click "Card Patches" on the desktop. The first time, a yellow box asks you to press "Sign in with Claude" (a browser page opens; sign in with your Claude account). Pictures are then read with your Claude plan, no API key and no extra bill. Pictures in the Drop folder are picked up as soon as the page opens.

You change the pool with pictures only. You never edit the card XML. Claude keeps the XML, the game's pool and the site in step.

1. DROP
   Put the card pictures into the "Drop" folder next to this file:
   - a new card, a changed card or new art for one: the picture, named as your exporter names it ("TBLD Card Name.png").
   - a new basic land art: "TBLD Swamp81.png" and so on.
   - a card to remove: a text file (any name ending in .txt) with one card name per line. Or just tell Claude "remove Card Name".
   Drop can be filled from anywhere Dropbox runs. Claude empties it when it picks the files up.

2. STAGE (on the review page, press "Stage the drop")
   The page runs the staging: it reads each picture (Claude reads each new card picture through your plan, no chat needed), finds out whether the card is new, an edit of a card already in the pool (even if you renamed it) or a removal, and adds it to the PENDING PATCH. Nothing in the game or on the website changes until you press Launch approved changes, art-only pictures included.

3. REVIEW (the page at http://localhost:8765/; open it with the "Card Patches" shortcut on the desktop)
   Only changes to a card's text, new cards and removals wait here. The page has one block per change: the picture (now and proposed), the old text and the proposed text with the changed words marked, and an Approve box.
   - Tick Approve for what is right. "Approve all shown" ticks everything in view.
   - A misread word? Click "Edit the proposed text", fix it, tick Approve again.
   - Claude matched it to the wrong card, or called an edit a new card? Type the right card's name in "Matched to" and press Set (empty = a new card).
   - Discard throws a change away (for a picture, the staged copy is gone; drop it again if you change your mind).
   - Items marked NEEDS CLAUDE (double-faced cards, tokens, emblems; split, aftermath and adventure cards are handled) are not handled by the page yet; Claude does those with you.
   - What you leave unticked stays in the pending patch for the next one.

4. LAUNCH (on the review page, press "Launch approved changes"; it asks you to confirm)
   Everything ticked goes onto the website: the new cards, changed text and pictures, and removals. The page shows the website's answer, and says plainly if it did not update. Ask Claude afterwards for anything that needs a game restart or which cards now need their abilities rewritten (a card whose text changed keeps its old script until it is scripted again; that is a separate job, on request).
   A launched patch is kept in "Archive\patch-N", with the XML as it was before, so it can be rolled back.

WHERE THINGS ARE
   Drop       your pictures go here (emptied by Claude)
   Pending    the patch being built (Claude's; don't touch)
   Pictures   the current pictures of cards changed through patches (the game reads this folder last, so it wins over "Next Patch" and the Cockatrice folder)
   Archive    launched patches

## Tags and search colors

Launch tags new cards, and cards whose text, cost or type it edits, by the rules in `tagrules.mjs` (Brett confirmed them 2026-12-09): creature types, XCOST (X in the cost or in an ability's cost), 2BRID, PLUSCOUNTER / MINUSCOUNTER (any mention), ENERGY, SPLIT, FETCH, LUCK, FOG, COUNTERSPELL, and WIPE, REANIMATE, SACOUTLET, RAMP from the clearest wording. Tags are only added, never removed. WEEB, POKEMON, UTILITY and TRON are Brett's alone. A new land's search color is the colors of mana it makes.

A tags-only change goes through `node tbld-pool/patch/patch.mjs meta <changes.json> [--dry-run]` (changes: `[{name, add, remove, rename, color}]`): same live-site guard, no game restart.

Launch also keeps ADDED, CHANGED and NEW right (measured against the last major patch, `tbld-pool/baseline/`): a new card gets ADDED and NEW; an edit that changes cost, type, power/toughness or rules text (not reminder text or punctuation) gets CHANGED and NEW.

## Editing tags yourself (review page)

Type a card's name in "Edit tags" at the top and press the button (or press "Edit tags" on any staged card, which shows the tags Launch will give it). Click x to remove a tag, type to add one (suggestions come from tags already in the pool), and for a land click W U B R G to set its search color. A change is approved as you make it and goes out on Launch; only that card changes, and a tags-only launch doesn't restart the game. Your tags replace the automatic ones.

## Patch or next version (added 2026-12-12)

Above the big button is a switch. It decides what the button does with everything you ticked:
- **Add to next version** (the default): the website and the game stay exactly as they are. Claude reads the card, writes its game script and tests it right now, and keeps all of it aside in a "banked" list.
- **Launch as patch (live now)**: exactly the old Launch. The cards also count as part of the next version; they are already live, so the major update leaves them alone. A patch on a card that was banked replaces the banked version (newest wins).

The "Banked for the next version" strip shows what is waiting. **Launch Major Update** sends every banked card to the website and the game in one go (text, pictures, scripts, game restart). It shows counts and asks once. It does no scripting, because that was done at banking time; it stops before sending anything if a banked card has no working script or if any other card would change.

Command line: `node tbld-pool/patch/patch.mjs launch --bank` (add to next version), `major [--dry-run]`, `banked` (list). The banked changes live in `tbld-pool/banked/` (see `bank.mjs`).

Each banked card in the list has a **Take out** button: it leaves the next version and its change returns to the review page, unticked. After a **major update**, ADDED / CHANGED / NEW stay only on the cards added or changed in that version (its banked cards and the patches launched since the last major update); every other card loses them.

## Token art

A token with several pictures (Food, Food2, ...) shows the picture assigned to the card that made it, in the game and on the website. On the review page, a new or changed card that makes such a token has a **Token art** row with every picture of it; click one to use it for that card (clicking approves it). The **Token art** button next to "Edit its tags" opens it for any card. A new card with no pick gets a picture no other card uses yet, automatically at Launch (or when banking); if every picture is taken it keeps the first one until you pick. It works the same for "Add to next version" and "Launch as patch".
