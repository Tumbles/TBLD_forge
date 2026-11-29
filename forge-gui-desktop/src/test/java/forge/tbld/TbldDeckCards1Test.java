package forge.tbld;

import forge.ai.AiCardMemory;
import forge.ai.ComputerUtilMana;
import forge.game.GameEntity;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.function.Predicate;

/**
 * Placeholder cards that the old decklists use most, first batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards1Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Autumnal Veil", "Backstab", "Blessed Fountain", "Burning-Tree Bloodcrow", "Chain of Lightning",
            "Chamber of Secrets", "Clockwork Portal", "Corroded Hollow", "Crackling Burst", "Deathblow", "Dense Aquascape",
            "Desert Cache", "Elder Pines", "Godless Altar", "Greenweald Advocate", "Gurgling Mill", "Ice Float",
            "Ingenuity Charm", "Interrogate", "Interrupt", "Invalidate", "Lurid Vision", "Mage-Eater Spider",
            "Massacre Totem", "Meaty Hog", "Miracle Growth", "Mox Bismuth", "Mysterious Disappearance", "Naga Scalesower",
            "Nissa Revane Animist", "Outpost Treefort", "Pyrodominate", "Read the Stars", "Regents Court", "Rosy Oldwood",
            "Rotted Dregs", "Roving Ballista", "Rumblethrag", "Sacred Standing Stones", "Salt Mire", "Scorch",
            "Sentinel Totem", "Shades Craving", "Solar Charm", "Solstice Charm", "Sovereign Estate", "Spooky Villa",
            "Stagnant Pools", "Staunch Naturalist", "Strange Utopia", "Subvert", "Summoned Stairway",
            "Surgical Expulsion", "Tropic Channel", "Unpiphany", "Volcanic Depths", "Withering Woods");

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

    /** The opponent casts the card from their hand, leaving it on the stack. */
    private SpellAbility oppCasts(final String name, final GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private static boolean canTarget(final Card spell, final Player p, final GameObject target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    private static boolean canTargetSpell(final Card spell, final Player p, final SpellAbility target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTargetSpellAbility(target);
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

    /** Counts the cards looked at by surveil. */
    public static final class Surveils {
        int total;

        @com.google.common.eventbus.Subscribe
        public void onSurveil(final forge.game.event.GameEventSurveil e) {
            total += e.toLibrary() + e.toGraveyard();
        }
    }

    private Surveils surveils() {
        final Surveils s = new Surveils();
        game.subscribeToEvents(s);
        return s;
    }

    // ---- Lands -----------------------------------------------------------------------------------------------

    /** Gurgling Mill and its cycle: the opponent may draw, then exiles a card at the next end step; discard: scry 2. */
    private void opponentDrawLand(final String name, final String a, final String b) {
        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = true;
        final Card land = enter(name, me);
        choices(me).targets = null;
        AssertJUnit.assertEquals("the opponent drew", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("exiled a card from their hand at the end step", 1, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue(produces(land).contains(a) && produces(land).contains(b));

        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = false;
        enter(name, me);
        AssertJUnit.assertEquals("declined: no draw", 0, count(opp, ZoneType.Hand));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("declined: nothing exiled", 0, count(opp, ZoneType.Exile));

        newGame();
        final Scries s = scries();
        final Card c = hand(name, me);
        activate(c, "Scry");
        AssertJUnit.assertEquals("discard this: scry 2", 2, s.total);
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void gurglingMill() {
        opponentDrawLand("Gurgling Mill", "G", "U");
    }

    @Test
    public void rosyOldwood() {
        opponentDrawLand("Rosy Oldwood", "G", "W");
    }

    @Test
    public void corrodedHollow() {
        opponentDrawLand("Corroded Hollow", "B", "G");
    }

    /** A stun counter on a land I control when it enters; discard: look at target player's hand. */
    private void stunLand(final String name, final String a, final String b) {
        newGame();
        final Card swamp = lands("Swamp", 1, me).get(0);
        choices(me).prefer = called("Swamp");
        final Card land = enter(name, me);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("a stun counter on the chosen land", 1, stun(current(swamp)));
        AssertJUnit.assertEquals(0, stun(current(land)));
        AssertJUnit.assertTrue(produces(land).contains(a) && produces(land).contains(b));

        newGame();
        final Card secret = hand("Ornithopter", opp);
        final Card c = hand(name, me);
        AssertJUnit.assertFalse(AiCardMemory.isRememberedCard(me, secret, AiCardMemory.MemorySet.REVEALED_CARDS));
        activate(c, "Look at target player", opp);
        AssertJUnit.assertTrue("looked at the hand", AiCardMemory.isRememberedCard(me, secret, AiCardMemory.MemorySet.REVEALED_CARDS));
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
    }

    @Test
    public void sacredStandingStones() {
        stunLand("Sacred Standing Stones", "R", "W");
    }

    @Test
    public void chamberOfSecrets() {
        stunLand("Chamber of Secrets", "U", "B");
    }

    /** Choose one when it enters: two stun counters on this, or lose 5 life; discard: gain 2 life. */
    private void modalLand(final String name, final String a, final String b) {
        newGame();
        choices(me).modes.add("stun");
        final Card land = enter(name, me);
        AssertJUnit.assertEquals(2, stun(current(land)));
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertTrue(produces(land).contains(a) && produces(land).contains(b));

        newGame();
        choices(me).modes.add("Lose 5");
        final Card l2 = enter(name, me);
        AssertJUnit.assertEquals(0, stun(current(l2)));
        AssertJUnit.assertEquals(15, me.getLife());

        newGame();
        final Card c = hand(name, me);
        activate(c, "Gain 2");
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void volcanicDepths() {
        modalLand("Volcanic Depths", "U", "R");
    }

    @Test
    public void denseAquascape() {
        modalLand("Dense Aquascape", "G", "U");
    }

    @Test
    public void iceFloat() {
        modalLand("Ice Float", "W", "U");
    }

    @Test
    public void godlessAltar() {
        modalLand("Godless Altar", "W", "B");
    }

    /** Enters tapped, surveil 1; adds two colours; T, Sacrifice this: surveil 2. */
    private void surveilLand(final String name, final String colours) {
        newGame();
        final Surveils s = surveils();
        final Card land = enter(name, me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("surveil 1", 1, s.total);
        AssertJUnit.assertTrue(produces(land), produces(land).contains("Combo " + colours));
        current(land).setTapped(false);
        activate(land, "Surveil 2");
        AssertJUnit.assertEquals("surveil 2", 3, s.total);
        AssertJUnit.assertTrue(in(land, ZoneType.Graveyard));
    }

    @Test
    public void stagnantPools() {
        surveilLand("Stagnant Pools", "U B");
    }

    @Test
    public void spookyVilla() {
        surveilLand("Spooky Villa", "W U");
    }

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
    public void regentsCourt() {
        oneOfLand("Regents Court", "W B");
    }

    @Test
    public void elderPines() {
        oneOfLand("Elder Pines", "G U");
    }

    @Test
    public void blessedFountain() {
        oneOfLand("Blessed Fountain", "W U");
    }

    /** Artifact land: enters tapped; adds its colour; T, sacrifice: CC; when it goes to a graveyard, fetch a basic type tapped. */
    private void artifactLand(final String name, final String colour, final String basic) {
        newGame();
        library(me, "Swamp", basic);
        final Card land = enter(name, me);
        AssertJUnit.assertTrue(current(land).isArtifact() && current(land).isLand());
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertTrue(produces(land), produces(land).startsWith(colour + "|"));
        current(land).setTapped(false);
        choices(me).prefer = called("Swamp").or(called(basic));
        mana(land, "CC");
        AssertJUnit.assertEquals("CC", 2, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertTrue(in(land, ZoneType.Graveyard));
        final Card fetched = first(me, ZoneType.Battlefield, basic);
        AssertJUnit.assertNotNull("searched for a " + basic, fetched);
        AssertJUnit.assertTrue("put into play tapped", fetched.isTapped());
        AssertJUnit.assertEquals("not the Swamp", 0, countNamed(me, ZoneType.Battlefield, "Swamp"));
    }

    @Test
    public void sovereignEstate() {
        artifactLand("Sovereign Estate", "W", "Plains");
    }

    @Test
    public void desertCache() {
        artifactLand("Desert Cache", "R", "Mountain");
    }

    @Test
    public void outpostTreefort() {
        artifactLand("Outpost Treefort", "G", "Forest");
    }

    /** Enters tapped if a land card is in my graveyard; T, sacrifice: fetch one of two types, untapped; can't be countered. */
    private void fetchLand(final String name, final String a, final String b) {
        newGame();
        final Card untapped = enter(name, me);
        AssertJUnit.assertFalse("no land in my graveyard: untapped", current(untapped).isTapped());
        grave("Swamp", opp);
        AssertJUnit.assertFalse(current(enter(name, me)).isTapped());
        grave("Plains", me);
        AssertJUnit.assertTrue("a land in my graveyard: tapped", current(enter(name, me)).isTapped());

        newGame();
        library(me, a, "Plains", b);
        final Card land = enter(name, me);
        AssertJUnit.assertFalse(ability(current(land), "Search").isCounterableBy(null));
        choices(me).prefer = called("Plains").or(called(a)).or(called(b));
        activate(land, "Search");
        AssertJUnit.assertTrue(in(land, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not a Plains", 0, countNamed(me, ZoneType.Battlefield, "Plains"));
        final long found = countNamed(me, ZoneType.Battlefield, a) + countNamed(me, ZoneType.Battlefield, b);
        AssertJUnit.assertEquals(1, found);
        AssertJUnit.assertTrue("untapped", me.getCardsIn(ZoneType.Battlefield).stream().noneMatch(Card::isTapped));
    }

    @Test
    public void tropicChannel() {
        fetchLand("Tropic Channel", "Forest", "Island");
    }

    @Test
    public void witheringWoods() {
        fetchLand("Withering Woods", "Swamp", "Forest");
    }

    @Test
    public void summonedStairway() {
        newGame();
        library(me, "Gurgling Mill", "Woolly Thoctar");
        final Card stair = enter("Summoned Stairway", me);
        final SpellAbility search = ability(current(stair), "Search");
        AssertJUnit.assertFalse("can't be countered", search.isCounterableBy(null));
        choices(me).prefer = called("Woolly Thoctar").or(called("Gurgling Mill"));
        activate(stair, "Search");
        final Card mill = first(me, ZoneType.Battlefield, "Gurgling Mill");
        AssertJUnit.assertNotNull("a basic-typed land (Forest Island)", mill);
        AssertJUnit.assertTrue("tapped", mill.isTapped());
        AssertJUnit.assertEquals("put into my graveyard: gain 1", 21, me.getLife());

        // Cycling 2, and the gain from the hand
        newGame();
        lands("Swamp", 2, me);
        final Card c = hand("Summoned Stairway", me);
        activate(c, "Cycling");
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("from anywhere: gain 1", 21, me.getLife());
    }

    @Test
    public void clockworkPortal() {
        newGame();
        library(me, "Plains");
        lands("Swamp", 1, me);
        final Card portal = enter("Clockwork Portal", me);
        AssertJUnit.assertTrue(current(portal).isArtifact());
        AssertJUnit.assertEquals("C|", produces(portal));
        final SpellAbility search = ability(current(portal), "Search");
        AssertJUnit.assertFalse("can't be countered", search.isCounterableBy(null));
        playUntil(opp, PhaseType.MAIN1);
        untapAll(me);
        AssertJUnit.assertFalse("not at flash speed", canPlay(ability(current(portal), "Search")));
        playUntil(me, PhaseType.MAIN1);
        untapAll(me);
        activate(portal, "Search");
        final Card plains = first(me, ZoneType.Battlefield, "Plains");
        AssertJUnit.assertNotNull(plains);
        AssertJUnit.assertFalse("untapped", plains.isTapped());
        AssertJUnit.assertTrue(in(portal, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid 1", 1, me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Swamp") && c.isTapped()).count());
    }

    @Test
    public void strangeUtopia() {
        newGame();
        final Card u = enter("Strange Utopia", me);
        AssertJUnit.assertTrue(produces(u).contains("C|") && produces(u).contains("Any|"));
        mana(u, "any color");
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("doesn't untap during my next untap step", current(u).isTapped());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("untaps the turn after", current(u).isTapped());
        mana(u, "Add C");
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("C: untaps as usual", current(u).isTapped());

        // WUBRG, T, Exile this: target player takes an extra turn
        newGame();
        for (final String l : List.of("Plains", "Island", "Swamp", "Mountain", "Forest")) {
            lands(l, 1, me);
        }
        final Card x = enter("Strange Utopia", me);
        final int turn = game.getPhaseHandler().getTurn();
        activate(x, "extra turn", me);
        AssertJUnit.assertTrue(in(x, ZoneType.Exile));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn comes next", turn + 1, game.getPhaseHandler().getTurn());
    }

    @Test
    public void saltMire() {
        newGame();
        final Card t = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(t);
        final Card m = enter("Salt Mire", me);
        choices(me).targets = null;
        AssertJUnit.assertTrue("enters tapped", current(m).isTapped());
        AssertJUnit.assertEquals("+2/+2", 806, pt(current(t)));
        AssertJUnit.assertTrue(produces(m).contains("Combo W B"));
        current(m).setTapped(false);
        activate(m, "+1/+1 counter", t);
        AssertJUnit.assertEquals(1, p1p1(current(t)));
        AssertJUnit.assertTrue(in(m, ZoneType.Graveyard));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("+2/+2 this turn only", 705, pt(current(t)));
    }

    @Test
    public void rottedDregs() {
        newGame();
        final Card d = enter("Rotted Dregs", me);
        AssertJUnit.assertTrue("enters tapped", current(d).isTapped());
        AssertJUnit.assertEquals("enters: gain 2", 22, me.getLife());
        AssertJUnit.assertEquals("B|", produces(d));

        newGame();
        lands("Swamp", 2, me);
        activate(hand("Rotted Dregs", me), "Cycling");
        AssertJUnit.assertEquals("cycling draws", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("discard: gain 2", 22, me.getLife());

        newGame();
        discard(me, hand("Rotted Dregs", me));
        AssertJUnit.assertEquals("discarded by an effect: gain 2", 22, me.getLife());
    }

    // ---- Spells ----------------------------------------------------------------------------------------------

    @Test
    public void invalidate() {
        newGame();
        lands("Island", 6, me);
        lands("Plains", 2, opp);
        lands("Swamp", 1, opp);
        final SpellAbility thopter = oppCasts("Ornithopter");
        cast(hand("Invalidate", me), thopter);
        AssertJUnit.assertTrue("artifact spell countered", in(thopter.getHostCard(), ZoneType.Graveyard));
        final SpellAbility obedience = oppCasts("Blind Obedience");
        cast(hand("Invalidate", me), obedience);
        AssertJUnit.assertTrue("enchantment spell countered", in(obedience.getHostCard(), ZoneType.Graveyard));
        final SpellAbility bump = oppCasts("Bump in the Night", me);
        cast(hand("Invalidate", me), bump);
        AssertJUnit.assertEquals("sorcery spell countered", 20, me.getLife());
        lands("Swamp", 3, opp);
        final SpellAbility hawk = oppCasts("Vampire Nighthawk");
        AssertJUnit.assertFalse("not a creature spell", canTargetSpell(hand("Invalidate", me), me, hawk));
    }

    @Test
    public void interrupt() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, opp);
        final SpellAbility bump = oppCasts("Bump in the Night", me);
        cast(hand("Interrupt", me), bump);
        AssertJUnit.assertEquals("countered", 20, me.getLife());
        lands("Swamp", 3, opp);
        final SpellAbility alms = oppCasts("Alms of the Vein", me);
        AssertJUnit.assertFalse("mana value 3", canTargetSpell(hand("Interrupt", me), me, alms));
        lands("Island", 2, opp);
        final SpellAbility chart = oppCasts("Chart a Course");
        AssertJUnit.assertTrue("mana value 2", canTargetSpell(hand("Interrupt", me), me, chart));

        newGame();
        lands("Island", 2, me);
        final Card c = hand("Interrupt", me);
        activate(c, "Cycling");
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertTrue("paid 2", me.getCardsIn(ZoneType.Battlefield).stream().allMatch(Card::isTapped));
    }

    @Test
    public void backstab() {
        newGame();
        lands("Swamp", 2, me);
        final Card shade = creature("Dread Shade", opp);
        shade.setCounters(CounterEnumType.P1P1, 2);
        hand("Woolly Thoctar", opp);
        final Card thoctar = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("black creatures only", canTarget(hand("Backstab", me), me, thoctar));
        cast(hand("Backstab", me), shade);
        AssertJUnit.assertEquals("-4/-4", 101, pt(current(shade)));
        AssertJUnit.assertEquals("its controller discards", 0, count(opp, ZoneType.Hand));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("this turn", 505, pt(current(shade)));
    }

    @Test
    public void interrogate() {
        newGame();
        lands("Swamp", 2, me);
        hand("Bump in the Night", opp);
        hand("Swamp", opp);
        final Card hidden = hand("Ornithopter", opp);
        choices(opp).prefer = called("Ornithopter");
        choices(me).modes.add("nonland card revealed");
        choices(me).prefer = called("Swamp").or(called("Bump in the Night"));
        cast(hand("Interrogate", me), opp);
        AssertJUnit.assertEquals("a nonland card revealed", 1, countNamed(opp, ZoneType.Graveyard, "Bump in the Night"));
        AssertJUnit.assertTrue(in(hidden, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Swamp"));
        AssertJUnit.assertEquals("no raid", 20, opp.getLife());
        AssertJUnit.assertFalse("the hidden card wasn't revealed", AiCardMemory.isRememberedCard(me, hidden, AiCardMemory.MemorySet.REVEALED_CARDS));

        // The card that wasn't revealed, and raid
        newGame();
        final Card a = creature("Woolly Thoctar", me);
        attack(me, null, a);
        lands("Swamp", 2, me);
        hand("Bump in the Night", opp);
        final Card h2 = hand("Ornithopter", opp);
        choices(opp).prefer = called("Ornithopter");
        choices(me).modes.add("wasn't revealed");
        cast(hand("Interrogate", me), opp);
        AssertJUnit.assertTrue("the unrevealed card", in(h2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Bump in the Night"));
        AssertJUnit.assertEquals("raid: loses 3", 20 - 6 - 3, opp.getLife());
    }

    @Test
    public void scorch() {
        newGame();
        lands("Mountain", 2, me);
        for (int i = 0; i < 3; i++) {
            grave("Woolly Thoctar", me);
        }
        grave("Bump in the Night", me);
        grave("Chart a Course", me);
        cast(hand("Scorch", me), opp);
        AssertJUnit.assertEquals("two sorceries: 2 damage", 18, opp.getLife());
        grave("Alms of the Vein", me);
        cast(hand("Scorch", me), opp);
        AssertJUnit.assertEquals("arcane mastery: 3 damage", 15, opp.getLife());
    }

    @Test
    public void mysteriousDisappearance() {
        newGame();
        lands("Plains", 2, me);
        final Scries s = scries();
        final Card hawk = creature("Vampire Nighthawk", opp);
        final int lib = count(opp, ZoneType.Library);
        cast(hand("Mysterious Disappearance", me), hawk);
        AssertJUnit.assertTrue("shuffled into its owner's library", in(hawk, ZoneType.Library));
        AssertJUnit.assertEquals(lib + 1, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("the owner investigates", 1, tokens(opp).size());
        final Card clue = tokens(opp).get(0);
        AssertJUnit.assertTrue(clue.isEnchantment() && clue.getType().hasSubtype("Clue"));
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertEquals("scry 2", 2, s.total);
    }

    @Test
    public void moxBismuth() {
        newGame();
        final Card mox = enter("Mox Bismuth", me);
        AssertJUnit.assertTrue(current(mox).getType().isLegendary());
        AssertJUnit.assertFalse("needs a card to exile", canPay(ability(current(mox), "CC"), me));
        final Card t = hand("Woolly Thoctar", me);
        mana(mox, "CC");
        AssertJUnit.assertEquals(2, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertTrue(in(t, ZoneType.Exile));
        AssertJUnit.assertTrue(current(mox).isTapped());
    }

    @Test
    public void subvert() {
        newGame();
        lands("Swamp", 2, me);
        library(me, "Plains", "Island");
        hand("Bump in the Night", opp);
        final Card annul = hand("Annul", opp);
        final Card thopter = hand("Ornithopter", opp);
        hand("Swamp", opp);
        choices(me).type = "Sorcery";
        choices(me).prefer = called("Annul");
        cast(hand("Subvert", me), opp);
        AssertJUnit.assertEquals("the nonflash sorcery", 1, countNamed(opp, ZoneType.Graveyard, "Bump in the Night"));
        AssertJUnit.assertTrue("not the flash sorcery", in(annul, ZoneType.Hand));
        AssertJUnit.assertTrue(in(thopter, ZoneType.Hand));
        AssertJUnit.assertEquals("scan exiles one of two", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(11, count(me, ZoneType.Library));

        newGame();
        lands("Swamp", 2, me);
        hand("Ornithopter", opp);
        hand("Swamp", opp);
        choices(me).type = "Creature";
        cast(hand("Subvert", me), opp);
        AssertJUnit.assertEquals("the chosen type", 1, countNamed(opp, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
    }

    @Test
    public void massacreTotem() {
        newGame();
        for (int i = 0; i < 6; i++) {
            grave("Woolly Thoctar", opp);
        }
        grave("Woolly Thoctar", me);
        lands("Swamp", 1, me);
        final Card totem = enter("Massacre Totem", me);
        activate(totem, "five cards");
        AssertJUnit.assertEquals("five from the opponent's graveyard", 5, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not mine", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("two stun counters", 2, stun(current(totem)));
        AssertJUnit.assertTrue(current(totem).isTapped());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("a stun counter keeps it tapped", current(totem).isTapped());
        AssertJUnit.assertEquals(1, stun(current(totem)));

        current(totem).setTapped(false);
        final int hand = count(me, ZoneType.Hand);
        final Card target = opp.getCardsIn(ZoneType.Graveyard).get(0);
        activate(totem, "Exile target card", target);
        AssertJUnit.assertTrue(in(target, ZoneType.Exile));
        AssertJUnit.assertEquals("draw a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(totem, ZoneType.Graveyard));
    }

    @Test
    public void sentinelTotem() {
        newGame();
        library(me, "Plains", "Island");
        final Card totem = enter("Sentinel Totem", me);
        AssertJUnit.assertEquals("scan: one exiled", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("the other stays", 11, count(me, ZoneType.Library));
        final Card top = me.getCardsIn(ZoneType.Library).get(0);
        AssertJUnit.assertTrue("on top", named(top, "Plains") || named(top, "Island"));

        grave("Woolly Thoctar", me);
        grave("Woolly Thoctar", opp);
        grave("Swamp", opp);
        activate(totem, "Exile all cards");
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Exile));
        AssertJUnit.assertTrue(in(totem, ZoneType.Exile));
    }

    @Test
    public void surgicalExpulsion() {
        newGame();
        final Card app = creature("Tattered Apparition", opp);
        final Card hawk = creature("Vampire Nighthawk", opp);
        final Card swamp = lands("Swamp", 1, opp).get(0);
        AssertJUnit.assertFalse("mana value 3", canTarget(hand("Surgical Expulsion", me), me, hawk));
        AssertJUnit.assertFalse("nonland", canTarget(hand("Surgical Expulsion", me), me, swamp));
        cast(hand("Surgical Expulsion", me), app);
        AssertJUnit.assertTrue(in(app, ZoneType.Hand));
        AssertJUnit.assertEquals("H/U paid with 2 life", 18, me.getLife());
    }

    @Test
    public void pyrodominate() {
        newGame();
        lands("Mountain", 1, me);
        lands("Mountain", 1, opp);
        final SpellAbility touch = oppCasts("Searing Touch", me);
        choices(me).confirm = true;
        choices(me).newTargets = List.of(opp);
        cast(hand("Pyrodominate", me), touch);
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals("new target", 18, opp.getLife());

        newGame();
        lands("Swamp", 1, opp);
        final SpellAbility bump = oppCasts("Bump in the Night", me);
        AssertJUnit.assertFalse("red spells only", canTargetSpell(hand("Pyrodominate", me), me, bump));
    }

    @Test
    public void unpiphany() {
        newGame();
        lands("Swamp", 1, me);
        final Card obedience = hand("Blind Obedience", opp);
        final Card thopter = hand("Ornithopter", opp);
        choices(me).prefer = called("Ornithopter");
        cast(hand("Unpiphany", me), opp);
        AssertJUnit.assertTrue("not an artifact", in(thopter, ZoneType.Hand));
        final List<Card> lib = new java.util.ArrayList<>(opp.getCardsIn(ZoneType.Library));
        AssertJUnit.assertTrue("on the bottom", named(lib.get(lib.size() - 1), "Blind Obedience"));
        AssertJUnit.assertFalse(in(obedience, ZoneType.Hand));

        newGame();
        lands("Swamp", 1, me);
        hand("Bump in the Night", opp);
        cast(hand("Unpiphany", me), opp);
        final List<Card> lib2 = new java.util.ArrayList<>(opp.getCardsIn(ZoneType.Library));
        AssertJUnit.assertTrue("a sorcery", named(lib2.get(lib2.size() - 1), "Bump in the Night"));
    }

    @Test
    public void cracklingBurst() {
        newGame();
        lands("Mountain", 3, me);
        cast(hand("Crackling Burst", me), opp);
        AssertJUnit.assertEquals("from the hand: 2", 18, opp.getLife());

        final Card f = hand("Crackling Burst", me);
        cast(me, current(f).getAllSpellAbilities().stream().filter(SpellAbility::isForetelling).findFirst().orElseThrow(), null);
        AssertJUnit.assertTrue(in(f, ZoneType.Exile) && current(f).isForetold());
        AssertJUnit.assertEquals("foretelling costs 2", 3, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isTapped).count());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("still foretold", in(f, ZoneType.Exile));
        lands("Mountain", 1, me);
        cast(me, alternative(f, SpellAbility::isForetold), targeting(opp));
        AssertJUnit.assertEquals("cast from exile: 5", 13, opp.getLife());
    }

    @Test
    public void chainOfLightning() {
        newGame();
        lands("Mountain", 1, me);
        choices(opp).confirm = false;
        cast(hand("Chain of Lightning", me), opp);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals("not copied", 20, me.getLife());

        newGame();
        lands("Mountain", 1, me);
        choices(opp).confirm = true;
        choices(me).confirm = false;
        cast(hand("Chain of Lightning", me), opp);
        AssertJUnit.assertEquals("the damaged player copied it: 3 more damage", 34, opp.getLife() + me.getLife());
        AssertJUnit.assertEquals(17, me.getLife());
    }

    @Test
    public void rumblethrag() {
        newGame();
        lands("Forest", 7, me);
        final Card r = hand("Rumblethrag", me);
        cast(r);
        AssertJUnit.assertEquals(606, pt(current(r)));
        AssertJUnit.assertTrue(current(r).isEnchantment());
        kill(r);
        AssertJUnit.assertEquals("two 3/3 Beasts", 2, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).stream().allMatch(t -> pt(t) == 303 && t.getType().hasCreatureType("Beast") && t.isGreen()));
        AssertJUnit.assertEquals("greatest power: 3", 23, me.getLife());

        // Evoke 5G: sacrificed when it enters, the greatest power is Woolly Thoctar's
        newGame();
        lands("Forest", 6, me);
        creature("Woolly Thoctar", me);
        final Card e = hand("Rumblethrag", me);
        cast(me, alternative(e, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue(in(e, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertEquals("greatest power: 6", 26, me.getLife());
    }

    @Test
    public void miracleGrowth() {
        newGame();
        lands("Forest", 1, me);
        final Card t = creature("Woolly Thoctar", me);
        final Card o = creature("Ornithopter", me);
        cast(hand("Miracle Growth", me));
        AssertJUnit.assertEquals("bolster 1: the least toughness", 1, p1p1(current(o)));
        AssertJUnit.assertEquals(0, p1p1(current(t)));

        newGame();
        lands("Forest", 1, me);
        lands("Swamp", 1, me);
        final Card t2 = creature("Woolly Thoctar", me);
        final Card o2 = creature("Ornithopter", me);
        cast(hand("Bump in the Night", me), opp);
        cast(hand("Miracle Growth", me));
        AssertJUnit.assertEquals("storm: one copy, two bolsters", 2, p1p1(current(o2)));
        AssertJUnit.assertEquals(0, p1p1(current(t2)));
    }

    @Test
    public void shadesCraving() {
        newGame();
        lands("Swamp", 3, me);
        final Card hawk = creature("Vampire Nighthawk", opp);
        hand("Woolly Thoctar", opp);
        hand("Woolly Thoctar", opp);
        hand("Woolly Thoctar", me);
        cast(hand("Shades Craving", me), hawk);
        AssertJUnit.assertTrue(in(hawk, ZoneType.Graveyard));
        AssertJUnit.assertEquals("each player discards one", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
    }

    @Test
    public void greenwealdAdvocate() {
        newGame();
        library(me, "Plains");
        library(opp, "Swamp");
        lands("Forest", 1, me);
        choices(me).confirm = true;
        choices(opp).confirm = false;
        final Card g = hand("Greenweald Advocate", me);
        cast(g);
        final Card plains = first(me, ZoneType.Battlefield, "Plains");
        AssertJUnit.assertNotNull("enters: I searched", plains);
        AssertJUnit.assertTrue("tapped", plains.isTapped());
        AssertJUnit.assertEquals("the opponent declined", 0, count(opp, ZoneType.Battlefield));
        AssertJUnit.assertEquals(201, pt(current(g)));

        choices(opp).confirm = true;
        choices(me).confirm = false;
        kill(g);
        final Card swamp = first(opp, ZoneType.Battlefield, "Swamp");
        AssertJUnit.assertNotNull("dies: the opponent searched", swamp);
        AssertJUnit.assertTrue(swamp.isTapped());
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Plains"));
    }

    @Test
    public void burningTreeBloodcrow() {
        newGame();
        lands("Forest", 1, me);
        final Card b = hand("Burning-Tree Bloodcrow", me);
        cast(b);
        AssertJUnit.assertTrue("R/G paid with G", in(b, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.TRAMPLE) && current(b).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("haste", CombatUtil.canAttack(current(b)));
        final Card t = enter("Woolly Thoctar", me);
        AssertJUnit.assertFalse("summoning sick", CombatUtil.canAttack(current(t)));
        activate(b, "creatures can attack");
        AssertJUnit.assertTrue(in(b, ZoneType.Graveyard));
        AssertJUnit.assertTrue("can attack as if it had haste", CombatUtil.canAttack(current(t)));
        AssertJUnit.assertFalse("no haste keyword", current(t).hasKeyword(Keyword.HASTE));
        attack(me, null, t);
        AssertJUnit.assertEquals(14, opp.getLife());
    }

    @Test
    public void nissaRevaneAnimist() {
        newGame();
        final Card swamp = lands("Swamp", 1, me).get(0);
        final Card nissa = creature("Nissa Revane Animist", me);
        AssertJUnit.assertTrue(current(nissa).getType().isLegendary());
        choices(me).modes.add("two +1/+1 counters");
        choices(me).targets = List.of(swamp);
        enter("Plains", me);
        AssertJUnit.assertTrue("became a creature", current(swamp).isCreature() && current(swamp).isLand());
        AssertJUnit.assertTrue(current(swamp).getType().hasCreatureType("Elemental"));
        AssertJUnit.assertEquals("0/0 with two counters", 202, pt(current(swamp)));
        AssertJUnit.assertTrue(current(swamp).hasKeyword(Keyword.HASTE));

        choices(me).targets = null;
        choices(me).modes.add("each land creature");
        enter("Island", me);
        AssertJUnit.assertEquals("one more counter", 303, pt(current(swamp)));
        AssertJUnit.assertTrue("vigilance this turn", current(swamp).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertFalse("not Nissa (not a land)", current(nissa).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals(0, p1p1(current(nissa)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse(current(swamp).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue("still a creature", current(swamp).isCreature());
    }

    @Test
    public void staunchNaturalist() {
        newGame();
        final Card hog = creature("Meaty Hog", me);
        AssertJUnit.assertTrue(canPay(ability(current(hog), "Food"), me));
        creature("Staunch Naturalist", opp);
        AssertJUnit.assertFalse("can't sacrifice for a cost", canPay(ability(current(hog), "Food"), me));
        final Card feeder = creature("Arbor Elf", opp);
        lands("Swamp", 1, me);
        cast(hand("Innocent Blood", me));
        AssertJUnit.assertTrue("nor for an effect", in(hog, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(feeder, ZoneType.Battlefield));
    }

    @Test
    public void readTheStars() {
        newGame();
        enter("Read the Stars", me);
        playUntil(opp, PhaseType.MAIN1);
        library(me, "Forest", "Island", "Swamp", "Plains");
        choices(me).order = List.of("Swamp", "Plains", "Island");
        playUntil(me, PhaseType.UPKEEP);
        final List<Card> lib = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        // before: Plains, Swamp, Island, Forest; the top three put back as Island, Plains, Swamp
        AssertJUnit.assertTrue(lib.get(0) + " " + lib.get(1) + " " + lib.get(2) + " " + lib.get(3),
                named(lib.get(0), "Island") && named(lib.get(1), "Plains") && named(lib.get(2), "Swamp") && named(lib.get(3), "Forest"));

        newGame();
        lands("Plains", 1, me);
        final Card c = hand("Read the Stars", me);
        activate(c, "Cycling");
        AssertJUnit.assertEquals("cycling 1", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    @Test
    public void rovingBallista() {
        newGame();
        lands("Swamp", 4, me);
        final Card b = hand("Roving Ballista", me);
        final SpellAbility sa = b.getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, null);
        AssertJUnit.assertEquals("X = 2 with four mana", 2, p1p1(current(b)));
        final SpellAbility shoot = ability(current(b), "for each counter");
        AssertJUnit.assertTrue(shoot.getRestrictions().isSorcerySpeed());
        shoot.setXManaCostPaid(2);
        cast(me, shoot, targeting(opp));
        AssertJUnit.assertEquals("two counters: 2 damage", 18, opp.getLife());
        AssertJUnit.assertTrue("0/0 dies", in(b, ZoneType.Graveyard));

        newGame();
        lands("Swamp", 6, me);
        final Card b2 = hand("Roving Ballista", me);
        final SpellAbility sa2 = b2.getFirstSpellAbility();
        sa2.setXManaCostPaid(1);
        cast(me, sa2, null);
        activate(b2, "Put a +1/+1 counter");
        AssertJUnit.assertEquals("4: a counter", 2, p1p1(current(b2)));
        final SpellAbility one = ability(current(b2), "for each counter");
        one.setXManaCostPaid(1);
        cast(me, one, targeting(opp));
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertEquals(1, p1p1(current(b2)));
    }

    @Test
    public void ingenuityCharm() {
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Swamp", 1, opp);
        final SpellAbility bump = oppCasts("Bump in the Night", me);
        choices(me).modes.add("Counter");
        cast(hand("Ingenuity Charm", me), bump);
        AssertJUnit.assertEquals("countered: the opponent couldn't pay 2", 20, me.getLife());

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        final Card app = creature("Tattered Apparition", opp);
        final Card hawk = creature("Vampire Nighthawk", opp);
        choices(me).modes.add("2 damage");
        cast(hand("Ingenuity Charm", me), hawk);
        AssertJUnit.assertEquals("2 damage", 2, current(hawk).getDamage());
        AssertJUnit.assertTrue(in(app, ZoneType.Battlefield));

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        hand("Woolly Thoctar", me);
        hand("Woolly Thoctar", me);
        choices(me).modes.add("draws two");
        cast(hand("Ingenuity Charm", me), me);
        AssertJUnit.assertEquals("drew two", 2, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("discarded two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(3, count(me, ZoneType.Graveyard));
    }

    @Test
    public void solsticeCharm() {
        newGame();
        lands("Mountain", 2, me);
        choices(me).modes.add("3 damage");
        cast(hand("Solstice Charm", me), opp);
        AssertJUnit.assertEquals(17, opp.getLife());

        newGame();
        lands("Mountain", 2, me);
        library(me, "Swamp", "Bump in the Night", "Forest");
        choices(me).modes.add("Exile the top two");
        cast(hand("Solstice Charm", me));
        final Card forest = first(me, ZoneType.Exile, "Forest");
        final Card bump = first(me, ZoneType.Exile, "Bump in the Night");
        AssertJUnit.assertNotNull(forest);
        AssertJUnit.assertNotNull(bump);
        AssertJUnit.assertEquals("two exiled", 2, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue("may play them", current(forest).mayPlay(me).size() > 0 && current(bump).mayPlay(me).size() > 0);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("this turn only", current(bump).mayPlay(me).isEmpty());

        newGame();
        lands("Mountain", 2, me);
        choices(me).modes.add("Add RRRR");
        cast(hand("Solstice Charm", me));
        AssertJUnit.assertEquals(4, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.RED));
        final Card bolt = hand("Scorch", me);
        bolt.setCastFrom(me.getZone(ZoneType.Hand));
        AssertJUnit.assertFalse("can't cast sorcery spells", bolt.getFirstSpellAbility().checkRestrictions(bolt, me));
        final Card touch = hand("Searing Touch", me);
        touch.setCastFrom(me.getZone(ZoneType.Hand));
        AssertJUnit.assertFalse("nor flash sorceries", touch.getFirstSpellAbility().checkRestrictions(touch, me));
        final Card hawk = hand("Vampire Nighthawk", me);
        AssertJUnit.assertTrue("creatures are fine", hawk.getFirstSpellAbility().checkRestrictions(hawk, me));
    }

    @Test
    public void meatyHog() {
        newGame();
        lands("Forest", 2, me);
        final Card hog = creature("Meaty Hog", me);
        AssertJUnit.assertTrue(current(hog).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals(202, pt(current(hog)));
        activate(hog, "Food");
        AssertJUnit.assertTrue(in(hog, ZoneType.Graveyard));
        AssertJUnit.assertEquals("three Food tokens", 3, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).stream().allMatch(t -> t.isArtifact() && t.getType().hasSubtype("Food")));
        activate(tokens(me).get(0), "gain 3 life");
        AssertJUnit.assertEquals(23, me.getLife());
    }

    @Test
    public void luridVision() {
        newGame();
        lands("Swamp", 1, me);
        library(me, "Forest", "Island", "Swamp");
        final int lib = count(me, ZoneType.Library);
        cast(hand("Lurid Vision", me));
        AssertJUnit.assertEquals("exiled two", 2, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("drew the third", 1, count(me, ZoneType.Hand));
        final Card drawn = me.getCardsIn(ZoneType.Hand).get(0);
        AssertJUnit.assertTrue(named(drawn, "Forest") || named(drawn, "Island") || named(drawn, "Swamp"));
        AssertJUnit.assertEquals(lib - 3, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(18, me.getLife());
    }

    @Test
    public void nagaScalesower() {
        newGame();
        library(me, "Plains", "Island");
        final Card n = creature("Naga Scalesower", me);
        AssertJUnit.assertEquals(201, pt(current(n)));
        choices(me).prefer = called("Plains").or(called("Island"));
        kill(n);
        final Card island = first(me, ZoneType.Battlefield, "Island");
        AssertJUnit.assertNotNull(island);
        AssertJUnit.assertFalse("untapped", island.isTapped());
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Plains"));
    }

    @Test
    public void deathblow() {
        newGame();
        lands("Swamp", 1, me);
        final Card app = creature("Tattered Apparition", opp);
        final Card hawk = creature("Vampire Nighthawk", opp);
        final Card elf = creature("Arbor Elf", opp);
        AssertJUnit.assertFalse("mana value 3", canTarget(hand("Deathblow", me), me, hawk));
        AssertJUnit.assertFalse("mana value 1", canTarget(hand("Deathblow", me), me, elf));
        cast(hand("Deathblow", me), app);
        AssertJUnit.assertTrue(in(app, ZoneType.Graveyard));
    }

    @Test
    public void mageEaterSpider() {
        newGame();
        final Card spell = hand("Mage-Eater Spider", me);
        AssertJUnit.assertFalse("can't be countered", spell.getFirstSpellAbility().isCounterableBy(null));
        final Card s = creature("Mage-Eater Spider", me);
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.REACH));
        AssertJUnit.assertFalse("hexproof from blue", canTarget(hand("Boomerang", opp), opp, s));
        AssertJUnit.assertTrue("not from red", canTarget(hand("Searing Touch", opp), opp, s));
        final Card target = lands("Swamp", 1, me).get(0);
        lands("Island", 2, opp);
        oppCasts("Boomerang", target);
        resolve();
        AssertJUnit.assertEquals("a blue spell during my turn: a Spider", 1, tokens(me).size());
        final Card spider = tokens(me).get(0);
        AssertJUnit.assertTrue(pt(spider) == 102 && spider.hasKeyword(Keyword.REACH) && spider.isGreen());

        playUntil(opp, PhaseType.MAIN1);
        untapAll(opp);
        lands("Island", 2, opp);
        oppCasts("Boomerang", current(target));
        resolve();
        AssertJUnit.assertEquals("not during their turn", 1, tokens(me).size());
    }

    @Test
    public void autumnalVeil() {
        newGame();
        lands("Forest", 1, me);
        final Card app = creature("Tattered Apparition", me);
        creature("Vampire Nighthawk", opp);
        cast(hand("Autumnal Veil", me));
        AssertJUnit.assertEquals("an opponent controls a black permanent: draw", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertFalse("I have hexproof from black", canTarget(hand("Bump in the Night", opp), opp, me));
        AssertJUnit.assertFalse("my permanents too", canTarget(hand("Deathblow", opp), opp, app));
        AssertJUnit.assertTrue("not from red", canTarget(hand("Searing Touch", opp), opp, me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("this turn", canTarget(hand("Bump in the Night", opp), opp, me));

        // A black spell
        newGame();
        lands("Forest", 1, me);
        lands("Swamp", 1, opp);
        oppCasts("Bump in the Night", opp);
        cast(hand("Autumnal Veil", me));
        AssertJUnit.assertEquals("a black spell: draw", 1, me.getNumDrawnThisTurn());

        newGame();
        lands("Forest", 1, me);
        creature("Woolly Thoctar", opp);
        cast(hand("Autumnal Veil", me));
        AssertJUnit.assertEquals("nothing black: no draw", 0, me.getNumDrawnThisTurn());
    }

    @Test
    public void solarCharm() {
        newGame();
        lands("Plains", 2, me);
        choices(me).modes.add("Treasure");
        cast(hand("Solar Charm", me));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).getType().hasSubtype("Treasure"));

        newGame();
        lands("Plains", 2, me);
        final Card t = creature("Woolly Thoctar", me);
        final Card o = creature("Woolly Thoctar", opp);
        choices(me).modes.add("Regenerate");
        cast(hand("Solar Charm", me));
        kill(t);
        kill(o);
        AssertJUnit.assertTrue("regenerated", in(t, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(t).isTapped());
        AssertJUnit.assertTrue("only mine", in(o, ZoneType.Graveyard));

        newGame();
        lands("Plains", 2, me);
        choices(me).modes.add("can't lose");
        cast(hand("Solar Charm", me));
        me.setLife(-3, null);
        game.getAction().checkStateEffects(true);
        AssertJUnit.assertFalse("can't lose this turn", game.isGameOver());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse(game.isGameOver());
        AssertJUnit.assertEquals("life becomes 4 at the end step", 4, me.getLife());
    }
}
