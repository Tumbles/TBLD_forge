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
 * Placeholder cards that the old decklists use most, second batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards2Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Archemages Academy", "Arrogant Slayer", "Ashen Stronghold", "Ashmaw Tyrant",
            "Bazaar of Urshad", "Bleak Hold", "Broken Angel", "Caller of Forgotten Faces",
            "Carnivorous Coppice", "Ceremonial Boneyard", "Chronoboost", "Davriel Cane Diabolist",
            "Diffuse", "Double Tap", "Dreamy Fen", "Drifting Glacier",
            "Eldritch Gate", "Embernut Orchard", "Expansive Tundra", "Glimmermoth",
            "Glimpse of Glory", "Gnarled Knotwood", "Hermit Shack", "Hollowed Confessor",
            "Igniclasm", "Junkshop Assistant", "Lunar Charm", "Magma Sink",
            "Magma Spikes", "Monumental Tragedy", "Myr Galvanizer", "Norns Disdain",
            "Open Grave", "Overgrown Crypt", "Paragon of Honor", "Prolific Necromancer",
            "Psychobstruct", "Purloin", "Quakestep Behemoth", "Scrappy Myr",
            "Seacoast Caretaker", "Shadow Ritual", "Sinister Edict", "Submerged Tower",
            "Timberprong", "Transguild Promenade", "Unstable Geyser", "Victor Obsessive Stitcher",
            "Waterlogged Tomb", "Yixilid Silencer");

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

    // ---- Lands -------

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

    /** Only one per deck; adds two colours. */
    private void oneOfLand(final String name, final String colours) {
        newGame();
        final forge.item.PaperCard pc = forge.StaticData.instance().getCommonCards().getCard(name);
        AssertJUnit.assertEquals("a deck may contain only one", Integer.valueOf(1), forge.deck.DeckFormat.canHaveSpecificNumberInDeck(pc));
        final Card land = enter(name, me);
        AssertJUnit.assertFalse(current(land).isTapped());
        AssertJUnit.assertEquals("Combo " + colours + "|", produces(land));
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

    // ---- Lands of the families verified before ------------------------------------------------------------------

    private void artifactLand2(final String name, final String colour, final String fetch) {
        newGame();
        final String decoy = fetch.equals("Forest") ? "Swamp" : "Forest";
        library(me, decoy, fetch);
        final Card land = enter(name, me);
        AssertJUnit.assertTrue(current(land).isArtifact() && current(land).isLand());
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertTrue(produces(land), produces(land).startsWith(colour + "|"));
        current(land).setTapped(false);
        choices(me).prefer = called(fetch);
        mana(land, "CC");
        AssertJUnit.assertEquals("CC", 2, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertTrue(in(land, ZoneType.Graveyard));
        AssertJUnit.assertEquals("the " + fetch + " was exiled, not put into play", 1, countNamed(me, ZoneType.Exile, fetch));
        AssertJUnit.assertEquals("not in play", 0, countNamed(me, ZoneType.Battlefield, fetch));
        AssertJUnit.assertEquals("only its own land type is fetched", 1, countNamed(me, ZoneType.Library, decoy));
        choices(me).prefer = null;
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("at the next end step it goes to hand", 1, countNamed(me, ZoneType.Hand, fetch));
        AssertJUnit.assertEquals("no longer in exile", 0, countNamed(me, ZoneType.Exile, fetch));
    }

    @Test
    public void bleakHold() {
        artifactLand2("Bleak Hold", "B", "Swamp");
    }

    @Test
    public void submergedTower() {
        artifactLand2("Submerged Tower", "U", "Island");
    }

    @Test
    public void driftingGlacier() {
        fetchLand("Drifting Glacier", "Island", "Mountain");
        newGame();
        library(me, "Mountain");
        final Card glacier = enter("Drifting Glacier", me);
        activate(glacier, "Search");
        AssertJUnit.assertEquals("a Mountain is a legal choice", 1, countNamed(me, ZoneType.Battlefield, "Mountain"));
    }

    @Test
    public void dreamyFen() {
        fetchLand("Dreamy Fen", "Island", "Swamp");
        newGame();
        library(me, "Swamp");
        final Card fen = enter("Dreamy Fen", me);
        activate(fen, "Search");
        AssertJUnit.assertEquals("a Swamp is a legal choice", 1, countNamed(me, ZoneType.Battlefield, "Swamp"));
    }

    @Test
    public void embernutOrchard() {
        modalLand("Embernut Orchard", "R", "G");
    }

    @Test
    public void overgrownCrypt() {
        modalLand("Overgrown Crypt", "B", "G");
    }

    @Test
    public void magmaSink() {
        opponentDrawLand("Magma Sink", "B", "R", true);
    }

    @Test
    public void hermitShack() {
        oneOfLand("Hermit Shack", "B G");
    }

    @Test
    public void ashenStronghold() {
        oneOfLand("Ashen Stronghold", "B R");
    }

    @Test
    public void archemagesAcademy() {
        oneOfLand("Archemages Academy", "U R");
    }

    @Test
    public void waterloggedTomb() {
        oneOfLand("Waterlogged Tomb", "U B");
    }

    private void pumpLand(final String name, final String a, final String b) {
        newGame();
        final Card t = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(t);
        final Card m = enter(name, me);
        choices(me).targets = null;
        AssertJUnit.assertTrue("enters tapped", current(m).isTapped());
        AssertJUnit.assertEquals("+2/+2", 806, pt(current(t)));
        AssertJUnit.assertTrue(produces(m).contains("Combo " + a + " " + b));
        current(m).setTapped(false);
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("can't be activated at flash speed",
                ability(current(m), "+1/+1 counter").getRestrictions().isSorcerySpeed());
        activate(m, "+1/+1 counter", t);
        AssertJUnit.assertEquals(1, p1p1(current(t)));
        AssertJUnit.assertTrue(in(m, ZoneType.Graveyard));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("+2/+2 this turn only", 705, pt(current(t)));
    }

    @Test
    public void carnivorousCoppice() {
        pumpLand("Carnivorous Coppice", "B", "G");
    }

    @Test
    public void unstableGeyser() {
        pumpLand("Unstable Geyser", "U", "R");
    }

    @Test
    public void transguildPromenade() {
        newGame();
        final Card forest = lands("Forest", 1, me).get(0);
        choices(me).payUnless = true;
        final Card t = enter("Transguild Promenade", me);
        AssertJUnit.assertTrue(in(t, ZoneType.Battlefield));
        AssertJUnit.assertTrue("enters tapped", current(t).isTapped());
        AssertJUnit.assertTrue("paid 1: the Forest is tapped", current(forest).isTapped());
        AssertJUnit.assertTrue("all lands: any colour " + produces(forest), produces(forest).contains("Any"));
        AssertJUnit.assertTrue(produces(t).contains("Any"));

        newGame();
        final Card f2 = lands("Forest", 1, me).get(0);
        choices(me).payUnless = false;
        final Card t2 = enter("Transguild Promenade", me);
        AssertJUnit.assertTrue("not paid: sacrificed", in(t2, ZoneType.Graveyard));
        AssertJUnit.assertFalse("Forest is a plain Forest again", produces(f2).contains("Any"));
    }

    @Test
    public void magmaSpikes() {
        newGame();
        lands("Mountain", 1, me);
        cast(hand("Magma Spikes", me));
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void glimpseOfGlory() {
        newGame();
        lands("Plains", 1, me);
        lands("Forest", 2, me);
        lands("Mountain", 1, me);
        cast(hand("Glimpse of Glory", me));
        final int before = count(me, ZoneType.Library);
        cast(hand("Magma Spikes", me));
        AssertJUnit.assertEquals("a sorcery draws nothing", before, count(me, ZoneType.Library));
        cast(hand("Arbor Elf", me));
        AssertJUnit.assertEquals("a creature spell draws", before - 1, count(me, ZoneType.Library));
        final Card second = hand("Arbor Elf", me);
        cast(second);
        AssertJUnit.assertEquals("every creature spell draws", before - 2, count(me, ZoneType.Library));
        // The effect lasts this turn only
        playUntil(opp, PhaseType.MAIN1);
        final int later = count(opp, ZoneType.Library);
        AssertJUnit.assertTrue(later > 0);
        final int mine = count(me, ZoneType.Library);
        lands("Forest", 1, me);
        final Card third = hand("Arbor Elf", me);
        cast(third);
        AssertJUnit.assertEquals("over: no draw", mine, count(me, ZoneType.Library));
    }

    @Test
    public void seacoastCaretaker() {
        newGame();
        final Card c = creature("Seacoast Caretaker", me);
        final Card other = creature("Woolly Thoctar", me);
        choices(me).targets = List.of(other);
        enter("Forest", me);
        choices(me).targets = null;
        AssertJUnit.assertEquals(1, p1p1(current(other)));
        AssertJUnit.assertEquals(0, p1p1(current(c)));
        choices(me).targets = List.of(c);
        enter("Forest", opp);
        AssertJUnit.assertEquals("an opponent's land does nothing", 0, p1p1(current(c)));
        enter("Forest", me);
        AssertJUnit.assertEquals(1, p1p1(current(c)));
    }

    @Test
    public void myrGalvanizer() {
        newGame();
        lands("Forest", 1, me);
        final Card g = creature("Myr Galvanizer", me);
        final Card myr = creature("Scrappy Myr", me);
        final Card elf = creature("Arbor Elf", me);
        current(myr).setTapped(true);
        current(elf).setTapped(true);
        activate(g, "Untap each other Myr");
        AssertJUnit.assertTrue("the other Myr untaps", !current(myr).isTapped());
        AssertJUnit.assertTrue("the Elf stays tapped", current(elf).isTapped());
        AssertJUnit.assertTrue("Galvanizer taps itself", current(g).isTapped());
    }

    /** Casts the card, each target getting the whole division in turn (one target) or one damage each (two). */
    private void castDivided(final Card c, final Card... targets) {
        cast(c.getController(), current(c).getFirstSpellAbility(), sa -> {
            for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
                if (s.hasParam("DividedAsYouChoose") && s.usesTargeting()) {
                    for (final Card t : targets) {
                        s.getTargets().add(t);
                        s.addDividedAllocation(t, 2 / targets.length);
                    }
                }
            }
        });
    }

    @Test
    public void doubleTap() {
        newGame();
        lands("Mountain", 6, me);
        choices(me).modes.add("damage to target player");
        cast(hand("Double Tap", me), opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertFalse("can't gain life", opp.canGainLife());
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("this turn only", opp.canGainLife());

        newGame();
        lands("Mountain", 6, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card thoctar = creature("Woolly Thoctar", opp);
        choices(me).modes.add("divided among");
        castDivided(hand("Double Tap", me), elf);
        AssertJUnit.assertTrue("exiled instead of dying", in(elf, ZoneType.Exile));
        AssertJUnit.assertEquals(20, opp.getLife());
        choices(me).modes.add("divided among");
        castDivided(hand("Double Tap", me), thoctar);
        AssertJUnit.assertEquals("survives 2 damage", 2, current(thoctar).getDamage());
        AssertJUnit.assertTrue(in(thoctar, ZoneType.Battlefield));
    }

    @Test
    public void prolificNecromancer() {
        newGame();
        lands("Swamp", 3, me);
        final Card n = creature("Prolific Necromancer", me);
        final Card corpse = grave("Woolly Thoctar", me);
        activate(n, "Exile a creature");
        AssertJUnit.assertTrue("the creature card is exiled", in(corpse, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.DECAYED));
        AssertJUnit.assertEquals(202, pt(tokens(me).get(0)));

        newGame();
        final Card miller = creature("Prolific Necromancer", me);
        final int lib = count(me, ZoneType.Library);
        activate(miller, "Mill two");
        AssertJUnit.assertEquals(2, lib - count(me, ZoneType.Library));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue("taps", current(miller).isTapped());

        newGame();
        lands("Swamp", 1, me);
        final Card g = grave("Prolific Necromancer", me);
        final SpellAbility fromGrave = current(g).getAllSpellAbilities().stream()
                .filter(sa -> !sa.isSpell() && sa.getRestrictions().getZone() == ZoneType.Graveyard).findFirst().orElseThrow();
        cast(me, fromGrave, targeting());
        AssertJUnit.assertTrue(in(g, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tokens(me).size());
    }

    @Test
    public void purloin() {
        newGame();
        lands("Swamp", 4, me);
        final Card flash = hand("Shades Craving", opp);
        final Card plain = hand("Woolly Thoctar", opp);
        cast(hand("Purloin", me), opp);
        AssertJUnit.assertTrue("the flash card is discarded", in(flash, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(plain, ZoneType.Hand));
        AssertJUnit.assertEquals("a Treasure", 1, tokens(me).size());
        AssertJUnit.assertEquals("Treasure Token", tokens(me).get(0).getName());

        newGame();
        lands("Swamp", 4, me);
        hand("Woolly Thoctar", opp);
        cast(hand("Purloin", me), opp);
        AssertJUnit.assertEquals("no flash card: no Treasure", 0, tokens(me).size());
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));

        newGame();
        lands("Swamp", 1, me);
        activate(hand("Purloin", me), "Cycling");
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void junkshopAssistant() {
        newGame();
        library(me, "Woolly Thoctar", "Mox Bismuth", "Woolly Thoctar");
        choices(me).prefer = called("Mox Bismuth");
        final Card a = creature("Junkshop Assistant", me);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("the artifact is on top", "Mox Bismuth", me.getZone(ZoneType.Library).get(0).getName());
        final Card dead = grave("Mox Bismuth", me);
        final Card creatureCard = grave("Ornithopter", me);
        lands("Forest", 7, me);
        activate(a, "Return target artifact", dead);
        AssertJUnit.assertTrue(in(dead, ZoneType.Battlefield));
        AssertJUnit.assertTrue("sacrificed", in(a, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(creatureCard, ZoneType.Graveyard));
    }

    @Test
    public void victorObsessiveStitcher() {
        newGame();
        lands("Island", 1, me);
        final Card v = creature("Victor Obsessive Stitcher", me);
        library(me, "Woolly Thoctar");
        hand("Mox Bismuth", me);
        choices(me).prefer = called("Woolly Thoctar");
        activate(v, "Draw a card");
        AssertJUnit.assertEquals("a creature card discarded: a Zombie", 1, tokens(me).size());
        AssertJUnit.assertEquals("Zombie Token", tokens(me).get(0).getName());

        newGame();
        lands("Island", 1, me);
        final Card v2 = creature("Victor Obsessive Stitcher", me);
        library(me, "Mox Bismuth");
        hand("Woolly Thoctar", me);
        choices(me).prefer = called("Mox Bismuth");
        activate(v2, "Draw a card");
        AssertJUnit.assertEquals("a noncreature card: no Zombie", 0, tokens(me).size());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));

        newGame();
        creature("Victor Obsessive Stitcher", me);
        final Card z1 = addToken("b_2_2_zombie_decayed", me);
        final Card z2 = addToken("b_2_2_zombie_decayed", me);
        choices(me).confirm = true;
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("two Zombies sacrificed", !in(z1, ZoneType.Battlefield) && !in(z2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals(304, pt(tokens(me).get(0)));
        AssertJUnit.assertEquals("Zombie Horror Token", tokens(me).get(0).getName());
        AssertJUnit.assertTrue(tokens(me).get(0).isBlue());

        newGame();
        creature("Victor Obsessive Stitcher", me);
        addToken("b_2_2_zombie_decayed", me);
        choices(me).confirm = true;
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("only one Zombie: nothing", 1, tokens(me).size());
        AssertJUnit.assertEquals(202, pt(tokens(me).get(0)));
    }

    @Test
    public void davrielCaneDiabolist() {
        newGame();
        lands("Swamp", 1, me);
        final Card d = creature("Davriel Cane Diabolist", me);
        AssertJUnit.assertTrue("a Demon costs 1 less", canPay(current(hand("Dream Devourer", me)).getFirstSpellAbility(), me));
        AssertJUnit.assertFalse("a non-Demon doesn't", canPay(current(hand("Interrogate", me)).getFirstSpellAbility(), me));
        lands("Swamp", 1, opp);
        AssertJUnit.assertFalse("opponent's Demons don't", canPay(current(hand("Dream Devourer", opp)).getFirstSpellAbility(), opp));
        library(me, "Ornithopter");
        library(me, "Woolly Thoctar");
        choices(me).prefer = called("Ornithopter");
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("lose 3 life", 17, me.getLife());
        AssertJUnit.assertEquals("the chosen card is on top", "Ornithopter", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertTrue(in(d, ZoneType.Battlefield));
    }

    @Test
    public void shadowRitual() {
        newGame();
        lands("Swamp", 1, me);
        cast(hand("Shadow Ritual", me));
        AssertJUnit.assertEquals("BBB", 3, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.BLACK));
        AssertJUnit.assertEquals(17, me.getLife());

        newGame();
        lands("Swamp", 1, me);
        final Card e1 = creature("Arbor Elf", opp);
        final Card e2 = creature("Arbor Elf", opp);
        choices(opp).payUnless = true;
        cast(hand("Shadow Ritual", me));
        AssertJUnit.assertTrue("both sacrificed", !in(e1, ZoneType.Battlefield) && !in(e2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("countered: no mana, no life lost", 20, me.getLife());
        AssertJUnit.assertEquals(0, me.getManaPool().totalMana());

        newGame();
        lands("Swamp", 1, me);
        final Card e3 = creature("Arbor Elf", opp);
        creature("Arbor Elf", opp);
        choices(opp).payUnless = false;
        cast(hand("Shadow Ritual", me));
        AssertJUnit.assertTrue(in(e3, ZoneType.Battlefield));
        AssertJUnit.assertEquals(17, me.getLife());

        newGame();
        lands("Swamp", 1, me);
        creature("Arbor Elf", opp);
        choices(opp).payUnless = true;
        cast(hand("Shadow Ritual", me));
        AssertJUnit.assertEquals("one creature isn't enough to sacrifice two", 17, me.getLife());
    }

    @Test
    public void ceremonialBoneyard() {
        newGame();
        library(me, "Ornithopter", "Woolly Thoctar", "Woolly Thoctar");
        choices(me).prefer = called("Ornithopter");
        final Card y = enter("Ceremonial Boneyard", me);
        choices(me).prefer = null;
        AssertJUnit.assertTrue("enters tapped", current(y).isTapped());
        AssertJUnit.assertEquals("four time counters", 4, current(y).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("a card exiled", 1, count(me, ZoneType.Exile));
        final Card exiled = me.getCardsIn(ZoneType.Exile).get(0);
        AssertJUnit.assertEquals("Ornithopter", exiled.getState(forge.card.CardStateName.Original).getName());
        AssertJUnit.assertTrue("face down", exiled.isFaceDown());
        AssertJUnit.assertTrue(produces(y).contains("Combo U B"));
        current(y).setCounters(CounterEnumType.TIME, 2);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("one counter removed", 1, current(y).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("not yet in hand", 0, count(me, ZoneType.Hand));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(0, current(y).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("0 counters: not put into hand", 0, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("0 counters: put on top of the library", "Ornithopter",
                me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
    }

    @Test
    public void lunarCharm() {
        newGame();
        lands("Swamp", 6, me);
        choices(me).modes.add("loses 2 life");
        cast(hand("Lunar Charm", me));
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals(22, me.getLife());

        final Card big = creature("Woolly Thoctar", opp);
        final int base = pt(current(big));
        choices(me).modes.add("-2/-2");
        cast(hand("Lunar Charm", me), big);
        AssertJUnit.assertEquals("gets -2/-2", base - 202, pt(current(big)));

        newGame();
        lands("Swamp", 3, me);
        final Card a = grave("Arbor Elf", me);
        final Card b = grave("Ornithopter", me);
        final Card c = grave("Woolly Thoctar", me);
        choices(me).modes.add("Return up to two");
        cast(hand("Lunar Charm", me), a, b, c);
        AssertJUnit.assertTrue("two returned", in(a, ZoneType.Hand) && in(b, ZoneType.Hand));
        AssertJUnit.assertTrue("up to two", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("lose 2 life", 18, me.getLife());
    }

    @Test
    public void diffuse() {
        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        AssertJUnit.assertTrue(current(hand("Diffuse", me)).hasKeyword(Keyword.STORM));
        lands("Forest", 1, opp);
        choices(opp).payUnless = false;
        final SpellAbility s = oppCasts("Arbor Elf");
        final Card diffuse = hand("Diffuse", me);
        cast(me, current(diffuse).getFirstSpellAbility(), targeting(s));
        AssertJUnit.assertEquals("countered: Arbor Elf in graveyard", 1, countNamed(opp, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertTrue("gained at least 2 life", me.getLife() >= 22);

        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Forest", 3, opp);
        choices(opp).payUnless = true;
        final SpellAbility s2 = oppCasts("Arbor Elf");
        cast(me, current(hand("Diffuse", me)).getFirstSpellAbility(), targeting(s2));
        AssertJUnit.assertEquals("paid 1: not countered", 1, countNamed(opp, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("no life", 20, me.getLife());
    }

    @Test
    public void scrappyMyr() {
        newGame();
        final Card myr = hand("Scrappy Myr", me);
        AssertJUnit.assertFalse("costs 1 without metalcraft", canPay(current(myr).getFirstSpellAbility(), me));
        lands("Forest", 1, me);
        AssertJUnit.assertTrue(canPay(current(myr).getFirstSpellAbility(), me));

        newGame();
        for (int i = 0; i < 3; i++) {
            enter("Ornithopter", me);
        }
        final Card m2 = hand("Scrappy Myr", me);
        AssertJUnit.assertTrue("metalcraft: costs 0", canPay(current(m2).getFirstSpellAbility(), me));
        cast(m2);
        AssertJUnit.assertTrue(in(m2, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(m2).hasKeyword(Keyword.HASTE));

        newGame();
        final Card c = creature("Scrappy Myr", me);
        attack(me, null, c);
        AssertJUnit.assertEquals("attack: get E, the AI pays it for +1/+0: 1 damage from a 0-power creature", 19, opp.getLife());
        me.setCounters(CounterEnumType.ENERGY, 1);
        activate(c, "gets +1/+0");
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("+1/+0 more than the AI's own pump", 202, pt(current(c)));
        AssertJUnit.assertFalse("no energy: can't", canPlay(ability(current(c), "gets +1/+0")));
    }

    @Test
    public void chronoboost() {
        newGame();
        lands("Island", 4, me);
        cast(hand("Chronoboost", me), me);
        AssertJUnit.assertFalse("can't draw", me.canDraw());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("first extra turn", me.isExtraTurn() || game.getPhaseHandler().getPlayerTurn().isExtraTurn());
        AssertJUnit.assertFalse("can't draw in the first extra turn", me.canDraw());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue(game.getPhaseHandler().getPlayerTurn().isExtraTurn());
        AssertJUnit.assertFalse("can't draw in the second", me.canDraw());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("a regular turn", game.getPhaseHandler().getPlayerTurn().isExtraTurn());
        AssertJUnit.assertTrue("can draw again", me.canDraw());
    }

    @Test
    public void igniclasm() {
        newGame();
        lands("Mountain", 1, me);
        AssertJUnit.assertFalse(canPay(hand("Igniclasm", me).getFirstSpellAbility(), me));
        lands("Mountain", 1, me);
        final Card spell = hand("Igniclasm", me);
        AssertJUnit.assertTrue("affinity for Mountains: 2 Mountains pay {3}{R}", canPay(current(spell).getFirstSpellAbility(), me));
        final Card elf = creature("Arbor Elf", opp);
        final Card bird = creature("Ornithopter", opp);
        final Card big = creature("Woolly Thoctar", me);
        cast(spell);
        AssertJUnit.assertTrue("a 1/1 dies", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("flying: no damage", 0, current(bird).getDamage());
        AssertJUnit.assertEquals("2 damage", 2, current(big).getDamage());
    }

    @Test
    public void sinisterEdict() {
        newGame();
        lands("Swamp", 2, me);
        final Card e1 = creature("Arbor Elf", opp);
        final Card e2 = creature("Ornithopter", opp);
        creature("Woolly Thoctar", me);
        cast(hand("Sinister Edict", me), opp);
        AssertJUnit.assertEquals("one sacrificed", 1, opp.getCreaturesInPlay().size());
        AssertJUnit.assertEquals("mine untouched", 1, me.getCreaturesInPlay().size());
        AssertJUnit.assertEquals("scan: one exiled", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("one of the top two stays on top", 10 - 1, count(me, ZoneType.Library));
        AssertJUnit.assertTrue(e1 != null && e2 != null);
    }

    @Test
    public void brokenAngel() {
        newGame();
        lands("Plains", 3, me);
        final Card spell = hand("Broken Angel", me);
        AssertJUnit.assertFalse("3 lands: not enough", canPay(current(spell).getFirstSpellAbility(), me));
        AssertJUnit.assertEquals("6 mana in all", 6, current(spell).getCMC());
        int phyrexian = 0;
        for (final forge.card.mana.ManaCostShard s : current(spell).getManaCost()) {
            if (s.isPhyrexian() && s.toString().contains("W")) {
                phyrexian++;
            }
        }
        AssertJUnit.assertEquals("two Phyrexian white symbols", 2, phyrexian);
        lands("Plains", 3, me);
        cast(spell);
        AssertJUnit.assertTrue(in(spell, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(spell).isArtifact() && current(spell).isCreature());
        AssertJUnit.assertEquals(502, pt(current(spell)));
        AssertJUnit.assertTrue(current(spell).hasKeyword(Keyword.FLYING));
        kill(spell);
        AssertJUnit.assertTrue("indestructible", in(spell, ZoneType.Battlefield));
        current(spell).setDamage(0);
        current(spell).setSickness(false);
        attack(me, null, spell);
        AssertJUnit.assertEquals(15, opp.getLife());
        AssertJUnit.assertFalse("vigilance: still untapped", current(spell).isTapped());
    }

    @Test
    public void timberprong() {
        newGame();
        lands("Forest", 4, me);
        lands("Plains", 1, me);
        final Card art = creature("Ornithopter", opp);
        choices(me).targets = List.of(art);
        final Card t = hand("Timberprong", me);
        cast(t);
        choices(me).targets = null;
        AssertJUnit.assertTrue(in(t, ZoneType.Battlefield));
        AssertJUnit.assertTrue("destroyed the artifact", in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals(402, pt(current(t)));
        current(t).setSickness(false);
        attack(me, null, t);
        AssertJUnit.assertEquals("lifelink", 24, me.getLife());

        newGame();
        lands("Forest", 1, me);
        final Card nonPay = hand("Timberprong", me);
        final SpellAbility evoke = alternative(nonPay, SpellAbility::isEvoke);
        AssertJUnit.assertFalse("evoke GW needs W", canPay(evoke, me));
        lands("Plains", 1, me);
        final Card art2 = creature("Mox Bismuth", opp);
        choices(me).targets = List.of(art2);
        cast(me, evoke, targeting());
        choices(me).targets = null;
        AssertJUnit.assertTrue("evoked: sacrificed", in(nonPay, ZoneType.Graveyard));
        AssertJUnit.assertTrue("its trigger still destroys", in(art2, ZoneType.Graveyard));
    }

    @Test
    public void psychobstruct() {
        newGame();
        lands("Island", 1, me);
        lands("Plains", 3, opp);
        final Card psy = hand("Psychobstruct", me);
        final SpellAbility rule = oppCasts("Rule of Law");
        AssertJUnit.assertTrue("nonflash enchantment", canTargetSpell(psy, me, rule));
        cast(me, current(psy).getFirstSpellAbility(), targeting(rule));
        AssertJUnit.assertTrue("countered", in(rule.getHostCard(), ZoneType.Graveyard));

        newGame();
        lands("Island", 1, me);
        lands("Swamp", 3, opp);
        lands("Mountain", 3, opp);
        lands("Forest", 2, opp);
        final Card psy2 = hand("Psychobstruct", me);
        final SpellAbility spikes = oppCasts("Magma Spikes");
        AssertJUnit.assertTrue("nonflash sorcery", canTargetSpell(psy2, me, spikes));
        final SpellAbility craving = oppCasts("Shades Craving", creature("Arbor Elf", me));
        AssertJUnit.assertFalse("a flash sorcery", canTargetSpell(psy2, me, craving));
        final SpellAbility creatureSpell = oppCasts("Arbor Elf");
        AssertJUnit.assertFalse("a creature spell", canTargetSpell(psy2, me, creatureSpell));
    }

    /** Where the library had Magma Spikes when it first moved there (a later scry can move it again). */
    public final class SpikesPosition {
        int index = -1;
        int size;

        @com.google.common.eventbus.Subscribe
        public void onMove(final forge.game.event.GameEventCardChangeZone e) {
            if (size == 0 && e.to() != null && e.to().zoneType() == ZoneType.Library && e.card().getName().equals("Magma Spikes")) {
                final List<Card> lib = new java.util.ArrayList<>(me.getZone(ZoneType.Library).getCards());
                size = lib.size();
                for (int i = 0; i < lib.size(); i++) {
                    if (lib.get(i).getName().equals("Magma Spikes")) {
                        index = i;
                    }
                }
            }
        }
    }

    @Test
    public void glimmermoth() {
        newGame();
        final Card g = creature("Glimmermoth", me);
        AssertJUnit.assertTrue(current(g).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(302, pt(current(g)));
        final Card sorcery = hand("Magma Spikes", me);
        final SpikesPosition position = new SpikesPosition();
        game.subscribeToEvents(position);
        choices(me).confirm = true;
        choices(me).prefer = called("Magma Spikes");
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("it moved to the library", position.size > 0);
        AssertJUnit.assertEquals("on the bottom of the library", position.size - 1, position.index);
        AssertJUnit.assertTrue("still here", in(g, ZoneType.Battlefield));
        AssertJUnit.assertTrue("the sorcery is on the bottom of the library", in(sorcery, ZoneType.Library));
        AssertJUnit.assertEquals("draw step + Glimmermoth; the sorcery isn't drawn back", 2, count(me, ZoneType.Hand));

        newGame();
        final Card g2 = creature("Glimmermoth", me);
        choices(me).confirm = true;
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("no sorcery in hand: sacrificed", in(g2, ZoneType.Graveyard));

        newGame();
        final Card g3 = creature("Glimmermoth", me);
        final Card sorcery3 = hand("Magma Spikes", me);
        choices(me).confirm = true;
        choices(me).prefer = e -> false;
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("chose not to: sacrificed", in(g3, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(sorcery3, ZoneType.Hand));
    }

    @Test
    public void bazaarOfUrshad() {
        newGame();
        final Card b = enter("Bazaar of Urshad", me);
        final Card f1 = hand("Forest", me);
        final Card f2 = hand("Forest", me);
        final Card f3 = hand("Forest", me);
        choices(me).prefer = called("Forest");
        activate(b, "Draw two cards");
        AssertJUnit.assertTrue("three lands exiled", in(f1, ZoneType.Exile) && in(f2, ZoneType.Exile) && in(f3, ZoneType.Exile));
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("three Treasures", 3, tokens(me).size());
        AssertJUnit.assertEquals("two drawn cards stay", 2, count(me, ZoneType.Hand));

        newGame();
        final Card b2 = enter("Bazaar of Urshad", me);
        final Card g1 = hand("Forest", me);
        final Card g2 = hand("Forest", me);
        choices(me).prefer = called("Forest");
        activate(b2, "Draw two cards");
        AssertJUnit.assertTrue("a nonland card discarded: nothing exiled", in(g1, ZoneType.Graveyard) && in(g2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue("stays", in(b2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void arrogantSlayer() {
        newGame();
        final Card s = creature("Arrogant Slayer", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertFalse("other creatures can't attack", CombatUtil.canAttack(elf, opp));
        AssertJUnit.assertTrue(CombatUtil.canAttack(s, opp));
        attack(me, null, s);
        AssertJUnit.assertEquals("1 + 3 damage", 16, opp.getLife());
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("+3/+0 until end of turn", 102, pt(current(s)));
    }

    @Test
    public void hollowedConfessor() {
        newGame();
        final Card pitched = hand("Woolly Thoctar", me);
        choices(me).confirm = true;
        choices(me).prefer = called("Woolly Thoctar");
        choices(me).modes.add("Spirit");
        enter("Hollowed Confessor", me);
        AssertJUnit.assertTrue("discarded", in(pitched, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));

        newGame();
        final Card pitched2 = hand("Woolly Thoctar", me);
        final Card sorcery = hand("Magma Spikes", opp);
        final Card other = hand("Woolly Thoctar", opp);
        choices(me).confirm = true;
        choices(me).modes.add("reveals their hand");
        choices(me).prefer = called("Magma Spikes").or(called("Woolly Thoctar"));
        choices(me).targets = List.of(opp);
        enter("Hollowed Confessor", me);
        AssertJUnit.assertTrue(in(pitched2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the sorcery is exiled", in(sorcery, ZoneType.Exile));
        AssertJUnit.assertTrue(in(other, ZoneType.Hand));
        AssertJUnit.assertEquals(0, tokens(me).size());

        newGame();
        final Card kept = hand("Woolly Thoctar", me);
        choices(me).confirm = false;
        choices(me).prefer = e -> false;
        enter("Hollowed Confessor", me);
        AssertJUnit.assertTrue("declined: nothing discarded", in(kept, ZoneType.Hand));
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void yixilidSilencer() {
        newGame();
        lands("Plains", 2, me);
        cast(hand("Yixilid Silencer", me));
        AssertJUnit.assertFalse("I can't cast", canCast(hand("Magma Spikes", me), me));
        AssertJUnit.assertFalse("neither can they", canCast(hand("Magma Spikes", opp), opp));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("next turn they can", canCast(hand("Magma Spikes", opp), opp));

        newGame();
        enter("Yixilid Silencer", me);
        AssertJUnit.assertTrue("not cast: no effect", canCast(hand("Magma Spikes", me), me));
    }

    @Test
    public void nornsDisdain() {
        newGame();
        final Card ench = enter("Rule of Law", opp);
        final Card other = enter("Megrim", opp);
        choices(opp).prefer = called("Rule of Law");
        cast(hand("Norns Disdain", me), opp);
        AssertJUnit.assertTrue("sacrificed", in(ench, ZoneType.Graveyard));
        AssertJUnit.assertTrue("only one", in(other, ZoneType.Battlefield));
        AssertJUnit.assertEquals("paid 2 life for H/W", 18, me.getLife());

        newGame();
        lands("Plains", 1, me);
        final Card token = addToken("tbld_w_e_memorial", opp);
        cast(hand("Norns Disdain", me), opp);
        AssertJUnit.assertTrue("a token isn't a nontoken enchantment", in(token, ZoneType.Battlefield));
        AssertJUnit.assertEquals("paid W", 20, me.getLife());
    }

    @Test
    public void eldritchGate() {
        newGame();
        choices(opp).confirm = true;
        final Card g = enter("Eldritch Gate", me);
        AssertJUnit.assertEquals("3 damage", 17, opp.getLife());
        AssertJUnit.assertTrue("enters tapped", current(g).isTapped());

        newGame();
        choices(opp).confirm = false;
        final Card g2 = enter("Eldritch Gate", me);
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertFalse(current(g2).isTapped());
        mana(g2, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertEquals(20, me.getLife());
        untapAll(me);
        me.getManaPool().clearPool(false);
        mana(g2, "any color");
        AssertJUnit.assertEquals("pay 1 life", 19, me.getLife());
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());

        newGame();
        final Card t = creature("Woolly Thoctar", me);
        lands("Forest", 1, me);
        final Card g3 = hand("Eldritch Gate", me);
        activate(g3, "+1/+1 counter", t);
        AssertJUnit.assertEquals(1, p1p1(current(t)));
        AssertJUnit.assertTrue(in(g3, ZoneType.Graveyard));
    }

    @Test
    public void callerOfForgottenFaces() {
        newGame();
        final Card a = grave("Arbor Elf", me);
        final Card b = grave("Ornithopter", me);
        final Card c = grave("Mox Bismuth", me);
        lands("Swamp", 3, me);
        choices(me).targets = List.of(a, b);
        final Card caller = hand("Caller of Forgotten Faces", me);
        cast(caller);
        choices(me).targets = null;
        AssertJUnit.assertTrue(in(caller, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(a, ZoneType.Library) && in(b, ZoneType.Library));
        AssertJUnit.assertTrue("the third isn't a target", in(c, ZoneType.Graveyard));
        final var top = me.getZone(ZoneType.Library).getCards();
        AssertJUnit.assertTrue("on top", top.indexOf(a) < 2 && top.indexOf(b) < 2);
        AssertJUnit.assertTrue(current(caller).hasKeyword(Keyword.CHANGELING));
        AssertJUnit.assertTrue(current(caller).getType().hasCreatureType("Goblin") && current(caller).getType().hasCreatureType("Elf"));
        AssertJUnit.assertTrue("flash", current(caller).getType().hasStringType("Flash"));
        final int hand = count(me, ZoneType.Hand);
        kill(caller);
        AssertJUnit.assertEquals("dies: draw", hand + 1, count(me, ZoneType.Hand));
    }

    @Test
    public void gnarledKnotwood() {
        newGame();
        final Card k = enter("Gnarled Knotwood", me);
        mana(k, "Add C");
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.COLORLESS));
        untapAll(me);
        me.getManaPool().clearPool(false);
        mana(k, "Pay 1 life");
        AssertJUnit.assertEquals(19, me.getLife());
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.mana.ManaAtom.GREEN));
        untapAll(me);
        library(me, "Plains", "Forest");
        final SpellAbility search = ability(current(k), "Search");
        AssertJUnit.assertFalse("can't be countered", search.isCounterableBy(null));
        choices(me).prefer = called("Forest");
        activate(k, "Search");
        AssertJUnit.assertTrue(in(k, ZoneType.Graveyard));
        final Card f = first(me, ZoneType.Battlefield, "Forest");
        AssertJUnit.assertNotNull(f);
        AssertJUnit.assertTrue("tapped", f.isTapped());

        newGame();
        final Card k2 = enter("Gnarled Knotwood", me);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("sorcery speed only", canPlay(ability(current(k2), "Search")));
    }

    @Test
    public void expansiveTundra() {
        newGame();
        final Card t = enter("Expansive Tundra", me);
        AssertJUnit.assertTrue("no basic-typed lands: tapped", current(t).isTapped());
        AssertJUnit.assertEquals("no life gained when it enters", 20, me.getLife());
        AssertJUnit.assertTrue(produces(t).contains("Combo W U"));

        newGame();
        enter("Island", me);
        AssertJUnit.assertTrue("one: tapped", current(enter("Expansive Tundra", me)).isTapped());

        newGame();
        enter("Island", me);
        enter("Plains", me);
        final Card u = enter("Expansive Tundra", me);
        AssertJUnit.assertFalse("two: untapped", current(u).isTapped());
        activate(current(u), "Gain 2 life");
        AssertJUnit.assertEquals("T, Sacrifice this: Gain 2 life", 22, me.getLife());
        AssertJUnit.assertTrue("sacrificed", in(u, ZoneType.Graveyard));

        newGame();
        enter("Overgrown Crypt", me);
        enter("Island", opp);
        enter("Island", opp);
        AssertJUnit.assertTrue("a dual and the opponent's lands: one of mine", current(enter("Expansive Tundra", me)).isTapped());

        newGame();
        enter("Overgrown Crypt", me);
        enter("Magma Sink", me);
        AssertJUnit.assertFalse("two basic-typed duals: untapped", current(enter("Expansive Tundra", me)).isTapped());
    }

    @Test
    public void paragonOfHonor() {
        newGame();
        final Card p = creature("Paragon of Honor", me);
        AssertJUnit.assertTrue(current(p).hasKeyword("Bushido:1"));
        AssertJUnit.assertTrue(current(p).getType().hasSubtype("Samurai"));
        final Card mine = enter("Arbor Elf", me);
        AssertJUnit.assertTrue("not cast: exiled", in(mine, ZoneType.Exile));
        final Card theirs = enter("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("an opponent's too", in(theirs, ZoneType.Exile));
        lands("Forest", 1, me);
        final Card cast = hand("Arbor Elf", me);
        cast(cast);
        AssertJUnit.assertTrue("cast: enters", in(cast, ZoneType.Battlefield));
        addToken("b_2_2_zombie_decayed", me);
        AssertJUnit.assertEquals("a token enters", 1, tokens(me).size());
        kill(p);
        AssertJUnit.assertEquals("no Samurai: returns (the cast one and this one)", 2, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertTrue("theirs returns under its owner", opp.getCardsIn(ZoneType.Battlefield).stream().anyMatch(c -> c.getName().equals("Woolly Thoctar")));
        final Card later = enter("Ornithopter", me);
        AssertJUnit.assertTrue("no Paragon: nothing exiled", in(later, ZoneType.Battlefield));
    }

    @Test
    public void openGrave() {
        newGame();
        lands("Swamp", 3, me);
        final Card sac = creature("Woolly Thoctar", opp);
        final Card big = grave("Resolute Archangel", me);
        final Card elf = grave("Arbor Elf", me);
        choices(me).prefer = called("Resolute Archangel").or(called("Arbor Elf"));
        cast(hand("Open Grave", me), opp);
        AssertJUnit.assertTrue("sacrificed", in(sac, ZoneType.Graveyard));
        AssertJUnit.assertTrue("mana value 1 <= 3", in(elf, ZoneType.Hand));
        AssertJUnit.assertTrue("mana value 5 > 3", in(big, ZoneType.Graveyard));

        newGame();
        lands("Swamp", 3, me);
        final Card low = creature("Arbor Elf", opp);
        final Card mid = grave("Woolly Thoctar", me);
        cast(hand("Open Grave", me), opp);
        AssertJUnit.assertTrue(in(low, ZoneType.Graveyard));
        AssertJUnit.assertTrue("mana value 3 > 1", in(mid, ZoneType.Graveyard));
    }

    @Test
    public void ashmawTyrant() {
        newGame();
        final Card t = creature("Ashmaw Tyrant", me);
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(306, pt(current(t)));
        attack(me, null, t);
        AssertJUnit.assertEquals("three Blight tokens", 3, tokens(opp).size());
        AssertJUnit.assertEquals("none for me", 0, tokens(me).size());
        AssertJUnit.assertEquals("Blight Token", tokens(opp).get(0).getName());
        AssertJUnit.assertEquals(17, opp.getLife());
        playUntil(opp, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("each Blight: lose 1 life", 14, opp.getLife());
        lands("Island", 2, opp);
        final Card blight = tokens(opp).get(0);
        activate(blight, "Exile this");
        AssertJUnit.assertEquals(2, tokens(opp).size());
    }

    @Test
    public void quakestepBehemoth() {
        newGame();
        final Card first = creature("Arbor Elf", me);
        final Card q = enter("Quakestep Behemoth", me);
        AssertJUnit.assertTrue(current(q).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("itself: its power 4 on each", 4, p1p1(current(first)));
        AssertJUnit.assertEquals(4, p1p1(current(q)));
        final Card elf = enter("Arbor Elf", me);
        AssertJUnit.assertEquals("another creature, power 1: one on each", 1, p1p1(current(elf)));
        AssertJUnit.assertEquals(5, p1p1(current(first)));
        AssertJUnit.assertEquals(5, p1p1(current(q)));
        enter("Woolly Thoctar", opp);
        AssertJUnit.assertEquals("an opponent's creature: nothing", 5, p1p1(current(q)));
    }

    @Test
    public void monumentalTragedy() {
        newGame();
        lands("Plains", 4, me);
        final Card mine = creature("Arbor Elf", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        cast(hand("Monumental Tragedy", me));
        AssertJUnit.assertTrue("all creatures destroyed", in(mine, ZoneType.Graveyard) && in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("each player who controlled a creature", 1, tokens(me).size());
        AssertJUnit.assertEquals(1, tokens(opp).size());
        AssertJUnit.assertTrue(tokens(me).get(0).isEnchantment() && tokens(me).get(0).isWhite());
        final Card later = enter("Arbor Elf", me);
        AssertJUnit.assertEquals("creatures you control get +1/+1", 202, pt(current(later)));
        AssertJUnit.assertEquals("their own token too", 202, pt(current(enter("Arbor Elf", opp))));

        newGame();
        lands("Plains", 4, me);
        creature("Arbor Elf", me);
        cast(hand("Monumental Tragedy", me));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals("a player with no creature gets none", 0, tokens(opp).size());
    }
}
