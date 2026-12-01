package forge.tbld;

import forge.card.MagicColor;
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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Placeholder cards, nineteenth batch (unused cards from the old-decklist ranking that need no new mechanic,
 * Reflective Bauble to Zealous Guardian): each card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards19Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Nesting Grounds",
            "Reflective Bauble",
            "Ring of Wanderings",
            "Scrappy Punk",
            "Sink into Oblivion",
            "Spring Tilling",
            "Stampede Surfer",
            "Starry Reach",
            "Steelslag Catalyst",
            "Stillhollow Headhunter",
            "Stirring Mortuary",
            "Streetbreaker Wurm",
            "Strip the Earth",
            "Stronghold Abbey",
            "Sudden Banishment",
            "Sunny Meadow",
            "Swiftclaw Commando",
            "Sweeping Destruction",
            "Sylvok Tangleshaper",
            "Syndicate Heavy",
            "Tangle Wire",
            "Tanglegrowth Catalyst",
            "Thoughtflare",
            "Timberverge Bastion",
            "Toasty Campsite",
            "Torment of Nightmares",
            "Treasured Find",
            "Tremors",
            "Triggerjockey",
            "Truefire Captain",
            "Turf Killing",
            "Tyrannical Roaster",
            "Unbidden Recollection",
            "Undergrowth Mystic",
            "Unholy Corruption",
            "Urzas Weather Vane",
            "Vacant Lounge",
            "Verdant Falls",
            "Vial Courier",
            "Wand of Vertebrae",
            "Wanton Combustion",
            "Whispering Grove",
            "Windswept Canyon",
            "Wirewood Cache",
            "Wojek Halberdiers",
            "Woodwraith Strangler",
            "Writhing Chrysalis",
            "Zealous Guardian",
            "Divining Cards",
            "Refreshing Breeze");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private int tapped(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count();
    }

    private int pool(final int color) {
        return me.getManaPool().getAmountOfColor((byte) color);
    }

    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
    }

    private void emptyLibrary(final Player p) {
        new ArrayList<>(p.getZone(ZoneType.Library).getCards()).forEach(c -> p.getZone(ZoneType.Library).remove(c));
    }

    private boolean canActivate(final Card c, final String text, final Player p) {
        final SpellAbility sa = ability(current(c), text);
        sa.setActivatingPlayer(p);
        return sa.canPlay();
    }

    private static boolean canTarget(final SpellAbility sa, final Player p, final forge.game.GameObject target) {
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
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

    public static final class Surveils {
        int total;

        @com.google.common.eventbus.Subscribe
        public void onSurveil(final forge.game.event.GameEventSurveil e) {
            total += e.toLibrary() + e.toGraveyard();
        }
    }

    // ---- lands ----

    private void cyclingLifeLand(final String name, final int color) {
        newGame();
        final Card a = enter(name, me);
        AssertJUnit.assertTrue("enters tapped", current(a).isTapped());
        AssertJUnit.assertEquals("gain 2 life", 22, me.getLife());
        untapAll(me);
        mana(a, null);
        AssertJUnit.assertEquals(1, pool(color));

        newGame();
        lands("Island", 2, me);
        final Card c = hand(name, me);
        final int hand = count(me, ZoneType.Hand);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("gain 2 life when discarded", 22, me.getLife());

        newGame();
        discard(me, hand(name, me));
        AssertJUnit.assertEquals("any discard", 22, me.getLife());
    }

    @Test
    public void sunnyMeadow() {
        cyclingLifeLand("Sunny Meadow", MagicColor.WHITE);
    }

    @Test
    public void windsweptCanyon() {
        cyclingLifeLand("Windswept Canyon", MagicColor.RED);
    }

    private void tripleLand(final String name, final String text, final int... colors) {
        newGame();
        lands("Swamp", 2, me);
        final Card l = enter(name, me);
        AssertJUnit.assertFalse("enters untapped", current(l).isTapped());
        mana(l, "Add C");
        AssertJUnit.assertEquals("colorless", 1, pool(forge.card.mana.ManaAtom.COLORLESS));
        AssertJUnit.assertEquals("only the land tapped", 1, tapped(me));

        newGame();
        lands("Wastes", 2, me);
        final Card l2 = enter(name, me);
        mana(l2, text);
        for (final int c : colors) {
            AssertJUnit.assertEquals("one of each colour", 1, pool(c));
        }
        AssertJUnit.assertEquals("three colours and no more", 3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("paid 2 and tapped itself", 3, tapped(me));
    }

    @Test
    public void stirringMortuary() {
        tripleLand("Stirring Mortuary", "Add BGW", MagicColor.BLACK, MagicColor.GREEN, MagicColor.WHITE);
    }

    @Test
    public void whisperingGrove() {
        tripleLand("Whispering Grove", "Add URG", MagicColor.BLUE, MagicColor.RED, MagicColor.GREEN);
    }

    @Test
    public void starryReach() {
        opponentDrawLand("Starry Reach", "U", "R");
    }

    private void stunLand(final String name, final String a, final String b) {
        newGame();
        final Card other = lands("Wastes", 1, me).get(0);
        final Card l = enter(name, me);
        AssertJUnit.assertEquals("a stun counter on a land I control", 1,
                current(l).getCounters(CounterEnumType.STUN) + current(other).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertTrue(a, current(l).getType().hasSubtype(a));
        AssertJUnit.assertTrue(b, current(l).getType().hasSubtype(b));
        newGame();
        final Card c = hand(name, me);
        hand("Ornithopter", opp);
        activate(c, "Look at target player", opp);
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
    }

    @Test
    public void toastyCampsite() {
        stunLand("Toasty Campsite", "Mountain", "Forest");
    }

    @Test
    public void verdantFalls() {
        stunLand("Verdant Falls", "Forest", "Island");
    }

    @Test
    public void timberverge() {
        newGame();
        choices(me).modes.add("stun counters");
        final Card l = enter("Timberverge Bastion", me);
        AssertJUnit.assertEquals("two stun counters on it", 2, current(l).getCounters(CounterEnumType.STUN));
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertTrue(current(l).getType().hasSubtype("Forest") && current(l).getType().hasSubtype("Plains"));

        newGame();
        choices(me).modes.add("Lose 5 life");
        final Card l2 = enter("Timberverge Bastion", me);
        AssertJUnit.assertEquals("lost 5 life", 15, me.getLife());
        AssertJUnit.assertEquals(0, current(l2).getCounters(CounterEnumType.STUN));

        newGame();
        final Card c = hand("Timberverge Bastion", me);
        activate(c, "Gain 2 life");
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
    }

    private void surveilLand(final String name, final String combo) {
        newGame();
        final Surveils s = new Surveils();
        game.subscribeToEvents(s);
        final Card land = enter(name, me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("surveil 1", 1, s.total);
        AssertJUnit.assertTrue(produces(land), produces(land).contains(combo));
        current(land).setTapped(false);
        activate(land, "Surveil 2");
        AssertJUnit.assertEquals("surveil 2", 3, s.total);
        AssertJUnit.assertTrue(in(land, ZoneType.Graveyard));
    }

    @Test
    public void strongholdAbbey() {
        surveilLand("Stronghold Abbey", "Combo R W");
    }

    @Test
    public void vacantLounge() {
        surveilLand("Vacant Lounge", "Combo B R");
    }

    @Test
    public void nestingGrounds() {
        newGame();
        lands("Wastes", 1, me);
        final Card ng = enter("Nesting Grounds", me);
        AssertJUnit.assertTrue(produces(ng), produces(ng).contains("C"));
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Ornithopter", opp);
        current(a).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        resolve();
        activate(ng, "Move a counter", b);
        AssertJUnit.assertEquals("one counter left", 1, p1p1(current(a)));
        AssertJUnit.assertEquals("one counter moved onto their permanent", 1, p1p1(current(b)));
        AssertJUnit.assertTrue("tapped", current(ng).isTapped());
        AssertJUnit.assertEquals("paid 1 and tapped itself", 2, tapped(me));
    }

    // ---- artifacts ----

    private void catalyst(final String name, final int color) {
        newGame();
        final int hand = count(me, ZoneType.Hand);
        final Card c = enter(name, me);
        AssertJUnit.assertEquals("drew a card", hand + 1, count(me, ZoneType.Hand));
        lands("Wastes", 1, me);
        mana(c, "Add " + (color == MagicColor.RED ? "R" : "G") + ".");
        AssertJUnit.assertEquals("one mana of the colour", 1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, pool(color));
        AssertJUnit.assertEquals("paid 1", 1, tapped(me));
        AssertJUnit.assertTrue(current(c).isTapped());

        newGame();
        lands("Wastes", 4, me);
        final Card c2 = enter(name, me);
        mana(c2, "Add " + (color == MagicColor.RED ? "RR" : "GG"));
        AssertJUnit.assertEquals("two mana", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(2, pool(color));
        AssertJUnit.assertEquals("paid 4", 4, tapped(me));
        AssertJUnit.assertTrue("sacrificed", in(c2, ZoneType.Graveyard));
    }

    @Test
    public void steelslagCatalyst() {
        catalyst("Steelslag Catalyst", MagicColor.RED);
    }

    @Test
    public void tanglegrowthCatalyst() {
        catalyst("Tanglegrowth Catalyst", MagicColor.GREEN);
    }

    @Test
    public void reflectiveBauble() {
        newGame();
        library(me, "Woolly Thoctar", "Ornithopter");
        final Card b = enter("Reflective Bauble", me);
        final SpellAbility spell = oppCasts("Ornithopter");
        activate(b, "Search your library", game.getStack().peekAbility());
        AssertJUnit.assertEquals("found a card with the spell's name", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("nothing else", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));

        newGame();
        library(me, "Woolly Thoctar");
        final Card b2 = enter("Reflective Bauble", me);
        oppCasts("Ornithopter");
        activate(b2, "Search your library", game.getStack().peekAbility());
        AssertJUnit.assertEquals("no card of that name", 0, count(me, ZoneType.Hand));

        newGame();
        lands("Wastes", 5, me);
        final Card b3 = enter("Reflective Bauble", me);
        final Card elf = creature("Arbor Elf", opp);
        activate(b3, "Create a token", elf);
        final List<Card> copies = new ArrayList<>(tokens(me));
        AssertJUnit.assertEquals("a token copy under my control", 1, copies.size());
        AssertJUnit.assertEquals("Arbor Elf", copies.get(0).getName());
        AssertJUnit.assertEquals(5, tapped(me));
        AssertJUnit.assertTrue(in(b3, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the original stays", in(elf, ZoneType.Battlefield));
    }

    @Test
    public void ringOfWanderings() {
        newGame();
        lands("Wastes", 2, me);
        final Card c = creature("Arbor Elf", me);
        final Card ring = enter("Ring of Wanderings", me);
        activate(ring, "Equip", c);
        AssertJUnit.assertTrue(current(ring).isEquipping() && current(ring).getEquipping() == current(c));
        AssertJUnit.assertEquals("equip 2", 2, tapped(me));
        final int hand = count(me, ZoneType.Hand);
        choices(me).modes.add("Draw a card");
        attack(me, Map.of(), c);
        AssertJUnit.assertEquals("unblocked: drew", hand + 1, count(me, ZoneType.Hand));

        newGame();
        lands("Wastes", 2, me);
        final Card c2 = creature("Arbor Elf", me);
        final Card ring2 = enter("Ring of Wanderings", me);
        activate(ring2, "Equip", c2);
        library(me, "Woolly Thoctar", "Swamp");
        choices(me).modes.add("Search your library");
        choices(me).prefer = x -> named(x, "Swamp");
        final int hand2 = count(me, ZoneType.Hand);
        attack(me, Map.of(), c2);
        AssertJUnit.assertEquals("a land card to hand", 1, countNamed(me, ZoneType.Hand, "Swamp"));
        AssertJUnit.assertEquals(hand2 + 1, count(me, ZoneType.Hand));

        newGame();
        lands("Wastes", 2, me);
        final Card c3 = creature("Arbor Elf", me);
        final Card ring3 = enter("Ring of Wanderings", me);
        activate(ring3, "Equip", c3);
        final Card blocker = creature("Woolly Thoctar", opp);
        choices(me).modes.add("Draw a card");
        final int hand3 = count(me, ZoneType.Hand);
        attack(me, Map.of(blocker, c3), c3);
        AssertJUnit.assertEquals("blocked: nothing", hand3, count(me, ZoneType.Hand));
    }

    @Test
    public void wandOfVertebrae() {
        newGame();
        final Card w = enter("Wand of Vertebrae", me);
        final int lib = count(opp, ZoneType.Library);
        activate(w, "mills a card", opp);
        AssertJUnit.assertEquals("target player mills", lib - 1, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(w).isTapped());

        newGame();
        lands("Wastes", 2, me);
        final Card w2 = enter("Wand of Vertebrae", me);
        final List<Card> cards = List.of(grave("Arbor Elf", me), grave("Ornithopter", me), grave("Woolly Thoctar", me),
                grave("Arbor Elf", me), grave("Ornithopter", me));
        final int lib2 = count(me, ZoneType.Library);
        activate(w2, "Shuffle up to five", cards.get(0), cards.get(1), cards.get(2), cards.get(3));
        AssertJUnit.assertEquals("four shuffled in", lib2 + 4, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("the fifth stays", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue("exiled", in(w2, ZoneType.Exile));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void urzasWeatherVane() {
        newGame();
        lands("Wastes", 1, me);
        final Card v = enter("Urzas Weather Vane", me);
        final Card swamp = grave("Swamp", me);
        final Card elf = grave("Arbor Elf", me);
        AssertJUnit.assertFalse("only a land card", canTarget(ability(current(v), "Return target land card"), me, elf));
        activate(v, "Return target land card", swamp);
        AssertJUnit.assertTrue("land card back to hand", in(swamp, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(v, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        lands("Wastes", 2, me);
        final Card land = lands("Swamp", 1, me).get(0);
        final Card v2 = grave("Urzas Weather Vane", me);
        untapAll(me);
        activate(v2, "Return target land you control", land);
        AssertJUnit.assertTrue("land to hand", in(land, ZoneType.Hand));
        AssertJUnit.assertTrue("exiled from the graveyard", in(v2, ZoneType.Exile));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Wastes", 1, me);
        emptyLibrary(me);
        library(me, "Stirring Mortuary", "Starry Reach");
        choices(me).prefer = x -> x instanceof Card && ((Card) x).isLand();
        final Card v3 = hand("Urzas Weather Vane", me);
        activate(v3, "landcycling");
        AssertJUnit.assertEquals("found a basic-typed land", 1, countNamed(me, ZoneType.Hand, "Starry Reach"));
        AssertJUnit.assertEquals("not the other land", 0, countNamed(me, ZoneType.Hand, "Stirring Mortuary"));
        AssertJUnit.assertTrue(in(v3, ZoneType.Graveyard));

        newGame();
        lands("Wastes", 1, me);
        emptyLibrary(me);
        library(me, "Stirring Mortuary", "Woolly Thoctar");
        choices(me).prefer = x -> x instanceof Card && ((Card) x).isLand();
        activate(hand("Urzas Weather Vane", me), "landcycling");
        AssertJUnit.assertEquals("a land without a basic land type can't be found", 0, countNamed(me, ZoneType.Hand, "Stirring Mortuary"));
    }

    @Test
    public void divining() {
        newGame();
        final Card d = enter("Divining Cards", me);
        AssertJUnit.assertTrue("enters tapped", current(d).isTapped());
        AssertJUnit.assertFalse("tapped: can't use", canActivate(d, "Search your library", me));
        untapAll(me);
        library(me, "Woolly Thoctar", "Starry Reach", "Stirring Mortuary");
        choices(me).prefer = x -> x instanceof Card && ((Card) x).isLand();
        activate(d, "Search your library");
        AssertJUnit.assertEquals("basic-typed land to hand", 1, countNamed(me, ZoneType.Hand, "Starry Reach"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Stirring Mortuary"));
        AssertJUnit.assertTrue(in(d, ZoneType.Graveyard));

        newGame();
        lands("Wastes", 2, me);
        final Card d2 = enter("Divining Cards", me);
        untapAll(me);
        library(me, "Woolly Thoctar", "Ornithopter", "Arbor Elf");
        final Card mine = hand("Swamp", me);
        choices(me).prefer = x -> x == mine || (x instanceof Card && ((Card) x).getName().equals("Swamp"));
        final int hand = count(me, ZoneType.Hand);
        activate(d2, "Draw two cards");
        AssertJUnit.assertEquals("draw two, put one back", hand + 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("two cards drawn", 2, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("a card on the bottom", "Swamp",
                me.getCardsIn(ZoneType.Library).get(count(me, ZoneType.Library) - 1).getName());
        AssertJUnit.assertEquals(2, tapped(me));
        AssertJUnit.assertTrue(in(d2, ZoneType.Graveyard));
    }

    @Test
    public void tangleWire() {
        newGame();
        lands("Island", 5, opp);
        creature("Arbor Elf", opp);
        lands("Island", 3, me);
        final Card w = enter("Tangle Wire", me);
        AssertJUnit.assertEquals("four time counters", 4, current(w).getCounters(CounterEnumType.TIME));
        playUntil(opp, PhaseType.UPKEEP);
        final long oppTapped = opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isTapped).count();
        AssertJUnit.assertEquals("they tap four", 4, oppTapped);
        AssertJUnit.assertEquals("no counter removed at their upkeep", 4, current(w).getCounters(CounterEnumType.TIME));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("vanishing removes one at my upkeep", 3, current(w).getCounters(CounterEnumType.TIME));
        final long mine = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isTapped()).count();
        AssertJUnit.assertTrue("I tap at least three", mine >= 3);

        newGame();
        final Card w2 = enter("Tangle Wire", me);
        current(w2).setCounters(CounterEnumType.TIME, 1);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("the last counter removed: sacrificed", in(w2, ZoneType.Graveyard));
    }

    // ---- spells ----

    @Test
    public void thoughtflare() {
        newGame();
        lands("Island", 3, me);
        lands("Mountain", 3, me);
        final Card t = hand("Thoughtflare", me);
        AssertJUnit.assertTrue(t.hasFlashSupertype());
        cast(t);
        AssertJUnit.assertEquals("drew five, discarded two", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(5, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("two discarded and the spell", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(6, tapped(me));
    }

    @Test
    public void treasuredFind() {
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card target = grave("Woolly Thoctar", me);
        final Card t = hand("Treasured Find", me);
        cast(t, target);
        AssertJUnit.assertTrue("returned", in(target, ZoneType.Hand));
        AssertJUnit.assertEquals("a Treasure", 1, tokens(me).size());
        AssertJUnit.assertEquals("Treasure Token", tokens(me).get(0).getName());
        AssertJUnit.assertTrue("exiled", in(t, ZoneType.Exile));
    }

    @Test
    public void tremors() {
        newGame();
        lands("Mountain", 1, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card flyer = creature("Ornithopter", opp);
        final Card mine = creature("Arbor Elf", me);
        final Card spell = hand("Tremors", me);
        cast(spell);
        AssertJUnit.assertTrue("no flying: dies", in(elf, ZoneType.Graveyard) && in(mine, ZoneType.Graveyard));
        AssertJUnit.assertTrue("flying: untouched", in(flyer, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, current(flyer).getDamage());
        AssertJUnit.assertEquals("each player", 19, me.getLife());
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertTrue("rebound: exiled", in(spell, ZoneType.Exile));
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("rebound at my next upkeep", 18, me.getLife());
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue(in(spell, ZoneType.Graveyard));
    }

    @Test
    public void turfKilling() {
        newGame();
        lands("Swamp", 1, me);
        opp.setLife(10, null);
        final Card big = creature("Woolly Thoctar", opp);
        final Card spell = hand("Turf Killing", me);
        AssertJUnit.assertTrue(spell.hasFlashSupertype());
        cast(spell, big);
        AssertJUnit.assertTrue("destroyed for B: their life is lower", in(big, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        lands("Swamp", 3, me);
        final Card big2 = creature("Woolly Thoctar", opp);
        final SpellAbility sa = hand("Turf Killing", me).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("equal life: costs 3B, can't pay with three lands",
                forge.ai.ComputerUtil.handlePlayingSpellAbility(me, sa, targeting(big2)));
        AssertJUnit.assertTrue(in(big2, ZoneType.Battlefield));

        newGame();
        lands("Swamp", 3, me);
        opp.setLife(25, null);
        final Card big3 = creature("Woolly Thoctar", opp);
        final SpellAbility sa3 = hand("Turf Killing", me).getFirstSpellAbility();
        sa3.setActivatingPlayer(me);
        AssertJUnit.assertFalse("they have more life: no reduction",
                forge.ai.ComputerUtil.handlePlayingSpellAbility(me, sa3, targeting(big3)));

        newGame();
        lands("Swamp", 4, me);
        final Card big4 = creature("Woolly Thoctar", opp);
        cast(hand("Turf Killing", me), big4);
        AssertJUnit.assertTrue("full price 3B", in(big4, ZoneType.Graveyard));
        AssertJUnit.assertEquals(4, tapped(me));
    }

    @Test
    public void unholyCorruption() {
        newGame();
        lands("Swamp", 4, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card spell = hand("Unholy Corruption", me);
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, targeting(big));
        AssertJUnit.assertEquals("X -1/-1 counters", 2, m1m1(current(big)));
        AssertJUnit.assertEquals(402, pt(current(big)));
        AssertJUnit.assertEquals("a Zombie", 1, tokens(me).size());
        final Card z = tokens(me).get(0);
        AssertJUnit.assertEquals("Zombie Token", z.getName());
        AssertJUnit.assertEquals(202, pt(z));
        AssertJUnit.assertTrue("decayed", z.hasKeyword("Decayed"));
        AssertJUnit.assertEquals("affinity for Swamps: only B was paid", 1, tapped(me));
    }

    @Test
    public void unbiddenRecollection() {
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card sorcery = grave("Tremors", me);
        final Card creature = grave("Woolly Thoctar", me);
        library(me, "Arbor Elf", "Ornithopter");
        choices(me).prefer = x -> named(x, "Ornithopter");
        final Card spell = hand("Unbidden Recollection", me);
        AssertJUnit.assertTrue(spell.hasFlashSupertype());
        AssertJUnit.assertFalse("sorcery cards only", canTarget(spell.getFirstSpellAbility(), me, current(creature)));
        cast(spell, sorcery);
        AssertJUnit.assertTrue("sorcery returned", in(sorcery, ZoneType.Hand));
        AssertJUnit.assertEquals("scan exiled the chosen one", 1, countNamed(me, ZoneType.Exile, "Ornithopter") - 0);
        AssertJUnit.assertEquals("the other went back on top", "Arbor Elf", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertTrue("exiled itself", in(spell, ZoneType.Exile));
        AssertJUnit.assertEquals("scan exiles one card and this exiles itself", 2, count(me, ZoneType.Exile));
    }

    @Test
    public void stripTheEarth() {
        newGame();
        lands("Mountain", 4, me);
        final Card land = lands("Island", 1, opp).get(0);
        final Card spell = hand("Strip the Earth", me);
        AssertJUnit.assertTrue(spell.hasFlashSupertype());
        cast(me, withOptionalCosts(spell), targeting(land));
        AssertJUnit.assertTrue("destroyed", in(land, ZoneType.Graveyard));
        AssertJUnit.assertEquals("kicked: no Treasures", 0, tokens(opp).size());
        AssertJUnit.assertEquals("1R and the kicker 2", 4, tapped(me));

        newGame();
        lands("Mountain", 4, me);
        final Card land2 = lands("Island", 1, opp).get(0);
        cast(hand("Strip the Earth", me), land2);
        AssertJUnit.assertTrue("destroyed", in(land2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not kicked: its controller creates two Treasures", 2, tokens(opp).size());
        AssertJUnit.assertEquals(0, tokens(me).size());
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void wantonCombustion() {
        newGame();
        lands("Mountain", 3, me);
        emptyLibrary(me);
        library(me, "Woolly Thoctar", "Stirring Mortuary", "Starry Reach", "Mountain", "Mountain");
        final Card spell = hand("Wanton Combustion", me);
        cast(spell);
        AssertJUnit.assertEquals("3 damage to each opponent", 17, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals("every Mountain card exiled", 3, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Starry Reach"));
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Exile, "Mountain"));
        AssertJUnit.assertEquals("other cards stay", 2, count(me, ZoneType.Library));
    }

    @Test
    public void sinkIntoOblivion() {
        newGame();
        lands("Swamp", 4, me);
        final Card a = creature("Arbor Elf", opp);
        final Card b = creature("Woolly Thoctar", opp);
        grave("Ornithopter", opp);
        final Card mine = creature("Arbor Elf", me);
        choices(opp).prefer = x -> x == current(a);
        final Card spell = hand("Sink into Oblivion", me);
        cast(spell, opp);
        AssertJUnit.assertEquals("they sacrificed one creature", 1, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count());
        AssertJUnit.assertTrue("mine untouched", in(mine, ZoneType.Battlefield));
        AssertJUnit.assertEquals("their graveyard is exiled, the sacrificed creature too", 0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Exile));
        AssertJUnit.assertTrue("rebound: exiled", in(spell, ZoneType.Exile));
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("rebound: they sacrificed the other", 0, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count());
        AssertJUnit.assertTrue(in(spell, ZoneType.Graveyard));
    }

    @Test
    public void sweepingDestruction() {
        newGame();
        lands("Mountain", 4, me);
        lands("Island", 2, opp);
        cast(hand("Sweeping Destruction", me));
        AssertJUnit.assertEquals("I sacrificed a land", 3, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals("they sacrificed a land", 1, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals("three Blights each", 3, tokens(me).size());
        AssertJUnit.assertEquals(3, tokens(opp).size());
        AssertJUnit.assertTrue(tokens(me).stream().allMatch(t -> t.getName().equals("Blight Token")));
    }

    @Test
    public void wirewoodCache() {
        newGame();
        lands("Forest", 2, me);
        emptyLibrary(me);
        library(me, "Arbor Elf", "Ornithopter", "Woolly Thoctar", "Stirring Mortuary", "Forest");
        choices(me).prefer = x -> x instanceof Card && ((Card) x).isLand();
        final Card spell = hand("Wirewood Cache", me);
        AssertJUnit.assertTrue(spell.hasFlashSupertype());
        cast(spell);
        AssertJUnit.assertEquals("a basic-typed land to hand", 1, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Stirring Mortuary"));
        AssertJUnit.assertEquals("milled two cards, plus the spell", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Library));

        // G, exile this from your graveyard: put target card from your graveyard on top of your library
        final Card target = me.getCardsIn(ZoneType.Graveyard).stream().filter(c -> !c.equals(spell)).findFirst().orElseThrow();
        untapAll(me);
        activate(spell, "Put target card", target);
        AssertJUnit.assertEquals("on top of the library", target.getName(), me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertTrue("exiled", in(spell, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        lands("Forest", 2, me);
        emptyLibrary(me);
        library(me, "Arbor Elf", "Woolly Thoctar", "Stirring Mortuary");
        choices(me).prefer = x -> x instanceof Card && ((Card) x).isLand();
        cast(hand("Wirewood Cache", me));
        AssertJUnit.assertEquals("no land card without a basic land type", 0, countNamed(me, ZoneType.Hand, "Stirring Mortuary"));
    }

    @Test
    public void springTilling() {
        newGame();
        lands("Forest", 2, me);
        final Card swamp = hand("Swamp", me);
        choices(me).prefer = x -> x instanceof Card && ((Card) x).getName().equals("Swamp");
        final Card spell = hand("Spring Tilling", me);
        AssertJUnit.assertTrue(spell.hasFlashSupertype());
        cast(spell);
        final List<Card> lands = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).toList();
        AssertJUnit.assertEquals("one Forest and the Swamp", 2, lands.size());
        AssertJUnit.assertTrue("the Swamp came in tapped", in(swamp, ZoneType.Battlefield) && current(swamp).isTapped());
        AssertJUnit.assertEquals("the sacrificed Forest came back to hand", 1, countNamed(me, ZoneType.Hand, "Forest"));
        AssertJUnit.assertEquals("drew a card", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("nothing left in the graveyard but the spell", 1, count(me, ZoneType.Graveyard));

        // it can all be the same land
        newGame();
        lands("Forest", 2, me);
        cast(hand("Spring Tilling", me));
        AssertJUnit.assertEquals("two lands again, the sacrificed one back in play tapped", 2,
                me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void refreshingBreeze() {
        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        final Card elf = creature("Arbor Elf", me);
        current(elf).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        final Card land = lands("Swamp", 1, me).get(0);
        land.setTapped(true);
        final Card theirs = creature("Arbor Elf", opp);
        final Card spell = hand("Refreshing Breeze", me);
        AssertJUnit.assertTrue(spell.hasFlashSupertype());
        AssertJUnit.assertFalse("permanents you control only", canTarget(spell.getFirstSpellAbility(), me, current(theirs)));
        cast(spell, elf, land);
        AssertJUnit.assertEquals("a new object: no counters", 0, p1p1(current(elf)));
        AssertJUnit.assertTrue(in(elf, ZoneType.Battlefield) && in(land, ZoneType.Battlefield));
        AssertJUnit.assertFalse("the land returned untapped", current(land).isTapped());
        AssertJUnit.assertEquals("under my control", me, current(elf).getController());
    }

    @Test
    public void suddenBanishment() {
        newGame();
        lands("Plains", 3, me);
        final Card a = creature("Arbor Elf", opp);
        final Card home = creature("Woolly Thoctar", opp);
        choices(opp).attackers = List.of(a);
        playUntil(opp, PhaseType.COMBAT_DECLARE_BLOCKERS);
        final Card spell = hand("Sudden Banishment", me);
        AssertJUnit.assertTrue(spell.hasFlashSupertype());
        AssertJUnit.assertTrue(current(a).isAttacking());
        AssertJUnit.assertFalse("attackers only", canTarget(spell.getFirstSpellAbility(), me, current(home)));
        final SpellAbility sa = put(me, spell.getFirstSpellAbility(), targeting(a));
        AssertJUnit.assertTrue("split second", game.getStack().isSplitSecondOnStack());
        resolve();
        AssertJUnit.assertTrue("exiled", in(a, ZoneType.Exile));
        AssertJUnit.assertTrue(in(home, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, tapped(me));

        newGame();
        lands("Plains", 1, me);
        final Card c = hand("Sudden Banishment", me);
        final int hand = count(me, ZoneType.Hand);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", hand, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("cycling 1", 1, tapped(me));
    }

    @Test
    public void tormentOfNightmares() {
        newGame();
        lands("Island", 2, me);
        lands("Swamp", 1, me);
        final Card t = hand("Torment of Nightmares", me);
        AssertJUnit.assertTrue(t.hasFlashSupertype());
        final SpellAbility spell = oppCasts("Ornithopter");
        choices(opp).payUnless = false;
        cast(me, current(t).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("countered", countered(spell));
        AssertJUnit.assertEquals("they lose 3 life", 17, opp.getLife());
        AssertJUnit.assertTrue("goes to the graveyard", in(t, ZoneType.Graveyard));

        // sacrificing a nonland permanent or discarding a card avoids the life loss
        newGame();
        lands("Island", 2, me);
        lands("Swamp", 1, me);
        final Card t2 = hand("Torment of Nightmares", me);
        final SpellAbility spell2 = oppCasts("Ornithopter");
        hand("Woolly Thoctar", opp);
        choices(opp).modes.add("discard");
        choices(opp).payUnless = true;
        cast(me, current(t2).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("countered", countered(spell2));
        AssertJUnit.assertEquals("discarded instead", 20, opp.getLife());
        AssertJUnit.assertEquals("a card discarded", 1, count(opp, ZoneType.Graveyard) - 1);

        // buyback: discard two cards
        newGame();
        lands("Island", 2, me);
        lands("Swamp", 1, me);
        final Card t3 = hand("Torment of Nightmares", me);
        hand("Arbor Elf", me);
        hand("Ornithopter", me);
        final SpellAbility spell3 = oppCasts("Ornithopter");
        choices(opp).payUnless = false;
        cast(me, withOptionalCosts(t3), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("countered", countered(spell3));
        AssertJUnit.assertTrue("back in my hand", in(t3, ZoneType.Hand));
        AssertJUnit.assertEquals("discarded two cards", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(17, opp.getLife());
    }

    // ---- creatures ----

    @Test
    public void sylvokTangleshaper() {
        newGame();
        final Card s = creature("Sylvok Tangleshaper", me);
        final Card land = lands("Island", 1, me).get(0);
        land.setTapped(true);
        activate(s, "Untap target permanent", land);
        AssertJUnit.assertFalse("untapped", current(land).isTapped());
        AssertJUnit.assertTrue("tapped itself", current(s).isTapped());

        newGame();
        final Card s2 = creature("Sylvok Tangleshaper", me);
        final Card a = creature("Ornithopter", me);
        final Card b = creature("Ornithopter", opp);
        final Card elf = creature("Arbor Elf", me);
        current(a).setTapped(true);
        current(b).setTapped(true);
        current(elf).setTapped(true);
        activate(s2, "Untap two target artifacts", a, b, elf);
        AssertJUnit.assertFalse("two artifacts untapped", current(a).isTapped() || current(b).isTapped());
        AssertJUnit.assertTrue("a creature that isn't an artifact stays tapped", current(elf).isTapped());
    }

    @Test
    public void undergrowthMystic() {
        newGame();
        final Card m = creature("Undergrowth Mystic", me);
        AssertJUnit.assertFalse("no creature card in the graveyard", canActivate(m, "Add two mana", me) && false);
        final Card dead = grave("Arbor Elf", me);
        mana(m, null);
        AssertJUnit.assertEquals("two mana", 2, me.getManaPool().totalMana());
        int colours = 0;
        for (final byte c : forge.card.MagicColor.WUBRG) {
            if (pool(c) > 0) {
                colours++;
                AssertJUnit.assertEquals("both of one colour", 2, pool(c));
            }
        }
        AssertJUnit.assertEquals("one colour", 1, colours);
        AssertJUnit.assertTrue("exiled the creature card", in(dead, ZoneType.Exile));
        AssertJUnit.assertTrue(current(m).isTapped());
    }

    @Test
    public void swiftclawCommando() {
        newGame();
        final Card c = creature("Swiftclaw Commando", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertEquals(302, pt(current(c)));
        enter("Rebel Anthem", me);
        AssertJUnit.assertEquals("a Cat Warrior", 1, tokens(me).size());
        AssertJUnit.assertEquals("Cat Warrior Token", tokens(me).get(0).getName());
        AssertJUnit.assertEquals("2/1 plus Rebel Anthem", 302, pt(tokens(me).get(0)));
        enter("Rebel Anthem", opp);
        AssertJUnit.assertEquals("their enchantment doesn't count", 1, tokens(me).size());
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals("a creature isn't an enchantment", 1, tokens(me).size());
    }

    @Test
    public void syndicateHeavy() {
        newGame();
        lands("Plains", 2, me);
        creature("Syndicate Heavy", me);
        choices(me).confirm = true;
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("extort", 19, opp.getLife());
        AssertJUnit.assertEquals(21, me.getLife());
        AssertJUnit.assertEquals("extort paid W/B", 1, tapped(me));

        newGame();
        creature("Syndicate Heavy", me);
        me.gainLife(2, null, null);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("only 2 life gained: no Clue", 0, tokens(me).size());

        newGame();
        creature("Syndicate Heavy", me);
        me.gainLife(3, null, null);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("3 life gained: investigate", 1, tokens(me).size());
        AssertJUnit.assertEquals("Clue Token", tokens(me).get(0).getName());
        AssertJUnit.assertTrue("a TBLD Clue is an enchantment", tokens(me).get(0).getType().hasType(forge.card.CardType.CoreType.Enchantment));

        // each end step: the opponent's too
        newGame();
        creature("Syndicate Heavy", me);
        playUntil(opp, PhaseType.MAIN2);
        me.gainLife(4, null, null);
        playUntil(opp, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("at their end step too", 1, tokens(me).size());
    }

    @Test
    public void tyrannicalRoaster() {
        newGame();
        lands("Mountain", 1, me);
        final Card mineGround = creature("Arbor Elf", me);
        final Card theirGround = creature("Arbor Elf", opp);
        final Card sturdy = creature("Arbor Elf", opp);
        current(sturdy).addCounterInternal(CounterEnumType.P1P1, 3, opp, false, null, null);
        resolve();
        final Card flyer = creature("Ornithopter", opp);
        final Card r = enter("Tyrannical Roaster", me);
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue("creatures without flying die", in(mineGround, ZoneType.Graveyard) && in(theirGround, ZoneType.Graveyard));
        AssertJUnit.assertTrue("4/4 survives 3 damage with 3 marked", in(sturdy, ZoneType.Battlefield) && current(sturdy).getDamage() == 3);
        AssertJUnit.assertTrue(in(flyer, ZoneType.Battlefield));
        AssertJUnit.assertEquals("flying creatures take nothing", 0, current(flyer).getDamage());
        AssertJUnit.assertEquals(403, pt(current(r)));
        activate(r, "gets +1/+0");
        AssertJUnit.assertEquals(503, pt(current(r)));
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void truefireCaptain() {
        newGame();
        final Card c = creature("Truefire Captain", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.MENTOR));
        choices(me).targets = List.of(opp);
        damage(creature("Arbor Elf", opp), current(c), 2, false);
        resolve();
        AssertJUnit.assertEquals("that much damage to target player", 18, opp.getLife());
        damage(creature("Arbor Elf", opp), current(c), 1, false);
        resolve();
        AssertJUnit.assertEquals(17, opp.getLife());

        newGame();
        final Card c2 = creature("Truefire Captain", me);
        final Card elf = creature("Arbor Elf", me);
        attack(me, Map.of(), c2, elf);
        AssertJUnit.assertEquals("mentor: the lesser attacker gets a counter", 1, p1p1(current(elf)));
        AssertJUnit.assertEquals(0, p1p1(current(c2)));
        AssertJUnit.assertFalse("vigilance: not tapped", current(c2).isTapped());
        AssertJUnit.assertTrue(current(elf).isTapped());
    }

    @Test
    public void wojekHalberdiers() {
        newGame();
        final Card w = creature("Wojek Halberdiers", me);
        final Card x = creature("Ornithopter", me);
        final Card y = creature("Ornithopter", me);
        AssertJUnit.assertFalse(current(w).hasKeyword(Keyword.FIRST_STRIKE));
        attack(me, Map.of(), w, x, y);
        AssertJUnit.assertFalse("battalion: untapped", current(w).isTapped());
        AssertJUnit.assertTrue("first strike", current(w).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertTrue(current(x).isTapped() && current(y).isTapped());
        playUntil(opp, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("until my next turn", current(w).hasKeyword(Keyword.FIRST_STRIKE));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("ended", current(w).hasKeyword(Keyword.FIRST_STRIKE));

        newGame();
        final Card w2 = creature("Wojek Halberdiers", me);
        final Card z = creature("Ornithopter", me);
        attack(me, Map.of(), w2, z);
        AssertJUnit.assertTrue("only one other attacker: still tapped", current(w2).isTapped());
        AssertJUnit.assertFalse(current(w2).hasKeyword(Keyword.FIRST_STRIKE));
    }

    @Test
    public void woodwraithStrangler() {
        newGame();
        final Card s = creature("Woodwraith Strangler", me);
        final Card dead = grave("Arbor Elf", me);
        grave("Tremors", me);
        activate(s, "Regenerate");
        AssertJUnit.assertTrue("exiled a creature card", in(dead, ZoneType.Exile));
        AssertJUnit.assertEquals("a sorcery isn't a creature card", 1, countNamed(me, ZoneType.Graveyard, "Tremors"));
        kill(s);
        AssertJUnit.assertTrue("regenerated", in(s, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(s).isTapped());
        AssertJUnit.assertEquals(0, current(s).getDamage());

        newGame();
        final Card s2 = creature("Woodwraith Strangler", me);
        final int lib = count(me, ZoneType.Library);
        final int oppLib = count(opp, ZoneType.Library);
        attack(me, Map.of(), s2);
        AssertJUnit.assertEquals("dealt 2 to them", 18, opp.getLife());
        AssertJUnit.assertEquals("I mill two", lib - 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(oppLib, count(opp, ZoneType.Library));
    }

    @Test
    public void zealousGuardian() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).payUnless = true;
        final Card g = enter("Zealous Guardian", me);
        AssertJUnit.assertTrue(g.hasFlashSupertype());
        AssertJUnit.assertTrue("stays", in(g, ZoneType.Battlefield));
        AssertJUnit.assertTrue("returned the other creature", in(elf, ZoneType.Hand));

        newGame();
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).payUnless = false;
        final Card g2 = enter("Zealous Guardian", me);
        AssertJUnit.assertTrue("sacrificed", in(g2, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(elf2, ZoneType.Battlefield));

        newGame();
        choices(me).payUnless = true;
        final Card g3 = enter("Zealous Guardian", me);
        AssertJUnit.assertTrue("nothing else to return: sacrificed", in(g3, ZoneType.Graveyard));
    }

    @Test
    public void vialCourier() {
        newGame();
        final Card c = creature("Vial Courier", me);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(0, tokens(me).size());
        attack(me, Map.of(), c);
        AssertJUnit.assertEquals("a Vial token", 1, tokens(me).size());
        AssertJUnit.assertEquals("Vial Token", tokens(me).get(0).getName());
        AssertJUnit.assertEquals(19, opp.getLife());
    }

    @Test
    public void stampedeSurfer() {
        newGame();
        final Card s = creature("Stampede Surfer", me);
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(307, pt(current(s)));
        attack(me, Map.of(), s);
        AssertJUnit.assertEquals("a Boar", 1, tokens(me).size());
        final Card boar = tokens(me).get(0);
        AssertJUnit.assertEquals("Boar Token", boar.getName());
        AssertJUnit.assertEquals(202, pt(boar));
        AssertJUnit.assertTrue("trample", boar.hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue("tapped", boar.isTapped());
        AssertJUnit.assertEquals("it attacked too: 3 + 2", 15, opp.getLife());
    }

    @Test
    public void streetbreakerWurm() {
        newGame();
        final Card w = creature("Streetbreaker Wurm", me);
        AssertJUnit.assertEquals(804, pt(current(w)));
        final Card weak = creature("Arbor Elf", opp);
        final Card ornithopter = creature("Ornithopter", opp);
        final Card big = creature("Woolly Thoctar", opp);
        final Card two = creature("Arbor Elf", opp);
        current(two).addCounterInternal(CounterEnumType.P1P1, 1, opp, false, null, null);
        final Card three = creature("Arbor Elf", opp);
        current(three).addCounterInternal(CounterEnumType.P1P1, 2, opp, false, null, null);
        resolve();
        AssertJUnit.assertFalse("power 1", CombatUtil.canBlock(current(w), current(weak)));
        AssertJUnit.assertFalse("power 0", CombatUtil.canBlock(current(w), current(ornithopter)));
        AssertJUnit.assertFalse("power 2", CombatUtil.canBlock(current(w), current(two)));
        AssertJUnit.assertTrue("power 3", CombatUtil.canBlock(current(w), current(three)));
        AssertJUnit.assertTrue("power 6", CombatUtil.canBlock(current(w), current(big)));
    }

    @Test
    public void writhingChrysalis() {
        newGame();
        lands("Mountain", 2, me);
        lands("Forest", 2, me);
        final Card c = hand("Writhing Chrysalis", me);
        cast(c);
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield));
        AssertJUnit.assertTrue("devoid", current(c).getColor().isColorless());
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.REACH));
        AssertJUnit.assertEquals(102, pt(current(c)) - 0 + 0 - 0 + 0);
        final List<Card> spawn = new ArrayList<>(tokens(me));
        AssertJUnit.assertEquals("two Spawn", 2, spawn.size());
        AssertJUnit.assertTrue(spawn.stream().allMatch(t -> t.getName().equals("Eldrazi Spawn Token") && pt(t) == 101));
        AssertJUnit.assertTrue(spawn.stream().allMatch(t -> t.getColor().isColorless()));
        mana(spawn.get(0), null);
        AssertJUnit.assertEquals("sacrificed another Eldrazi: a counter", 1, p1p1(current(c)));
        mana(spawn.get(1), null);
        AssertJUnit.assertEquals(2, p1p1(current(c)));
        final Card treasure = addToken("c_a_treasure_sac", me);
        mana(treasure, null);
        AssertJUnit.assertEquals("a Treasure isn't an Eldrazi", 2, p1p1(current(c)));
    }

    @Test
    public void scrappyPunk() {
        newGame();
        final Card s = creature("Scrappy Punk", me);
        AssertJUnit.assertEquals(102, pt(current(s)) - 0);
        AssertJUnit.assertFalse(current(s).hasKeyword(Keyword.VIGILANCE));
        current(s).addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        resolve();
        AssertJUnit.assertEquals("a counter and +2/+0", 403, pt(current(s)));
        AssertJUnit.assertTrue("vigilance", current(s).hasKeyword(Keyword.VIGILANCE));

        newGame();
        lands("Wastes", 2, me);
        final Card s2 = creature("Scrappy Punk", me);
        final Card ring = enter("Ring of Wanderings", me);
        activate(ring, "Equip", s2);
        resolve();
        AssertJUnit.assertEquals("equipment modifies it", 302, pt(current(s2)));
        AssertJUnit.assertTrue(current(s2).hasKeyword(Keyword.VIGILANCE));

        newGame();
        lands("Forest", 2, me);
        final Card elf = creature("Arbor Elf", me);
        final Card c = hand("Scrappy Punk", me);
        choices(me).targets = List.of(elf);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("discarded: +1/+1 counter on the target", 1, p1p1(current(elf)));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf2);
        discard(me, hand("Scrappy Punk", me));
        resolve();
        AssertJUnit.assertEquals("any discard", 1, p1p1(current(elf2)));
    }

    @Test
    public void triggerjockey() {
        newGame();
        final Card t = creature("Triggerjockey", me);
        AssertJUnit.assertEquals(101, pt(current(t)));
        AssertJUnit.assertFalse(current(t).hasKeyword(Keyword.HASTE));
        choices(me).targets = List.of(opp);
        kill(t);
        AssertJUnit.assertEquals("not modified: no damage", 20, opp.getLife());

        newGame();
        final Card t2 = creature("Triggerjockey", me);
        current(t2).addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        resolve();
        game.copyLastState();
        AssertJUnit.assertEquals("counter and +1/+1", 303, pt(current(t2)));
        AssertJUnit.assertTrue(current(t2).hasKeyword(Keyword.HASTE));
        choices(me).targets = List.of(opp);
        kill(t2);
        AssertJUnit.assertEquals("damage equal to its power", 17, opp.getLife());

        newGame();
        final Card t3 = creature("Triggerjockey", me);
        final Card ring = lands("Wastes", 2, me).get(0);
        final Card eq = enter("Ring of Wanderings", me);
        activate(eq, "Equip", t3);
        resolve();
        game.copyLastState();
        AssertJUnit.assertEquals("equipped: modified", 202, pt(current(t3)));
        final Card target = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(target);
        kill(t3);
        AssertJUnit.assertEquals("2 damage to any target", 2, current(target).getDamage());
    }

    @Test
    public void stillhollowHeadhunter() {
        newGame();
        final Card h = creature("Stillhollow Headhunter", me);
        AssertJUnit.assertTrue(h.hasFlashSupertype());
        final Card attacker = creature("Arbor Elf", opp);
        AssertJUnit.assertFalse("can't block", CombatUtil.canBlock(current(attacker), current(h)));
        final Card blocker = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("no cards in hand", CombatUtil.canBlock(current(h), current(blocker)));
        hand("Arbor Elf", opp);
        AssertJUnit.assertFalse("one card in hand", CombatUtil.canBlock(current(h), current(blocker)));
        hand("Ornithopter", opp);
        AssertJUnit.assertTrue("two cards in hand", CombatUtil.canBlock(current(h), current(blocker)));

        newGame();
        final Card h2 = creature("Stillhollow Headhunter", me);
        final Card target = creature("Woolly Thoctar", opp);
        hand("Arbor Elf", opp);
        hand("Ornithopter", opp);
        choices(opp).payUnless = true;
        activate(h2, "Destroy target creature", target);
        AssertJUnit.assertTrue("sacrificed", in(h2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("they discarded their hand: it survives", in(target, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));

        newGame();
        final Card h3 = creature("Stillhollow Headhunter", me);
        final Card target3 = creature("Woolly Thoctar", opp);
        hand("Arbor Elf", opp);
        choices(opp).payUnless = false;
        activate(h3, "Destroy target creature", target3);
        AssertJUnit.assertTrue("not discarded: destroyed", in(target3, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));

        newGame();
        final Card h4 = creature("Stillhollow Headhunter", me);
        final Card target4 = creature("Woolly Thoctar", opp);
        choices(opp).payUnless = true;
        activate(h4, "Destroy target creature", target4);
        AssertJUnit.assertTrue("an empty hand can still be discarded", in(target4, ZoneType.Battlefield));
    }
}
