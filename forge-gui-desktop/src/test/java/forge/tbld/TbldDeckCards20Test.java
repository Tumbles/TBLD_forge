package forge.tbld;

import forge.card.MagicColor;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.AlternativeCost;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Placeholder cards, twentieth batch (1-deck and unused cards from the old-decklist ranking that need no new mechanic):
 * each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards20Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Absurdity", "Altar of Compleation", "Attuned Necromancer", "Auroras Invitation", "Avacyn Hope of Innistrad",
            "Blossoming Heath", "Conquest Charm", "Corpus Manipulator", "Cytoplastic Splice", "Dynamo Relic",
            "Echoes of Power", "Endurance Charm", "Eternal Light", "Fjoldorin Siege-Corpse", "Focus Charm",
            "Gilded Goblet", "Gillys Command", "Grand Finale", "Greenbelt Harmonization", "Harvest Aether",
            "Legion Stronghold", "Master of Faces", "Mating Call", "Mind Grind", "Multicast", "Neoform",
            "Occult Ritual", "Prideful Imperator", "Primordial Beat", "Rafter Demon", "Riftsweepers Bauble",
            "Staggering Force", "Stellar Resonance", "Stormfront Hellkite", "Stubborn Resistance",
            "Sun-Blessed Veteran", "Survival Guide", "Teleportal", "Tiderift Kraken", "Trostani Voice of Selesnya",
            "Unblinking Occulo", "Undercity Guildmage", "Unnatural Moonrise", "Wade Through", "Waker of Eons",
            "Wilderness Charm", "Willbreakers Sway", "Zhakinaes Shackled", "Wretched Chantry");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private int pool(final int color) {
        return me.getManaPool().getAmountOfColor((byte) color);
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private static boolean canPlay(final Player p, final SpellAbility sa) {
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(sa.getHostCard(), p);
    }

    private final Set<Integer> resolved = new HashSet<>();

    @Override
    protected void newGame() {
        super.newGame();
        resolved.clear();
        game.subscribeToEvents(this);
    }

    @com.google.common.eventbus.Subscribe
    public void onResolved(final forge.game.event.GameEventSpellResolved e) {
        if (e.spell().getHostCard() != null) {
            resolved.add(e.spell().getHostCard().getId());
        }
    }

    private boolean countered(final SpellAbility spell) {
        return in(spell.getHostCard(), ZoneType.Graveyard) && !resolved.contains(spell.getHostCard().getId());
    }

    /** me casts a Firebolt (2 damage) at the opponent. */
    private void firebolt() {
        cast(hand("Firebolt", me), opp);
    }

    // ---- copies of sorceries ----

    @Test
    public void echoesOfPower() {
        newGame();
        lands("Mountain", 1, me);
        lands("Wastes", 3, me);
        enter("Echoes of Power", me);
        final Card cyc = hand("Primordial Beat", me);
        final SpellAbility fb = put(me, hand("Firebolt", me).getFirstSpellAbility(), targeting(opp));
        choices(me).targets = List.of(game.getStack().peekAbility());
        choices(me).confirm = true;
        activate(cyc, "Cycling");
        AssertJUnit.assertEquals("Firebolt and its copy", 16, opp.getLife());

        newGame();
        lands("Mountain", 1, me);
        lands("Wastes", 3, me);
        enter("Echoes of Power", me);
        final Card cyc2 = hand("Primordial Beat", me);
        put(me, hand("Firebolt", me).getFirstSpellAbility(), targeting(opp));
        choices(me).targets = List.of(game.getStack().peekAbility());
        choices(me).confirm = false;
        activate(cyc2, "Cycling");
        AssertJUnit.assertEquals("declined: only Firebolt", 18, opp.getLife());

        // the opponent's cycling triggers it too
        newGame();
        lands("Mountain", 1, me);
        lands("Wastes", 3, opp);
        enter("Echoes of Power", me);
        put(me, hand("Firebolt", me).getFirstSpellAbility(), targeting(opp));
        choices(me).targets = List.of(game.getStack().peekAbility());
        choices(me).confirm = true;
        activate(hand("Primordial Beat", opp), "Cycling");
        AssertJUnit.assertEquals(16, opp.getLife());
    }

    @Test
    public void primordialBeat() {
        newGame();
        lands("Wastes", 3, me);
        enter("Primordial Beat", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Ornithopter", opp);
        choices(me).modes.add("+1/+0");
        activate(hand("Primordial Beat", me), "Cycling");
        AssertJUnit.assertEquals("+1/+0", 201, pt(current(elf)));
        AssertJUnit.assertEquals("not theirs", 2, pt(current(theirs)));

        newGame();
        lands("Wastes", 3, opp);
        enter("Primordial Beat", me);
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).modes.add("+0/+1");
        activate(hand("Primordial Beat", opp), "Cycling");
        AssertJUnit.assertEquals("+0/+1, a player's cycling", 102, pt(current(elf2)));
    }

    @Test
    public void stellarResonance() {
        newGame();
        lands("Wastes", 3, me);
        enter("Stellar Resonance", me);
        final Card elf = creature("Greenweaver Druid", me);
        elf.setTapped(true);
        choices(me).targets = List.of(elf);
        activate(hand("Primordial Beat", me), "Cycling");
        AssertJUnit.assertFalse("untapped", current(elf).isTapped());
        final SpellAbility m = current(elf).getManaAbilities().get(0);
        AssertJUnit.assertFalse("its mana ability can't be activated", canPlay(me, m));

        newGame();
        lands("Wastes", 3, me);
        enter("Stellar Resonance", me);
        final Card elf2 = creature("Greenweaver Druid", me);
        choices(me).targets = List.of();
        activate(hand("Primordial Beat", me), "Cycling");
        AssertJUnit.assertTrue("up to one: nothing chosen, the elf still taps for mana",
                canPlay(me, current(elf2).getManaAbilities().get(0)));
    }

    @Test
    public void grandFinale() {
        newGame();
        lands("Mountain", 6, me);
        cast(hand("Grand Finale", me));
        firebolt();
        AssertJUnit.assertEquals("the next sorcery is copied", 16, opp.getLife());
        firebolt();
        AssertJUnit.assertEquals("only the next one", 14, opp.getLife());

        newGame();
        lands("Mountain", 6, me);
        firebolt();
        AssertJUnit.assertEquals(18, opp.getLife());
        cast(hand("Grand Finale", me));
        firebolt();
        AssertJUnit.assertEquals("storm: one copy of Grand Finale, so two copies of the next sorcery", 12, opp.getLife());
    }

    @Test
    public void multicast() {
        newGame();
        lands("Mountain", 5, me);
        choices(me).number = 1;
        cast(hand("Multicast", me));
        firebolt();
        AssertJUnit.assertEquals("replicated once: two effects, two copies", 14, opp.getLife());

        newGame();
        lands("Mountain", 5, me);
        choices(me).number = 0;
        cast(hand("Multicast", me));
        firebolt();
        AssertJUnit.assertEquals("one effect: one copy", 16, opp.getLife());
    }

    // ---- lands ----

    @Test
    public void legionStronghold() {
        newGame();
        lands("Wastes", 1, me);
        final Card l = enter("Legion Stronghold", me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        untapAll(me);
        mana(l, "Add RW");
        AssertJUnit.assertEquals(1, pool(MagicColor.RED));
        AssertJUnit.assertEquals(1, pool(MagicColor.WHITE));
        AssertJUnit.assertEquals("paid 1 and tapped itself", 2, tapped(me));

        newGame();
        final Card elf = creature("Arbor Elf", me);
        attack(me, null, elf);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertTrue(current(elf).isTapped());
        final Card l2 = enter("Legion Stronghold", me);
        untapAll(me);
        elf.setTapped(true);
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        activate(l2, "Untap all creatures");
        AssertJUnit.assertTrue("sacrificed", in(l2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("paid R and W", 2, me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count());
        AssertJUnit.assertFalse("untapped the attacker", current(elf).isTapped());
        choices(me).attackers = List.of(elf);
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("an additional combat phase", 18, opp.getLife());
    }

    @Test
    public void blossomingHeath() {
        newGame();
        library(me, "Ornithopter", "Woolly Thoctar", "Woolly Thoctar");
        choices(me).prefer = x -> named(x, "Ornithopter");
        final Card y = enter("Blossoming Heath", me);
        choices(me).prefer = null;
        AssertJUnit.assertFalse("doesn't enter tapped", current(y).isTapped());
        AssertJUnit.assertEquals(4, current(y).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("a card exiled face down", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue(me.getCardsIn(ZoneType.Exile).get(0).isFaceDown());
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(y).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        AssertJUnit.assertTrue(sb.toString(), sb.toString().contains("Combo G W"));
        current(y).setCounters(CounterEnumType.TIME, 1);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(0, current(y).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("not put into hand", 0, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("put on top of the library", "Ornithopter",
                me.getZone(ZoneType.Library).get(0).getName());
    }

    // ---- charms and instants ----

    @Test
    public void conquestCharm() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).attackers = List.of(elf);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue(current(elf).isTapped());
        choices(me).modes.add("Untap");
        cast(hand("Conquest Charm", me), elf);
        AssertJUnit.assertFalse("untapped", current(elf).isTapped());
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("attacked in the first and the additional combat", 18, opp.getLife());

        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        final Card big = creature("Woolly Thoctar", opp);
        final int power = current(big).getNetPower();
        choices(me).modes.add("Exile target");
        cast(hand("Conquest Charm", me), big);
        AssertJUnit.assertTrue(in(big, ZoneType.Exile));
        AssertJUnit.assertEquals("its controller gains life equal to its power", 20 + power, opp.getLife());

        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        final int hand = count(me, ZoneType.Hand);
        choices(me).modes.add("Draw two");
        cast(hand("Conquest Charm", me));
        AssertJUnit.assertEquals("drew two (the charm left)", hand + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(18, me.getLife());
    }

    @Test
    public void endurenceCharm() {
        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card small = creature("Arbor Elf", me);
        final Card mid = creature("Ornithopter", opp);
        final Card big = creature("Woolly Thoctar", opp);
        choices(me).modes.add("Destroy all");
        cast(hand("Endurance Charm", me), small);
        AssertJUnit.assertTrue("power greater than the elf's", in(big, ZoneType.Graveyard));
        AssertJUnit.assertTrue("power 0 is not greater", in(mid, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(small, ZoneType.Battlefield));

        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card dead = grave("Woolly Thoctar", me);
        choices(me).modes.add("Return target");
        cast(hand("Endurance Charm", me), dead);
        AssertJUnit.assertTrue(in(dead, ZoneType.Battlefield));
        AssertJUnit.assertEquals("lost life equal to its mana value", 20 - 3, me.getLife());

        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card e = creature("Arbor Elf", me);
        choices(me).modes.add("three +1/+1");
        cast(hand("Endurance Charm", me), e);
        AssertJUnit.assertEquals(3, p1p1(current(e)));
    }

    @Test
    public void focusCharm() {
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        lands("Forest", 2, opp);
        final SpellAbility s = put(opp, hand("Arbor Elf", opp).getFirstSpellAbility(), null);
        choices(me).modes.add("Counter");
        cast(me, hand("Focus Charm", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("creature spell countered", countered(s));

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        lands("Mountain", 1, opp);
        final Card mine = creature("Woolly Thoctar", me);
        final Card other = creature("Ornithopter", me);
        final SpellAbility fb = put(opp, hand("Firebolt", opp).getFirstSpellAbility(), targeting(other));
        choices(me).modes.add("new targets");
        choices(me).newTargets = List.of(mine);
        cast(me, hand("Focus Charm", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertEquals("Firebolt now hits the other creature", 2, current(mine).getDamage());
        AssertJUnit.assertEquals(0, current(other).getDamage());

        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        choices(me).modes.add("Monk");
        cast(hand("Focus Charm", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("2/2 this turn", 202, pt(t));
            AssertJUnit.assertTrue(t.hasKeyword(Keyword.PROWESS));
        }
    }

    @Test
    public void gillysCommand() {
        newGame();
        lands("Island", 3, me);
        final Card theirs = creature("Woolly Thoctar", opp);
        final int base = pt(current(theirs));
        choices(me).modes.add("-2/-0");
        choices(me).modes.add("Investigate twice");
        cast(hand("Gillys Command", me));
        AssertJUnit.assertEquals(base - 200, pt(current(theirs)));
        AssertJUnit.assertEquals("two Clues", 2, tokens(me).size());

        newGame();
        lands("Island", 3, me);
        choices(me).modes.add("Merfolk");
        choices(me).modes.add("Investigate");
        cast(hand("Gillys Command", me));
        AssertJUnit.assertEquals("Merfolk and two Clues", 3, tokens(me).size());
        final Card merfolk = tokens(me).stream().filter(t -> t.getType().hasSubtype("Merfolk")).findFirst().get();
        AssertJUnit.assertTrue(merfolk.hasKeyword(Keyword.HEXPROOF));
        AssertJUnit.assertTrue("it explored: +1/+1 counter or a land to hand", p1p1(current(merfolk)) == 1 || merfolk.getNetPower() == 1);

        newGame();
        lands("Mountain", 1, opp);
        final SpellAbility ritual = put(opp, hand("Firebolt", opp).getFirstSpellAbility(), targeting(me));
        lands("Island", 3, me);
        final int hand = count(opp, ZoneType.Hand);
        choices(me).modes.add("Counter target");
        choices(me).modes.add("Investigate");
        cast(me, hand("Gillys Command", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("noncreature spell countered", countered(ritual));
        AssertJUnit.assertEquals("its controller draws a card", hand + 1, count(opp, ZoneType.Hand));
    }

    @Test
    public void wildernessCharm() {
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card e = creature("Arbor Elf", me);
        choices(me).modes.add("+1/+0");
        cast(hand("Wilderness Charm", me), e);
        AssertJUnit.assertEquals(201, pt(current(e)));
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.DOUBLE_STRIKE));

        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card h = hand("Mountain", me);
        library(me, "Forest", "Forest", "Island");
        final int hand = count(me, ZoneType.Hand);
        choices(me).modes.add("Search");
        cast(hand("Wilderness Charm", me));
        AssertJUnit.assertEquals("two basic lands to hand (the charm left)", hand + 2, count(me, ZoneType.Hand));

        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Swamp", 2, opp);
        choices(me).modes.add("sacrifices a land");
        cast(hand("Wilderness Charm", me));
        AssertJUnit.assertEquals("I sacrificed a land", 1, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals("so did they", 1, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals(1, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
    }

    // ---- other spells ----

    @Test
    public void auroraInvitation() {
        newGame();
        lands("Island", 1, me);
        me.setCounters(CounterEnumType.ENERGY, 2);
        choices(me).modes.add("Monk");
        final Card c = hand("Auroras Invitation", me);
        cast(me, withOptionalCosts(c), null);
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertEquals("buyback: paid EE", 0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue("back in hand", in(c, ZoneType.Hand));

        newGame();
        lands("Island", 1, me);
        choices(me).modes.add("Spirit");
        final Card c2 = hand("Auroras Invitation", me);
        cast(c2);
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue("no energy: no buyback", in(c2, ZoneType.Graveyard));

        newGame();
        lands("Island", 1, me);
        choices(me).modes.add("Crab");
        final int lib = count(opp, ZoneType.Library);
        choices(me).prefer = x -> x == opp;
        cast(hand("Auroras Invitation", me));
        choices(me).prefer = null;
        AssertJUnit.assertEquals(3, tokens(me).get(0).getNetToughness());
        AssertJUnit.assertEquals(0, tokens(me).get(0).getNetPower());
        AssertJUnit.assertEquals("milled three", lib - 3, count(opp, ZoneType.Library));
    }

    @Test
    public void cytoplasticSplice() {
        newGame();
        lands("Forest", 2, me);
        lands("Island", 2, me);
        lands("Plains", 1, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Ornithopter", me);
        final SpellAbility sa = hand("Cytoplastic Splice", me).getFirstSpellAbility();
        sa.addDividedAllocation(a, 2);
        sa.addDividedAllocation(b, 1);
        cast(me, sa, targeting(a, b));
        AssertJUnit.assertEquals("two counters, then proliferate", 3, p1p1(current(a)));
        AssertJUnit.assertEquals("one counter, then proliferate", 2, p1p1(current(b)));
    }

    @Test
    public void eternalLight() {
        newGame();
        lands("Forest", 2, me);
        lands("Plains", 2, me);
        lands("Swamp", 1, me);
        opp.setLife(7, null);
        cast(hand("Eternal Light", me), opp);
        AssertJUnit.assertEquals("starting life total", 20, opp.getLife());

        newGame();
        me.setLife(35, null);
        lands("Forest", 2, me);
        lands("Plains", 2, me);
        lands("Swamp", 1, me);
        cast(hand("Eternal Light", me), me);
        AssertJUnit.assertEquals("lowered to it too", 20, me.getLife());
    }

    @Test
    public void harvestAether() {
        newGame();
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        lands("Wastes", 1, me);
        library(me, "Island", "Swamp", "Mountain");
        me.setCounters(CounterEnumType.ENERGY, 4);
        choices(me).number = 2;
        cast(hand("Harvest Aether", me));
        AssertJUnit.assertEquals("replicated twice: three more lands", 6, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals("paid EEEE", 0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("untapped", 3, me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && !c.isTapped()).count());

        newGame();
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        lands("Wastes", 1, me);
        library(me, "Island");
        choices(me).number = 0;
        cast(hand("Harvest Aether", me));
        AssertJUnit.assertEquals(4, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
    }

    @Test
    public void mindGrind() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Wastes", 1, me);
        library(opp, "Forest", "Ornithopter", "Forest");
        final int lib = count(opp, ZoneType.Library);
        final Card c = hand("Mind Grind", me);
        c.getFirstSpellAbility().setXManaCostPaid(1);
        cast(c);
        AssertJUnit.assertEquals("revealed until two lands: three cards", 3, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(lib - 3, count(opp, ZoneType.Library));
    }

    @Test
    public void neoform() {
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card elf = creature("Arbor Elf", me);
        library(me, "Academy Nuisance", "Woolly Thoctar", "Abbot of Keral Keep");
        choices(me).prefer = x -> named(x, "Abbot of Keral Keep");
        cast(hand("Neoform", me));
        choices(me).prefer = null;
        AssertJUnit.assertTrue("sacrificed the elf", in(elf, ZoneType.Graveyard));
        final Card found = me.getCardsIn(ZoneType.Battlefield).stream().filter(x -> named(x, "Abbot of Keral Keep")).findFirst().get();
        AssertJUnit.assertEquals("mana value 2, with an extra +1/+1 counter", 1, p1p1(current(found)));
    }

    @Test
    public void occultRitual() {
        newGame();
        lands("Swamp", 4, me);
        hand("Ornithopter", opp);
        hand("Ornithopter", opp);
        choices(opp).payUnless = false;
        final SpellAbility r = hand("Occult Ritual", me).getFirstSpellAbility();
        cast(me, r, null);
        AssertJUnit.assertEquals("six black mana", 6, pool(MagicColor.BLACK));

        newGame();
        lands("Swamp", 4, me);
        hand("Ornithopter", opp);
        hand("Ornithopter", opp);
        choices(opp).payUnless = true;
        final SpellAbility r2 = hand("Occult Ritual", me).getFirstSpellAbility();
        cast(me, r2, null);
        AssertJUnit.assertTrue("countered", in(r2.getHostCard(), ZoneType.Graveyard));
        AssertJUnit.assertEquals("no mana", 0, pool(MagicColor.BLACK));
        AssertJUnit.assertEquals("they discarded two", 2, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void pridefulImperator() {
        newGame();
        lands("Mountain", 1, me);
        lands("Island", 3, me);
        final Card p = hand("Prideful Imperator", me);
        AssertJUnit.assertFalse("no spectacle yet", current(p).getAllPossibleAbilities(me, false).stream().anyMatch(SpellAbility::isSpectacle));
        firebolt();
        AssertJUnit.assertTrue(current(p).getAllPossibleAbilities(me, false).stream().anyMatch(SpellAbility::isSpectacle));
        cast(me, alternative(p, SpellAbility::isSpectacle), null);
        AssertJUnit.assertTrue(in(p, ZoneType.Battlefield));
        AssertJUnit.assertEquals(404, pt(current(p)));
        AssertJUnit.assertTrue(current(p).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(p).hasKeyword(Keyword.WARD));
    }

    @Test
    public void rafterDemon() {
        newGame();
        lands("Mountain", 3, me);
        lands("Swamp", 2, me);
        final Card d = hand("Rafter Demon", me);
        hand("Arbor Elf", me);
        hand("Ornithopter", opp);
        firebolt();
        final int mine = count(me, ZoneType.Hand);
        cast(me, alternative(d, SpellAbility::isSpectacle), null);
        AssertJUnit.assertTrue(in(d, ZoneType.Battlefield));
        AssertJUnit.assertEquals("each player discarded a card", 1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("I discarded one and drew one", mine - 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, me.getCardsIn(ZoneType.Graveyard).stream().filter(x -> !named(x, "Firebolt")).count());

        newGame();
        lands("Mountain", 1, me);
        lands("Swamp", 3, me);
        final Card d2 = hand("Rafter Demon", me);
        hand("Ornithopter", opp);
        cast(d2);
        AssertJUnit.assertEquals("cast normally: no discard", 0, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void staggeringForce() {
        newGame();
        lands("Forest", 1, me);
        final Card e = creature("Arbor Elf", me);
        cast(hand("Staggering Force", me), e);
        AssertJUnit.assertEquals(302, pt(current(e)));
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.TRAMPLE));

        newGame();
        lands("Forest", 4, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Carrion Feeder", me);
        final Card t = creature("Ornithopter", opp);
        cast(me, alternative(hand("Staggering Force", me), sa -> sa.isAlternativeCost(AlternativeCost.Overload)), null);
        AssertJUnit.assertEquals(302, pt(current(a)));
        AssertJUnit.assertEquals(302, pt(current(b)));
        AssertJUnit.assertEquals("not theirs", 2, pt(current(t)));
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.TRAMPLE));
    }

    @Test
    public void teleportal() {
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        final Card e = creature("Arbor Elf", me);
        final Card blocker = creature("Ornithopter", opp);
        cast(hand("Teleportal", me), e);
        AssertJUnit.assertEquals(301, pt(current(e)));
        AssertJUnit.assertFalse("can't be blocked", forge.game.combat.CombatUtil.canBlock(current(e), current(blocker)));

        newGame();
        lands("Island", 2, me);
        lands("Mountain", 2, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Carrion Feeder", me);
        final Card t = creature("Ornithopter", opp);
        cast(me, alternative(hand("Teleportal", me), sa -> sa.isAlternativeCost(AlternativeCost.Overload)), null);
        AssertJUnit.assertEquals(301, pt(current(a)));
        AssertJUnit.assertEquals(301, pt(current(b)));
        AssertJUnit.assertEquals(2, pt(current(t)));
        AssertJUnit.assertFalse(forge.game.combat.CombatUtil.canBlock(current(b), current(t)));
    }

    @Test
    public void unnaturalMoonrise() {
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card e = creature("Arbor Elf", me);
        final Card m = hand("Unnatural Moonrise", me);
        cast(m, e);
        AssertJUnit.assertTrue("night", game.isNight());
        AssertJUnit.assertEquals(202, pt(current(e)));
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.TRAMPLE));
        final int hand = count(me, ZoneType.Hand);
        attack(me, null, e);
        AssertJUnit.assertEquals("combat damage draws a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(18, opp.getLife());
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card e2 = creature("Carrion Feeder", me);
        cast(me, alternative(m, SpellAbility::isFlashback), targeting(e2));
        AssertJUnit.assertTrue("flashback for RG, then exiled", in(m, ZoneType.Exile));
        AssertJUnit.assertEquals(202, pt(current(e2)));
    }

    @Test
    public void unblinkingOcculo() {
        newGame();
        lands("Plains", 3, me);
        final Card t = creature("Ornithopter", opp);
        choices(me).targets = List.of(t);
        final Card o = hand("Unblinking Occulo", me);
        cast(o);
        AssertJUnit.assertTrue(in(t, ZoneType.Exile));
        AssertJUnit.assertTrue("vigilance", current(o).hasKeyword(Keyword.VIGILANCE));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("returned at the end step", 1, countNamed(opp, ZoneType.Battlefield, "Ornithopter"));

        newGame();
        lands("Plains", 1, me);
        final Card t2 = creature("Ornithopter", opp);
        choices(me).targets = List.of(t2);
        final Card o2 = hand("Unblinking Occulo", me);
        cast(me, alternative(o2, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("evoked: sacrificed", in(o2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("its trigger still exiled the target", in(t2, ZoneType.Exile));
    }

    @Test
    public void tideriftKraken() {
        newGame();
        lands("Island", 9, me);
        final Card mine = creature("Arbor Elf", me);
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Ornithopter", opp);
        final Card land = lands("Mountain", 1, opp).get(0);
        final Card k = hand("Tiderift Kraken", me);
        AssertJUnit.assertTrue(k.hasFlashSupertype());
        cast(k);
        AssertJUnit.assertTrue(in(a, ZoneType.Hand) && in(b, ZoneType.Hand));
        AssertJUnit.assertTrue("lands stay", in(land, ZoneType.Battlefield));
        AssertJUnit.assertTrue("mine stay", in(mine, ZoneType.Battlefield));
        AssertJUnit.assertEquals(405, pt(current(k)));
        AssertJUnit.assertTrue(current(k).hasKeyword(Keyword.CONVOKE));
    }

    @Test
    public void wakerOfEons() {
        newGame();
        lands("Island", 7, me);
        grave("Ornithopter", me);
        grave("Ornithopter", opp);
        hand("Ornithopter", opp);
        final Card w = hand("Waker of Eons", me);
        cast(w);
        AssertJUnit.assertTrue(in(w, ZoneType.Battlefield));
        AssertJUnit.assertEquals(7, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(7, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Graveyard));

        newGame();
        lands("Island", 5, me);
        final Card w2 = hand("Waker of Eons", me);
        cast(me, alternative(w2, SpellAbility::isEvoke), null);
        AssertJUnit.assertFalse("evoked: sacrificed", in(w2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(7, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(7, count(opp, ZoneType.Hand));
    }

    @Test
    public void stubbornResistance() {
        newGame();
        lands("Plains", 6, me);
        final Card t = creature("Ornithopter", opp);
        final Card land = lands("Mountain", 1, opp).get(0);
        choices(me).targets = List.of(t);
        final Card s = enter("Stubborn Resistance", me);
        AssertJUnit.assertTrue("exiled", in(t, ZoneType.Exile));
        AssertJUnit.assertTrue("no lands", in(land, ZoneType.Battlefield));
        final Card e = creature("Arbor Elf", me);
        activate(s, "Creatures you control get +1/+1");
        AssertJUnit.assertEquals(202, pt(current(e)));
        game.getAction().moveToGraveyard(current(s), null);
        resolve();
        AssertJUnit.assertEquals("returns when it leaves", 1, countNamed(opp, ZoneType.Battlefield, "Ornithopter"));
    }

    @Test
    public void sunBlessedVeteran() {
        newGame();
        final Card v = creature("Sun-Blessed Veteran", me);
        AssertJUnit.assertTrue(current(v).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals("devotion to white: one W", 101, pt(current(v)));
        final Card v2 = creature("Sun-Blessed Veteran", me);
        AssertJUnit.assertEquals("two W", 202, pt(current(v)));
        AssertJUnit.assertEquals(202, pt(current(v2)));
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("green isn't counted", 202, pt(current(v)));
    }

    @Test
    public void survivalGuide() {
        newGame();
        lands("Forest", 1, me);
        final Card g = enter("Survival Guide", me);
        hand("Arbor Elf", me);
        library(me, "Woolly Thoctar");
        choices(me).prefer = x -> named(x, "Woolly Thoctar") || named(x, "Arbor Elf");
        activate(g, "Search your library for a creature");
        choices(me).prefer = null;
        AssertJUnit.assertEquals("fetched a creature", 1, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        AssertJUnit.assertEquals("discarded the elf", 1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertTrue(current(g).isTapped());
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("doesn't untap", current(g).isTapped());
        enter("Carrion Feeder", me);
        AssertJUnit.assertFalse("a creature entered: untapped", current(g).isTapped());
    }

    @Test
    public void fjoldorinSiegeCorpse() {
        newGame();
        lands("Swamp", 1, me);
        final Card c = creature("Fjoldorin Siege-Corpse", me);
        c.setTapped(true);
        final Card fodder = creature("Arbor Elf", me);
        activate(c, "Untap target Zombie", c);
        AssertJUnit.assertFalse("untapped", current(c).isTapped());
        AssertJUnit.assertTrue("sacrificed the elf", in(fodder, ZoneType.Graveyard));
        c.setTapped(true);
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("doesn't untap during my untap step", current(c).isTapped());
        activate(c, "Regenerate");
        kill(c);
        AssertJUnit.assertTrue("regenerated", in(c, ZoneType.Battlefield));
    }

    @Test
    public void undercityGuildmage() {
        newGame();
        lands("Swamp", 2, me);
        final Card g = creature("Undercity Guildmage", me);
        final Card e = creature("Arbor Elf", me);
        final Card dead = grave("Ornithopter", me);
        activate(g, "Put a +1/+1 counter", e);
        AssertJUnit.assertTrue("exiled the creature card", in(dead, ZoneType.Exile));
        AssertJUnit.assertEquals("a counter, then proliferate", 2, p1p1(current(e)));
        AssertJUnit.assertTrue(current(g).isTapped());

        newGame();
        lands("Swamp", 2, me);
        final Card g2 = creature("Undercity Guildmage", me);
        grave("Ornithopter", me);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("sorcery speed only", canPlay(me, ability(current(g2), "Put a +1/+1 counter")));

        newGame();
        lands("Swamp", 4, me);
        final Card g3 = creature("Undercity Guildmage", me);
        library(me, "Swamp", "Woolly Thoctar", "Island", "Swamp");
        activate(g3, "Mill four cards");
        AssertJUnit.assertEquals("milled four", 4, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("three lands milled: 6 life", 26, me.getLife());
        AssertJUnit.assertTrue(current(g3).isTapped());
    }

    @Test
    public void wadeThrough() {
        newGame();
        lands("Island", 2, me);
        lands("Wastes", 2, me);
        library(me, "Ornithopter", "Ornithopter");
        choices(me).prefer = x -> named(x, "Ornithopter");
        final Card c = hand("Wade Through", me);
        c.getFirstSpellAbility().setXManaCostPaid(2);
        cast(c);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("discarded the two Ornithopters", 2, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals("two Treasures", 2, tokens(me).size());
        AssertJUnit.assertEquals("Treasure Token", tokens(me).get(0).getName());

        newGame();
        lands("Island", 2, me);
        lands("Wastes", 1, me);
        final int hand = count(me, ZoneType.Hand);
        choices(me).prefer = x -> false;
        final Card c2 = hand("Wade Through", me);
        c2.getFirstSpellAbility().setXManaCostPaid(1);
        cast(c2);
        AssertJUnit.assertEquals("kept the card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void willbreakersSway() {
        newGame();
        lands("Forest", 2, me);
        final Card sway = enter("Willbreakers Sway", me);
        final Card t = creature("Woolly Thoctar", opp);
        cast(hand("Giant Growth", me), t);
        AssertJUnit.assertEquals("gained control", me, current(t).getController());
        game.getAction().destroy(current(sway), null, false, null);
        resolve();
        AssertJUnit.assertEquals("control returns when it leaves", opp, current(t).getController());

        newGame();
        lands("Forest", 1, me);
        lands("Mountain", 1, opp);
        enter("Willbreakers Sway", me);
        final Card mine = creature("Arbor Elf", me);
        final Card t2 = creature("Woolly Thoctar", opp);
        cast(hand("Giant Growth", me), mine);
        AssertJUnit.assertEquals("my own creature stays mine", me, current(mine).getController());
        cast(opp, hand("Firebolt", opp).getFirstSpellAbility(), targeting(t2));
        AssertJUnit.assertEquals("their spell doesn't take it", opp, current(t2).getController());
    }

    @Test
    public void zhakinaesShackled() {
        newGame();
        lands("Mountain", 4, me);
        final Card z = creature("Zhakinaes Shackled", me);
        AssertJUnit.assertTrue(current(z).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(z).hasKeyword(Keyword.WARD));
        AssertJUnit.assertFalse("power 2: can't attack", forge.game.combat.CombatUtil.canAttack(current(z)));
        final Card attacker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("can't block", forge.game.combat.CombatUtil.canBlock(current(attacker), current(z)));
        firebolt();
        AssertJUnit.assertEquals(3, current(z).getNetPower());
        AssertJUnit.assertEquals("2 damage to the caster", 18, me.getLife());
        firebolt();
        firebolt();
        AssertJUnit.assertEquals(5, current(z).getNetPower());
        AssertJUnit.assertFalse("power 5: can't attack", forge.game.combat.CombatUtil.canAttack(current(z)));
        AssertJUnit.assertFalse("power 5: can't block", forge.game.combat.CombatUtil.canBlock(current(attacker), current(z)));
        firebolt();
        AssertJUnit.assertEquals(6, current(z).getNetPower());
        AssertJUnit.assertEquals(12, me.getLife());
        AssertJUnit.assertTrue("power 6: can attack", forge.game.combat.CombatUtil.canAttack(current(z)));
        AssertJUnit.assertTrue("power 6: can block", forge.game.combat.CombatUtil.canBlock(current(attacker), current(z)));

        newGame();
        lands("Mountain", 1, opp);
        final Card z2 = creature("Zhakinaes Shackled", me);
        cast(opp, hand("Firebolt", opp).getFirstSpellAbility(), targeting(me));
        AssertJUnit.assertEquals("an opponent's noncreature spell too", 3, current(z2).getNetPower());
        AssertJUnit.assertEquals("2 damage to that player", 18, opp.getLife());
        AssertJUnit.assertEquals("Firebolt hit me", 18, me.getLife());
    }

    @Test
    public void wretchedChantry() {
        newGame();
        lands("Wastes", 1, me);
        final Card c = enter("Wretched Chantry", me);
        final Card pitch = hand("Ornithopter", me);
        activate(c, "1 damage", opp);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertTrue("discarded", in(pitch, ZoneType.Graveyard) || count(me, ZoneType.Graveyard) >= 1);
        AssertJUnit.assertTrue(current(c).isTapped());
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("sorcery speed only", canPlay(me, ability(current(c), "1 damage")));

        final int[] hands = new int[2];
        for (int i = 0; i < 2; i++) {
            newGame();
            lands("Wastes", 2, me);
            final Card ch = enter("Wretched Chantry", me);
            ch.setTapped(true);
            choices(me).payUnless = i == 0;
            playUntil(opp, PhaseType.UPKEEP);
            playUntil(me, PhaseType.UPKEEP);
            hands[i] = count(me, ZoneType.Hand);
            AssertJUnit.assertFalse("untapped", current(ch).isTapped());
        }
        AssertJUnit.assertEquals("paying draws a card", hands[1] + 1, hands[0]);
    }

    @Test
    public void masterOfFaces() {
        newGame();
        lands("Mountain", 1, me);
        final Card m = creature("Master of Faces", me);
        final Card big = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.PROWESS));
        choices(me).confirm = true;
        choices(me).targets = List.of(big);
        firebolt();
        AssertJUnit.assertEquals("a copy of the Thoctar", "Woolly Thoctar", current(m).getName());
        AssertJUnit.assertTrue("Shapeshifter in addition", current(m).getType().hasSubtype("Shapeshifter"));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.PROWESS));
        AssertJUnit.assertEquals("6/4 and prowess from the Firebolt", 705, pt(current(m)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", "Master of Faces", current(m).getName());

        newGame();
        lands("Mountain", 1, me);
        final Card m2 = creature("Master of Faces", me);
        creature("Woolly Thoctar", opp);
        choices(me).confirm = false;
        firebolt();
        AssertJUnit.assertEquals("declined", "Master of Faces", current(m2).getName());
    }

    @Test
    public void matingCall() {
        newGame();
        lands("Forest", 3, me);
        creature("Arbor Elf", me);
        library(me, "Carrion Feeder", "Woolly Thoctar", "Carrion Feeder");
        choices(me).prefer = x -> named(x, "Carrion Feeder");
        final Card c = hand("Mating Call", me);
        cast(c);
        choices(me).prefer = null;
        AssertJUnit.assertEquals("mana value 1 = one creature", 1, countNamed(me, ZoneType.Battlefield, "Carrion Feeder"));
        AssertJUnit.assertTrue("no buyback", in(c, ZoneType.Graveyard));

        newGame();
        lands("Forest", 7, me);
        creature("Arbor Elf", me);
        library(me, "Carrion Feeder");
        final Card c2 = hand("Mating Call", me);
        cast(me, withOptionalCosts(c2), null);
        AssertJUnit.assertTrue("buyback", in(c2, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Carrion Feeder"));
    }

    // ---- permanents ----

    @Test
    public void absurdity() {
        newGame();
        lands("Mountain", 6, me);
        final Card e = creature("Arbor Elf", me);
        choices(me).modes.add("trample counter");
        choices(me).targets = List.of(e);
        final Card a = hand("Absurdity", me);
        AssertJUnit.assertTrue(a.hasFlashSupertype());
        cast(a);
        AssertJUnit.assertEquals(1, p1p1(current(e)));
        AssertJUnit.assertTrue(current(e).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals(603, pt(current(a)));

        newGame();
        lands("Mountain", 7, me);
        lands("Mountain", 1, opp);
        final Card mine = creature("Woolly Thoctar", me);
        final Card other = creature("Arbor Elf", me);
        put(opp, hand("Firebolt", opp).getFirstSpellAbility(), targeting(other));
        choices(me).modes.add("new targets");
        choices(me).targets = List.of(game.getStack().peekAbility());
        choices(me).newTargets = List.of(mine);
        cast(hand("Absurdity", me));
        AssertJUnit.assertEquals("Firebolt hit the new target", 2, current(mine).getDamage());
        AssertJUnit.assertTrue(in(other, ZoneType.Battlefield));

        newGame();
        lands("Mountain", 1, me);
        final Card e2 = creature("Arbor Elf", me);
        hand("Ornithopter", me);
        choices(me).modes.add("trample counter");
        choices(me).targets = List.of(e2);
        final Card ev = hand("Absurdity", me);
        cast(me, alternative(ev, SpellAbility::isEvoke), null);
        AssertJUnit.assertTrue("evoked: sacrificed", in(ev, ZoneType.Graveyard));
        AssertJUnit.assertTrue("its trigger still resolved", current(e2).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("exiled a nonland card from hand", 1, count(me, ZoneType.Exile));
    }

    @Test
    public void altarOfCompleation() {
        newGame();
        final Card altar = enter("Altar of Compleation", me);
        creature("Arbor Elf", me);
        final int mine = count(me, ZoneType.Library);
        final int theirs = count(opp, ZoneType.Library);
        activate(altar, "Any number of target players", me, opp);
        AssertJUnit.assertEquals(mine - 3, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(theirs - 3, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("a Blight token each", 1, tokens(me).stream().filter(t -> named(t, "Blight Token")).count());
        AssertJUnit.assertEquals(1, tokens(opp).stream().filter(t -> named(t, "Blight Token")).count());
        AssertJUnit.assertEquals("sacrificed the other creature", 1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));

        newGame();
        final Card altar2 = enter("Altar of Compleation", me);
        creature("Arbor Elf", me);
        final int theirs2 = count(opp, ZoneType.Library);
        activate(altar2, "Any number of target players", opp);
        AssertJUnit.assertEquals("only the chosen player", theirs2 - 3, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertEquals(1, tokens(opp).size());
    }

    @Test
    public void attunedNecromancer() {
        newGame();
        final int hand = count(me, ZoneType.Hand);
        final Card n = enter("Attuned Necromancer", me);
        AssertJUnit.assertEquals("drew", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("EEE", 3, me.getCounters(CounterEnumType.ENERGY));
        final Card fodder = creature("Arbor Elf", me);
        activate(n, "You get E");
        AssertJUnit.assertTrue("sacrificed the elf", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertEquals(4, me.getCounters(CounterEnumType.ENERGY));

        final Card dead = grave("Woolly Thoctar", opp);
        me.setCounters(CounterEnumType.ENERGY, 8);
        AssertJUnit.assertFalse("eight isn't enough", canPlay(me, ability(current(n), "Put target creature card")));
        me.setCounters(CounterEnumType.ENERGY, 9);
        activate(n, "Put target creature card", dead);
        AssertJUnit.assertTrue("mine now", me.getCardsIn(ZoneType.Battlefield).stream().anyMatch(c -> named(c, "Woolly Thoctar")));
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));
    }

    @Test
    public void avacynHopeOfInnistrad() {
        newGame();
        lands("Plains", 3, me);
        final Card a = enter("Avacyn Hope of Innistrad", me);
        AssertJUnit.assertEquals("toughness = Plains", 303, pt(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.FLYING) && current(a).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.HEXPROOF));
        final Card e = creature("Arbor Elf", me);
        AssertJUnit.assertTrue("others have hexproof from black", current(e).hasKeyword(Keyword.HEXPROOF));
        final Card src = creature("Ornithopter", opp);
        damage(src, me, 2, false);
        AssertJUnit.assertEquals("no damage to me", 20, me.getLife());
        AssertJUnit.assertEquals("dealt to her instead", 2, current(a).getDamage());
        lands("Plains", 1, me);
        resolve();
        AssertJUnit.assertEquals(304, pt(current(a)));
    }

    @Test
    public void corpusManipulator() {
        newGame();
        lands("Plains", 2, me);
        final Card c = hand("Corpus Manipulator", me);
        cast(c);
        final Card germ = tokens(me).get(0);
        AssertJUnit.assertEquals("a Germ with +2/+1", 201, pt(current(germ)));
        AssertJUnit.assertEquals(current(germ), current(c).getEquipping());
        germ.setSickness(false);
        final Card elf = creature("Arbor Elf", me);
        current(elf).addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        resolve();
        choices(me).targets = List.of(elf);
        attack(me, null, germ);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("exiled and returned: its counter is gone", 0, p1p1(me.getCardsIn(ZoneType.Battlefield).stream().filter(x -> named(x, "Arbor Elf")).findFirst().get()));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));

        newGame();
        lands("Wastes", 2, me);
        final Card eq = enter("Corpus Manipulator", me);
        final Card e2 = creature("Arbor Elf", me);
        activate(eq, "Equip", e2);
        AssertJUnit.assertEquals("equipped: +2/+1", 302, pt(current(e2)));
    }

    @Test
    public void dynamoRelic() {
        newGame();
        final Card r = enter("Dynamo Relic", me);
        AssertJUnit.assertTrue("enters tapped", current(r).isTapped());
        AssertJUnit.assertEquals(1, current(r).getCounters(CounterEnumType.CHARGE));
        untapAll(me);
        mana(r, "charge counter");
        AssertJUnit.assertEquals(2, current(r).getCounters(CounterEnumType.CHARGE));
        AssertJUnit.assertEquals(1, current(r).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertEquals("two charge counters: CC", 2, pool(forge.card.mana.ManaAtom.COLORLESS));
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("a stun counter keeps it tapped", current(r).isTapped());
        AssertJUnit.assertEquals(0, current(r).getCounters(CounterEnumType.STUN));
    }

    @Test
    public void giledGoblet() {
        newGame();
        lands("Wastes", 5, me);
        final Card g = hand("Gilded Goblet", me);
        g.getFirstSpellAbility().setXManaCostPaid(2);
        cast(g);
        AssertJUnit.assertEquals("two charge counters", 2, current(g).getCounters(CounterEnumType.CHARGE));
        AssertJUnit.assertEquals("paid 2X+1", 5, tapped(me));
        mana(current(g), "Choose a color");
        AssertJUnit.assertEquals("two mana of one colour", 2, me.getManaPool().totalMana());
        final int[] colors = {MagicColor.WHITE, MagicColor.BLUE, MagicColor.BLACK, MagicColor.RED, MagicColor.GREEN};
        int one = 0;
        for (final int c : colors) {
            if (pool(c) == 2) {
                one++;
            }
        }
        AssertJUnit.assertEquals(1, one);

        newGame();
        lands("Wastes", 3, me);
        final Card g2 = enter("Gilded Goblet", me);
        final Card art = creature("Ornithopter", me);
        activate(g2, "Put a charge counter", art);
        AssertJUnit.assertEquals(1, current(art).getCounters(CounterEnumType.CHARGE));
        AssertJUnit.assertTrue(current(g2).isTapped());
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void greenbeltHarmonization() {
        newGame();
        final Card h = enter("Greenbelt Harmonization", me);
        enter("Forest", me);
        AssertJUnit.assertEquals("landfall: E", 1, me.getCounters(CounterEnumType.ENERGY));
        enter("Forest", opp);
        AssertJUnit.assertEquals("not for their land", 1, me.getCounters(CounterEnumType.ENERGY));
        me.setCounters(CounterEnumType.ENERGY, 2);
        AssertJUnit.assertFalse(canPlay(me, ability(current(h), "Search your library")));
        me.setCounters(CounterEnumType.ENERGY, 3);
        library(me, "Toasty Campsite", "Forest");
        choices(me).prefer = x -> named(x, "Toasty Campsite");
        final int hand = count(me, ZoneType.Hand);
        activate(h, "Search your library");
        choices(me).prefer = null;
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("a basic-typed land to hand", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Toasty Campsite has basic land types", 1, countNamed(me, ZoneType.Hand, "Toasty Campsite"));
    }

    @Test
    public void riftsweepersBauble() {
        newGame();
        final Card b = enter("Riftsweepers Bauble", me);
        final Card mine = addCardToZone("Ornithopter", me, ZoneType.Exile);
        final int hand = count(me, ZoneType.Hand);
        final int lib = count(me, ZoneType.Library);
        activate(b, "Choose up to one card in exile", mine);
        AssertJUnit.assertTrue("shuffled into its owner's library", in(mine, ZoneType.Library));
        AssertJUnit.assertEquals(lib + 1 - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("mine: draw a card", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));

        newGame();
        final Card b2 = enter("Riftsweepers Bauble", me);
        final Card theirs = addCardToZone("Ornithopter", opp, ZoneType.Exile);
        final int hand2 = count(me, ZoneType.Hand);
        activate(b2, "Choose up to one card in exile", theirs);
        AssertJUnit.assertTrue(in(theirs, ZoneType.Library));
        AssertJUnit.assertEquals("an opponent's card: no draw", hand2, count(me, ZoneType.Hand));

        newGame();
        final Card b3 = enter("Riftsweepers Bauble", me);
        final int hand3 = count(me, ZoneType.Hand);
        activate(b3, "Choose up to one card in exile");
        AssertJUnit.assertEquals("nothing chosen: draw", hand3 + 1, count(me, ZoneType.Hand));
    }

    @Test
    public void tostani() {
        newGame();
        lands("Wastes", 2, me);
        enter("Trostani Voice of Selesnya", me);
        final Card wolf = addToken("tbld_g_2_1_wolf", me);
        choices(me).payUnless = true;
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("paid 1: a copy of the token (plus the copy itself next turn)", 2, tokens(me).stream().filter(t -> named(t, "Wolf Token")).count());
        AssertJUnit.assertTrue(in(wolf, ZoneType.Battlefield));

        newGame();
        lands("Wastes", 2, me);
        enter("Trostani Voice of Selesnya", me);
        addToken("tbld_g_2_1_wolf", me);
        choices(me).payUnless = false;
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("didn't pay", 1, tokens(me).stream().filter(t -> named(t, "Wolf Token")).count());
    }

    @Test
    public void stormfrontHellkite() {
        newGame();
        lands("Mountain", 7, me);
        lands("Forest", 1, me);
        final Card h = hand("Stormfront Hellkite", me);
        cast(h);
        AssertJUnit.assertTrue(in(h, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(503, pt(current(h)));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).isEnchantment());
        AssertJUnit.assertTrue(tokens(me).get(0).getColor().hasRed());
        firebolt();
        AssertJUnit.assertEquals("a sorcery deals twice that much", 16, opp.getLife());
        cast(hand("Giant Growth", me), current(h));
        damage(current(h), opp, 3, false);
        AssertJUnit.assertEquals("a creature's damage isn't doubled", 13, opp.getLife());

        newGame();
        lands("Mountain", 3, me);
        final Card k = hand("Stormfront Hellkite", me);
        resolve();
        choices(me).confirm = true;
        discard(me, k);
        AssertJUnit.assertTrue("madness: cast for 2R", in(k, ZoneType.Battlefield));
    }
}
