# Placeholder batch 3: paused (usage limit), not on master

Status: 55 scripts written (`check` passes), engine change for Sulfur Charm, `TbldDeckCards3Test` written and compiling.
Last run (`-Dtest='TbldDeckCards3Test,TbldCardPoolTest'`): 109 tests, 22 failures. Failing: ancientSeal, basilicaGuildmageReturn,
birthingSlimeCast, briarScarp, callousOppressionCost, cyberEnhancedTyrannoEnrage, drossGorgon, eremiteShelter,
fellowshipCharmDestroyEnchantment, fromTheFurnace, fromTheFurnaceOverload, goblinMonarchLord, hedronField, karnSolemnVoyager,
mossyDell, riddlespeakerAttack, shamblingCorpse, shatteringBlow, sleuthingWoodsman(+BackFightsNothing), ulamogTheInsatiable, victoryScene.
Read the failures in the Maven log (`grep -n "FAILURE" log`), fix scripts (or test mistakes), rerun only those.
Generator (scratch, not committed): scripts were produced by a Python script; edit the .txt scripts directly now.
Still to do after green: mutation-check 5-30 scripts, CLAUDE.md counts (1,338 implemented, 1,238 placeholders, 54 blocked),
memory note placeholder-batches, then merge to master. `tbld-pool/verified.txt` and `TbldVerified` already list the 55 cards.
Blocked this batch (in blocked.txt): Forum Moderator, Spawn of Emrakul, Flurry of Fists, Curse of Malware.
Picture/XML disagreements to list for Brett: Zen ("If you do" read as: if it is countered, draw), MDFC back-face costs taken from pictures.
