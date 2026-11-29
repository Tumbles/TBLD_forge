# Patch 1, launched 2026-11-29

The 50 corrections Brett approved (the other 12 he discarded; their lines left corrections.txt, so the card XML's own text is in the pool for them). Approving a correction changes nothing in the game: it was already in the pool.

- edit   Fathom Feeder (cost)
- edit   Brutal Brutal Subjugation -> Brutal Subjugation (name)
- edit   Horribly Awry (cost, text)
- edit   Novijen Sages (cost, text)
- edit   Phantasmal Dreadmaw (text)
- edit   Psychic Surgery (text)
- edit   Qumulox (text)
- edit   Retraction Helix (text)
- edit   River Herald Scout (text)
- edit   Shipwreck Dowser (text)
- edit   Summary Dismissal (text)
- edit   Boneyard Wurm (formatting only)
- edit   Brutalizer Exarch (text)
- edit   Creeping Renaissance (text)
- edit   Explore (text)
- edit   Greenbelt Rampager (text)
- edit   Herald of the Pantheon (text)
- edit   Swift Warden (type)
- edit   Goblin Arsonist (type)
- edit   Goblin Firebug (type)
- edit   Flame Jab (text)
- edit   Krenko Tin Street Kingpin (text)
- edit   Kuldotha Rebirth (text)
- edit   Mudbutton Torchrunner (text)
- edit   Slice and Dice (cost)
- edit   Viashino Fangtail (cost)
- edit   Survey the Wreckage (type)
- edit   Battle Screech (text)
- edit   Blade Instructor (text)
- edit   Bring Down (type)
- edit   Deadeye Harpooner (text)
- edit   Disposal Mummy (text)
- edit   Elite Arrester (text)
- edit   Felidar Sovereign (type)
- edit   Flourishing Fox (text)
- edit   Sacred Cat (text)
- edit   Settle the Wreckage (text)
- edit   Solemn Offering (type)
- edit   Standardize (text)
- edit   Summary Judgment (text)
- edit   Summon the School (text)
- edit   Veteran Armorer (type)
- edit   Drag to the Bottom (text)
- edit   Gurgling Mill (text)
- edit   Rosy Oldwood (text)
- edit   Corroded Hollow (text)
- edit   Chamber of Secrets (text)
- edit   Sentinel Totem (text)
- edit   Unpiphany (text)
- edit   Mage-Eater Spider (text)

Follow-ups: scripts that no longer match the pool (the pool now has the XML's text, or text Brett changed on the review page, instead of the correction the script was written for). Their verifying tests still list them in verified.txt, so `verify` exits 1 and TbldCardPoolTest fails until they are rewritten and retested:
- Boneyard Wurm
- Eureka
- Fallow Earth
- Fortifying Draught
- Grapple with the Past
- Maximize Altitude
- Memorys Journey
- Minotaur Skullcleaver
- Novijen Sages
- Sightless Ghoul
- Summary Dismissal
- Surtland Elementalist
- Thought Collapse
- Triton Shorestalker
- Twiddle

Pool change nobody asked for, restored by hand: the import removed Agony Warp (gone from Brett's XML since before this patch, still used by a test deck and TbldMultiCards1Test). Its pool entry, picture and manifest line were put back. Every full import will remove it again until Brett's XML has it or the deck and test drop it.
Also added by the import: the card "???" (it is in Brett's XML since 2026-11-27, no picture).

Site import: cards:export (with a saved verify output) and cards:import ran: 1 new card, 15 new versions.
Archive (Dropbox): Card Patches/Archive/patch-001
