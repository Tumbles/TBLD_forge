# Transcribing dropped card pictures (for the Sonnet agent)

Run this on Sonnet (a Sonnet subagent, or the session itself when it already is Sonnet). It is reading, not thinking.

`node tbld-pool/patch/patch.mjs stage` lists pictures under "NEEDS TRANSCRIPTION". For each listed picture:

1. Look at the picture (the Read tool shows images).
2. Write `<picture path>.json` next to it (same folder, the picture's file name plus `.json`), UTF-8, exactly this shape:

```json
{
  "kind": "card",
  "name": "Krenko, Tin Street Kingpin",
  "cost": "2R",
  "type": "Legendary Creature - Goblin Warrior",
  "pt": "2/3",
  "text": "Whenever this attacks, put a +1/+1 counter on it.\nAnother line of rules text.",
  "confidence": "high",
  "notes": ""
}
```

3. Say nothing else. Do not compare with the card pool, do not look anything up, do not edit other files. `stage` does the comparing.

## Fields

- `kind`: `"card"` for an ordinary single-faced card. `"multiface"` for a card with two halves or faces in one picture (see "Two-faced pictures" below), `"token"`, `"emblem"`, or `"unreadable"`. For `"unreadable"` only `kind` and `notes` (one sentence saying what it is) are needed.
- Tokens and emblems (`"token"`, `"emblem"`): give `name`, `type` (the whole type line as printed, e.g. `Token Artifact - Equipment`), `pt`, `text` (as below; a symbol drawn in the text is written as its letter or digit) and `color`: the token's color as letters from `WUBRG` judged by its frame and symbols, `""` for a colorless token or an emblem. Cards always have `color` `""`. For `"card"`, `layout` is `""` and `faces` is `[]`.
- `name`: the title at the top, as printed, except that a `*` next to the name is not part of it. Leave it out of `name` silently: never mention the asterisk in `notes` or lower `confidence` for it. The gear next to the type line is just the set symbol: do not flag or mention it, and do not report a rarity.
- `cost`: the mana cost in Brett's notation, **no braces, no spaces**: `2R`, `XUU`, `1W/B` (a hybrid symbol is `W/B`; two of them are `W/BW/B`), `2/W`, `H/U`. Empty string for lands and other cards with no cost.
- `type`: the whole type line, with a plain hyphen between types and subtypes: `Legendary Creature - Goblin Warrior`, `Flash Sorcery`, `Basic Land - Swamp`.
- `pt`: `"2/3"` for creatures, empty otherwise.
- `text`: the rules text, one line per paragraph, joined with `\n` (an actual newline inside the JSON string, written `\n`). Copy it **word for word as printed**: Brett's wording differs from official Oracle text ("this" for the card's own name, "into play", "gain 2 life", "at your upkeep", "can't be activated at flash speed"); never correct, modernise or complete it. Keep reminder text in parentheses when it is printed. Flavor text is the italic text below the divider line under the rules; it is never part of `text`, not even in parentheses: put it in `flavor` instead and leave it out of `text`. Also leave out the artist, the collector number and the set symbol.
- Symbols inside the text are written as letters, no braces: `T` for the tap symbol (`T: Add one mana of any color.`, `1U, T: Detain target creature.`), `E` for energy, `3UB: Draw two cards.`, `W/UW/U` for two hybrid symbols, `C` for colorless mana. Planeswalker loyalty does not exist in this game.
- **Symbol sheet (this set's own symbols, checked against real card frames; never ask about these, never describe one in words, never lower `confidence` or write a note for any of them):** every symbol is a small round disc. Mana: red `R` is a salmon-pink disc with a black dragon-swirl (not a plain flame; a swirl is normal and certain); white `W` is a cream disc with a black sun; blue `U` is a light-blue disc with a black drop; black `B` is a grey disc with a black skull; green `G` is a pale-green disc with a black tree; generic mana is a grey/beige disc with a digit (`2`), and `X` likewise; colorless `C` is a beige disc with an empty diamond. A disc in ONE color is a plain symbol: a red disc then a white disc in a cost is `RW`, never hybrid. Only a disc visibly split diagonally into two colors is hybrid (`W/U`, `2/W` is a grey 2 half and a white half); two of them are written `W/UW/U`. A symbol with a phi mark (a circle with a vertical line through it) on a colored disc is Phyrexian of that color (`H/W`, `H/U`); on a grey disc it is generic Phyrexian `H`. Energy `E` is a black lightning bolt in a shield shape with no disc. **Tap `T` vs untap `Q` is decided by the disc's fill, never by the arrow:** the tap symbol is a LIGHT beige/tan/grey disc with a BLACK arrow that bends to the right (a bold arrow stem going up and hooking right, like "↱"); this is what appears on Mox cards, talismans, and every "T: Add ..." ability, so a mana rock's "T:" is always this. The untap symbol is a DARK navy-black filled disc with a WHITE arrow in a counter-clockwise hook, and is rare (only a few cards use it: its reminder text says "(Q is the untap symbol)"). A beige disc with a black arrow is NEVER the untap symbol, however dark the arrow makes it look at a small size; if you cannot tell, it is `T`. In a cost or in text everything is written as letters with no braces (`G, T, Discard a creature card: ...`, `2, Q: Untap target permanent.`). If a symbol is still unreadable, give your best letter, but do not lower `confidence` for it.
- Quote marks: write apostrophes as `'` and quotes as `"`; the program standardizes them.
- `flavor`: the italic flavor text below the rules divider, or an empty string. It is only reported here and is thrown away afterwards.
- `notes`: one short plain sentence about something genuinely unclear in the picture, or an empty string. Never mention flavor text, instructions or your own reasoning in `notes`; a card having flavor text is normal and needs no note.
- `confidence`: `"high"` when every word was clearly legible, `"medium"` or `"low"` otherwise. `notes`: say what is unclear (for example "last line of text is small", "P/T could be 3/3 or 3/2"). Never guess silently.

## Checking yourself

Before writing the file, reread the picture's text once more against your transcription, paragraph by paragraph. A wrong number or a missing clause is the usual error. If the picture is cropped, blurry or in a frame you don't know, set `confidence` to `low` and say so in `notes`.

## The bottom tab of a double-faced picture

A double-faced card (modal or transforming) is dropped as two pictures, one per face. Each picture shows a small tab at the bottom edge with the OTHER face's type line, its mana cost (if any) and its first ability. Copy that tab into `tab` as `{"cost": "4GG", "type": "Sorcery", "text": "T: Add G"}` (cost in the notation above, `type` the tab's type line, `text` whatever ability line the tab shows, or `""`). A picture with no such tab has `"tab": {"cost": "", "type": "", "text": ""}`. The rest of the JSON describes the face the picture itself shows, as for any card (`kind` stays `"card"`, `layout` stays `""`, `faces` stays `[]`); stage pairs the two pictures by their tabs, so do not mention the tab in `notes` or lower `confidence` for it.

## Not needed

Basic lands whose file name is a basic land plus a number (`TBLD Swamp78.png`) are staged without a transcription. Token and emblem pictures are transcribed like any other.

## Two-faced pictures

When the picture shows two halves (split card, aftermath card, fuse card, adventure card) set `"kind": "multiface"`, `"layout"` to `"split"` (two halves side by side or stacked, both castable from hand), `"aftermath"` (the second half says Aftermath and is cast from the graveyard), `"fuse"` (a split card with a Fuse line) or `"adventure"` (a creature card with a small adventure spell box), and give both halves in `faces`, **first the main half** (a split card's left or upper half; an aftermath card's upper half; an adventure card's creature) then the other. Each face has `name`, `cost`, `type`, `pt` and `text`, written exactly as the fields above describe (an aftermath face's text includes its Aftermath reminder line; a fuse line goes on the last line of the second face's text). Look at each half's own mana cost: it is a small symbol at the corner of the half's title bar, or at the bottom of a rotated half; read it from the whole picture, and never leave a half's `cost` empty unless it truly has none (a rotated half's cost is a small round symbol at the bottom of its title strip, beside the name). Use `"double-faced"` for a card whose two faces are two separate pictures (a transforming or modal double-faced card); then `faces` may be empty. `confidence` as above (the set symbol of an aftermath card is on the top half's type line).
