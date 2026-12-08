# Patch 3, launched 2026-12-08

- remove Precognitive Perception
- edit   Ancestral Whispers (text)
- edit   Astral Eye (type, text)
- edit   Cheery Leprechaun (text)
- edit   Gutsy Muskrat (type, text)
- edit   Magus of the Oath (text)
- edit   Read the Stars (text)
- edit   Reckless Lancer (pt)
- edit   Divination -> Seers Divination (name)
- add    Adjudicate
- add    Cruel Entertainment
- add    Sacred Excavation

Follow-ups (scripts to rewrite, tests and decks to fix):
- Precognitive Perception: removed, but it has a script, verified by a test
- Ancestral Whispers: script out of date (Oracle should be "If this was cast from exile, scry 3.\nDraw three cards.\nSuspend 5—U (Rather than cast this ...)
- Astral Eye: script out of date (Types should be "Sorcery" (is "Flash Sorcery"); Oracle should be "Look at the top five cards of your library. ...)
- Cheery Leprechaun: script out of date (Oracle should be "When this dies, choose one —\n• Roll a d6 twice. Create a number of Treasure tokens equal to...)
- Divination: script out of date (not in the pool)
- Gutsy Muskrat: script out of date (Types should be "Creature Beast Samurai" (is "Creature Beast Soldier"); Oracle should be "Bushido 1 (Whenever ...)
- Lantern Bearer: script out of date (face 2 Types should be "Token Enchantment" (is "Enchantment Aura"))
- Magus of the Oath: script out of date (Oracle should be "At each player’s upkeep, if that player controls fewer creatures than each other player, the...)
- Precognitive Perception: script out of date (not in the pool)
- Read the Stars: script out of date (Oracle should be "At your upkeep, look at the top three cards of your library, then put them back in any order...)
- Reckless Lancer: script out of date (PT should be "2/2" (is "2/3"))

Site import: cards:export and cards:import ran.
Archive (Dropbox): Card Patches/Archive/patch-003
