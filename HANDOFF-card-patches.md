# Handoff: the card-change pipeline (patches)

**Since 2026-12-09 the website's card list is the master copy** (Brett: no file on his PC may change the website unless he handed it over through Drop). Launch no longer imports Brett's XML: it applies the approved items straight to the repository's pool (`forge-gui/res/tbld/pool`), takes pictures only of the patch's cards and only from `Card Patches/Pictures` (`TbldPool import --pool --pictures-of`), writes the items into the XML only as a Cockatrice copy, and before writing anything compares the resulting card list with the website's (`simulate` in `patch.mjs`, `unaskedChanges` in `publish-site.mjs`): any change to a card outside the patch (text, type, cost, P/T, rarity, tags, faces, tokens, picture, added, removed) stops it. `publish` checks again, and the site's `cards:import --allow` refuses versions for other cards. `patch.mjs guard` is a read-only check that the repository and the website agree. Where this note below says the launch edits the XML and runs a full import, read it as history.

Written 2026-11-29. Brett's how-to is `tbld-pool/patch/HOWTO.md` (a copy sits in his Dropbox folder as "HOW TO.txt"). This note is for whoever runs the pipeline for him.

## What it is

Card changes arrive as pictures only. Brett no longer edits the card XML (`tumbled-mtg-cards.xml` in his Dropbox "TumbledMTG Spoiler"); the pipeline edits it. Changes are collected in a **pending patch**, reviewed by Brett on a local page, and applied together when he says "launch the patch". Scripting new or changed cards stays a separate job, on request.

```
Drop (Dropbox)  --stage-->  Pending/inbox  --transcribe (Sonnet)-->  items in Pending/patch.json
                                                                        |  review page: Brett ticks Approve, fixes text
                                                                        v
                                    launch: card XML + pictures + pool import + site import  -->  Archive/patch-N
```

Brett's decisions (2026-11-29): a new drop folder that Claude controls, emptied as files are picked up; removals are supported; the transcriber must recognise an edit of an existing card; changes are batched into patches, never applied one by one.

## Where things are

Everything stateful is in Brett's Dropbox, `C:\Users\Tumbles\Dropbox\Custom MTG\TumbledMTG\Card Patches\` (`patches=` in the untracked `tbld-pool/sources.properties`):

| Folder | Content |
|---|---|
| `Drop` | what Brett puts in: pictures, `.txt` removal lists. `stage` empties it. |
| `Pending` | `patch.json` (the items), `pics/` (staged pictures, named by item id), `inbox/` (swept pictures waiting for a transcription; `<picture>.json` beside each). |
| `Pictures` | current pictures of cards changed through patches. It is the **last** folder in `pictures=`, so it beats `Next Patch` and the Cockatrice `CUSTOM` folder (`TbldPool import` takes the later folder for the same card). |
| `Archive/patch-NNN` | `cards.before.xml`, `corrections.before.txt`, `patch.json` (items with `applied`), `replaced/` (pictures that were overwritten or removed), `import.log`, `site-renames.json`. Rolling back a patch = restore the XML and corrections, put `replaced/` back, import. |

In the repo: `tbld-pool/patch/` (`patch.mjs`, `review.html`, `TRANSCRIBE.md`, `HOWTO.md`) and `tbld-pool/patches/patch-NNN.md` (a short committed record of each launched patch).

`sources.properties` keys: `cards=` (card XML), `patches=` (the folder above), `pictures=` (must end with `.../Card Patches/Pictures`; `launch` refuses otherwise), optional `site=` (default: the `tumbledmtg` clone next to this repo) and `java=` (default `java`). Tests use `TBLD_SOURCES`, `TBLD_CORRECTIONS` and `TBLD_RECORDS` to point the tool at scratch copies.

## Commands (`node tbld-pool/patch/patch.mjs ...`, Node only)

- `init`: makes the folders, writes "HOW TO.txt", says if `pictures=` lacks the Pictures folder.
- `stage`: sweeps `Drop` into `Pending/inbox` (removal lists are read and deleted; names that match no card are reported once), then turns every inbox picture that has a transcription into an item. Prints **NEEDS TRANSCRIPTION** with the paths still to read. Basic land pictures (`TBLD Swamp81.png`) need none. A picture whose bytes and text equal the pool's is skipped as unchanged.
- `corrections`: stages the lines of `tbld-pool/corrections.txt` as items (one per card, `source: corrections`). Idempotent.
- `remove NAME...`: stages removals.
- `status`: counts.
- `stage` only stages; it never applies or publishes anything (the picture-only shortcut `launch --auto` was removed 2026-12-09 after it published pictures without Brett pressing Launch). `stage --skip-import --skip-site` is for tests.
- `review [--port N] [--no-open]`: the local review page, http://localhost:8765/, bound to 127.0.0.1 only, stops after 4 idle hours. Start it hidden (`Start-Process node ... -WindowStyle Hidden`) and give Brett the link.
- `launch [--dry-run] [--skip-import] [--skip-site]`: applies the approved items. `site` re-runs only the site import.

## Brett says... (what to do)

**"Stage the drop"**: run `stage`. For each path under NEEDS TRANSCRIPTION, have a Sonnet agent follow `tbld-pool/patch/TRANSCRIBE.md` (Agent tool with `model: "sonnet"`, giving it the paths; if the session itself is Sonnet, do it directly; split large drops over a few agents). Then `stage` again and report: new, edits (with which fields changed), removals, needs-Claude, flagged items. Mention the Drop is empty.

**"Show me the patch"**: `review` hidden, link. Nothing else.

**"Launch the patch"**: `launch --dry-run` first when unsure, then `launch`. Read its output: items it could not apply stay pending with a note; the import's "Scripts that no longer match the pool" list and `check` output are the script follow-ups; the Follow-ups list names touched cards that have a script, a verifying test or a place in a test deck. Then:
1. If pictures changed, restart the game servers that cache the picture list (the playtest table on 8091 here, the `game` service on the VPS) and the site if it serves pictures.
2. Commit and push what changed in the repo (`forge-gui/res/tbld/pool/*.txt`, `forge-gui/res/tbld/pics/`, `tbld-pool/pictures.txt`, `tbld-pool/corrections.txt`, the edition, `tbld-pool/patches/patch-NNN.md`), as the standing rule says.
3. Tell Brett what launched, what is left pending, and which cards now need scripting or tests. **A changed card's old script stays and no longer matches its pool text, so `TbldPool check` (and `TbldCardPoolTest` in CI) fails until it is rewritten; a removed card's script and its verifying test, and test decks that hold a removed or changed card, need hand work.** The launch does not touch scripts, tests or `verified.txt`; deciding whether to hold the push, demote stale scripts or script at once is the caller's call (it was left open on purpose: scripting is "separate and on request").

## Picture-only changes (REMOVED 2026-12-09: the text below describes the old behaviour; Brett wants only the Launch button to change the website)

`stage` marks an item `auto` and approved when it is `isArtOnly`: an edit of a card by its own name whose transcribed text equals the XML's (formatting aside), or a new basic land version (no transcription needed), and the transcriber raised no doubt (no confidence, title or name-match flag). It then runs `launch --auto` at once: only those items, outside the patch numbering (the pending patch keeps its id and every other item), archived in `Archive/pictures-<timestamp>` (`cards.before.xml`, `replaced/`, `items.json`, `import.log`), recorded by appending to `tbld-pool/patches/pictures.md`. A new basic land version adds an XML block; new art for an existing card only moves the picture into `Pictures`. After a `stage` that applied pictures, commit and push the repo changes (`forge-gui/res/tbld/pics/`, `tbld-pool/pictures.txt`, the pool and edition if they changed, `pictures.md`) and restart the game servers that cache the picture list. Anything with a text change, a rename, a new non-basic card, a removal or a doubtful reading still goes to review.

## How items work

`Pending/patch.json`: `{id, nextId, items[], dropCorrections[]}`. An item: `{id, kind, source, name, oldName, old, new, image, file, flags[], approved, key}`.

- `kind`: `new`, `edit` (`oldName` is the pool card it changes; `name` differs when it is renamed), `remove`, `other` (cannot be applied by the tool: multi-face cards, tokens, emblems, unreadable pictures; shown on the page as NEEDS CLAUDE, never approvable; they stay pending until Claude handles or discards them).
- `old` is the card as the **raw XML** has it (not the pool, which already includes `corrections.txt`); `new` holds `cost`, `type`, `pt`, `text` (and `rarity` for new cards). Brett can edit `new` and `name` on the page. Formatting-only differences (quote style, dashes, spacing, braces in costs) are not changes; the old value is kept.
- One item per card: a later item for the same card replaces the earlier one (flagged).
- **Edit or new?** The name comes from the file name (`TBLD <name>.png`, Brett's exporter naming), else the transcription's title with apostrophes and commas dropped; a match in the XML (punctuation-insensitive) makes it an edit. Without one, a card with the same cost, type, P/T and text, or the same picture bytes, as an existing card is proposed as an edit of it (a rename); a similar name or a picture titled as an existing card is only flagged. Brett can set "Matched to" on the page to override either way.
- `source: corrections` items: the picture is already right and the corrected text is already in the pool; approving writes it into the XML and deletes the line from `corrections.txt`; discarding deletes the line, putting the XML's text back at the next import.

## What launch does, in order

1. For approved items only (unticked ones wait): applies each to the XML text by string surgery on its `<card>` block, preserving everything else and the file's CRLF line endings. Edits change only fields that differ from the XML *now*; a changed cost also updates `<color>` and `<cmc>` if they matched the old cost; a renamed card also changes its `picURL`; new cards get `<tags>NEW</tags>`, a derived colour, mana value and `tablerow`, and go at the end; removals delete every `<card>` with that name. The result is re-parsed and each item verified before anything is written (a mismatch stops the whole launch).
2. Backs up the XML and `corrections.txt` to the archive, writes the XML.
3. Pictures: staged pictures are moved to `Pictures` as `TBLD <name>.<ext>` (what they replace goes to `replaced/`); a removed card's picture in `Pictures` is shelved too (copies in the other picture folders are ignored by the import once no card matches).
4. Deletes the `corrections.txt` lines of every applied card (and discarded corrections), or they would overrule the new XML.
5. `java tbld-pool/TbldPool.java import`, then `check`; both outputs are summarised.
6. Site: `corepack pnpm cards:export` and `cards:import` in the site clone's `apps/web` (with `--renames` for renamed cards), if the clone exists and Postgres answers on 5432; otherwise it says so and `patch.mjs site` can be run later.
7. Archives the patch, starts the next one with what is left, writes `tbld-pool/patches/patch-NNN.md`.

## Not handled (on purpose, for now)

- Multi-face cards (split, adventure, double-faced), tokens (`tokens.xml`), emblems: staged as `other`, applied by hand.
- Colour, mana value and tablerow are derived, not read; rarity of a new card is read from the set symbol and often missing (set to Rare and flagged).
- No scripting, no tests, no `verified.txt` changes (see above).
- The review page runs on Brett's PC only, while its process lives. A hosted version (a private Artifact with approvals saved) would need the pictures and decisions to travel; not built to keep usage low.
- The Cockatrice repo and `Next Patch` folder are still pictures sources (older pictures); nothing writes to them. Pictures there that disagree with the XML are the same problem the first patch solves card by card (e.g. a test drop of the CUSTOM picture of Searing Touch showed its text differs from the XML's), so a bulk audit of the pictures against the XML is a possible later job: drop them all and let `stage` do the diffing, at one transcription per picture.

## Gotchas met by the first launch (2026-11-29)

- **A full import also applies every other difference between Brett's XML and the committed pool.** Agony Warp is not in his XML but is used by `TbldTestDecks` and `TbldMultiCards1Test`, so the import deleted it from the pool and its picture. Launch now prints "Pool changes no approved item asked for"; check that list. Brett decided (2026-11-29) that Agony Warp stays out of the pool, so it is gone: its script, its test, its place in the blue-black test deck (now Go for the Throat) and its `verified.txt` line were removed. A removal that reaches the pool this way still needs that clean-up by hand.
- The 62 staged corrections were readings of pictures by earlier sessions, and about one in five was wrong (Brett discarded 12, and checking Sightless Ghoul and Fallow Earth showed the pictures agree with his XML). Treat any Claude transcription as a proposal Brett checks against the picture, never as the truth.
- Discarding a correction on the page puts the XML's text back into the pool at the next import, so the card's script goes stale (and `verify` exits 1 while `verified.txt` names stale cards). The launch's follow-up list now comes from the import's "Scripts that no longer match" list.
- The site's `cards:export` runs `verify`, which exits 1 in that state; the launch therefore runs `verify` itself and hands the saved output over with `--verify-output`.
- The permission check of Brett's PC blocked the first attempt to run `launch` from a session whose only approval was a relayed message; it ran after Brett wrote in the thread that he doesn't want to do it manually.

## State on 2026-11-29

- Built and tested on a scratch copy of Brett's XML (real pictures, real pool): new card, basic land, edit, rename, removal, a card with a missing `<pt>`, a cost removed, a discarded correction, an unchanged picture skipped, supersede by a later drop, a collision refused. The Java importer read the patched XML: the pool differed from the one made from the original XML only in the intended cards, so moving `corrections.txt` into the XML loses nothing.
- **Patch 1 is launched** (2026-11-29, `tbld-pool/patches/patch-001.md`): Brett approved 50 of the 62 corrections and discarded 12; they are in the XML and out of `corrections.txt`; the site import ran (1 new card, 15 new versions). 15 scripted cards went stale (listed in the record); they were re-scripted and their tests updated the same day at Brett's request, and Agony Warp was removed from the pool (see above). `check` is at 0 problems, 1,233 implemented.
- Brett's Drop folder held six pictures after patch 1 (Minotaur Skullcleaver, Novijen Sages, Summary Dismissal, Swamp78 to Swamp80): the start of patch 2, to be staged.
- The transcription instructions were exercised by hand on four real pictures (no subagent run yet).
