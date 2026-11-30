package forge.tbld;

import forge.ai.ComputerUtilMana;
import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.card.CardStateName;
import forge.game.card.CounterEnumType;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Placeholder cards that the old decklists use most, third batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards3Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Academy Nuisance", "Ancient Seal", "Arbor Loft", "Basilica Guildmage",
            "Bestial Rancor", "Birthing Slime", "Bloodletting Ritual", "Bridle the Insolent",
            "Briar Scarp", "Bronze Bell Shrine", "Callous Oppression", "Commanders Bauble",
            "Corpsebind", "Curiosity Charm", "Cyber-Enhanced Tyranno", "Deft Disruption",
            "Dross Gorgon", "Emberform Changeling", "Eremite Shelter", "Fellowship Charm",
            "Flense", "Foreboding Entrance", "From the Furnace", "Fungus Gorge",
            "Goblin Monarch", "Grumpy Squatters", "Heartland Thicket", "Hedron Field",
            "Industry Charm", "Jace Prodigious Telepath", "Jealous Changeling", "Karn Solemn Voyager",
            "League Electro-Reactor", "Look Upon the Dark", "Magus of Silent Stone", "Maim",
            "Mossy Dell", "Prophesied Calamity", "Purelight Cleric", "Riddlespeaker",
            "Seething Crater", "Shambling Corpse", "Shattering Blow", "Skittering Infestor",
            "Sleuthing Woodsman", "Spite Charm", "Stitchers Laboratory", "Sudden Disintegration",
            "Sulfur Charm", "Thundering Charge", "Ulamog the Insatiable", "Victory Scene",
            "Wealthy Prelate", "Winding Waterway", "Zen");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static Predicate<GameEntity> called(final String name) {
        return e -> named(e, name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private Card first(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).findFirst().orElse(null);
    }

    private int clues(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().startsWith("Clue")).count();
    }

    /** The opponent casts the card from their hand, leaving it on the stack. */
    private SpellAbility oppCasts(final String name, final GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private boolean canCast(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(current(spell), p);
    }

    private boolean canPlay(final SpellAbility sa) {
        sa.setActivatingPlayer(sa.getHostCard().getController());
        return sa.canPlay();
    }

    private boolean canPay(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilCost.canPayCost(sa, p, false)
                && ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    /** What each of the card's mana abilities produces, separated by "|". */
    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
    }

    private static int stun(final Card c) {
        return c.getCounters(CounterEnumType.STUN);
    }

    /** Counts the cards looked at by scry. */
    public static final class Scries {
        int total;

        @com.google.common.eventbus.Subscribe
        public void onScry(final forge.game.event.GameEventScry e) {
            total += e.toTop() + e.toBottom();
        }
    }

    private Scries scries() {
        final Scries s = new Scries();
        game.subscribeToEvents(s);
        return s;
    }

    /** Destroys the permanent the way a destroy effect does, so its leaves-the-battlefield triggers run. */
    private void destroy(final Card c) {
        game.copyLastState();
        final forge.game.card.CardZoneTable table = new forge.game.card.CardZoneTable(game.getLastStateBattlefield(),
                game.getLastStateGraveyard());
        final Map<forge.game.ability.AbilityKey, Object> params = forge.game.ability.AbilityKey.newMap();
        params.put(forge.game.ability.AbilityKey.InternalTriggerTable, table);
        game.getAction().destroy(current(c), null, false, params);
        table.triggerChangesZoneAll(game, null);
        resolve();
    }

    /** Puts the top card of the library into the graveyard, as a mill does. */
    private Card mill(final Player p) {
        final Card top = p.getZone(ZoneType.Library).get(0);
        game.getAction().moveToGraveyard(top, null);
        game.copyLastState();
        return current(top);
    }

    private void addCounters(final Card c, final CounterEnumType type, final int n) {
        current(c).addCounterInternal(type, n, me, false, null, null);
    }

    // ---- Lands -------

    /** Only one per deck; adds two colours. */
    private void oneOfLand(final String name, final String colours) {
        newGame();
        final forge.item.PaperCard pc = forge.StaticData.instance().getCommonCards().getCard(name);
        AssertJUnit.assertEquals("a deck may contain only one", Integer.valueOf(1), forge.deck.DeckFormat.canHaveSpecificNumberInDeck(pc));
        final Card land = enter(name, me);
        AssertJUnit.assertFalse(current(land).isTapped());
        AssertJUnit.assertEquals("Combo " + colours + "|", produces(land));
    }

    @Test
    public void bronzeBellShrine() {
        oneOfLand("Bronze Bell Shrine", "R W");
    }

    @Test
    public void heartlandThicket() {
        oneOfLand("Heartland Thicket", "R G");
    }

    /** Enters tapped if a land card is in my graveyard; T, sacrifice: fetch one of two types, untapped; can't be countered. */
    private void fetchLand(final String name, final String a, final String b, final String decoy) {
        newGame();
        final Card untapped = enter(name, me);
        AssertJUnit.assertFalse("no land in my graveyard: untapped", current(untapped).isTapped());
        grave("Mountain".equals(a) ? "Forest" : "Swamp", opp);
        AssertJUnit.assertFalse("a land in their graveyard: untapped", current(enter(name, me)).isTapped());
        grave(decoy, me);
        AssertJUnit.assertTrue("a land in my graveyard: tapped", current(enter(name, me)).isTapped());

        newGame();
        library(me, decoy, a, b);
        final Card land = enter(name, me);
        AssertJUnit.assertFalse(ability(current(land), "Search").isCounterableBy(null));
        choices(me).prefer = called(decoy).or(called(a)).or(called(b));
        activate(land, "Search");
        AssertJUnit.assertTrue(in(land, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not the " + decoy, 0, countNamed(me, ZoneType.Battlefield, decoy));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, a) + countNamed(me, ZoneType.Battlefield, b));
        AssertJUnit.assertTrue("untapped", me.getCardsIn(ZoneType.Battlefield).stream().noneMatch(Card::isTapped));
    }

    @Test
    public void windingWaterway() {
        fetchLand("Winding Waterway", "Plains", "Island", "Swamp");
        newGame();
        library(me, "Island");
        activate(enter("Winding Waterway", me), "Search");
        AssertJUnit.assertEquals("an Island is a legal choice", 1, countNamed(me, ZoneType.Battlefield, "Island"));
    }

    @Test
    public void forebodingEntrance() {
        fetchLand("Foreboding Entrance", "Swamp", "Mountain", "Forest");
        newGame();
        library(me, "Mountain");
        activate(enter("Foreboding Entrance", me), "Search");
        AssertJUnit.assertEquals("a Mountain is a legal choice", 1, countNamed(me, ZoneType.Battlefield, "Mountain"));
    }

    @Test
    public void fungusGorge() {
        newGame();
        AssertJUnit.assertEquals("Combo B G|", produces(hand("Fungus Gorge", me)));
        final Card first = enter("Fungus Gorge", me);
        AssertJUnit.assertTrue("no basic-typed lands: tapped", current(first).isTapped());
        AssertJUnit.assertEquals("gain 1 life when it enters", 21, me.getLife());
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("one basic land (and the Gorge): tapped", current(enter("Fungus Gorge", me)).isTapped());
        lands("Forest", 1, me);
        AssertJUnit.assertFalse("two or more basic-typed lands: untapped", current(enter("Fungus Gorge", me)).isTapped());
        AssertJUnit.assertEquals(23, me.getLife());
        // An Arbor Loft (Forest Plains) is a basic-typed land
        newGame();
        enter("Arbor Loft", me);
        lands("Swamp", 1, me);
        AssertJUnit.assertFalse("a land with a basic land type counts", current(enter("Fungus Gorge", me)).isTapped());
    }

    @Test
    public void mossyDell() {
        newGame();
        final Card dell = enter("Mossy Dell", me);
        AssertJUnit.assertTrue("enters tapped", current(dell).isTapped());
        AssertJUnit.assertEquals("gain 2 life when it enters", 22, me.getLife());
        AssertJUnit.assertEquals("G|", produces(dell));
        newGame();
        lands("Forest", 2, me);
        final Card c = hand("Mossy Dell", me);
        final int before = count(me, ZoneType.Hand);
        activate(c, "Cycling");
        AssertJUnit.assertTrue("cycled", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", before, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("gain 2 life when you discard it", 22, me.getLife());
        newGame();
        final Card d = hand("Mossy Dell", me);
        discard(me, d);
        AssertJUnit.assertEquals("gain 2 life when it is discarded, however", 22, me.getLife());
    }

    @Test
    public void arborLoft() {
        newGame();
        final Card swamp = lands("Swamp", 1, me).get(0);
        choices(me).prefer = called("Swamp");
        final Card land = enter("Arbor Loft", me);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("a stun counter on the chosen land", 1, stun(current(swamp)));
        AssertJUnit.assertEquals(0, stun(current(land)));
        AssertJUnit.assertTrue(current(land).getType().hasSubtype("Forest") && current(land).getType().hasSubtype("Plains"));
        AssertJUnit.assertTrue(produces(land), produces(land).contains("G") && produces(land).contains("W"));

        newGame();
        final Scries s = scries();
        final Card c = hand("Arbor Loft", me);
        activate(c, "Scry 2");
        AssertJUnit.assertEquals("scry 2", 2, s.total);
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
    }

    @Test
    public void eremiteShelter() {
        newGame();
        lands("Island", 2, me);
        lands("Forest", 4, opp);
        final Card shelter = enter("Eremite Shelter", me);
        AssertJUnit.assertEquals("C|", produces(shelter));
        // The next creature spell can't be countered
        final Card first = hand("Arbor Elf", me);
        final SpellAbility firstSa = put(me, first.getFirstSpellAbility(), null);
        oppCastsScatter(firstSa);
        resolve();
        AssertJUnit.assertTrue("the first creature spell isn't countered", in(first, ZoneType.Battlefield));
        // Only the next one
        lands("Island", 2, me);
        final Card second = hand("Arbor Elf", me);
        final SpellAbility secondSa = put(me, second.getFirstSpellAbility(), null);
        oppCastsScatter(secondSa);
        resolve();
        AssertJUnit.assertTrue("the second one is countered", in(second, ZoneType.Graveyard));

        // Without the land, the first is countered
        newGame();
        lands("Island", 2, me);
        lands("Forest", 4, opp);
        final Card plain = hand("Arbor Elf", me);
        oppCastsScatter(put(me, plain.getFirstSpellAbility(), null));
        resolve();
        AssertJUnit.assertTrue(in(plain, ZoneType.Graveyard));
    }

    private void oppCastsScatter(final SpellAbility target) {
        final Card scatter = hand("Essence Scatter", opp);
        lands("Island", 2, opp);
        put(opp, scatter.getFirstSpellAbility(), targeting(target));
    }

    @Test
    public void eremiteShelterNoncreature() {
        newGame();
        lands("Island", 2, opp);
        enter("Eremite Shelter", me);
        // A noncreature spell is not protected: Annul counters an artifact spell
        lands("Mountain", 1, me);
        final Card totem = hand("Sentinel Totem", me);
        final SpellAbility sa = put(me, totem.getFirstSpellAbility(), null);
        put(opp, hand("Annul", opp).getFirstSpellAbility(), targeting(sa));
        resolve();
        AssertJUnit.assertTrue("an artifact spell is countered", in(totem, ZoneType.Graveyard));
    }

    @Test
    public void seethingCrater() {
        newGame();
        final Card crater = enter("Seething Crater", me);
        AssertJUnit.assertEquals("lose 1 life when it enters", 19, me.getLife());
        lands("Mountain", 1, me);
        mana(crater, "Add RR");
        AssertJUnit.assertEquals("RR", 2, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.RED));

        // Discard: sorcery damage doubled this turn
        newGame();
        lands("Mountain", 4, me);
        final Card c = hand("Seething Crater", me);
        final Card jab = hand("Flame Jab", me);
        final SpellAbility ability = ability(c, "twice that much");
        cast(me, ability, null);
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
        cast(jab, opp);
        AssertJUnit.assertEquals("Flame Jab deals 2 instead of 1", 18, opp.getLife());

        newGame();
        lands("Mountain", 4, me);
        cast(hand("Flame Jab", me), opp);
        AssertJUnit.assertEquals("without it, 1", 19, opp.getLife());
    }

    @Test
    public void seethingCraterOnlyForSorceries() {
        newGame();
        lands("Mountain", 6, me);
        final Card c = hand("Seething Crater", me);
        cast(me, ability(c, "twice that much"), null);
        final Card fighter = creature("Ornithopter", me);
        damage(fighter, opp, 1, false);
        AssertJUnit.assertEquals("damage from a permanent isn't doubled", 19, opp.getLife());
    }

    // ---- Double-faced cards -------

    @Test
    public void sleuthingWoodsman() {
        newGame();
        game.setDayTime(true);
        final Card w = creature("Sleuthing Woodsman", me);
        AssertJUnit.assertEquals("investigate when it enters", 1, clues(me));
        AssertJUnit.assertEquals("2/2", 202, pt(current(w)));
        AssertJUnit.assertTrue(current(w).hasKeyword(Keyword.DAYBOUND));
        attack(me, null, w);
        AssertJUnit.assertEquals("investigate when it deals combat damage to a player", 2, clues(me));

        // Night: Gleeful Predator
        newGame();
        game.setDayTime(true);
        final Card w2 = creature("Sleuthing Woodsman", me);
        game.setDayTime(false);
        resolve();
        AssertJUnit.assertEquals("Gleeful Predator", current(w2).getName());
        AssertJUnit.assertEquals("4/4", 404, pt(current(w2)));
        AssertJUnit.assertTrue(current(w2).hasKeyword(Keyword.NIGHTBOUND));
        AssertJUnit.assertEquals("no new Clue from transforming to the back", 1, clues(me));
        lands("Island", 2, me);
        final Card victim = creature("Arbor Elf", opp);
        final Card bystander = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim);
        final Card clue = first(me, ZoneType.Battlefield, "Clue Token");
        activate(clue, "Scan");
        AssertJUnit.assertEquals("sacrificed the Clue", 0, clues(me));
        AssertJUnit.assertTrue("fights up to one other target creature", in(victim, ZoneType.Graveyard));
        AssertJUnit.assertEquals("took 1 damage", 1, current(w2).getDamage());
        AssertJUnit.assertTrue("the other creature isn't touched", in(bystander, ZoneType.Battlefield) && current(bystander).getDamage() == 0);

        // Day again: transforms back and investigates
        game.setDayTime(true);
        resolve();
        AssertJUnit.assertEquals("Sleuthing Woodsman", current(w2).getName());
        AssertJUnit.assertEquals("investigate when it transforms into Sleuthing Woodsman", 1, clues(me));
    }

    @Test
    public void sleuthingWoodsmanBackFightsNothing() {
        newGame();
        game.setDayTime(false);
        final Card w = creature("Sleuthing Woodsman", me);
        resolve();
        AssertJUnit.assertEquals("Gleeful Predator", current(w).getName());
        lands("Island", 2, me);
        choices(me).targets = List.of();
        addToken("tbld_c_e_clue_scan", me);
        final Card victim = creature("Woolly Thoctar", opp);
        activate(first(me, ZoneType.Battlefield, "Clue Token"), "Scan");
        AssertJUnit.assertEquals("up to one: no target, no fight", 0, current(victim).getDamage());
    }

    @Test
    public void grumpySquatters() {
        newGame();
        final Card a = creature("Grumpy Squatters", me);
        final Card b = creature("Grumpy Squatters", me);
        activate(a, "Put three", b);
        AssertJUnit.assertTrue("sacrificed", in(a, ZoneType.Graveyard));
        AssertJUnit.assertEquals("three counters then remove them all and transform", "Jovial Gadabout", current(b).getName());
        AssertJUnit.assertEquals("counters removed", 0, p1p1(current(b)));
        AssertJUnit.assertEquals("4/4", 404, pt(current(b)));
        // T: Add GG
        mana(b, "Add GG");
        AssertJUnit.assertEquals("GG", 2, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.GREEN));
        current(b).setTapped(false);
        // End step: a +1/+1 counter on each other creature
        final Card elf = creature("Woolly Thoctar", me);
        final Card oppElf = creature("Arbor Elf", opp);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("each other creature I control", 1, p1p1(current(elf)));
        AssertJUnit.assertEquals("not the Gadabout itself", 0, p1p1(current(b)));
        AssertJUnit.assertEquals("not their creatures", 0, p1p1(current(oppElf)));
    }

    @Test
    public void grumpySquattersThreeCounters() {
        newGame();
        final Card egg = creature("Grumpy Squatters", me);
        addCounters(egg, CounterEnumType.P1P1, 2);
        resolve();
        AssertJUnit.assertEquals("two counters: no transform", "Grumpy Squatters", current(egg).getName());
        AssertJUnit.assertEquals("3/3", 303, pt(current(egg)));
        addCounters(egg, CounterEnumType.P1P1, 1);
        resolve();
        AssertJUnit.assertEquals("three counters: transforms", "Jovial Gadabout", current(egg).getName());
        AssertJUnit.assertEquals(0, p1p1(current(egg)));
        // Only Eggs are targets
        newGame();
        final Card e = creature("Grumpy Squatters", me);
        final Card other = creature("Arbor Elf", me);
        final SpellAbility sa = ability(current(e), "Put three");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("Arbor Elf is not an Egg", sa.canTarget(other));
        AssertJUnit.assertTrue(sa.canTarget(e));
    }

    @Test
    public void victoryScene() {
        newGame();
        library(me, "Ornithopter", "Arbor Elf");
        choices(me).prefer = called("Ornithopter");
        final Card land = enter("Victory Scene", me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("W|", produces(land));
        AssertJUnit.assertEquals("scan exiles one of the top two", 1, countNamed(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals("the other stays on top", "Arbor Elf", me.getZone(ZoneType.Library).get(0).getName());

        // Back face: Path to Redemption
        newGame();
        lands("Plains", 2, me);
        final Card c = hand("Victory Scene", me);
        final SpellAbility back = current(c).getAllPossibleAbilities(me, false).stream()
                .filter(sa -> sa.isSpell() && sa.getCardState().getName().equals("Path to Redemption")).findFirst().orElseThrow();
        final Card victim = creature("Arbor Elf", opp);
        library(opp, "Ashen Stronghold", "Forest");
        choices(opp).prefer = called("Forest").or(called("Ashen Stronghold"));
        cast(me, back, targeting(victim));
        AssertJUnit.assertTrue("exiled? no: the creature goes to the bottom of its owner's library", in(victim, ZoneType.Library));
        AssertJUnit.assertEquals("on the bottom", "Arbor Elf", opp.getZone(ZoneType.Library).get(count(opp, ZoneType.Library) - 1).getName());
        final Card land2 = first(opp, ZoneType.Battlefield, "Forest");
        AssertJUnit.assertNotNull("their controller fetched a basic-typed land", land2);
        AssertJUnit.assertTrue("tapped", land2.isTapped());
        AssertJUnit.assertEquals("not the land without a basic type", 0, countNamed(opp, ZoneType.Battlefield, "Ashen Stronghold"));
    }

    @Test
    public void hedronField() {
        newGame();
        final Card land = enter("Hedron Field", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        current(land).setTapped(false);
        mana(land, "Add CC");
        AssertJUnit.assertEquals("CC", 2, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertEquals("pay 2 life", 18, me.getLife());

        // Back face: Scour from Existence, 7, flash
        newGame();
        lands("Swamp", 7, me);
        final Card c = hand("Hedron Field", me);
        AssertJUnit.assertTrue("a flash sorcery", c.getState(CardStateName.Backside).getType().hasSupertype(forge.card.CardType.Supertype.Flash));
        final SpellAbility back = current(c).getAllPossibleAbilities(me, false).stream()
                .filter(sa -> sa.isSpell() && sa.getCardState().getName().equals("Scour from Existence")).findFirst().orElseThrow();
        final Card target = creature("Ornithopter", opp);
        cast(me, back, targeting(target));
        AssertJUnit.assertTrue("exiles target permanent", in(target, ZoneType.Exile));
        AssertJUnit.assertEquals("cost 7", 0, me.getCardsIn(ZoneType.Battlefield).stream().filter(l -> !l.isTapped()).count());

        newGame();
        lands("Swamp", 6, me);
        final Card c6 = hand("Hedron Field", me);
        final SpellAbility back6 = current(c6).getAllPossibleAbilities(me, false).stream()
                .filter(sa -> sa.isSpell() && sa.getCardState().getName().equals("Scour from Existence")).findFirst().orElseThrow();
        AssertJUnit.assertFalse("six isn't enough", canPay(back6, me));
    }

    // ---- Sorceries, charms and counterspells -------

    @Test
    public void fromTheFurnace() {
        newGame();
        lands("Mountain", 2, me);
        lands("Swamp", 2, me);
        final Card edict = grave("Sinister Edict", me);
        final Card growth = grave("Giant Growth", me);
        final Card theirs = grave("Sinister Edict", opp);
        final Card victim = creature("Arbor Elf", opp);
        final Card furnace = hand("From the Furnace", me);
        AssertJUnit.assertTrue("a flash sorcery", furnace.hasFlashSupertype());
        AssertJUnit.assertFalse("an instant can't be targeted", furnace.getFirstSpellAbility().canTarget(growth));
        AssertJUnit.assertFalse("neither can a card in their graveyard", canTargetBy(furnace, theirs));
        cast(furnace, edict);
        AssertJUnit.assertTrue("the sorcery gains flashback", current(edict).hasKeyword(Keyword.FLASHBACK));
        AssertJUnit.assertFalse(current(growth).hasKeyword(Keyword.FLASHBACK));
        AssertJUnit.assertFalse(current(theirs).hasKeyword(Keyword.FLASHBACK));
        // The flashback cost is its mana cost
        final SpellAbility fb = alternative(edict, SpellAbility::isFlashback);
        AssertJUnit.assertEquals("BB", fb.getPayCosts().getTotalMana().toString().replace(" ", ""));
        cast(me, fb, targeting(opp));
        AssertJUnit.assertTrue("Sinister Edict made them sacrifice", in(victim, ZoneType.Graveyard));
        AssertJUnit.assertTrue("flashback exiles it", in(edict, ZoneType.Exile));
    }

    private boolean canTargetBy(final Card spell, final GameObject target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(spell.getController());
        return sa.canTarget(target);
    }

    @Test
    public void fromTheFurnaceThisTurnOnly() {
        newGame();
        lands("Mountain", 2, me);
        final Card edict = grave("Sinister Edict", me);
        cast(hand("From the Furnace", me), edict);
        AssertJUnit.assertTrue(current(edict).hasKeyword(Keyword.FLASHBACK));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("only this turn", current(edict).hasKeyword(Keyword.FLASHBACK));
    }

    @Test
    public void fromTheFurnaceOverload() {
        newGame();
        lands("Mountain", 6, me);
        final Card a = grave("Sinister Edict", me);
        final Card b = grave("Flame Jab", me);
        final Card growth = grave("Giant Growth", me);
        final Card theirs = grave("Sinister Edict", opp);
        final Card furnace = hand("From the Furnace", me);
        final SpellAbility overload = alternative(furnace, sa -> sa.isAlternativeCost(forge.game.spellability.AlternativeCost.Overload));
        AssertJUnit.assertFalse("overload doesn't target", overload.usesTargeting());
        cast(me, overload, null);
        AssertJUnit.assertTrue("each sorcery card in my graveyard", current(a).hasKeyword(Keyword.FLASHBACK)
                && current(b).hasKeyword(Keyword.FLASHBACK));
        AssertJUnit.assertFalse(current(growth).hasKeyword(Keyword.FLASHBACK));
        AssertJUnit.assertFalse("not theirs", current(theirs).hasKeyword(Keyword.FLASHBACK));
        AssertJUnit.assertEquals("five plus one for the Phyrexian R, paid with lands", 0,
                me.getCardsIn(ZoneType.Battlefield).stream().filter(l -> !l.isTapped()).count());

        newGame();
        lands("Mountain", 5, me);
        final Card f2 = hand("From the Furnace", me);
        final SpellAbility ov2 = alternative(f2, sa -> sa.isAlternativeCost(forge.game.spellability.AlternativeCost.Overload));
        ov2.setActivatingPlayer(me);
        AssertJUnit.assertTrue("five lands and 2 life", canPay(ov2, me));
        newGame();
        lands("Mountain", 4, me);
        final SpellAbility ov3 = alternative(hand("From the Furnace", me), sa -> sa.isAlternativeCost(forge.game.spellability.AlternativeCost.Overload));
        AssertJUnit.assertFalse("four lands is not enough", canPay(ov3, me));
    }

    @Test
    public void ancientSeal() {
        newGame();
        final Card mine = grave("Ornithopter", me);
        final Card theirs = grave("Arbor Elf", opp);
        final Card seal = enter("Ancient Seal", me);
        AssertJUnit.assertTrue(in(mine, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("at my end step all cards from all graveyards are exiled", in(mine, ZoneType.Exile) && in(theirs, ZoneType.Exile));
        AssertJUnit.assertTrue(in(seal, ZoneType.Battlefield));
        AssertJUnit.assertFalse("can't be activated at flash speed", canPlay(ability(current(seal), "Draw a card")));
        // A card that goes to a graveyard later in that turn isn't exiled until the next end step
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("not at the opponent's end step", in(mine, ZoneType.Exile) && in(theirs, ZoneType.Exile));
        final int cards = count(me, ZoneType.Hand);
        AssertJUnit.assertTrue("in my main phase", canPlay(ability(current(seal), "Draw a card")));
        activate(seal, "Draw a card");
        AssertJUnit.assertEquals("draw a card", cards + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(seal, ZoneType.Graveyard));
        AssertJUnit.assertTrue("when it leaves, the cards go to their owners' graveyards",
                in(mine, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals(me, current(mine).getZone().getPlayer());
        AssertJUnit.assertEquals(opp, current(theirs).getZone().getPlayer());
    }

    @Test
    public void sulfurCharm() {
        newGame();
        lands("Mountain", 3, me);
        choices(me).modes.add("Destroy target artifact creature");
        final Card art = creature("Ornithopter", opp);
        final Card elf = creature("Arbor Elf", opp);
        cast(hand("Sulfur Charm", me), elf, art);
        AssertJUnit.assertTrue("destroyed the artifact creature", in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not a nonartifact creature", in(elf, ZoneType.Battlefield));
    }

    @Test
    public void sulfurCharmCombatDamage() {
        newGame();
        lands("Mountain", 3, me);
        final Card src = creature("Ornithopter", opp);
        final Card mine = creature("Arbor Elf", me);
        AssertJUnit.assertTrue("normally preventable", src.canDamagePrevented(me, true));
        choices(me).modes.add("can't be prevented");
        cast(hand("Sulfur Charm", me));
        AssertJUnit.assertFalse("combat damage dealt to a player can't be prevented", src.canDamagePrevented(me, true));
        AssertJUnit.assertFalse("any player", src.canDamagePrevented(opp, true));
        AssertJUnit.assertTrue("combat damage to a creature can", src.canDamagePrevented(mine, true));
        AssertJUnit.assertTrue("noncombat damage to a player can", src.canDamagePrevented(me, false));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("only this turn", src.canDamagePrevented(me, true));
    }

    @Test
    public void sulfurCharmDeathBurn() {
        newGame();
        lands("Mountain", 3, me);
        final Card elf = creature("Arbor Elf", me);
        final Card feeder = creature("Carrion Feeder", me);
        final Card token = addToken("r_1_1_goblin", me);
        choices(me).modes.add("nontoken creature you control dies");
        cast(hand("Sulfur Charm", me));
        // A token dying: nothing
        kill(token);
        AssertJUnit.assertEquals("a token", 20, opp.getLife());
        // A creature the opponent controls dying: nothing
        final Card theirs = creature("Arbor Elf", opp);
        kill(theirs);
        AssertJUnit.assertEquals("their creature", 20, opp.getLife());
        // A creature sacrificed: nothing
        feeder.setSickness(false);
        choices(me).prefer = called("Arbor Elf");
        activate(feeder, "Sacrifice a creature");
        choices(me).prefer = null;
        AssertJUnit.assertTrue("the Elf was sacrificed", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("sacrificed", 20, opp.getLife());
        // A nontoken creature of mine that dies: 2 damage
        kill(feeder);
        AssertJUnit.assertEquals("dies, not sacrificed", 18, opp.getLife());
        kill(creature("Woolly Thoctar", me));
        AssertJUnit.assertEquals("again", 16, opp.getLife());
        // Only this turn
        playUntil(opp, PhaseType.MAIN1);
        kill(creature("Woolly Thoctar", me));
        AssertJUnit.assertEquals("only this turn", 16, opp.getLife());
    }

    @Test
    public void prophesiedCalamity() {
        newGame();
        lands("Swamp", 7, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Woolly Thoctar", me);
        final Card c = creature("Ornithopter", opp);
        final Card keep = creature("Ornithopter", opp);
        kill(keep); // already dead: doesn't count
        cast(hand("Prophesied Calamity", me));
        AssertJUnit.assertTrue("all creatures destroyed", in(a, ZoneType.Graveyard) && in(b, ZoneType.Graveyard) && in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("I lose 2", 18, me.getLife());
        AssertJUnit.assertEquals("they lose 1", 19, opp.getLife());
    }

    @Test
    public void prophesiedCalamityNoCreatures() {
        newGame();
        lands("Swamp", 7, me);
        creature("Woolly Thoctar", opp);
        creature("Arbor Elf", opp);
        creature("Ornithopter", opp);
        cast(hand("Prophesied Calamity", me));
        AssertJUnit.assertEquals("none of mine", 20, me.getLife());
        AssertJUnit.assertEquals("three of theirs", 17, opp.getLife());
    }

    @Test
    public void prophesiedCalamityForetell() {
        newGame();
        lands("Swamp", 2, me);
        final Card c = hand("Prophesied Calamity", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.FORETELL));
        final Card victim = creature("Woolly Thoctar", opp);
        cast(me, current(c).getAllSpellAbilities().stream().filter(SpellAbility::isForetelling).findFirst().orElseThrow(), null);
        AssertJUnit.assertTrue("exiled", in(c, ZoneType.Exile));
        playUntil(me, PhaseType.MAIN1);
        lands("Swamp", 4, me);
        final SpellAbility foretold = alternative(c, SpellAbility::isForetold);
        AssertJUnit.assertEquals("foretell cost 2BB", 4, foretold.getPayCosts().getTotalMana().getCMC());
        cast(me, foretold, null);
        AssertJUnit.assertTrue(in(victim, ZoneType.Graveyard));
        AssertJUnit.assertEquals("they lose 1", 19, opp.getLife());
    }

    @Test
    public void leagueElectroReactor() {
        newGame();
        final Card land = enter("League Electro-Reactor", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        current(land).setTapped(false);
        lands("Mountain", 1, me);
        mana(land, "Add UR");
        AssertJUnit.assertEquals("U", 1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals("R", 1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.RED));
    }

    @Test
    public void leagueElectroReactorDamage() {
        newGame();
        final Card reactor = enter("League Electro-Reactor", me);
        current(reactor).setTapped(false);
        lands("Island", 1, me);
        lands("Mountain", 3, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card orn = creature("Ornithopter", opp);
        final Card bystander = creature("Woolly Thoctar", opp);
        final SpellAbility sa = ability(current(reactor), "deals 2 damage");
        AssertJUnit.assertTrue("can't be activated at flash speed", sa.getRestrictions().isSorcerySpeed());
        sa.setXManaCostPaid(2);
        AssertJUnit.assertEquals("X plus one targets", 3, sa.getMinTargets());
        cast(me, sa, targeting(opp, elf, orn, bystander));
        AssertJUnit.assertEquals("2 damage to the player", 18, opp.getLife());
        AssertJUnit.assertTrue("2 damage kills both", in(elf, ZoneType.Graveyard) && in(orn, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the fourth isn't a target", in(bystander, ZoneType.Battlefield) && current(bystander).getDamage() == 0);
        AssertJUnit.assertTrue("sacrificed", in(reactor, ZoneType.Graveyard));
    }

    @Test
    public void leagueElectroReactorZero() {
        newGame();
        final Card reactor = enter("League Electro-Reactor", me);
        current(reactor).setTapped(false);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        final SpellAbility sa = ability(current(reactor), "deals 2 damage");
        sa.setXManaCostPaid(0);
        AssertJUnit.assertEquals("one target", 1, sa.getMinTargets());
        cast(me, sa, targeting(opp));
        AssertJUnit.assertEquals(18, opp.getLife());
    }

    @Test
    public void shatteringBlow() {
        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card art = creature("Ornithopter", opp);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).modes.add("Exile target artifact");
        final Card blow = hand("Shattering Blow", me);
        AssertJUnit.assertFalse("only artifacts", canTargetBy(blow, elf) && !current(elf).isArtifact());
        cast(blow, art);
        AssertJUnit.assertTrue("exiled the artifact", in(art, ZoneType.Exile));
        AssertJUnit.assertTrue(in(elf, ZoneType.Battlefield));
        // The second mode, paid with W
        final Card thoctar = creature("Woolly Thoctar", me);
        choices(me).modes.add("gets +2/+0");
        cast(hand("Shattering Blow", me), thoctar);
        AssertJUnit.assertEquals("+2/+0", 804, pt(current(thoctar)));
        AssertJUnit.assertTrue("first strike", current(thoctar).hasKeyword(Keyword.FIRST_STRIKE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 604, pt(current(thoctar)));
        AssertJUnit.assertFalse(current(thoctar).hasKeyword(Keyword.FIRST_STRIKE));
    }

    @Test
    public void ulamogTheInsatiable() {
        newGame();
        for (int i = 0; i < 15; i++) {
            addCardToZone("Woolly Thoctar", opp, ZoneType.Library);
        }
        lands("Swamp", 10, me);
        lands("Island", 2, opp);
        final Card u = hand("Ulamog the Insatiable", me);
        AssertJUnit.assertEquals(25, count(opp, ZoneType.Library));
        final int mine = count(me, ZoneType.Library);
        final SpellAbility spell = put(me, u.getFirstSpellAbility(), null);
        // It can't be countered
        final Card scatter = hand("Essence Scatter", opp);
        put(opp, scatter.getFirstSpellAbility(), targeting(spell));
        resolve();
        AssertJUnit.assertTrue("not countered", in(u, ZoneType.Battlefield));
        AssertJUnit.assertEquals("exile the top ten of the opponent's library", 15, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(10, count(opp, ZoneType.Exile) - 0);
        AssertJUnit.assertEquals("not mine", mine, count(me, ZoneType.Library));
        AssertJUnit.assertTrue(current(u).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertEquals("10/10", 1010, pt(current(u)));
        // Attack
        current(u).setSickness(false);
        attack(me, null, u);
        AssertJUnit.assertEquals("whenever this attacks, exile ten more", 5, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(10, opp.getLife());
    }

    @Test
    public void bridleTheInsolent() {
        newGame();
        final Card red = creature("Akroan Crusader", opp);
        final Card idle = creature("Akroan Crusader", opp);
        final Card green = creature("Arbor Elf", opp);
        choices(opp).attackers = List.of(red, green);
        playUntil(opp, PhaseType.COMBAT_DECLARE_BLOCKERS);
        final Card bridle = hand("Bridle the Insolent", me);
        lands("Island", 3, me);
        AssertJUnit.assertTrue(bridle.hasFlashSupertype());
        AssertJUnit.assertTrue(current(red).isAttacking());
        AssertJUnit.assertTrue("an attacking red creature", canTargetBy(bridle, red));
        AssertJUnit.assertFalse("not a red creature that isn't attacking", canTargetBy(bridle, idle) && !current(idle).isAttacking());
        AssertJUnit.assertFalse("not a green attacker", canTargetBy(bridle, green));
        cast(bridle, red);
        AssertJUnit.assertEquals("I control it", me, current(red).getController());
        AssertJUnit.assertFalse("and it is removed from combat", current(red).isAttacking());
    }

    @Test
    public void jaceProdigiousTelepath() {
        newGame();
        lands("Island", 1, me);
        final Card jace = creature("Jace Prodigious Telepath", me);
        final int top = opp.getZone(ZoneType.Library).size();
        activate(jace, "Look at the top card", opp);
        AssertJUnit.assertEquals("nothing moves", top, opp.getZone(ZoneType.Library).size());
        AssertJUnit.assertEquals("U was paid", 0, me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && !c.isTapped()).count());
    }

    @Test
    public void jaceCastsMilledSorceries() {
        newGame();
        creature("Jace Prodigious Telepath", me);
        // A sorcery milled from the opponent's library
        library(opp, "Sinister Edict");
        final Card milled = mill(opp);
        AssertJUnit.assertFalse("sorcery spells from an opponent's graveyard that were put there from their library this turn",
                milled.mayPlay(me).isEmpty());
        // Not one that wasn't milled
        final Card placed = grave("Sinister Edict", opp);
        AssertJUnit.assertTrue(placed.mayPlay(me).isEmpty());
        // Not a creature
        library(opp, "Arbor Elf");
        AssertJUnit.assertTrue("not a creature", mill(opp).mayPlay(me).isEmpty());
        // Not from my own library
        library(me, "Sinister Edict");
        AssertJUnit.assertTrue("not my graveyard", mill(me).mayPlay(me).isEmpty());
        // The opponent can't cast it from their own graveyard
        AssertJUnit.assertTrue(milled.mayPlay(opp).isEmpty());
        // Next turn it isn't there
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("only this turn", current(milled).mayPlay(me).isEmpty());
    }

    @Test
    public void jaceWithoutHim() {
        newGame();
        library(opp, "Sinister Edict");
        AssertJUnit.assertTrue("without Jace nothing can be cast", mill(opp).mayPlay(me).isEmpty());
    }

    @Test
    public void karnSolemnVoyager() {
        newGame();
        library(me, "Ornithopter", "Arbor Elf");
        choices(me).modes.add("Search your library");
        choices(me).prefer = called("Ornithopter");
        final Card karn = enter("Karn Solemn Voyager", me);
        choices(me).prefer = null;
        final Card exiled = first(me, ZoneType.Exile, "Ornithopter");
        AssertJUnit.assertNotNull("a card searched for and exiled", exiled);
        AssertJUnit.assertTrue("face down", exiled.isFaceDown());
        AssertJUnit.assertEquals("with a silver counter", 1, exiled.getCounters(CounterEnumType.SILVER));
        // Another face-down card without a counter stays
        final Card plain = addCardToZone("Arbor Elf", me, ZoneType.Exile);
        plain.turnFaceDown(true);
        // A face-up card with a silver counter stays too
        final Card faceUp = addCardToZone("Carrion Feeder", me, ZoneType.Exile);
        faceUp.addCounterInternal(CounterEnumType.SILVER, 1, me, false, null, null);
        choices(me).modes.add("Put a face down card");
        choices(me).prefer = e -> e instanceof Card;
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("at my first main phase: into my hand", in(exiled, ZoneType.Hand));
        AssertJUnit.assertTrue("not the one without a counter", in(plain, ZoneType.Exile));
        AssertJUnit.assertTrue("nor the face-up one", in(faceUp, ZoneType.Exile));
        AssertJUnit.assertTrue(in(karn, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, current(karn).getNetPower());
    }

    @Test
    public void karnPutsTheCardOnEnter() {
        newGame();
        final Card exiled = addCardToZone("Ornithopter", me, ZoneType.Exile);
        exiled.turnFaceDown(true);
        exiled.addCounterInternal(CounterEnumType.SILVER, 1, me, false, null, null);
        choices(me).modes.add("Put a face down card");
        enter("Karn Solemn Voyager", me);
        AssertJUnit.assertTrue("when it enters", in(exiled, ZoneType.Hand));
    }

    @Test
    public void callousOppression() {
        newGame();
        lands("Forest", 1, me);
        final Card elf = hand("Arbor Elf", me);
        AssertJUnit.assertTrue(canPay(elf.getFirstSpellAbility(), me));
        enter("Callous Oppression", opp);
        AssertJUnit.assertFalse("spells cost 2 more", canPay(current(elf).getFirstSpellAbility(), me));
        lands("Forest", 2, me);
        AssertJUnit.assertTrue("with three lands", canPay(current(elf).getFirstSpellAbility(), me));
        final Card oppElf = hand("Arbor Elf", opp);
        lands("Forest", 1, opp);
        AssertJUnit.assertFalse("their spells too", canPay(current(oppElf).getFirstSpellAbility(), opp));
        cast(elf);
        AssertJUnit.assertTrue("paid 3", me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand()).allMatch(Card::isTapped));
    }

    @Test
    public void callousOppressionCost() {
        newGame();
        lands("Plains", 4, me);
        final Card c = hand("Callous Oppression", me);
        cast(c);
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield));
        AssertJUnit.assertEquals("W paid with 2 life", 18, me.getLife());
        // A Phyrexian shard paid with W instead
        newGame();
        lands("Plains", 5, me);
        cast(hand("Callous Oppression", me));
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void industryCharmCopy() {
        newGame();
        lands("Island", 3, me);
        final Card totem = creature("Sentinel Totem", me);
        choices(me).modes.add("pay target artifacts");
        choices(me).payUnless = true;
        choices(me).prefer = e -> false;
        cast(hand("Industry Charm", me), totem);
        AssertJUnit.assertEquals("a token copy", 2, countNamed(me, ZoneType.Battlefield, "Sentinel Totem"));
        AssertJUnit.assertEquals("one of them is a token", 1, tokens(me).stream().filter(c -> c.getName().equals("Sentinel Totem")).count());
        AssertJUnit.assertEquals("paid its mana cost", 0, me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && !c.isTapped()).count());
    }

    @Test
    public void industryCharmDeclined() {
        newGame();
        lands("Island", 3, me);
        final Card totem = creature("Sentinel Totem", me);
        choices(me).modes.add("pay target artifacts");
        choices(me).payUnless = false;
        cast(hand("Industry Charm", me), totem);
        AssertJUnit.assertEquals("no copy without paying", 1, countNamed(me, ZoneType.Battlefield, "Sentinel Totem"));
    }

    @Test
    public void industryCharmUntap() {
        newGame();
        lands("Island", 2, me);
        final Card orn = creature("Ornithopter", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        orn.setTapped(true);
        elf.setTapped(true);
        theirs.setTapped(true);
        choices(me).modes.add("Untap all");
        cast(hand("Industry Charm", me));
        AssertJUnit.assertFalse("untapped", current(orn).isTapped() || current(elf).isTapped());
        AssertJUnit.assertTrue("not their permanents", current(theirs).isTapped());
        AssertJUnit.assertTrue("not lands", me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).allMatch(Card::isTapped));
    }

    @Test
    public void industryCharmReturn() {
        newGame();
        lands("Island", 2, me);
        final Card orn = creature("Ornithopter", me);
        final Card totem = creature("Sentinel Totem", me);
        final Card theirs = creature("Ornithopter", opp);
        choices(me).modes.add("Return any number");
        choices(me).prefer = called("Ornithopter");
        cast(hand("Industry Charm", me));
        AssertJUnit.assertTrue("returned to my hand", in(orn, ZoneType.Hand));
        AssertJUnit.assertTrue("any number: not the one I didn't choose", in(totem, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not theirs", in(theirs, ZoneType.Battlefield));
    }

    /** Whether the player may activate the ability now: its timing plus statics such as "can't be activated". */
    private boolean canActivate(final SpellAbility sa) {
        final Player p = sa.getHostCard().getController();
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(sa.getHostCard(), p);
    }

    private long treasures(final Player p) {
        return tokens(p).stream().filter(t -> t.getName().startsWith("Treasure")).count();
    }

    // ---- Creatures and other permanents -------

    @Test
    public void skitteringInfestorCast() {
        newGame();
        lands("Forest", 3, me);
        final Card c = hand("Skittering Infestor", me);
        cast(c);
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield));
        AssertJUnit.assertEquals("a land returned to my hand when I cast it", 2,
                me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("an Eldrazi Spawn", 1, tokens(me).stream().filter(t -> t.getName().startsWith("Eldrazi Spawn")).count());
        AssertJUnit.assertTrue("devoid", current(c).getColor().isColorless());
        AssertJUnit.assertEquals(202, pt(current(c)));
    }

    @Test
    public void skitteringInfestorIndomitable() {
        newGame();
        final Card inf = creature("Skittering Infestor", me);
        final Card small = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("power 2 or less can't block it", CombatUtil.canBlock(current(inf), current(small)));
        AssertJUnit.assertTrue("power 6 can", CombatUtil.canBlock(current(inf), current(big)));
    }

    @Test
    public void skitteringInfestorDamage() {
        newGame();
        lands("Forest", 1, me);
        final Card inf = creature("Skittering Infestor", me);
        attack(me, null, inf);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("ingest: the top two cards of their library", 2, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals("a land returned", 0, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("an Eldrazi Spawn", 1, tokens(me).stream().filter(t -> t.getName().startsWith("Eldrazi Spawn")).count());
    }

    @Test
    public void basilicaGuildmageReturn() {
        newGame();
        lands("Plains", 2, me);
        final Card mage = creature("Basilica Guildmage", me);
        final Card elf = creature("Arbor Elf", me);
        final Card feeder = grave("Carrion Feeder", me);
        final Card thoctar = grave("Woolly Thoctar", me);
        AssertJUnit.assertEquals(elf.getCMC(), feeder.getCMC());
        AssertJUnit.assertTrue(thoctar.getCMC() != elf.getCMC());
        choices(me).prefer = e -> e instanceof Card;
        activate(mage, "Return a creature card");
        AssertJUnit.assertTrue("sacrificed", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the creature with the same mana value", in(feeder, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not the other mana value", in(thoctar, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(mage).isTapped());
    }

    @Test
    public void basilicaGuildmageReturnsTheSacrificedCreature() {
        newGame();
        lands("Plains", 2, me);
        final Card mage = creature("Basilica Guildmage", me);
        final Card elf = creature("Arbor Elf", me);
        grave("Woolly Thoctar", me);
        choices(me).prefer = called("Arbor Elf");
        activate(mage, "Return a creature card");
        AssertJUnit.assertTrue("the sacrificed creature came back", in(elf, ZoneType.Battlefield));
    }

    @Test
    public void basilicaGuildmageShrink() {
        newGame();
        lands("Swamp", 4, me);
        final Card mage = creature("Basilica Guildmage", me);
        final Card theirs = creature("Arbor Elf", opp);
        final SpellAbility sa = ability(current(mage), "Another target creature");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("another creature", sa.canTarget(current(mage)));
        activate(mage, "Another target creature", theirs);
        AssertJUnit.assertTrue("-1/-1 kills a 1/1", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a Treasure", 1, treasures(me));
        AssertJUnit.assertTrue(current(mage).isTapped());
    }

    @Test
    public void goblinMonarchLord() {
        newGame();
        final Card monarch = creature("Goblin Monarch", me);
        final Card gob = addToken("r_1_1_goblin", me);
        final Card theirs = addToken("r_1_1_goblin", opp);
        AssertJUnit.assertEquals("+1/+1", 202, pt(current(gob)));
        AssertJUnit.assertTrue(current(gob).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("not itself", 202, pt(current(monarch)));
        AssertJUnit.assertEquals("not their Goblins", 101, pt(current(theirs)));
        AssertJUnit.assertFalse("the Goblin must attack", CombatUtil.validateAttackers(new Combat(me)));
        final Combat c = new Combat(me);
        c.addAttacker(current(gob), opp);
        AssertJUnit.assertTrue(CombatUtil.validateAttackers(c));
        kill(monarch);
        AssertJUnit.assertEquals(101, pt(current(gob)));
        AssertJUnit.assertTrue("no longer required", CombatUtil.validateAttackers(new Combat(me)));
    }

    @Test
    public void goblinMonarchTreasure() {
        newGame();
        final Card monarch = creature("Goblin Monarch", me);
        attack(me, null, monarch);
        AssertJUnit.assertEquals("a Treasure when I attack", 1, treasures(me));
        AssertJUnit.assertEquals(18, opp.getLife());
        playUntil(opp, PhaseType.MAIN1);
        choices(opp).attackers = List.of();
        AssertJUnit.assertEquals("not when they attack", 1, treasures(me));
    }

    @Test
    public void lookUponTheDark() {
        newGame();
        lands("Swamp", 4, me);
        final Scries s = scries();
        cast(hand("Look Upon the Dark", me));
        AssertJUnit.assertEquals("scry 2", 2, s.total);
        AssertJUnit.assertEquals("no creature died: no cards", 0, count(me, ZoneType.Hand));
        kill(creature("Arbor Elf", opp));
        cast(hand("Look Upon the Dark", me));
        AssertJUnit.assertEquals("scry 2 again", 4, s.total);
        AssertJUnit.assertEquals("a creature died this turn: two cards", 2, count(me, ZoneType.Hand));
    }

    @Test
    public void emberformChangeling() {
        newGame();
        final Card ch = creature("Emberform Changeling", me);
        AssertJUnit.assertTrue(current(ch).getType().hasCreatureType("Goblin") && current(ch).getType().hasCreatureType("Elf"));
        AssertJUnit.assertEquals(103, pt(current(ch)));
        final Card elf = creature("Arbor Elf", me);
        lands("Mountain", 3, opp);
        oppCasts("Searing Touch", current(elf));
        resolve();
        AssertJUnit.assertEquals("3 damage to the player who targeted my creature", 17, opp.getLife());
        // Targeting their own creature, or me: nothing
        final Card theirs = creature("Arbor Elf", opp);
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(current(theirs)));
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
        resolve();
        AssertJUnit.assertEquals(17, opp.getLife());
        // Targeting the Changeling itself counts
        newGame();
        final Card ch2 = creature("Emberform Changeling", me);
        lands("Mountain", 1, opp);
        oppCasts("Searing Touch", current(ch2));
        resolve();
        AssertJUnit.assertEquals(17, opp.getLife());
    }

    @Test
    public void emberformChangelingMyOwnSpell() {
        newGame();
        creature("Emberform Changeling", me);
        final Card elf = creature("Arbor Elf", me);
        lands("Mountain", 1, me);
        cast(hand("Searing Touch", me), current(elf));
        AssertJUnit.assertEquals("my own spell: no damage to me", 20, me.getLife());
    }

    @Test
    public void suddenDisintegration() {
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card mid = creature("Woolly Thoctar", opp);
        final Card big = creature("Resolute Archangel", opp);
        final Card orn = enter("Ornithopter", opp);
        final Card land = lands("Swamp", 1, opp).get(0);
        final Card spell = hand("Sudden Disintegration", me);
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue(sa.canTarget(mid));
        AssertJUnit.assertTrue("a noncreature permanent", sa.canTarget(current(orn)));
        AssertJUnit.assertFalse("mana value 7", sa.canTarget(big));
        AssertJUnit.assertFalse("not a land", sa.canTarget(land));
        // Split second: no spells while it is on the stack
        put(me, sa, targeting(mid));
        lands("Island", 2, opp);
        final SpellAbility leak = hand("Mana Leak", opp).getFirstSpellAbility();
        leak.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("split second", leak.canPlay());
        resolve();
        AssertJUnit.assertTrue("destroyed", in(mid, ZoneType.Graveyard));
    }

    @Test
    public void thunderingCharge() {
        newGame();
        lands("Forest", 4, me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        cast(hand("Thundering Charge", me));
        AssertJUnit.assertEquals("+1/+1", 202, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.INDESTRUCTIBLE));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        final int before = count(me, ZoneType.Hand);
        attack(me, null, elf);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("drew that many cards", before + 2, count(me, ZoneType.Hand));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 101, pt(current(elf)));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Command));
    }

    @Test
    public void thunderingChargeCost() {
        newGame();
        lands("Swamp", 8, me);
        final Card c = hand("Thundering Charge", me);
        cast(c);
        AssertJUnit.assertTrue("{2/G} four times: eight lands pay it", in(c, ZoneType.Graveyard));
        newGame();
        lands("Swamp", 7, me);
        final SpellAbility sa = hand("Thundering Charge", me).getFirstSpellAbility();
        AssertJUnit.assertFalse("seven lands don't", canPay(sa, me));
    }

    @Test
    public void briarScarp() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(current(elf));
        final Card scarp = enter("Briar Scarp", me);
        choices(me).targets = null;
        AssertJUnit.assertTrue("enters tapped", current(scarp).isTapped());
        AssertJUnit.assertEquals("+2/+2 this turn", 303, pt(current(elf)));
        AssertJUnit.assertEquals("Combo R G|", produces(scarp));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals(101, pt(current(elf)));
    }

    @Test
    public void briarScarpCounter() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card scarp = enter("Briar Scarp", me);
        current(scarp).setTapped(false);
        activate(scarp, "Put a +1/+1 counter", elf);
        AssertJUnit.assertEquals(1, p1p1(current(elf)));
        AssertJUnit.assertTrue("sacrificed", in(scarp, ZoneType.Graveyard));
    }

    @Test
    public void purelightCleric() {
        newGame();
        final Card c = creature("Purelight Cleric", me);
        AssertJUnit.assertEquals("gain 2 life when it enters", 22, me.getLife());
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.LIFELINK));
        attack(me, null, c);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("lifelink", 24, me.getLife());
    }

    @Test
    public void magusOfSilentStone() {
        newGame();
        final Card bauble = enter("Commanders Bauble", me);
        final Card theirBauble = enter("Commanders Bauble", opp);
        final Card talisman = enter("Reapers Talisman", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertTrue(canActivate(ability(current(bauble), "Search")));
        AssertJUnit.assertTrue(canActivate(ability(current(theirBauble), "Search")));
        AssertJUnit.assertTrue(canActivate(ability(current(talisman), "Equip")));
        final Card magus = creature("Magus of Silent Stone", me);
        AssertJUnit.assertFalse("mine", canActivate(ability(current(bauble), "Search")));
        AssertJUnit.assertFalse("theirs", canActivate(ability(current(theirBauble), "Search")));
        AssertJUnit.assertFalse("equip", canActivate(ability(current(talisman), "Equip")));
        AssertJUnit.assertTrue("an ability of a creature that isn't an artifact", canActivate(ability(current(elf), "Untap")));
        kill(magus);
        AssertJUnit.assertTrue("after it leaves", canActivate(ability(current(bauble), "Search")));
    }

    @Test
    public void shamblingCorpse() {
        newGame();
        final Card corpse = creature("Shambling Corpse", me);
        AssertJUnit.assertEquals(202, pt(current(corpse)));
        AssertJUnit.assertFalse("can't block", canBlock(current(corpse)));
        final Card elf = creature("Arbor Elf", me);
        final Combat alone = new Combat(me);
        alone.addAttacker(current(corpse), opp);
        AssertJUnit.assertTrue("attacking alone is fine", CombatUtil.validateAttackers(alone));
        AssertJUnit.assertTrue("no attack, no requirement", CombatUtil.validateAttackers(new Combat(me)));
        final Combat other = new Combat(me);
        other.addAttacker(current(elf), opp);
        AssertJUnit.assertFalse("the Corpse must attack too", CombatUtil.validateAttackers(other));
        other.addAttacker(current(corpse), opp);
        AssertJUnit.assertTrue(CombatUtil.validateAttackers(other));
    }

    @Test
    public void shamblingCorpseMorbid() {
        newGame();
        lands("Swamp", 3, me);
        final Card corpse = grave("Shambling Corpse", me);
        AssertJUnit.assertFalse("no creature died this turn", canActivate(ability(current(corpse), "Return this")));
        kill(creature("Arbor Elf", opp));
        AssertJUnit.assertTrue(canActivate(ability(current(corpse), "Return this")));
        activate(corpse, "Return this");
        AssertJUnit.assertTrue(in(corpse, ZoneType.Battlefield));
    }

    @Test
    public void stitchersLaboratory() {
        newGame();
        choices(me).payUnless = true;
        final Card lone = enter("Stitchers Laboratory", me);
        AssertJUnit.assertTrue("no Zombie to behold: tapped", current(lone).isTapped());
        AssertJUnit.assertEquals("U|", produces(lone));
        creature("Shambling Corpse", me);
        AssertJUnit.assertFalse("beheld a Zombie I control", current(enter("Stitchers Laboratory", me)).isTapped());

        newGame();
        hand("Shambling Corpse", me);
        choices(me).payUnless = true;
        AssertJUnit.assertFalse("revealed a Zombie card from my hand", current(enter("Stitchers Laboratory", me)).isTapped());

        newGame();
        creature("Shambling Corpse", me);
        choices(me).payUnless = false;
        AssertJUnit.assertTrue("I chose not to behold", current(enter("Stitchers Laboratory", me)).isTapped());
    }

    @Test
    public void stitchersLaboratoryCopy() {
        newGame();
        lands("Island", 4, me);
        final Card corpse = creature("Shambling Corpse", me);
        final Card elf = creature("Arbor Elf", me);
        final Card lab = hand("Stitchers Laboratory", me);
        final SpellAbility copy = ability(current(lab), "Create a token");
        copy.setActivatingPlayer(me);
        AssertJUnit.assertTrue("a Zombie", copy.canTarget(current(corpse)));
        AssertJUnit.assertFalse("only Zombies", copy.canTarget(current(elf)));
        activate(lab, "Create a token", corpse);
        AssertJUnit.assertTrue("discarded", in(lab, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a token copy", 1, tokens(me).stream().filter(t -> t.getName().equals("Shambling Corpse")).count());
    }

    @Test
    public void corpsebind() {
        newGame();
        lands("Swamp", 2, me);
        final Card dead = grave("Woolly Thoctar", opp);
        final Card cb = hand("Corpsebind", me);
        cast(cb, dead);
        AssertJUnit.assertTrue(in(dead, ZoneType.Battlefield));
        AssertJUnit.assertEquals("under my control", me, current(dead).getController());
        AssertJUnit.assertEquals("with a +1/+1 counter", 1, p1p1(current(dead)));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("at my end step, lose 2 life", 18, me.getLife());
    }

    @Test
    public void corpsebindLeaves() {
        newGame();
        lands("Swamp", 2, me);
        final Card dead = grave("Woolly Thoctar", opp);
        final Card cb = hand("Corpsebind", me);
        cast(cb, dead);
        destroy(cb);
        AssertJUnit.assertTrue("when this leaves play, sacrifice that creature", in(dead, ZoneType.Graveyard));
        AssertJUnit.assertEquals("it goes to its owner's graveyard", 1, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void corpsebindCreatureLeaves() {
        newGame();
        lands("Swamp", 2, me);
        final Card dead = grave("Woolly Thoctar", me);
        final Card cb = hand("Corpsebind", me);
        cast(cb, dead);
        kill(dead);
        AssertJUnit.assertTrue("when that creature leaves play, sacrifice this", in(cb, ZoneType.Graveyard));
    }

    @Test
    public void jealousChangeling() {
        newGame();
        final Card theirs = creature("Arbor Elf", opp);
        final Card mine = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(current(theirs));
        final Card jc = enter("Jealous Changeling", me);
        choices(me).targets = null;
        AssertJUnit.assertTrue("returned to its owner's hand", in(theirs, ZoneType.Hand));
        AssertJUnit.assertTrue(in(jc, ZoneType.Battlefield) && in(mine, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(jc).hasKeyword(Keyword.CHANGELING));
        // Any creature, mine too
        newGame();
        final Card mine2 = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(current(mine2));
        enter("Jealous Changeling", me);
        AssertJUnit.assertTrue(in(mine2, ZoneType.Hand));
        // Another creature: alone it targets nothing
        newGame();
        final Card alone = enter("Jealous Changeling", me);
        AssertJUnit.assertTrue(in(alone, ZoneType.Battlefield));
    }

    private boolean deftCounters(final String spellName, final int graveyard) {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 5, opp);
        for (int i = 0; i < graveyard; i++) {
            grave("Woolly Thoctar", opp);
        }
        final SpellAbility sa = oppCasts(spellName);
        final Card spell = sa.getHostCard();
        cast(hand("Deft Disruption", me), sa);
        return !in(spell, ZoneType.Battlefield);
    }

    @Test
    public void deftDisruption() {
        AssertJUnit.assertTrue("mana value 0", deftCounters("Ornithopter", 0));
        AssertJUnit.assertTrue("mana value 1", deftCounters("Sentinel Totem", 0));
        AssertJUnit.assertFalse("mana value 3", deftCounters("Alloy Myr", 0));
        AssertJUnit.assertFalse("seven cards in their graveyard", deftCounters("Alloy Myr", 7));
        AssertJUnit.assertTrue("eight cards: up to 3", deftCounters("Alloy Myr", 8));
        AssertJUnit.assertTrue("eight cards: up to 4", deftCounters("Frogmite", 8));
        AssertJUnit.assertFalse("eight cards: not 5", deftCounters("Darksteel Juggernaut", 8));
    }

    @Test
    public void deftDisruptionYourGraveyardDoesntCount() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 5, opp);
        for (int i = 0; i < 9; i++) {
            grave("Woolly Thoctar", me);
        }
        final SpellAbility sa = oppCasts("Alloy Myr");
        cast(hand("Deft Disruption", me), sa);
        AssertJUnit.assertTrue("the spell's controller's graveyard", in(sa.getHostCard(), ZoneType.Battlefield));
    }

    private void zenSetup(final int oppLands, final boolean pay) {
        newGame();
        lands("Plains", 2, me);
        lands("Plains", oppLands, opp);
        choices(opp).payUnless = pay;
    }

    @Test
    public void zenCountersAndDraws() {
        zenSetup(2, false);
        final SpellAbility sa = oppCasts("Purelight Cleric");
        final Card cleric = sa.getHostCard();
        cast(hand("Zen", me), sa);
        AssertJUnit.assertFalse("countered", in(cleric, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(cleric, ZoneType.Graveyard));
        AssertJUnit.assertEquals("I draw a card", 1, count(me, ZoneType.Hand));
    }

    @Test
    public void zenPaid() {
        zenSetup(4, true);
        final SpellAbility sa = oppCasts("Purelight Cleric");
        final Card cleric = sa.getHostCard();
        cast(hand("Zen", me), sa);
        AssertJUnit.assertTrue("they paid 2", in(cleric, ZoneType.Battlefield));
        AssertJUnit.assertEquals("nothing to draw for", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("with the lands tapped", 0, opp.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && !c.isTapped()).count());
    }

    @Test
    public void zenWhiteSpellsOnly() {
        newGame();
        lands("Plains", 2, me);
        lands("Forest", 1, opp);
        final SpellAbility green = oppCasts("Arbor Elf");
        final Card zen = hand("Zen", me);
        final SpellAbility sa = zen.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a green spell", sa.canTarget(green));
    }

    @Test
    public void maim() {
        newGame();
        lands("Swamp", 1, me);
        final Card thoctar = creature("Woolly Thoctar", opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card orn = creature("Ornithopter", opp);
        final Card spell = hand("Maim", me);
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a colourless creature", sa.canTarget(orn));
        cast(spell, thoctar, thoctar, elf);
        AssertJUnit.assertEquals("-2/-2", 402, pt(current(thoctar)));
        AssertJUnit.assertTrue("-1/-1 kills a 1/1", in(elf, ZoneType.Graveyard));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn", 604, pt(current(thoctar)));
    }

    @Test
    public void bestialRancor() {
        newGame();
        lands("Forest", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final Card other = creature("Arbor Elf", me);
        final Card third = creature("Arbor Elf", me);
        cast(hand("Bestial Rancor", me), elf);
        AssertJUnit.assertEquals("+2/+0", 301, pt(current(elf)));
        AssertJUnit.assertTrue("trample", current(elf).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals(101, pt(current(other)));
        choices(me).confirm = true;
        choices(me).targets = List.of(current(other));
        kill(elf);
        AssertJUnit.assertEquals("a token copy of it", 1, tokens(me).stream().filter(t -> t.getName().equals("Bestial Rancor")).count());
        AssertJUnit.assertEquals("attached to the target creature", 301, pt(current(other)));
        // The token isn't copied again
        choices(me).targets = List.of(current(third));
        kill(other);
        AssertJUnit.assertEquals(0, tokens(me).stream().filter(t -> t.getName().equals("Bestial Rancor")).count());
        AssertJUnit.assertEquals(101, pt(current(third)));
    }

    @Test
    public void bestialRancorDeclined() {
        newGame();
        lands("Forest", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final Card other = creature("Arbor Elf", me);
        final Card rancor = hand("Bestial Rancor", me);
        cast(rancor, elf);
        choices(me).confirm = false;
        kill(elf);
        AssertJUnit.assertEquals("no token", 0, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(current(other)));
        AssertJUnit.assertTrue(in(rancor, ZoneType.Graveyard));
    }

    @Test
    public void spiteCharmExile() {
        newGame();
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        final Card a = grave("Ornithopter", opp);
        final Card b = grave("Arbor Elf", opp);
        final Card mine = grave("Carrion Feeder", me);
        choices(me).modes.add("Exile target");
        cast(hand("Spite Charm", me), opp);
        AssertJUnit.assertTrue("their graveyard is exiled", in(a, ZoneType.Exile) && in(b, ZoneType.Exile));
        AssertJUnit.assertTrue("not mine", in(mine, ZoneType.Graveyard));
    }

    @Test
    public void spiteCharmArtifact() {
        newGame();
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        final Card art = creature("Ornithopter", opp);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).modes.add("Destroy target artifact");
        cast(hand("Spite Charm", me), elf, art);
        AssertJUnit.assertTrue(in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue("not a nonartifact", in(elf, ZoneType.Battlefield));
    }

    @Test
    public void spiteCharmCounters() {
        newGame();
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        final Card thoctar = creature("Woolly Thoctar", opp);
        final Card elf = creature("Arbor Elf", opp);
        final Card third = creature("Woolly Thoctar", opp);
        choices(me).modes.add("-1/-1 counter");
        cast(hand("Spite Charm", me), thoctar, elf, third);
        AssertJUnit.assertEquals(1, m1m1(current(thoctar)));
        AssertJUnit.assertTrue("up to two targets: the 1/1 died", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not a third", 0, m1m1(current(third)));
        newGame();
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        final Card lone = creature("Woolly Thoctar", opp);
        choices(me).modes.add("-1/-1 counter");
        cast(hand("Spite Charm", me), lone);
        AssertJUnit.assertEquals("up to: one target is fine", 1, m1m1(current(lone)));
    }

    @Test
    public void fellowshipCharmHexproof() {
        newGame();
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("hexproof counter");
        cast(hand("Fellowship Charm", me), elf);
        AssertJUnit.assertEquals(1, current(elf).getCounters(forge.game.card.CounterType.getType("Hexproof")));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.HEXPROOF));
    }

    @Test
    public void fellowshipCharmDestroyBig() {
        newGame();
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Arbor Elf", opp);
        choices(me).modes.add("power 5 or greater");
        cast(hand("Fellowship Charm", me), small, big);
        AssertJUnit.assertTrue(in(big, ZoneType.Graveyard));
        AssertJUnit.assertTrue("power 1 can't be chosen", in(small, ZoneType.Battlefield));
    }

    @Test
    public void fellowshipCharmDestroyEnchantment() {
        newGame();
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        final Card ench = enter("Callous Oppression", opp);
        choices(me).modes.add("Destroy target enchantment");
        cast(hand("Fellowship Charm", me), ench);
        AssertJUnit.assertTrue(in(ench, ZoneType.Graveyard));
    }

    @Test
    public void curiosityCharmPump() {
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("+3/+3");
        cast(hand("Curiosity Charm", me), elf);
        AssertJUnit.assertEquals(404, pt(current(elf)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn", 101, pt(current(elf)));
    }

    @Test
    public void curiosityCharmBounce() {
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card theirs = creature("Arbor Elf", opp);
        choices(me).modes.add("Return target creature");
        cast(hand("Curiosity Charm", me), theirs);
        AssertJUnit.assertTrue(in(theirs, ZoneType.Hand));
    }

    @Test
    public void curiosityCharmCopy() {
        newGame();
        lands("Forest", 2, me);
        lands("Island", 1, me);
        final Card elf = hand("Arbor Elf", me);
        final SpellAbility spell = put(me, elf.getFirstSpellAbility(), null);
        choices(me).modes.add("Copy target creature spell");
        cast(me, hand("Curiosity Charm", me).getFirstSpellAbility(), targeting(spell));
        AssertJUnit.assertEquals("the spell and its copy", 2, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("one is a token", 1, tokens(me).stream().filter(t -> t.getName().equals("Arbor Elf")).count());
    }

    @Test
    public void commandersBauble() {
        newGame();
        final forge.item.PaperCard pc = forge.StaticData.instance().getCommonCards().getCard("Commanders Bauble");
        AssertJUnit.assertEquals("a deck may contain only one", Integer.valueOf(1), forge.deck.DeckFormat.canHaveSpecificNumberInDeck(pc));
        library(me, "Arbor Elf", "Lazav Wearer of Faces", "Woolly Thoctar");
        final Card bauble = enter("Commanders Bauble", me);
        choices(me).prefer = e -> e instanceof Card;
        activate(bauble, "Search your library");
        AssertJUnit.assertEquals("a legendary creature card", 1, countNamed(me, ZoneType.Hand, "Lazav Wearer of Faces"));
        AssertJUnit.assertEquals("only that", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(bauble, ZoneType.Graveyard));
    }

    @Test
    public void drossGorgon() {
        newGame();
        lands("Swamp", 6, me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card art = creature("Ornithopter", me);
        final Card gorgon = hand("Dross Gorgon", me);
        AssertJUnit.assertEquals(9, gorgon.getCMC());
        cast(gorgon);
        AssertJUnit.assertTrue(in(gorgon, ZoneType.Battlefield));
        AssertJUnit.assertEquals("three Phyrexian B paid with 2 life each", 14, me.getLife());
        AssertJUnit.assertTrue("mine", in(mine, ZoneType.Graveyard));
        AssertJUnit.assertTrue("theirs", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue("an artifact creature survives", in(art, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(gorgon).hasKeyword(Keyword.DEATHTOUCH));
        AssertJUnit.assertEquals(304, pt(current(gorgon)));
    }

    @Test
    public void riddlespeaker() {
        newGame();
        final Card r = creature("Riddlespeaker", me);
        AssertJUnit.assertEquals(404, pt(current(r)));
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.FLYING));
        lands("Mountain", 1, opp);
        choices(opp).payUnless = false;
        oppCasts("Searing Touch", current(r));
        resolve();
        AssertJUnit.assertEquals("ward 3: countered", 0, current(r).getDamage());
        // Pay 3
        newGame();
        final Card r2 = creature("Riddlespeaker", me);
        lands("Mountain", 4, opp);
        choices(opp).payUnless = true;
        oppCasts("Searing Touch", current(r2));
        resolve();
        AssertJUnit.assertEquals("they paid 3", 2, current(r2).getDamage());
    }

    @Test
    public void riddlespeakerAttack() {
        newGame();
        final Card r = creature("Riddlespeaker", me);
        final int before = count(me, ZoneType.Hand);
        attack(me, null, r);
        AssertJUnit.assertEquals(16, opp.getLife());
        AssertJUnit.assertEquals("drew four cards", before + 4, count(me, ZoneType.Hand));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("my next turn was skipped", 5, game.getPhaseHandler().getTurn());
    }

    @Test
    public void wealthyPrelate() {
        newGame();
        choices(me).number = 3;
        final Card p = enter("Wealthy Prelate", me);
        AssertJUnit.assertEquals("two Treasures", 2, treasures(me));
        final Card woolly = hand("Woolly Thoctar", me);
        final Card elf = hand("Arbor Elf", me);
        final Card theirs = hand("Woolly Thoctar", opp);
        AssertJUnit.assertEquals(3, woolly.getCMC());
        AssertJUnit.assertFalse("mana value 3", canCast(woolly, me));
        AssertJUnit.assertTrue("mana value 1", canCast(elf, me));
        AssertJUnit.assertFalse("their spells too", canCast(theirs, opp));
        kill(p);
        AssertJUnit.assertTrue("after it leaves", canCast(woolly, me));
    }

    @Test
    public void wealthyPrelateZero() {
        newGame();
        choices(me).number = 0;
        enter("Wealthy Prelate", me);
        AssertJUnit.assertFalse("mana value 0", canCast(hand("Ornithopter", me), me));
        AssertJUnit.assertTrue(canCast(hand("Arbor Elf", me), me));
    }

    @Test
    public void cyberEnhancedTyranno() {
        newGame();
        final Card src = creature("Ornithopter", opp);
        final Card mine = creature("Arbor Elf", me);
        AssertJUnit.assertTrue("preventable before", src.canDamagePrevented(me, true) && src.canDamagePrevented(mine, false));
        final Card t = creature("Cyber-Enhanced Tyranno", me);
        AssertJUnit.assertEquals(403, pt(current(t)));
        AssertJUnit.assertFalse("to a player", src.canDamagePrevented(me, true));
        AssertJUnit.assertFalse("to a creature", src.canDamagePrevented(mine, false));
        kill(t);
        AssertJUnit.assertTrue("preventable again", src.canDamagePrevented(me, true));
    }

    @Test
    public void cyberEnhancedTyrannoAgainstAFog() {
        newGame();
        final Card frog = creature("Spore Frog", opp);
        activate(frog, "Prevent all combat damage");
        final Card elf = creature("Arbor Elf", me);
        attack(me, null, elf);
        AssertJUnit.assertEquals("the fog prevents it", 20, opp.getLife());
        newGame();
        final Card frog2 = creature("Spore Frog", opp);
        creature("Cyber-Enhanced Tyranno", me);
        activate(frog2, "Prevent all combat damage");
        final Card elf2 = creature("Arbor Elf", me);
        attack(me, null, elf2);
        AssertJUnit.assertEquals("damage can't be prevented", 19, opp.getLife());
    }

    @Test
    public void cyberEnhancedTyrannoEnrage() {
        newGame();
        final Card src = creature("Ornithopter", opp);
        final Card t = creature("Cyber-Enhanced Tyranno", me);
        choices(me).counterType = "Reach";
        damage(src, current(t), 1, false);
        AssertJUnit.assertEquals("five types offered", 5, choices(me).offeredCounters.size());
        AssertJUnit.assertTrue(choices(me).offeredCounters.toString(),
                choices(me).offeredCounters.stream().map(String::toLowerCase).collect(java.util.stream.Collectors.toList())
                        .containsAll(List.of("haste", "reach", "trample", "vigilance", "+1/+1")));
        AssertJUnit.assertEquals(1, current(t).getCounters(forge.game.card.CounterType.getType("Reach")));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.REACH));
        choices(me).counterType = "+1/+1";
        damage(src, current(t), 1, false);
        AssertJUnit.assertEquals(1, p1p1(current(t)));
        AssertJUnit.assertEquals(503, pt(current(t)));
        choices(me).counterType = "Haste";
        damage(src, current(t), 0, false);
        AssertJUnit.assertEquals("0 damage isn't damage", 1, p1p1(current(t)));
    }

    @Test
    public void flense() {
        newGame();
        lands("Swamp", 1, me);
        final Card even = creature("Arbor Elf", opp);
        final Card uneven = creature("Woolly Thoctar", opp);
        final Card orn = creature("Ornithopter", opp);
        final Card flense = hand("Flense", me);
        final SpellAbility sa = flense.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("1/1", sa.canTarget(current(even)));
        AssertJUnit.assertTrue("6/4", sa.canTarget(current(uneven)));
        AssertJUnit.assertTrue("0/2", sa.canTarget(current(orn)));
        cast(flense, uneven);
        AssertJUnit.assertTrue(in(uneven, ZoneType.Graveyard));
    }

    @Test
    public void academyNuisance() {
        newGame();
        AssertJUnit.assertEquals("without it, drawing works", 2, me.drawCards(2).size());
        final Card n = enter("Academy Nuisance", me);
        AssertJUnit.assertEquals(201, pt(current(n)));
        AssertJUnit.assertTrue(current(n).hasKeyword(Keyword.FLYING));
        final int before = count(me, ZoneType.Hand);
        me.drawCards(2);
        opp.drawCards(1);
        AssertJUnit.assertEquals("I can't draw", before, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("neither can they", 0, count(opp, ZoneType.Hand));
        // The first card of the draw step
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("their draw step", 1, count(opp, ZoneType.Hand));
        kill(n);
        opp.drawCards(1);
        AssertJUnit.assertEquals("gone: drawing works again", 2, count(opp, ZoneType.Hand));
    }

    @Test
    public void birthingSlime() {
        newGame();
        lands("Forest", 2, me);
        final Card slime = creature("Birthing Slime", me);
        final Card elf = creature("Arbor Elf", me);
        library(me, "Woolly Thoctar", "Skittering Infestor", "Ornithopter");
        choices(me).prefer = e -> e instanceof Card;
        activate(slime, "Search your library");
        AssertJUnit.assertTrue("sacrificed", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("mana value 1 + 1", 1, countNamed(me, ZoneType.Battlefield, "Skittering Infestor"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        AssertJUnit.assertTrue("at sorcery speed", ability(current(slime), "Search your library").getRestrictions().isSorcerySpeed());
    }

    @Test
    public void birthingSlimeNoMatch() {
        newGame();
        lands("Forest", 2, me);
        final Card slime = creature("Birthing Slime", me);
        final Card elf = creature("Arbor Elf", me);
        library(me, "Woolly Thoctar", "Ornithopter");
        choices(me).prefer = e -> e instanceof Card;
        activate(slime, "Search your library");
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("nothing with mana value 2", 0, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar")
                + countNamed(me, ZoneType.Battlefield, "Ornithopter"));
    }

    @Test
    public void birthingSlimeCast() {
        newGame();
        lands("Forest", 3, me);
        final Card slime = hand("Birthing Slime", me);
        cast(slime);
        AssertJUnit.assertTrue(in(slime, ZoneType.Battlefield));
        AssertJUnit.assertEquals("the Phyrexian G paid with 2 life", 18, me.getLife());
        AssertJUnit.assertTrue(current(slime).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(4, current(slime).getCMC());
        AssertJUnit.assertEquals(4, pt(current(slime)));
    }

    @Test
    public void bloodlettingRitual() {
        newGame();
        lands("Swamp", 1, me);
        cast(hand("Bloodletting Ritual", me));
        AssertJUnit.assertEquals("lose 1 life", 19, me.getLife());
        AssertJUnit.assertEquals("add B", 1, me.getManaPool().totalMana());
    }

    @Test
    public void bloodlettingRitualStorm() {
        newGame();
        lands("Swamp", 1, me);
        cast(hand("Ornithopter", me));
        cast(hand("Bloodletting Ritual", me));
        AssertJUnit.assertEquals("a copy for the Ornithopter", 18, me.getLife());
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
    }

    @Test
    public void bloodlettingRitualTransmute() {
        newGame();
        lands("Swamp", 2, me);
        library(me, "Woolly Thoctar", "Arbor Elf");
        final Card r = hand("Bloodletting Ritual", me);
        choices(me).prefer = e -> e instanceof Card;
        AssertJUnit.assertTrue("sorcery speed", ability(current(r), "Transmute").getRestrictions().isSorcerySpeed());
        activate(r, "Transmute");
        AssertJUnit.assertTrue("exiled from the hand, not discarded", in(r, ZoneType.Exile));
        AssertJUnit.assertEquals("a card with the same mana value", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard));
    }
}
