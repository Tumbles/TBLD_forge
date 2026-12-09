/**
 * The rules for the card pool's objective search tags and for land search colors (Brett confirmed them on 2026-12-09;
 * the review page "Card tag sweep" lists them). Launch uses them on every new card and every card whose text, cost or type
 * it edits: tags are only ever ADDED (never removed), and WEEB, POKEMON, UTILITY, TRON, NEW, ADDED and CHANGED are never
 * touched (only Brett applies those).
 *
 * A card here is {name, cost, type, text} as the pool stores it (cost "X2RR", type "Enchantment Creature - Elemental").
 */
const noReminder = (t) => (t ?? "").replace(/\([^)]*\)/g, "");
const TRIBES = {
  zombie: "zombies?", merfolk: "merfolk", elf: "elf|elves", goblin: "goblins?", vampire: "vampires?", eldrazi: "eldrazi", spirit: "spirits?",
  myr: "myr", angel: "angels?", rat: "rats?", dragon: "dragons?", fungus: "fungus|fungi", minotaur: "minotaurs?", faerie: "faeries|faerie",
  ooze: "oozes?", plant: "plants?", dwarf: "dwarf|dwarves", cat: "cats?", hydra: "hydras?", werewolf: "werewolf|werewolves",
};

/** The objective tags (lowercase) a card should carry. */
export function objectiveTags(card) {
  const cost = card.cost ?? "", type = card.type ?? "", text = card.text ?? "", plain = noReminder(text);
  const out = new Set();
  // XCOST: X in the mana cost, or in an ability's cost ("XG:", "X, T:")
  if (/X/.test(cost) || plain.split("\n").some((l) => { const i = l.indexOf(":"); return i > 0 && /(?:^|, )X[WUBRGCH0-9]*(?=,|$)/.test(l.slice(0, i)); })) out.add("xcost");
  if (/(?<![\w\/])2\/[WUBRG]/.test(cost + " " + plain)) out.add("2brid");
  if (/\+1\/\+1 counter|\+1\+1 counter|\bgerminate\b|\bexplores?\b/i.test(text)) out.add("pluscounter");
  if (/-1\/-1 counter/i.test(text)) out.add("minuscounter");
  if (/\benergy\b|\b(?:get|gets|pay|paying|Pay)\s+E+\b|\bE{1,5}\b(?=[ ,.:])/.test(text)) out.add("energy");
  if (type.includes(" // ") && !/Adventure/.test(type.split(" // ")[1] ?? "")) out.add("split");
  if (/\bLand\b/.test(type) && /Sacrifice this[^:\n]*: Search your library for [^.\n]*(?:land|Forest|Island|Swamp|Mountain|Plains|Wastes)/i.test(plain)) out.add("fetch");
  if (/luck counter|flip a coin|\broll an? d\d+|\broll d\d+|\brolls? a die|roll a d\d+/i.test(text)) out.add("luck");
  if (/Prevent all combat damage|creatures can.t attack until/i.test(plain)) out.add("fog");
  if (/(?:^|[.,:•]\s?|then |and |may |to |would )counter (?:target|all|up to|that spell|that ability|a spell|each spell|it\b|them\b|the spell|any spell)/im.test(plain.replace(/ward[^\n]*/gi, ""))) out.add("counterspell");
  // creature types: the card is the type, is a changeling / has all creature types, or its text makes or names it ("non-X" does not count)
  const changeling = /changeling|all creature types/i.test(text);
  const typeLine = type.split(" // ").join(" ");
  for (const [t, plural] of Object.entries(TRIBES)) {
    const named = new RegExp("(?<!non-)(?<!non- )\\b(" + plural + ")\\b", "i").test(text.replace(/choose Khans or Dragons/gi, "").replace(/Dragons\s+—/g, "").replace(/Dragons\s+-/g, ""));
    const isType = new RegExp("\\b" + t + "\\b", "i").test(typeLine);
    const extra = t === "fungus" ? /saproling|germinate/i.test(text) : t === "angel" ? /angelcycling/i.test(text) : false;
    if (isType || changeling || named || extra) out.add(t);
  }
  return out;
}

const SAC_CREATURE = /(?:^|\n)(?:[^\n:]*[, ])?Sacrifice (?:a|another|an|two|three|X|one)\b(?!\s+(?:land|Island|Swamp|Mountain|Forest|Plains|Food|Clue|Treasure|Blood))[^\n:]*:|As an additional cost to cast this, sacrifice (?:a|an|two|three|X) (?!land)\w*\s?(?:creature|artifact|nonland)|\bexploit\b/i;
/** The judgment tags the same way, from the clearest wording only (Brett: apply all by itself, 2026-12-09). */
export function judgmentTags(card) {
  const type = card.type ?? "", text = card.text ?? "", plain = noReminder(text), out = new Set();
  if (/\b(?:destroy|exile) all (?:other |non\w+ )?(?:creatures|nonland permanents|permanents|artifacts|enchantments)|all creatures get -|each creature (?:gets|takes)|deals? (?:\d+|X) damage to each (?:other |non\w+ )?creature|creatures (?:target player|your opponents|target opponent) controls? get -|return (?:each|all) (?:creature|nonland permanent)s?|exile each other/i.test(plain)) out.add("wipe");
  if (/(?:return|put) (?:up to \w+ )?(?:target |another target )?(?:[\w-]+ )*?(?:creature|artifact creature) cards?[^.\n]{0,60}graveyard[^.\n]{0,40}(?:to|into|onto) (?:the battlefield|play)|when (?:enchanted|that|target) creature dies[^.\n]*return (?:it|that card) to (?:the battlefield|play)/i.test(plain)) out.add("reanimate");
  if (SAC_CREATURE.test(plain)) out.add("sacoutlet");
  if (!/\bLand\b/.test(type) && /(?:^|\n|: |, |\. )(?:[^\n]*?: )?(?:you )?adds? (?:one mana of any|[WUBRGC]{1,6}\b|X mana|an amount)|Treasure token|Eldrazi Spawn token|Powerstone token|put (?:a|up to \w+) [^.\n]*land cards?[^.\n]* into play|you may play an additional land/i.test(plain)) out.add("ramp");
  return out;
}

const ORDER = ["W", "U", "B", "R", "G"], BASIC = { Plains: "W", Island: "U", Swamp: "B", Mountain: "R", Forest: "G" };
/** The colors a land can make, in WUBRG order (Brett, 2026-12-09): mana it adds, its basic land types, the lands it fetches
 *  (a fetch for any basic-typed land, or a Treasure, counts as all five), "any color" = all five, colorless only = none. */
export function landColors(card) {
  const type = (card.type ?? "").split(" // ")[0], plain = noReminder(card.text ?? "");
  if (!/\bLand\b/.test(type)) return [];
  const set = new Set();
  for (const [k, v] of Object.entries(BASIC)) if (new RegExp("\\b" + k + "\\b").test(type)) set.add(v);
  for (const p of plain.split(/[\n.]/)) {
    const m = /\badds?\b(.*)/i.exec(p);
    if (m) {
      const rest = m[1];
      if (/any color|any one color|any type/i.test(rest) && !/combination|^[^:]*[0-9][^:]*:/i.test(p) && !/Spend this mana only/i.test(plain)) ORDER.forEach((k) => set.add(k));
      else if (/combination of/i.test(rest)) { for (const k of ORDER) if (new RegExp("\\b" + k + "\\b").test(rest)) set.add(k); }
      else if (!/chosen|a color|color of/i.test(rest)) for (const w of rest.replace(/[^A-Za-z0-9 ]/g, " ").split(/\s+/).filter(Boolean)) { if (/^(or|and)$/i.test(w)) continue; if (/^[WUBRGC0-9X]+$/.test(w)) { for (const ch of w) if (ORDER.includes(ch)) set.add(ch); } else break; }
    }
    if (/Search your library for/i.test(p)) {
      if (/basic-typed land/i.test(p) && !/Spend this mana only/i.test(plain)) ORDER.forEach((k) => set.add(k));
      for (const [k, v] of Object.entries(BASIC)) if (new RegExp("\\b" + k + "\\b").test(p)) set.add(v);
    }
    if (/^[^:]*T[^:]*:[^.]*Create a Treasure token/i.test(p) && !/Spend this mana only/i.test(plain)) ORDER.forEach((k) => set.add(k));
  }
  return ORDER.filter((k) => set.has(k));
}

/** The pool's color field for a list of colors: one letter, M + letters for two to four, H + letters for all five. */
export const colorField = (ls) => (ls.length === 0 ? "" : ls.length === 1 ? ls[0] : (ls.length === 5 ? "H" : "M") + ls.join(""));
