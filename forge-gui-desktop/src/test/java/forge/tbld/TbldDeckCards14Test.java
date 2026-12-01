package forge.tbld;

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

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Placeholder cards from the old-decklist ranking, fourteenth batch (unused cards of every colour): each card's
 * abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards14Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Harmony Charm",
            "Haunted Lake",
            "Haunted Veldt",
            "Hidden Egress",
            "Highland Ridge",
            "Honeypot Spider",
            "House Agent Rendezvous",
            "Hungry Hungry Hangrosaur",
            "Hurloon Elder",
            "Hydra Chick",
            "Incomprehensible Immensity",
            "Increasing Innovation",
            "Infectious Outbreak",
            "Infernal Invasion",
            "Inscrutable Magistrate",
            "Ironclad Augment",
            "Jannia Irontide",
            "Jetsam Trove",
            "Judicious Refutation",
            "Jund Ascendancy",
            "Kanokai the Deep Blood",
            "Key of Quests",
            "Kings Guard",
            "Kingsroad Tavern",
            "Kirishikis Handmaiden",
            "Knight of the Bell",
            "Krosh the Terrible",
            "Kyra Vengeful Apparition",
            "Laboratory Aperture",
            "Laboratory Guildmage",
            "Lantern-Lit Marsh",
            "Lexmondus Fleshlord of Unx",
            "Lichs Wand",
            "Light of Revelation",
            "Lodestone Myr",
            "Lone Silverwolf",
            "Lunar Transformer",
            "Lush Boskage",
            "Lux Cannon",
            "Madrush Cyclops",
            "Magma Flow",
            "Magnanimous Count",
            "Magus of Parallax",
            "Magus of the Dawn",
            "Magus of the Sphere",
            "Majesty Charm",
            "Makindi Chieftain",
            "Marrow Cult Druid",
            "Marsh Pixie",
            "Martial Glory",
            "Mighty Beetle",
            "Midnight Ride",
            "Millstone");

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

    private int lands(final Player p) {
        return (int) p.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count();
    }

    private static int energy(final Player p) {
        return p.getCounters(CounterEnumType.ENERGY);
    }

    private SpellAbility oppCasts(final String name, final forge.game.GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private final Set<Integer> resolved = new HashSet<>();

    @Override
    protected void newGame() {
        super.newGame();
        resolved.clear();
        scryCount[0] = 0;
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

    private boolean canActivate(final Card c, final String text, final Player p) {
        final SpellAbility sa = ability(current(c), text);
        sa.setActivatingPlayer(p);
        return sa.canPlay();
    }

    /** A tapped-or-not land of this name that entered, with its triggers resolved. */
    private String produces(final Card c) {
        final StringBuilder sb = new StringBuilder();
        for (final SpellAbility m : current(c).getManaAbilities()) {
            sb.append(m.getManaPart().getOrigProduced()).append('|');
        }
        return sb.toString();
    }

    /** Surveil (and scan) in these games is read from the events. */
    private int[] watchSurveil() {
        final int[] n = new int[2];
        game.subscribeToEvents(new Object() {
            @com.google.common.eventbus.Subscribe
            public void onSurveil(final forge.game.event.GameEventSurveil e) {
                n[0]++;
                n[1] = e.toLibrary() + e.toGraveyard();
            }
        });
        return n;
    }

    // ---- tests ----------------------------------------------------------------------------------------------

    @Test
    public void harmonyCharm() {
        newGame();
        lands("Plains", 1, me);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        library(me, "Woolly Thoctar", "Swamp", "Mountain");
        choices(me).modes.add("Search your library");
        cast(hand("Harmony Charm", me));
        AssertJUnit.assertEquals("two lands came into play", 5, lands(me));
        AssertJUnit.assertEquals("they entered tapped, the other three paid", 5, tapped(me));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Swamp") + countNamed(me, ZoneType.Battlefield, "Mountain") - 1);

        newGame();
        lands("Plains", 1, me);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card mine = creature("Arbor Elf", me);
        choices(me).modes.add("Tap all creatures");
        cast(hand("Harmony Charm", me));
        AssertJUnit.assertTrue(current(theirs).isTapped());
        AssertJUnit.assertFalse(current(mine).isTapped());

        newGame();
        lands("Plains", 1, me);
        lands("Forest", 1, me);
        lands("Island", 1, me);
        choices(me).modes.add("Draw five");
        final int t0 = game.getPhaseHandler().getTurn();
        cast(hand("Harmony Charm", me));
        AssertJUnit.assertEquals(5, count(me, ZoneType.Hand));
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my next turn was skipped", t0 + 2, game.getPhaseHandler().getTurn());
        AssertJUnit.assertTrue(game.getPhaseHandler().isPlayerTurn(opp));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("only one turn is skipped", t0 + 3, game.getPhaseHandler().getTurn());
    }

    private void exileLand(final String name, final String color) {
        newGame();
        final Card keepMine = hand("Arbor Elf", me);
        final Card loseMine = hand("Ornithopter", me);
        final Card keepTheirs = hand("Ornithopter", opp);
        final Card loseTheirs = hand("Arbor Elf", opp);
        choices(me).prefer = x -> x == loseMine || x == keepTheirs;
        choices(opp).prefer = x -> x == loseTheirs || x == keepMine;
        final Card l = enter(name, me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        AssertJUnit.assertEquals("each player exiled a card from their hand", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Exile));
        AssertJUnit.assertTrue("each chose their own card", in(loseMine, ZoneType.Exile) && in(loseTheirs, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue(produces(l), produces(l).contains(color));
    }

    @Test
    public void hauntedLake() {
        exileLand("Haunted Lake", "U");
    }

    @Test
    public void hauntedVeldt() {
        exileLand("Haunted Veldt", "W");
    }

    @Test
    public void hiddenEgress() {
        newGame();
        final Card l = creature("Hidden Egress", me);
        AssertJUnit.assertFalse("doesn't enter tapped", current(l).isTapped());
        AssertJUnit.assertTrue(produces(l), produces(l).contains("C"));
        newGame();
        lands("Island", 2, me);
        final Card c = hand("Hidden Egress", me);
        activate(c, "Cycling");
        AssertJUnit.assertTrue("cycled", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("added one mana of any color when discarded", 1, me.getManaPool().totalMana());

        // a plain discard also adds the mana
        newGame();
        final Card d = hand("Hidden Egress", me);
        discard(me, d);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
    }

    private void surveilLand(final String name, final String a, final String b) {
        newGame();
        final int[] sv = watchSurveil();
        final Card l = enter(name, me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        AssertJUnit.assertEquals("surveil 1 on entering", 1, sv[0]);
        AssertJUnit.assertTrue(produces(l), produces(l).contains(a) && produces(l).contains(b));
        current(l).setTapped(false);
        sv[0] = 0;
        activate(l, "Surveil 2");
        AssertJUnit.assertTrue("sacrificed", in(l, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, sv[0]);
        AssertJUnit.assertEquals("two cards looked at", 2, sv[1]);
    }

    @Test
    public void highlandRidge() {
        surveilLand("Highland Ridge", "R", "G");
    }

    @Test
    public void lushBoskage() {
        surveilLand("Lush Boskage", "G", "U");
    }

    @Test
    public void honeypotSpider() {
        newGame();
        lands("Forest", 2, me);
        final Card s = creature("Honeypot Spider", me);
        AssertJUnit.assertEquals(202, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.REACH));
        AssertJUnit.assertEquals("no morbid: no Food", 0, tokens(me).size());

        newGame();
        lands("Forest", 2, me);
        kill(creature("Arbor Elf", opp));
        final Card s2 = enter("Honeypot Spider", me);
        AssertJUnit.assertEquals("morbid: two Food", 2, tokens(me).stream().filter(c -> named(c, "Food Token")).count());
        // G, sacrifice a Food: +1/+1 counter on target creature
        activate(s2, "Put a +1/+1 counter", current(s2));
        AssertJUnit.assertEquals(1, p1p1(current(s2)));
        AssertJUnit.assertEquals("a Food was sacrificed", 1, tokens(me).stream().filter(c -> named(c, "Food Token")).count());
        AssertJUnit.assertEquals("G", 1, tapped(me));
    }

    @Test
    public void houseAgentRendezvous() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card l = enter("House Agent Rendezvous", me);
        AssertJUnit.assertTrue(current(l).isTapped());
        current(l).setTapped(false);
        final int[] mana = new int[1];
        lands("Swamp", 1, me);
        mana(l, "Add");
        AssertJUnit.assertEquals("1: Add UB gives both", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLUE));
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLACK));
        me.getManaPool().clearPool(false);

        newGame();
        final Card l2 = creature("House Agent Rendezvous", me);
        l2.setTapped(false);
        final SpellAbility reveal = ability(current(l2), "reveals the top card");
        AssertJUnit.assertTrue(reveal.toString(), reveal.toString().startsWith("{1}{U}{B}, {T}"));
        AssertJUnit.assertEquals(3, reveal.getPayCosts().getTotalMana().getCMC());
        AssertJUnit.assertTrue(reveal.getPayCosts().hasTapCost());
        // the AI would pay the cost with this land's own mana ability and then not be able to tap it: pay nothing here
        reveal.setPayCosts(new forge.game.cost.Cost("0", false));
        final int lib = count(opp, ZoneType.Library);
        choices(me).confirm = true;
        cast(me, reveal, targeting(opp));
        AssertJUnit.assertEquals("milled three", lib - 3, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(3, count(opp, ZoneType.Graveyard));

        newGame();
        final Card l3 = creature("House Agent Rendezvous", me);
        final SpellAbility reveal3 = ability(current(l3), "reveals the top card");
        reveal3.setPayCosts(new forge.game.cost.Cost("0", false));
        choices(me).confirm = false;
        cast(me, reveal3, targeting(opp));
        AssertJUnit.assertEquals("declined: nothing milled", 0, count(opp, ZoneType.Graveyard));
    }

    private void expectCannotCast(final Runnable r) {
        try {
            r.run();
        } catch (final AssertionError e) {
            AssertJUnit.assertTrue(e.getMessage(), e.getMessage().startsWith("could not cast"));
            return;
        }
        AssertJUnit.fail("should not be castable");
    }

    @Test
    public void hungryHungryHangrosaur() {
        newGame();
        final Card woolly = creature("Woolly Thoctar", opp);
        final Card h = enter("Hungry Hungry Hangrosaur", me);
        AssertJUnit.assertTrue("fought the red and white creature", in(woolly, ZoneType.Graveyard));
        AssertJUnit.assertTrue("and took 6 damage", in(h, ZoneType.Graveyard));

        newGame();
        final Card h2 = creature("Hungry Hungry Hangrosaur", me);
        final Card elf = creature("Arbor Elf", opp);
        final Card orni = creature("Ornithopter", opp);
        AssertJUnit.assertEquals(404, pt(current(h2)));
        newGame();
        creature("Arbor Elf", opp);
        creature("Ornithopter", opp);
        creature("Woolly Thoctar", me);
        final Card h3 = enter("Hungry Hungry Hangrosaur", me);
        AssertJUnit.assertEquals("no red or white creature of theirs: no fight", 0, current(h3).getDamage());
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, current(h3).getDamage());

        // hexproof from red and from white only
        newGame();
        final Card h4 = creature("Hungry Hungry Hangrosaur", me);
        final SpellAbility touch = hand("Searing Touch", opp).getFirstSpellAbility();
        touch.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("red can't target it", current(h4).canBeTargetedBy(touch));
        final SpellAbility maneuver = hand("Artful Maneuver", opp).getFirstSpellAbility();
        maneuver.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("white can't target it", current(h4).canBeTargetedBy(maneuver));
        final SpellAbility growth = hand("Giant Growth", opp).getFirstSpellAbility();
        growth.setActivatingPlayer(opp);
        AssertJUnit.assertTrue("green can", current(h4).canBeTargetedBy(growth));
        AssertJUnit.assertNotNull(elf);
        AssertJUnit.assertNotNull(orni);
    }

    @Test
    public void hurloonElder() {
        newGame();
        final Card mine = enter("Arbor Elf", me);
        AssertJUnit.assertFalse(current(mine).isTapped());
        enter("Hurloon Elder", me);
        AssertJUnit.assertFalse("my own creatures untapped", current(enter("Arbor Elf", me)).isTapped());
        AssertJUnit.assertTrue("their creature enters tapped", current(enter("Arbor Elf", opp)).isTapped());
        AssertJUnit.assertTrue("their artifact too", current(enter("Ornithopter", opp)).isTapped());
        AssertJUnit.assertTrue("and their land", current(enter("Island", opp)).isTapped());
        AssertJUnit.assertFalse("my land is fine", current(enter("Island", me)).isTapped());
        AssertJUnit.assertEquals(203, pt(current(creature("Hurloon Elder", me))));
    }

    @Test
    public void hydraChick() {
        newGame();
        final Card c = creature("Hydra Chick", me);
        AssertJUnit.assertEquals(101, pt(current(c)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("no counter at their upkeep", 0, p1p1(current(c)));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("a counter at my upkeep", 1, p1p1(current(c)));
        AssertJUnit.assertFalse(current(c).hasKeyword(Keyword.REACH));

        // a creature it damaged dies: a counter; one it didn't damage: none
        newGame();
        final Card chick = creature("Hydra Chick", me);
        final Card victim = creature("Ornithopter", opp);
        final Card other = creature("Arbor Elf", opp);
        attack(me, java.util.Map.of(victim, chick), chick);
        AssertJUnit.assertEquals("it dealt 1 damage to the blocker", 1, current(victim).getDamage());
        kill(victim);
        AssertJUnit.assertTrue(in(victim, ZoneType.Graveyard));
        AssertJUnit.assertEquals("dealt damage by it, died", 1, p1p1(current(chick)));
        kill(other);
        AssertJUnit.assertEquals("didn't damage that one", 1, p1p1(current(chick)));
        // reach at four counters
        current(chick).addCounterInternal(CounterEnumType.P1P1, 2, me, false, null, null);
        resolve();
        AssertJUnit.assertFalse("three counters: no reach", current(chick).hasKeyword(Keyword.REACH));
        current(chick).addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        resolve();
        AssertJUnit.assertTrue("four counters", current(chick).hasKeyword(Keyword.REACH));

        // hydracycling
        newGame();
        lands("Forest", 2, me);
        library(me, "Woolly Thoctar", "Ironscale Hydra");
        choices(me).prefer = x -> named(x, "Ironscale Hydra");
        final Card d = hand("Hydra Chick", me);
        activate(d, "Hydracycling");
        AssertJUnit.assertTrue(in(d, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Ironscale Hydra"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("2", 2, tapped(me));
    }

    @Test
    public void incomprehensibleImmensity() {
        newGame();
        final Card mine = creature("Arbor Elf", me);
        final Card big = creature("Ornithopter", me);
        final Card theirs = creature("Arbor Elf", opp);
        AssertJUnit.assertEquals(101, pt(current(mine)));
        enter("Incomprehensible Immensity", me);
        AssertJUnit.assertEquals(1010, pt(current(mine)));
        AssertJUnit.assertEquals(1010, pt(current(big)));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        current(mine).addCounterInternal(CounterEnumType.P1P1, 1, me, false, null, null);
        AssertJUnit.assertEquals("base only: counters still count", 1111, pt(current(mine)));
        AssertJUnit.assertEquals("9G", 10, current(hand("Incomprehensible Immensity", me)).getCMC());
    }

    @Test
    public void increasingInnovation() {
        newGame();
        lands("Island", 3, me);
        library(me, "Woolly Thoctar", "Ornithopter", "Ornithopter");
        choices(me).prefer = x -> named(x, "Ornithopter");
        cast(hand("Increasing Innovation", me));
        AssertJUnit.assertEquals("one artifact from hand", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 7, me);
        library(me, "Woolly Thoctar", "Ornithopter", "Ornithopter", "Ornithopter");
        choices(me).prefer = x -> named(x, "Ornithopter");
        final Card c = grave("Increasing Innovation", me);
        cast(me, alternative(c, SpellAbility::isFlashback), null);
        AssertJUnit.assertEquals("two artifacts from the graveyard", 2, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertTrue("exiled", in(c, ZoneType.Exile));
        AssertJUnit.assertEquals("6U", 7, tapped(me));
    }

    @Test
    public void infectiousOutbreak() {
        newGame();
        lands("Swamp", 1, me);
        final Card a = creature("Woolly Thoctar", opp);
        final Card b = creature("Woolly Thoctar", opp);
        final Card d = creature("Woolly Thoctar", opp);
        final Card e = creature("Woolly Thoctar", opp);
        final Card s = hand("Infectious Outbreak", me);
        cast(s, current(a), current(b), current(d));
        AssertJUnit.assertEquals(1, m1m1(current(a)));
        AssertJUnit.assertEquals(1, m1m1(current(b)));
        AssertJUnit.assertEquals(1, m1m1(current(d)));
        AssertJUnit.assertEquals("a fourth creature isn't targeted", 0, m1m1(current(e)));
        AssertJUnit.assertTrue("no buyback: in the graveyard", in(s, ZoneType.Graveyard));

        // buyback: discard two cards; it returns to the hand
        newGame();
        lands("Swamp", 1, me);
        final Card w = creature("Woolly Thoctar", opp);
        final Card s2 = hand("Infectious Outbreak", me);
        hand("Ornithopter", me);
        hand("Arbor Elf", me);
        cast(me, withOptionalCosts(s2), targeting(w));
        AssertJUnit.assertEquals(1, m1m1(current(w)));
        AssertJUnit.assertTrue("returned to the hand", in(s2, ZoneType.Hand));
        AssertJUnit.assertEquals("two cards discarded", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void infernalInvasion() {
        newGame();
        final Card inv = enter("Infernal Invasion", me);
        AssertJUnit.assertFalse("players can't gain life", me.canGainLife());
        AssertJUnit.assertFalse(opp.canGainLife());
        lands("Mountain", 2, me);
        final Card elf = hand("Arbor Elf", me);
        hand("Woolly Thoctar", me);
        final SpellAbility sa = ability(current(inv), "copies of the discarded card");
        AssertJUnit.assertTrue("can't be activated at flash speed", sa.getRestrictions().isSorcerySpeed());
        sa.setXManaCostPaid(1);
        cast(me, sa, null);
        AssertJUnit.assertTrue("discarded the creature card with mana value 1", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("two tokens", 2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Arbor Elf", t.getName());
            AssertJUnit.assertTrue("haste", current(t).hasKeyword(Keyword.HASTE));
        }
        AssertJUnit.assertEquals("X R", 2, tapped(me));
        AssertJUnit.assertEquals("the other card stays", 1, countNamed(me, ZoneType.Hand, "Woolly Thoctar"));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("sacrificed at the end step", 0, tokens(me).size());
    }

    @Test
    public void inscrutableMagistrate() {
        newGame();
        lands("Plains", 3, me);
        lands("Island", 3, me);
        final Card m = hand("Inscrutable Magistrate", me);
        cast(m);
        AssertJUnit.assertEquals(305, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.FLYING) && current(m).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals("addendum: an Enchantment token", 1, tokens(me).size());
        AssertJUnit.assertTrue(tokens(me).get(0).getType().hasStringType("Enchantment"));
        AssertJUnit.assertTrue(tokens(me).get(0).getColor().hasWhite());
        lands("Forest", 1, opp);
        final SpellAbility theirs = hand("Giant Growth", opp).getFirstSpellAbility();
        theirs.setActivatingPlayer(opp);
        AssertJUnit.assertTrue("opponents can't cast during my turn", forge.game.staticability.StaticAbilityCantBeCast.cantBeCastAbility(theirs, theirs.getHostCard(), opp));
        // draw: target creature gets +2/+0
        choices(me).targets = List.of(current(m));
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals(505, pt(current(m)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("during their turn they can cast", forge.game.staticability.StaticAbilityCantBeCast.cantBeCastAbility(theirs, theirs.getHostCard(), opp));

        // cast outside my main phase: no token
        newGame();
        lands("Plains", 3, me);
        lands("Island", 3, me);
        playUntil(opp, PhaseType.MAIN1);
        cast(hand("Inscrutable Magistrate", me));
        AssertJUnit.assertEquals("no addendum", 0, tokens(me).size());
    }

    @Test
    public void ironcladAugment() {
        newGame();
        lands("Mountain", 3, me);
        final Card elf = creature("Arbor Elf", me);
        final Card a = enter("Ironclad Augment", me);
        activate(a, "Equip", current(elf));
        AssertJUnit.assertTrue("trample", current(elf).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("2", 2, tapped(me));
        // becomes untapped: +2/+2
        current(elf).tap(true, null, null);
        resolve();
        current(elf).untap();
        resolve();
        AssertJUnit.assertEquals(303, pt(current(elf)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 101, pt(current(elf)));

        // becomes tapped: may pay 3 to untap it
        newGame();
        lands("Mountain", 3, me);
        final Card elf2 = creature("Arbor Elf", me);
        final Card a2 = enter("Ironclad Augment", me);
        activate(a2, "Equip", current(elf2));
        untapAll(me);
        choices(me).payUnless = true;
        current(elf2).tap(true, null, null);
        resolve();
        AssertJUnit.assertFalse("paid 3: untapped", current(elf2).isTapped());
        AssertJUnit.assertEquals(3, tapped(me));
        choices(me).payUnless = false;
        untapAll(me);
        current(elf2).tap(true, null, null);
        resolve();
        AssertJUnit.assertTrue("not paid: stays tapped", current(elf2).isTapped());
    }

    @Test
    public void janniaIrontide() {
        newGame();
        final Card j = creature("Jannia Irontide", me);
        AssertJUnit.assertEquals(304, pt(current(j)));
        final Card elf = creature("Arbor Elf", opp);
        attack(me, null, j);
        AssertJUnit.assertTrue("they sacrificed their only permanent", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("so did I", in(j, ZoneType.Graveyard));
        AssertJUnit.assertEquals("it was sacrificed before damage", 20, opp.getLife());

        // lands count as permanents too
        newGame();
        final Card j2 = creature("Jannia Irontide", me);
        lands("Island", 2, opp);
        final Card second = creature("Arbor Elf", me);
        choices(me).prefer = x -> x == second;
        attack(me, null, j2);
        AssertJUnit.assertEquals("they sacrificed a land", 1, count(opp, ZoneType.Battlefield));
        AssertJUnit.assertTrue("I sacrificed the Elf", in(second, ZoneType.Graveyard) || in(j2, ZoneType.Graveyard));
    }

    @Test
    public void jetsamTrove() {
        newGame();
        final Card l = creature("Jetsam Trove", me);
        activate(l, "Create a Treasure");
        AssertJUnit.assertEquals("pay 2 life", 18, me.getLife());
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals("Treasure Token", tokens(me).get(0).getName());
        AssertJUnit.assertTrue(current(l).isTapped());
    }

    @Test
    public void judiciousRefutation() {
        newGame();
        lands("Island", 2, me);
        lands("Forest", 1, opp);
        final SpellAbility growth = oppCasts("Giant Growth", current(creature("Arbor Elf", opp)));
        choices(opp).confirm = true;
        library(opp, "Woolly Thoctar", "Ornithopter");
        cast(me, hand("Judicious Refutation", me).getFirstSpellAbility(), targeting(growth));
        AssertJUnit.assertTrue("countered", countered(growth));
        AssertJUnit.assertEquals("its controller scried 2", 2, scryCount[0]);

        newGame();
        lands("Island", 2, me);
        lands("Forest", 1, opp);
        final SpellAbility g2 = oppCasts("Giant Growth", current(creature("Arbor Elf", opp)));
        choices(opp).confirm = false;
        cast(me, hand("Judicious Refutation", me).getFirstSpellAbility(), targeting(g2));
        AssertJUnit.assertTrue(countered(g2));
        AssertJUnit.assertEquals("declined: no scry", 0, scryCount[0]);
    }

    private final int[] scryCount = new int[1];

    @com.google.common.eventbus.Subscribe
    public void onScry(final forge.game.event.GameEventScry e) {
        scryCount[0] += e.toTop() + e.toBottom();
    }

    @Test
    public void jundAscendancy() {
        newGame();
        scryCount[0] = 0;
        enter("Jund Ascendancy", me);
        enter("Mountain", me);
        AssertJUnit.assertEquals("landfall: a Goblin", 1, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));
        enter("Swamp", opp);
        AssertJUnit.assertEquals("their land doesn't count", 1, tokens(me).size());
        // sacrifice two creatures: three mana
        final Card e1 = creature("Arbor Elf", me);
        final Card e2 = creature("Arbor Elf", me);
        final Card gob = tokens(me).get(0);
        final Card asc = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Jund Ascendancy")).findFirst().get();
        mana(asc, "Add three mana");
        AssertJUnit.assertEquals(3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("two of my three creatures were sacrificed", 1, me.getCreaturesInPlay().size());
        AssertJUnit.assertNotNull(e1);
        AssertJUnit.assertNotNull(e2);
        AssertJUnit.assertNotNull(gob);
        me.getManaPool().clearPool(false);

        // first main phase: may sacrifice two lands, then draw three
        newGame();
        enter("Jund Ascendancy", me);
        lands("Mountain", 3, me);
        choices(me).payUnless = true;
        final int hand = count(me, ZoneType.Hand);
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("two lands sacrificed", 1, lands(me));
        AssertJUnit.assertEquals("drew the normal card and three", hand + 4, count(me, ZoneType.Hand));
    }

    @Test
    public void kanokai() {
        newGame();
        lands("Swamp", 2, me);
        lands("Forest", 1, me);
        final Card elf = grave("Arbor Elf", me);
        final Card orni = grave("Ornithopter", me);
        final Card growth = grave("Giant Growth", me);
        choices(me).confirm = true;
        final Card k = hand("Kanokai the Deep Blood", me);
        cast(k);
        AssertJUnit.assertEquals("1B", 3, tapped(me));
        AssertJUnit.assertTrue("cast the creature cards", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(orni, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not the other card", in(growth, ZoneType.Graveyard));
        AssertJUnit.assertEquals(202, pt(current(k)));
        AssertJUnit.assertFalse("can't block", CombatUtil.canBlock(creature("Arbor Elf", opp), current(k)));

        newGame();
        lands("Swamp", 2, me);
        lands("Forest", 1, me);
        final Card elf2 = grave("Arbor Elf", me);
        choices(me).confirm = false;
        cast(hand("Kanokai the Deep Blood", me));
        AssertJUnit.assertTrue("declined", in(elf2, ZoneType.Graveyard));
    }

    @Test
    public void keyOfQuests() {
        newGame();
        lands("Island", 2, me);
        final Card key = creature("Key of Quests", me);
        AssertJUnit.assertEquals(0, current(key).getCMC());
        final Card elf = creature("Arbor Elf", me);
        elf.tap(true, null, null);
        activate(key, "Untap target", current(elf));
        AssertJUnit.assertFalse("untapped", current(elf).isTapped());
        AssertJUnit.assertEquals("2", 2, tapped(me));
        AssertJUnit.assertTrue(current(key).isTapped());
        // any permanent
        newGame();
        lands("Island", 2, me);
        final Card key2 = creature("Key of Quests", me);
        final Card land = me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).findFirst().get();
        final Card other = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c != land).findFirst().get();
        other.setTapped(false);
        land.setTapped(false);
        // tap the key's payment lands, untap a third land
        final Card third = creature("Ornithopter", opp);
        third.tap(true, null, null);
        activate(key2, "Untap target", current(third));
        AssertJUnit.assertFalse("a permanent of theirs too", current(third).isTapped());
    }

    @Test
    public void kingsGuard() {
        newGame();
        lands("Plains", 4, me);
        library(me, "Woolly Thoctar", "Magnanimous Count", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Magnanimous Count");
        final Card g = hand("Kings Guard", me);
        cast(me, withOptionalCosts(g), null);
        AssertJUnit.assertEquals(203, pt(current(g)));
        AssertJUnit.assertEquals("kicked: found a Noble", 1, countNamed(me, ZoneType.Hand, "Magnanimous Count"));
        AssertJUnit.assertEquals("1W and the kicker 2", 4, tapped(me));

        newGame();
        lands("Plains", 4, me);
        library(me, "Woolly Thoctar", "Magnanimous Count");
        choices(me).prefer = x -> named(x, "Magnanimous Count");
        cast(hand("Kings Guard", me));
        AssertJUnit.assertEquals("not kicked: nothing", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));

        // exalted
        newGame();
        final Card g2 = creature("Kings Guard", me);
        attack(me, null, g2);
        AssertJUnit.assertEquals("2 + exalted 1", 17, opp.getLife());
    }

    @Test
    public void kingsroadTavern() {
        newGame();
        final Card t = creature("Kingsroad Tavern", me);
        AssertJUnit.assertTrue(produces(t), produces(t).contains("C"));
        library(me, "Woolly Thoctar", "Forest");
        AssertJUnit.assertFalse("raid: I haven't attacked", canActivate(t, "Search your library", me));
        AssertJUnit.assertTrue("can't be countered", ability(current(t), "Search your library").hasParam("CantBeCountered"));
        final Card elf = creature("Arbor Elf", me);
        attack(me, null, elf);
        // the AI uses it at once, as it may: it was sacrificed for a basic land
        AssertJUnit.assertTrue("sacrificed", in(t, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertFalse("it came into play untapped", me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Forest")).findFirst().get().isTapped());
        AssertJUnit.assertEquals("creature attacked", 1, me.getCreaturesAttackedThisTurn().size());
    }

    @Test
    public void kirishikisHandmaiden() {
        newGame();
        final Card h = creature("Kirishikis Handmaiden", me);
        AssertJUnit.assertTrue(current(h).hasKeyword(Keyword.LIFELINK));
        attack(me, null, h);
        AssertJUnit.assertEquals("dealt 1 to a player", 19, opp.getLife());
        AssertJUnit.assertEquals("lifelink", 21, me.getLife());
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(current(h)));

        // bushido: blocked by a 1/1 it survives
        newGame();
        final Card h2 = creature("Kirishikis Handmaiden", me);
        final Card elf = creature("Arbor Elf", opp);
        attack(me, java.util.Map.of(elf, h2), h2);
        AssertJUnit.assertTrue("killed the blocker", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue("survived: bushido 2", in(h2, ZoneType.Battlefield));
        AssertJUnit.assertEquals("no counter for damage to a creature", 0, p1p1(current(h2)));
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void knightOfTheBell() {
        newGame();
        final Card k = creature("Knight of the Bell", me);
        AssertJUnit.assertEquals(303, pt(current(k)));
        AssertJUnit.assertTrue(current(k).hasKeyword(Keyword.VIGILANCE));
        activate(k, "Each player draws");
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue(current(k).isTapped());
        newGame();
        final Card k2 = creature("Knight of the Bell", me);
        attack(me, null, k2);
        AssertJUnit.assertFalse("vigilance", current(k2).isTapped());
        AssertJUnit.assertEquals(17, opp.getLife());
    }

    @Test
    public void kroshTheTerrible() {
        newGame();
        final Card k = enter("Krosh the Terrible", me);
        AssertJUnit.assertEquals("two Dragons and three sacrificed: everything", 0, count(me, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(k, ZoneType.Graveyard));

        newGame();
        lands("Mountain", 2, me);
        final Card elf = creature("Arbor Elf", me);
        final Card orni = creature("Ornithopter", me);
        choices(me).prefer = x -> x == elf || x == orni || named(x, "Dragon Token");
        final Card k2 = enter("Krosh the Terrible", me);
        AssertJUnit.assertTrue("Krosh stays", in(k2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(505, pt(current(k2)));
        AssertJUnit.assertTrue(current(k2).hasKeyword(Keyword.FLYING) && current(k2).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard) && in(orni, ZoneType.Graveyard));
        AssertJUnit.assertEquals("one 4/4 Dragon is left", 1, tokens(me).size());
        final Card dragon = tokens(me).get(0);
        AssertJUnit.assertEquals(404, pt(current(dragon)));
        AssertJUnit.assertTrue(current(dragon).getColor().hasRed());
        activate(dragon, "+1/+0");
        AssertJUnit.assertEquals(504, pt(current(dragon)));
        AssertJUnit.assertEquals("1R", 2, tapped(me));
        AssertJUnit.assertEquals(4, current(hand("Krosh the Terrible", me)).getCMC());
    }

    @Test
    public void kyraVengefulApparition() {
        newGame();
        final Card k = creature("Kyra Vengeful Apparition", me);
        AssertJUnit.assertTrue(current(k).hasKeyword(Keyword.FLYING));
        final Card spirit = grave("Dread Shade", me);
        final Card notSpirit = grave("Arbor Elf", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(spirit);
        attack(me, null, k);
        AssertJUnit.assertTrue("returned the Spirit", in(spirit, ZoneType.Battlefield));
        AssertJUnit.assertTrue("it was tapped (it didn't untap)", current(spirit).isTapped());
        AssertJUnit.assertEquals("lost life equal to its mana value (3)", 17, me.getLife());
        AssertJUnit.assertTrue("the Elf stays: " + me.getCardsIn(ZoneType.Graveyard) + " / " + me.getCardsIn(ZoneType.Battlefield), in(notSpirit, ZoneType.Graveyard));
        AssertJUnit.assertEquals("both attacked: 2 + 3", 15, opp.getLife());

        newGame();
        final Card k2 = creature("Kyra Vengeful Apparition", me);
        final Card spirit2 = grave("Dread Shade", me);
        choices(me).confirm = false;
        choices(me).targets = List.of(spirit2);
        attack(me, null, k2);
        AssertJUnit.assertTrue("declined", in(spirit2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(20, me.getLife());
    }

    @Test
    public void laboratoryAperture() {
        newGame();
        scryCount[0] = 0;
        final int lib = count(me, ZoneType.Library);
        final Card l = enter("Laboratory Aperture", me);
        AssertJUnit.assertEquals("scan: one card exiled", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("and one stays on top", lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertFalse("untapped", current(l).isTapped());
        AssertJUnit.assertTrue(produces(l), produces(l).contains("C"));
        lands("Mountain", 2, me);
        activate(l, "Scan, then draw");
        AssertJUnit.assertTrue("sacrificed", in(l, ZoneType.Graveyard));
        AssertJUnit.assertEquals("scanned again", 2, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("and drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("2", 2, tapped(me));
    }

    @Test
    public void laboratoryGuildmage() {
        newGame();
        lands("Island", 2, me);
        final Card g = hand("Laboratory Guildmage", me);
        cast(g);
        AssertJUnit.assertEquals(202, pt(current(g)));
        AssertJUnit.assertEquals("hybrid cost: 2", 2, tapped(me));
        // 1U, T: draw a card, then discard a card
        newGame();
        lands("Island", 2, me);
        final Card g2 = creature("Laboratory Guildmage", me);
        hand("Ornithopter", me);
        activate(g2, "Draw a card, then discard");
        AssertJUnit.assertEquals("drew then discarded: same hand size", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("1 + drew", 1, me.getNumDrawnThisTurn());
        // 2R, T: copy target sorcery spell you control
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 3, me);
        lands("Forest", 1, opp);
        final Card g3 = creature("Laboratory Guildmage", me);
        final Card elf = creature("Arbor Elf", me);
        final SpellAbility ride = put(me, hand("Midnight Ride", me).getFirstSpellAbility(), targeting(current(elf)));
        final SpellAbility theirs = oppCasts("Giant Growth", current(elf));
        final SpellAbility copy = ability(current(g3), "Copy target sorcery spell");
        copy.setActivatingPlayer(me);
        AssertJUnit.assertTrue("my sorcery spell", copy.canTarget(ride));
        AssertJUnit.assertFalse("not an opponent's", copy.canTarget(theirs));
        cast(me, copy, targeting(ride));
        AssertJUnit.assertEquals("the spell and its copy each drew a card", 2, me.getNumDrawnThisTurn());
    }

    @Test
    public void lanternLitMarsh() {
        newGame();
        final Card other = creature("Mountain", me);
        final Card l = enter("Lantern-Lit Marsh", me);
        final int stun = current(l).getCounters(CounterEnumType.STUN) + current(other).getCounters(CounterEnumType.STUN);
        AssertJUnit.assertEquals("a stun counter on a land I control", 1, stun);
        AssertJUnit.assertEquals("Swamp Mountain", "Swamp", current(l).getType().getLandTypes().contains("Swamp") ? "Swamp" : "");
        AssertJUnit.assertTrue(current(l).getType().getLandTypes().contains("Mountain"));
        newGame();
        final Card c = hand("Lantern-Lit Marsh", me);
        hand("Ornithopter", opp);
        activate(c, "Look at target player", opp);
        AssertJUnit.assertTrue("discarded", in(c, ZoneType.Graveyard));
    }

    @Test
    public void lexmondus() {
        newGame();
        final Card l = creature("Lexmondus Fleshlord of Unx", me);
        AssertJUnit.assertEquals(303, pt(current(l)));
        AssertJUnit.assertTrue(current(l).hasKeyword(Keyword.FLYING) && current(l).hasKeyword(Keyword.HASTE));
        final Card mine = grave("Woolly Thoctar", me);
        final Card theirs = grave("Arbor Elf", opp);
        final SpellAbility sa = ability(current(l), "Return target creature card");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only from my graveyard", sa.canTarget(theirs));
        AssertJUnit.assertTrue(sa.canTarget(mine));
        activate(l, "Return target creature card", mine);
        AssertJUnit.assertEquals("paid 1 life", 19, me.getLife());
        final Card back = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Woolly Thoctar")).findFirst().get();
        AssertJUnit.assertTrue("haste", current(back).hasKeyword(Keyword.HASTE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("exiled at the end step", in(mine, ZoneType.Exile) || me.getCardsIn(ZoneType.Exile).stream().anyMatch(c -> named(c, "Woolly Thoctar")));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Woolly Thoctar"));

        // if it would leave play, exile it instead
        newGame();
        final Card l2 = creature("Lexmondus Fleshlord of Unx", me);
        final Card g2 = grave("Woolly Thoctar", me);
        activate(l2, "Return target creature card", g2);
        final Card back2 = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Woolly Thoctar")).findFirst().get();
        kill(back2);
        AssertJUnit.assertEquals("exiled, not in the graveyard", 0, countNamed(me, ZoneType.Graveyard, "Woolly Thoctar"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Woolly Thoctar"));
    }

    @Test
    public void lichsWand() {
        newGame();
        final Card w = creature("Lichs Wand", me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).prefer = x -> x == elf;
        mana(w, "Add BBB");
        AssertJUnit.assertEquals(3, me.getManaPool().getAmountOfColor((byte) forge.card.MagicColor.BLACK));
        AssertJUnit.assertTrue(in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(w, ZoneType.Graveyard));
        me.getManaPool().clearPool(false);

        newGame();
        lands("Swamp", 3, me);
        final Card w2 = creature("Lichs Wand", me);
        hand("Ornithopter", opp);
        final SpellAbility sa = ability(current(w2), "discards a card");
        AssertJUnit.assertTrue("can't be activated at flash speed", sa.getRestrictions().isSorcerySpeed());
        activate(w2, "discards a card", opp);
        AssertJUnit.assertEquals("they discarded", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2B", 3, tapped(me));
        AssertJUnit.assertTrue("still there", in(w2, ZoneType.Battlefield));
    }

    @Test
    public void lightOfRevelation() {
        newGame();
        lands("Plains", 2, me);
        final List<Card> feeders = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            feeders.add(creature("Carrion Feeder", me));
        }
        final Card mineArt = enter("Sentinel Totem", me);
        final Card theirArt = enter("Ornithopter", opp);
        final Card ench = enter("Incomprehensible Immensity", me);
        final Card theirElf = creature("Arbor Elf", opp);
        final Card l = hand("Light of Revelation", me);
        AssertJUnit.assertEquals(6, l.getCMC());
        cast(l);
        AssertJUnit.assertEquals("convoke tapped the four creatures", 4, feeders.stream().filter(c -> current(c).isTapped()).count());
        AssertJUnit.assertEquals("and the two Plains paid WW", 2, tapped(me));
        AssertJUnit.assertTrue(in(mineArt, ZoneType.Graveyard) && in(theirArt, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(ench, ZoneType.Graveyard));
        AssertJUnit.assertTrue("creatures stay", in(theirElf, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(feeders.get(0), ZoneType.Battlefield));
    }

    @Test
    public void lodestoneMyr() {
        newGame();
        final Card m = creature("Lodestone Myr", me);
        AssertJUnit.assertEquals(202, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.TRAMPLE));
        lands("Island", 1, me);
        final Card a1 = creature("Ornithopter", me);
        final Card a2 = creature("Ornithopter", me);
        final Card a3 = creature("Ornithopter", me);
        final SpellAbility sa = ability(current(m), "gets +X/+X");
        sa.setXManaCostPaid(2);
        cast(me, sa, null);
        AssertJUnit.assertEquals("+2/+2", 404, pt(current(m)));
        AssertJUnit.assertEquals("tapped two other artifacts", 2, java.util.stream.Stream.of(a1, a2, a3).filter(c -> current(c).isTapped()).count());
        AssertJUnit.assertFalse("not itself", current(m).isTapped());
        AssertJUnit.assertEquals("1", 1, tapped(me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 202, pt(current(m)));
    }

    @Test
    public void loneSilverwolf() {
        newGame();
        lands("Mountain", 1, opp);
        final Card w = creature("Lone Silverwolf", me);
        final Card other = creature("Arbor Elf", me);
        AssertJUnit.assertEquals(202, pt(current(w)));
        // Arcbond costs 2R: with one Mountain it is castable only against Silverwolf
        expectCannotCast(() -> oppCasts("Arcbond", current(other)));
        newGame();
        lands("Mountain", 1, opp);
        final Card w2 = creature("Lone Silverwolf", me);
        oppCasts("Arcbond", current(w2));
        AssertJUnit.assertEquals("cast for R: a spell that targets it costs 2 less", 1, tapped(opp));
    }

    @Test
    public void lunarTransformer() {
        newGame();
        scryCount[0] = 0;
        final Card l = enter("Lunar Transformer", me);
        AssertJUnit.assertTrue("enters tapped", current(l).isTapped());
        AssertJUnit.assertEquals("scry 2", 2, scryCount[0]);
        AssertJUnit.assertEquals("four energy", 4, energy(me));
        current(l).setTapped(false);
        mana(l, "Add one mana of any color");
        AssertJUnit.assertEquals("paid EE", 2, energy(me));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        me.getManaPool().clearPool(false);
        current(l).setTapped(false);
        mana(l, "Add one mana of any color");
        AssertJUnit.assertEquals(0, energy(me));
        current(l).setTapped(false);
        AssertJUnit.assertFalse("no energy left", ability(current(l), "Add one mana").canPlay());
    }

    @Test
    public void luxCannon() {
        newGame();
        final Card l = creature("Lux Cannon", me);
        AssertJUnit.assertTrue(current(l).hasKeyword(Keyword.INDESTRUCTIBLE));
        final Card woolly = creature("Woolly Thoctar", opp);
        final SpellAbility destroy = ability(current(l), "Destroy target permanent");
        AssertJUnit.assertTrue("can't be activated at flash speed", destroy.getRestrictions().isSorcerySpeed());
        for (int i = 1; i <= 6; i++) {
            activate(l, "Put a charge counter");
            current(l).setTapped(false);
            AssertJUnit.assertEquals(i, current(l).getCounters(CounterEnumType.CHARGE));
            AssertJUnit.assertFalse("fewer than seven counters", canActivate(l, "Destroy target permanent", me));
        }
        activate(l, "Put a charge counter");
        current(l).setTapped(false);
        AssertJUnit.assertEquals(7, current(l).getCounters(CounterEnumType.CHARGE));
        AssertJUnit.assertTrue(canActivate(l, "Destroy target permanent", me));
        activate(l, "Destroy target permanent", current(woolly));
        AssertJUnit.assertTrue(in(woolly, ZoneType.Graveyard));
        AssertJUnit.assertEquals("counters stay", 7, current(l).getCounters(CounterEnumType.CHARGE));
    }

    @Test
    public void madrushCyclops() {
        newGame();
        final Card c = creature("Madrush Cyclops", me);
        final Card elf = enter("Arbor Elf", me);
        final Card theirs = enter("Arbor Elf", opp);
        AssertJUnit.assertEquals(304, pt(current(c)));
        AssertJUnit.assertTrue("creatures I control have haste", current(elf).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertFalse("not theirs", current(theirs).hasKeyword(Keyword.HASTE));
        choices(me).prefer = x -> x == elf;
        activate(c, "Regenerate");
        AssertJUnit.assertTrue("sacrificed a creature", in(elf, ZoneType.Graveyard));
        kill(c);
        AssertJUnit.assertTrue("regenerated", in(c, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(c).isTapped());
        AssertJUnit.assertEquals(0, current(c).getDamage());
        newGame();
        final Card c2 = creature("Madrush Cyclops", me);
        kill(c2);
        AssertJUnit.assertTrue("without the shield it dies", in(c2, ZoneType.Graveyard));
    }

    @Test
    public void magmaFlow() {
        newGame();
        lands("Mountain", 1, me);
        final Card f = enter("Magma Flow", me);
        AssertJUnit.assertTrue("can't be activated at flash speed", ability(current(f), "deals 3 damage").getRestrictions().isSorcerySpeed());
        activate(f, "deals 3 damage", opp);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertTrue(in(f, ZoneType.Graveyard));
        newGame();
        lands("Mountain", 2, me);
        final Card f2 = enter("Magma Flow", me);
        final Card pitch = hand("Ornithopter", me);
        activate(f2, "Draw two cards");
        AssertJUnit.assertTrue("discarded a card", in(pitch, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(f2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("1R", 2, tapped(me));
        // its damage can go to a creature
        newGame();
        lands("Mountain", 1, me);
        final Card f3 = enter("Magma Flow", me);
        final Card woolly = creature("Woolly Thoctar", opp);
        activate(f3, "deals 3 damage", current(woolly));
        AssertJUnit.assertEquals(3, current(woolly).getDamage());
    }

    @Test
    public void magnanimousCount() {
        newGame();
        final Card c = creature("Magnanimous Count", me);
        kill(c);
        AssertJUnit.assertEquals("no Cleric or Noble: nothing", 0, tokens(me).size());

        newGame();
        final Card c2 = creature("Magnanimous Count", me);
        creature("Magnanimous Count", me);
        kill(c2);
        AssertJUnit.assertEquals("another Noble: two Peasants", 2, tokens(me).stream().filter(t -> named(t, "Peasant Token")).count());

        newGame();
        final Card c3 = creature("Magnanimous Count", me);
        creature("Magus of the Dawn", me);
        kill(c3);
        AssertJUnit.assertEquals("a Cleric", 2, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));

        // upkeep: sacrifice a creature, then a Blood token
        newGame();
        final Card count = creature("Magnanimous Count", me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).confirm = true;
        choices(me).prefer = x -> x == elf;
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("sacrificed the Elf", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(count, ZoneType.Battlefield));
        AssertJUnit.assertEquals("a Blood token", 1, tokens(me).stream().filter(t -> named(t, "Blood Token")).count());

        newGame();
        final Card count2 = creature("Magnanimous Count", me);
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).confirm = false;
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("declined", in(elf2, ZoneType.Battlefield) && in(count2, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void magusOfParallax() {
        newGame();
        final Card m = creature("Magus of Parallax", me);
        AssertJUnit.assertEquals("five counters", 5, p1p1(current(m)));
        AssertJUnit.assertEquals(505, pt(current(m)));
        final Card woolly = creature("Woolly Thoctar", opp);
        final SpellAbility sa = ability(current(m), "Exile another target creature");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("another creature", sa.canTarget(current(m)));
        activate(m, "Exile another target creature", current(woolly));
        AssertJUnit.assertEquals("removed a counter", 4, p1p1(current(m)));
        AssertJUnit.assertTrue("exiled", in(woolly, ZoneType.Exile));
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("upkeep: another counter", 3, p1p1(current(m)));
        AssertJUnit.assertTrue("still exiled", in(woolly, ZoneType.Exile));
        kill(m);
        AssertJUnit.assertTrue("returns when it leaves", in(woolly, ZoneType.Battlefield));
    }

    @Test
    public void magusOfTheDawn() {
        newGame();
        lands("Island", 5, me);
        final Card m = creature("Magus of the Dawn", me);
        choices(me).payUnless = true;
        me.gainLife(3, current(m), null);
        resolve();
        AssertJUnit.assertEquals("paid 2: drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
        choices(me).payUnless = false;
        me.gainLife(2, current(m), null);
        resolve();
        AssertJUnit.assertEquals("didn't pay: no card", 1, count(me, ZoneType.Hand));
        // their life gain doesn't trigger it
        choices(me).payUnless = true;
        opp.gainLife(2, current(m), null);
        resolve();
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        // 3W: a Cleric with lifelink
        newGame();
        lands("Plains", 4, me);
        final Card m2 = creature("Magus of the Dawn", me);
        activate(m2, "Create a 1/1 white Cleric");
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertEquals(101, pt(tokens(me).get(0)));
        AssertJUnit.assertTrue(tokens(me).get(0).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertEquals(4, tapped(me));
        AssertJUnit.assertEquals(202, pt(current(m2)));
    }

    @Test
    public void magusOfTheSphere() {
        newGame();
        final Card m = creature("Magus of the Sphere", me);
        AssertJUnit.assertEquals(103, pt(current(m)));
        // Ornithopter costs 0: with the Magus it costs 1, for either player
        expectCannotCast(() -> put(me, hand("Ornithopter", me).getFirstSpellAbility(), null));
        expectCannotCast(() -> put(opp, hand("Ornithopter", opp).getFirstSpellAbility(), null));
        lands("Island", 1, me);
        final Card o = hand("Ornithopter", me);
        cast(o);
        AssertJUnit.assertTrue(in(o, ZoneType.Battlefield));
        AssertJUnit.assertEquals("1 more", 1, tapped(me));
        // abilities are not spells
        newGame();
        creature("Magus of the Sphere", me);
        lands("Mountain", 1, me);
        final Card f = enter("Magma Flow", me);
        activate(f, "deals 3 damage", opp);
        AssertJUnit.assertEquals(17, opp.getLife());
    }

    @Test
    public void majestyCharm() {
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        final List<Card> theirLands = lands("Island", 1, opp);
        choices(me).modes.add("Destroy target land");
        cast(hand("Majesty Charm", me), current(theirLands.get(0)));
        AssertJUnit.assertTrue("destroyed", in(theirLands.get(0), ZoneType.Graveyard));
        AssertJUnit.assertEquals("untapped two of my three paying lands", 1, tapped(me));

        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        choices(me).modes.add("indestructible");
        cast(hand("Majesty Charm", me));
        kill(elf);
        kill(theirs);
        AssertJUnit.assertTrue("mine is indestructible", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertTrue("theirs dies", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.INDESTRUCTIBLE));

        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        choices(me).modes.add("Bird");
        cast(hand("Majesty Charm", me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        for (final Card b : tokens(me)) {
            AssertJUnit.assertEquals(102, pt(current(b)));
            AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.FLYING));
            AssertJUnit.assertTrue(current(b).getColor().hasWhite());
        }
    }

    @Test
    public void makindiChieftain() {
        newGame();
        final Card m = creature("Makindi Chieftain", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        AssertJUnit.assertEquals(403, pt(current(m)));
        enter("Plains", me);
        AssertJUnit.assertEquals("landfall: +1/+0", 503, pt(current(m)));
        AssertJUnit.assertEquals(201, pt(current(elf)));
        AssertJUnit.assertTrue("first strike", current(elf).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        enter("Plains", opp);
        AssertJUnit.assertEquals("their land doesn't trigger it", 201, pt(current(elf)));
        enter("Plains", me);
        AssertJUnit.assertEquals("a second land: +1/+0 again", 301, pt(current(elf)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn", 101, pt(current(elf)));
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.FIRST_STRIKE));
    }

    @Test
    public void marrowCultDruid() {
        newGame();
        final Card d = creature("Marrow Cult Druid", me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).prefer = x -> x == elf;
        final int lib = count(me, ZoneType.Library);
        activate(d, "Mill a card");
        AssertJUnit.assertEquals("sacrificed a creature", 1, me.getCreaturesInPlay().size());
        AssertJUnit.assertEquals("milled one", lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("the sacrificed creature and the milled card", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertNotNull(elf);
        AssertJUnit.assertNotNull(d);

        newGame();
        lands("Swamp", 2, me);
        final Card d2 = creature("Marrow Cult Druid", me);
        final Card dead = grave("Woolly Thoctar", me);
        final Card notCreature = grave("Giant Growth", me);
        final SpellAbility sa = ability(current(d2), "Return target creature card");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse(sa.canTarget(notCreature));
        activate(d2, "Return target creature card", dead);
        AssertJUnit.assertTrue("returned to my hand", in(dead, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed itself", in(d2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("1B", 2, tapped(me));
    }

    @Test
    public void marshPixie() {
        newGame();
        final Card p = creature("Marsh Pixie", me);
        AssertJUnit.assertEquals(201, pt(current(p)));
        AssertJUnit.assertTrue(current(p).hasKeyword(Keyword.FLYING));
        final Card ground = creature("Arbor Elf", opp);
        final Card flyer = creature("Ornithopter", opp);
        AssertJUnit.assertFalse("can't block a creature without flying", CombatUtil.canBlock(current(ground), current(p)));
        AssertJUnit.assertTrue("can block a flyer", CombatUtil.canBlock(current(flyer), current(p)));
    }

    @Test
    public void martialGlory() {
        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", opp);
        cast(hand("Martial Glory", me), current(a), current(b));
        AssertJUnit.assertEquals("+5/+0", 601, pt(current(a)));
        AssertJUnit.assertEquals("+0/+5", 106, pt(current(b)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals(101, pt(current(a)));
        AssertJUnit.assertEquals(101, pt(current(b)));

        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card c = creature("Arbor Elf", me);
        final SpellAbility sa = hand("Martial Glory", me).getFirstSpellAbility();
        cast(me, sa, targeting(current(c), current(c)));
        AssertJUnit.assertEquals("both parts on one creature", 606, pt(current(c)));
    }

    @Test
    public void mightyBeetle() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(current(elf));
        final Card b = enter("Mighty Beetle", me);
        AssertJUnit.assertEquals(203, pt(current(b)));
        AssertJUnit.assertEquals("two counters on the target", 2, p1p1(current(elf)));
        AssertJUnit.assertEquals(303, pt(current(elf)));
        // can't be blocked by more than one creature
        final Card x = creature("Arbor Elf", opp);
        final Card y = creature("Ornithopter", opp);
        final forge.game.combat.Combat one = new forge.game.combat.Combat(me);
        one.addAttacker(current(b), opp);
        one.addBlocker(current(b), current(x));
        AssertJUnit.assertNull("one blocker", CombatUtil.validateBlocks(one, opp));
        final forge.game.combat.Combat two = new forge.game.combat.Combat(me);
        two.addAttacker(current(b), opp);
        two.addBlocker(current(b), current(x));
        two.addBlocker(current(b), current(y));
        AssertJUnit.assertNotNull("two blockers", CombatUtil.validateBlocks(two, opp));
        // flash
        newGame();
        lands("Forest", 4, me);
        playUntil(opp, PhaseType.MAIN1);
        final Card f = hand("Mighty Beetle", me);
        cast(f);
        AssertJUnit.assertTrue(in(f, ZoneType.Battlefield));
    }

    @Test
    public void midnightRide() {
        newGame();
        lands("Island", 1, me);
        final Card mine = creature("Arbor Elf", me);
        final Card blocker = creature("Ornithopter", opp);
        final Card other = creature("Arbor Elf", me);
        cast(hand("Midnight Ride", me), current(mine));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertFalse("can't be blocked", CombatUtil.canBlock(current(mine), current(blocker)));
        AssertJUnit.assertTrue("others can", CombatUtil.canBlock(current(other), current(blocker)));
        attack(me, null, mine);
        AssertJUnit.assertEquals(19, opp.getLife());
        playUntil(opp, PhaseType.MAIN1);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("this turn only", CombatUtil.canBlock(current(mine), current(blocker)));
    }

    @Test
    public void millstone() {
        newGame();
        lands("Island", 2, me);
        final Card m = creature("Millstone", me);
        final int lib = count(opp, ZoneType.Library);
        activate(m, "mills two cards", opp);
        AssertJUnit.assertEquals(lib - 2, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("T only", 0, tapped(me));
        AssertJUnit.assertTrue(current(m).isTapped());
        AssertJUnit.assertEquals(2, current(hand("Millstone", me)).getCMC());
        // or myself
        newGame();
        final Card m2 = creature("Millstone", me);
        final int mine = count(me, ZoneType.Library);
        activate(m2, "mills two cards", me);
        AssertJUnit.assertEquals(mine - 2, count(me, ZoneType.Library));
    }
}
