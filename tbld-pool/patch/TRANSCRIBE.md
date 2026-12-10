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

- `kind`: `"card"` for an ordinary single-faced card. `"multiface"` for a card with two halves or faces in one picture (see "Two-faced pictures" below), `"token"`, `"emblem"`, or `"unreadable"`. For anything other than `"card"` and `"multiface"` only `kind` and `notes` (one sentence saying what it is) are needed. For `"card"`, `layout` is `""` and `faces` is `[]`.
- `name`: the title at the top, as printed, except that a `*` next to the name is not part of it. Leave it out of `name` silently: never mention the asterisk in `notes` or lower `confidence` for it. The gear next to the type line is just the set symbol: do not flag or mention it, and do not report a rarity.
- `cost`: the mana cost in Brett's notation, **no braces, no spaces**: `2R`, `XUU`, `1W/B` (a hybrid symbol is `W/B`; two of them are `W/BW/B`), `2/W`, `H/U`. Empty string for lands and other cards with no cost.
- `type`: the whole type line, with a plain hyphen between types and subtypes: `Legendary Creature - Goblin Warrior`, `Flash Sorcery`, `Basic Land - Swamp`.
- `pt`: `"2/3"` for creatures, empty otherwise.
- `text`: the rules text, one line per paragraph, joined with `\n` (an actual newline inside the JSON string, written `\n`). Copy it **word for word as printed**: Brett's wording differs from official Oracle text ("this" for the card's own name, "into play", "gain 2 life", "at your upkeep", "can't be activated at flash speed"); never correct, modernise or complete it. Keep reminder text in parentheses when it is printed. Leave out flavor text (usually italic, at the bottom), the artist, the collector number and the set symbol.
- Symbols inside the text are written as letters, no braces: `T` for the tap symbol (`T: Add one mana of any color.`, `1U, T: Detain target creature.`), `E` for energy, `3UB: Draw two cards.`, `W/UW/U` for two hybrid symbols, `C` for colorless mana. Planeswalker loyalty does not exist in this game.
- **Symbol sheet (this set's symbols; never ask about these, never describe one in words):** a green tree is green mana, `G`; a white sun is `W`; a blue water drop is `U`; a black skull is `B`; a red flame is `R`; a grey or empty circle is generic or colorless mana (a digit, or `C` for the colorless symbol); **tap vs untap is decided by the circle's color first, the arrow second:** a LIGHT grey/silver circle with a dark arrow is the tap symbol, `T`; a DARK (black or near-black) circle with a light arrow curving the other way is the untap symbol, `Q`. Go by the circle's color, and never report doubt about this pair in `notes` or lower `confidence` for it (e.g. `2, (dark circle): Untap target permanent.` is `2, Q: Untap target permanent.`); a lightning bolt is energy, `E`; a circle split between two colors is a hybrid symbol (`W/U`); a symbol with a P or a circled number is Phyrexian or generic Phyrexian (`H`). In a mana cost or in text these are written as letters with no braces (`G, T, Discard a creature card: ...`). If a symbol is still unreadable, give your best letter and say which one in `notes`, but do not lower `confidence` for it.
- Quote marks: write apostrophes as `'` and quotes as `"`; the program standardizes them.
- `confidence`: `"high"` when every word was clearly legible, `"medium"` or `"low"` otherwise. `notes`: say what is unclear (for example "last line of text is small", "P/T could be 3/3 or 3/2"). Never guess silently.

## Checking yourself

Before writing the file, reread the picture's text once more against your transcription, paragraph by paragraph. A wrong number or a missing clause is the usual error. If the picture is cropped, blurry or in a frame you don't know, set `confidence` to `low` and say so in `notes`.

## Not needed

Basic lands whose file name is a basic land plus a number (`TBLD Swamp78.png`) are staged without a transcription. Token and emblem pictures are staged as "needs Claude" and are handled by hand.

## Two-faced pictures

When the picture shows two halves (split card, aftermath card, fuse card, adventure card) set `"kind": "multiface"`, `"layout"` to `"split"` (two halves side by side or stacked, both castable from hand), `"aftermath"` (the second half says Aftermath and is cast from the graveyard), `"fuse"` (a split card with a Fuse line) or `"adventure"` (a creature card with a small adventure spell box), and give both halves in `faces`, **first the main half** (a split card's left or upper half; an aftermath card's upper half; an adventure card's creature) then the other. Each face has `name`, `cost`, `type`, `pt` and `text`, written exactly as the fields above describe (an aftermath face's text includes its Aftermath reminder line; a fuse line goes on the last line of the second face's text). Look at each half's own mana cost: it is a small symbol at the corner of the half's title bar, or at the bottom of a rotated half; read it from the whole picture, and never leave a half's `cost` empty unless it truly has none (a rotated half's cost is a small round symbol at the bottom of its title strip, beside the name). Use `"double-faced"` for a card whose two faces are two separate pictures (a transforming or modal double-faced card); then `faces` may be empty. `confidence` as above (the set symbol of an aftermath card is on the top half's type line).
