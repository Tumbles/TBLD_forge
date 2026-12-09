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
  "rarity": "Rare",
  "confidence": "high",
  "notes": ""
}
```

3. Say nothing else. Do not compare with the card pool, do not look anything up, do not edit other files. `stage` does the comparing.

## Fields

- `kind`: `"card"` for an ordinary single-faced card. `"multiface"` for a split, adventure or double-faced card (two halves or two faces in one picture), `"token"`, `"emblem"`, or `"unreadable"`. For anything other than `"card"` only `kind` and `notes` (one sentence saying what it is) are needed.
- `name`: the title at the top, as printed, except that a `*` next to the name is not part of it. Leave it out of `name` and set `rarity` to `"Uncommon"`. The gear next to the type line is just the set symbol: do not flag or mention it.
- `cost`: the mana cost in Brett's notation, **no braces, no spaces**: `2R`, `XUU`, `1W/B` (a hybrid symbol is `W/B`; two of them are `W/BW/B`), `2/W`, `H/U`. Empty string for lands and other cards with no cost.
- `type`: the whole type line, with a plain hyphen between types and subtypes: `Legendary Creature - Goblin Warrior`, `Flash Sorcery`, `Basic Land - Swamp`.
- `pt`: `"2/3"` for creatures, empty otherwise.
- `text`: the rules text, one line per paragraph, joined with `\n` (an actual newline inside the JSON string, written `\n`). Copy it **word for word as printed**: Brett's wording differs from official Oracle text ("this" for the card's own name, "into play", "gain 2 life", "at your upkeep", "can't be activated at flash speed"); never correct, modernise or complete it. Keep reminder text in parentheses when it is printed. Leave out flavor text (usually italic, at the bottom), the artist, the collector number and the set symbol.
- Symbols inside the text are written as letters, no braces: `T` for the tap symbol (`T: Add one mana of any color.`, `1U, T: Detain target creature.`), `E` for energy, `3UB: Draw two cards.`, `W/UW/U` for two hybrid symbols, `C` for colorless mana. Planeswalker loyalty does not exist in this game.
- `rarity`: `"Common"`, `"Uncommon"` or `"Rare"` from the set symbol's color (black, silver, gold); empty string if you cannot tell. Brett's cards have no mythics.
- `confidence`: `"high"` when every word was clearly legible, `"medium"` or `"low"` otherwise. `notes`: say what is unclear (for example "last line of text is small", "P/T could be 3/3 or 3/2"). Never guess silently.

## Checking yourself

Before writing the file, reread the picture's text once more against your transcription, paragraph by paragraph. A wrong number or a missing clause is the usual error. If the picture is cropped, blurry or in a frame you don't know, set `confidence` to `low` and say so in `notes`.

## Not needed

Basic lands whose file name is a basic land plus a number (`TBLD Swamp78.png`) are staged without a transcription. Token and emblem pictures are staged as "needs Claude" and are handled by hand.
