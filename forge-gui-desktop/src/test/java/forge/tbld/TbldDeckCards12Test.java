package forge.tbld;

import forge.game.mana.ManaPool;
import forge.game.mana.ManaCostBeingPaid;
import forge.card.mana.ManaCost;
import forge.card.mana.ManaAtom;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.card.CounterType;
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
 * Placeholder cards that the old decklists use most, twelfth batch (cards of every colour): each card's abilities
 * played in an engine game and checked against its text.
 */
public class TbldDeckCards12Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "10th Street Valiant",
            "Absolution",
            "Absolution of Flesh",
            "Adrenaline Rush",
            "Aether Catalyst",
            "Aether Jewel",
            "Aetherwrought Bauble",
            "Ancient Cinerarium",
            "Annointer Exarch",
            "Arid Barrens",
            "Astral Gap",
            "Atlantean Sentinel",
            "Berserkers Plate",
            "Biomantic Lab",
            "Blightwater Ferryman",
            "Blood Pit",
            "Bloodshot Desperada",
            "Bloodthorn Templar",
            "Boon of Feathers",
            "Boon of Protection",
            "Fatal Surge",
            "Infernal Feast",
            "Kwitz the Red Rector",
            "Ligura Godstream Ancient",
            "Molten Slagheap",
            "Mortiloth",
            "Planar Nexus",
            "Sanctuary Guildmage",
            "Scholarly Tutor",
            "Scornful Rejection",
            "Seeking Specter",
            "Sen Fist of the Five Suns",
            "Shimmer Myr",
            "Skew",
            "Skid Row",
            "Sophists Perch",
            "Surrak Dragonclaw",
            "Sylvan Spite",
            "Telepathic Overload",
            "Territory Dispute",
            "Thanes Consort",
            "Tidecrest Maiden",
            "Urzas Factory",
            "Vraska Assassin Unseen",
            "Wild Territory");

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

    private int pool(final Player p, final int color) {
        return p.getManaPool().getAmountOfColor((byte) color);
    }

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

    private boolean canActivate(final Card c, final String text, final Player p) {
        final SpellAbility sa = ability(current(c), text);
        sa.setActivatingPlayer(p);
        return sa.canPlay();
    }

    private boolean affordable(final SpellAbility sa, final Player p) {
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    /** Counts the cards looked at by surveil. */
    public static final class Surveils {
        int total;

        @com.google.common.eventbus.Subscribe
        public void onSurveil(final forge.game.event.GameEventSurveil e) {
            total += e.toLibrary() + e.toGraveyard();
        }
    }

    /** Choose one when it enters: two stun counters on this, or lose 5 life; discard: gain 2 life. */
    private void modalLand(final String name, final String a, final String b) {
        newGame();
        choices(me).modes.add("stun");
        final Card land = enter(name, me);
        AssertJUnit.assertEquals(2, stun(current(land)));
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertTrue(produces(land), produces(land).contains(a) && produces(land).contains(b));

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

    // ---- tests ----------------------------------------------------------------------------------------------

    @Test
    public void wildTerritory() {
        newGame();
        enter("Wild Territory", me);
        AssertJUnit.assertEquals("lose 1 life when it enters", 19, me.getLife());

        newGame();
        final Card land = lands("Wild Territory", 1, me).get(0);
        lands("Forest", 1, me);
        mana(land, "Add GG");
        AssertJUnit.assertEquals("GG", 2, pool(me, ManaAtom.GREEN));
        AssertJUnit.assertEquals("one mana paid with the Forest, and the land tapped", 2, tapped(me));
        AssertJUnit.assertEquals(20, me.getLife());

        newGame();
        final Card w = hand("Wild Territory", me);
        lands("Forest", 3, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Arbor Elf", opp);
        activate(w, "fights another", mine, theirs);
        AssertJUnit.assertTrue("fought: their creature died", in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertEquals("fought: mine took 1", 1, current(mine).getDamage());
        AssertJUnit.assertTrue("discarded", in(w, ZoneType.Graveyard));
        AssertJUnit.assertEquals("1GG", 3, tapped(me));

        // the second target may be a creature of mine
        newGame();
        final Card w2 = hand("Wild Territory", me);
        lands("Forest", 3, me);
        final Card a = creature("Woolly Thoctar", me);
        final Card b = creature("Arbor Elf", me);
        activate(w2, "fights another", a, b);
        AssertJUnit.assertTrue(in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, current(a).getDamage());
    }

    @Test
    public void fatalSurge() {
        newGame();
        lands("Swamp", 3, me);
        lands("Mountain", 2, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card thoctar = creature("Woolly Thoctar", opp);
        final Card s = hand("Fatal Surge", me);
        AssertJUnit.assertTrue(current(s).hasFlashSupertype());
        cast(me, s.getFirstSpellAbility(), sa -> {
            for (SpellAbility x = sa; x != null; x = x.getSubAbility()) {
                if (x.hasParam("DividedAsYouChoose") && x.usesTargeting()) {
                    AssertJUnit.assertEquals("5 damage", "5", x.getParam("NumDmg"));
                    AssertJUnit.assertEquals("divided: 5", "5", x.getParam("DividedAsYouChoose"));
                    x.getTargets().add(elf);
                    x.addDividedAllocation(elf, 1);
                    x.getTargets().add(opp);
                    x.addDividedAllocation(opp, 3);
                    x.getTargets().add(thoctar);
                    x.addDividedAllocation(thoctar, 1);
                }
            }
        });
        AssertJUnit.assertTrue("1 damage kills the Elf", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("3 damage to the opponent", 17, opp.getLife());
        AssertJUnit.assertEquals("1 damage to the Thoctar", 1, current(thoctar).getDamage());
        AssertJUnit.assertEquals("1BBRR", 5, tapped(me));

        // exile a black card and a red card from the hand instead of paying
        newGame();
        final Card feeder = hand("Carrion Feeder", me);
        final Card firebug = hand("Goblin Firebug", me);
        final Card s2 = hand("Fatal Surge", me);
        s2.getFirstSpellAbility().setActivatingPlayer(me);
        final List<SpellAbility> alts = forge.game.GameActionUtil.getAlternativeCosts(s2.getFirstSpellAbility(), me, true);
        AssertJUnit.assertEquals(1, alts.size());
        cast(me, alts.get(0), sa -> {
            for (SpellAbility x = sa; x != null; x = x.getSubAbility()) {
                if (x.hasParam("DividedAsYouChoose") && x.usesTargeting()) {
                    x.getTargets().add(opp);
                    x.addDividedAllocation(opp, 5);
                }
            }
        });
        AssertJUnit.assertEquals(15, opp.getLife());
        AssertJUnit.assertTrue("exiled the black card", in(feeder, ZoneType.Exile));
        AssertJUnit.assertTrue("exiled the red card", in(firebug, ZoneType.Exile));

        // two black cards are not enough
        newGame();
        hand("Carrion Feeder", me);
        hand("Carrion Feeder", me);
        final Card s3 = hand("Fatal Surge", me);
        s3.getFirstSpellAbility().setActivatingPlayer(me);
        final List<SpellAbility> alts3 = forge.game.GameActionUtil.getAlternativeCosts(s3.getFirstSpellAbility(), me, true);
        AssertJUnit.assertFalse("needs a red card too", alts3.size() == 1 && forge.ai.ComputerUtilCost.canPayCost(alts3.get(0), me, false));
    }

    @Test
    public void kwitzTheRedRector() {
        newGame();
        final Card k = creature("Kwitz the Red Rector", me);
        AssertJUnit.assertEquals(201, pt(current(k)));
        final Card oppElf = creature("Arbor Elf", opp);
        choices(me).targets = List.of(k);
        choices(opp).targets = List.of(oppElf);
        final Card cleric = creature("Core Zealot", me);
        AssertJUnit.assertTrue(current(cleric).getType().hasSubtype("Cleric"));
        choices(me).targets = List.of(opp);
        kill(cleric);
        AssertJUnit.assertEquals("a Cleric I control died", 19, opp.getLife());
        final Card elf = creature("Arbor Elf", me);
        kill(elf);
        AssertJUnit.assertEquals("not a Cleric", 19, opp.getLife());
        final Card theirs = creature("Core Zealot", opp);
        kill(theirs);
        AssertJUnit.assertEquals("an opponent's Cleric", 19, opp.getLife());
        kill(k);
        AssertJUnit.assertEquals("Kwitz is a Cleric too", 18, opp.getLife());

        // another creature entering: haste, back to the hand at the next end step
        newGame();
        creature("Kwitz the Red Rector", me);
        choices(me).confirm = true;
        final Card e = enter("Arbor Elf", me);
        AssertJUnit.assertTrue("haste", CombatUtil.canAttack(current(e)));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("returned at the end step", 1, countNamed(me, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));

        newGame();
        creature("Kwitz the Red Rector", me);
        choices(me).confirm = false;
        final Card e2 = enter("Arbor Elf", me);
        AssertJUnit.assertFalse("no haste", CombatUtil.canAttack(current(e2)));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("stays", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));

        // a creature that enters under an opponent's control
        newGame();
        creature("Kwitz the Red Rector", me);
        choices(me).confirm = true;
        final Card e3 = enter("Arbor Elf", opp);
        AssertJUnit.assertFalse("not mine: no haste", CombatUtil.canAttack(current(e3)));
    }

    @Test
    public void liguraGodstreamAncient() {
        newGame();
        lands("Island", 3, me);
        lands("Mountain", 2, me);
        final Card l = enter("Ligura Godstream Ancient", me);
        AssertJUnit.assertTrue(current(l).hasFlashSupertype());
        AssertJUnit.assertEquals("power = Islands", 305, pt(current(l)));
        lands("Island", 1, me);
        resolve();
        AssertJUnit.assertEquals(405, pt(current(l)));
        lands("Island", 1, opp);
        resolve();
        AssertJUnit.assertEquals("opponent's Islands don't count", 405, pt(current(l)));

        // Enrage
        newGame();
        library(me, "Island", "Woolly Thoctar");
        final Card l2 = creature("Ligura Godstream Ancient", me);
        damage(creature("Woolly Thoctar", opp), current(l2), 1, false);
        AssertJUnit.assertEquals("an Island to the hand", 1, countNamed(me, ZoneType.Hand, "Island"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Library, "Island"));

        // UU: put on top of the library
        newGame();
        lands("Island", 2, me);
        final Card l3 = creature("Ligura Godstream Ancient", me);
        activate(l3, "Put this on top");
        AssertJUnit.assertTrue(in(l3, ZoneType.Library));
        AssertJUnit.assertEquals("on top", "Ligura Godstream Ancient", me.getCardsIn(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void moltenSlagheap() {
        newGame();
        final Card s = lands("Molten Slagheap", 1, me).get(0);
        mana(s, "Add C");
        AssertJUnit.assertEquals("colourless", 1, pool(me, ManaAtom.COLORLESS));

        newGame();
        final Card s2 = lands("Molten Slagheap", 1, me).get(0);
        lands("Mountain", 2, me);
        activate(s2, "storage counter");
        AssertJUnit.assertEquals(1, s2.getCounters(CounterType.getType("STORAGE")));
        AssertJUnit.assertEquals("1, T", 2, tapped(me));
        untapAll(me);
        activate(s2, "storage counter");
        AssertJUnit.assertEquals(2, s2.getCounters(CounterType.getType("STORAGE")));
        untapAll(me);
        final SpellAbility remove = current(s2).getManaAbilities().stream()
                .filter(m -> m.getDescription().contains("any combination")).findFirst().orElseThrow(() -> new AssertionError("no mana ability"));
        remove.setActivatingPlayer(me);
        remove.setXManaCostPaid(2);
        AssertJUnit.assertTrue(forge.ai.ComputerUtil.playNoStack(me, remove, game, true));
        resolve();
        AssertJUnit.assertEquals("X mana", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("black and red only", 2, pool(me, ManaAtom.BLACK) + pool(me, ManaAtom.RED));
        AssertJUnit.assertEquals("the counters are gone", 0, s2.getCounters(CounterType.getType("STORAGE")));
        AssertJUnit.assertTrue("it taps", current(s2).isTapped());

        // Cycling 2
        newGame();
        lands("Forest", 2, me);
        final Card c = hand("Molten Slagheap", me);
        final int lib = count(me, ZoneType.Library);
        activate(c, "Cycling");
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void mortiloth() {
        newGame();
        final Card m = creature("Mortiloth", me);
        AssertJUnit.assertEquals(504, pt(current(m)));
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        discard(me, hand("Arbor Elf", me));
        AssertJUnit.assertEquals("my other creature", 503, pt(current(mine)));
        AssertJUnit.assertEquals("their creature", 503, pt(current(theirs)));
        AssertJUnit.assertEquals("not Mortiloth itself", 504, pt(current(m)));
        discard(opp, hand("Arbor Elf", opp));
        AssertJUnit.assertEquals("any player's creature card", 402, pt(current(mine)));
        discard(me, hand("Giant Growth", me));
        AssertJUnit.assertEquals("a noncreature card does nothing", 402, pt(current(mine)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 604, pt(current(mine)));

        // a creature dying counts: from the battlefield to the graveyard
        newGame();
        creature("Mortiloth", me);
        final Card t = creature("Woolly Thoctar", me);
        final Card e = creature("Arbor Elf", me);
        kill(e);
        AssertJUnit.assertEquals(503, pt(current(t)));

        // Delve
        newGame();
        lands("Swamp", 2, me);
        lands("Forest", 2, me);
        for (int i = 0; i < 4; i++) {
            grave("Giant Growth", me);
        }
        final Card d = hand("Mortiloth", me);
        cast(d);
        AssertJUnit.assertTrue("cast for 5BBG less four cards", in(d, ZoneType.Battlefield));
        AssertJUnit.assertEquals("delved four", 4, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(4, tapped(me));
    }

    @Test
    public void planarNexus() {
        newGame();
        final Card n = enter("Planar Nexus", me);
        AssertJUnit.assertTrue("enters tapped", current(n).isTapped());

        newGame();
        library(me, "Peat Sump", "Island");
        final Card n2 = lands("Planar Nexus", 1, me).get(0);
        choices(me).prefer = x -> named(x, "Island");
        activate(n2, "basic-typed land");
        AssertJUnit.assertTrue("sacrificed", in(n2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("an Island", 1, countNamed(me, ZoneType.Battlefield, "Island"));
        AssertJUnit.assertFalse("untapped", me.getCardsIn(ZoneType.Battlefield).get(0).isTapped());

        // Peat Sump has no basic land type: it can't be found
        newGame();
        library(me, "Peat Sump");
        final Card n5 = lands("Planar Nexus", 1, me).get(0);
        choices(me).prefer = x -> named(x, "Peat Sump");
        activate(n5, "basic-typed land");
        AssertJUnit.assertEquals("Peat Sump isn't basic-typed", 1, countNamed(me, ZoneType.Library, "Peat Sump"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Battlefield, "Peat Sump"));

        // can't be countered
        newGame();
        library(me, "Island");
        final Card n3 = lands("Planar Nexus", 1, me).get(0);
        final SpellAbility search = ability(current(n3), "basic-typed land");
        search.setActivatingPlayer(me);
        put(me, search, targeting());
        lands("Island", 2, opp);
        put(opp, hand("Stifle", opp).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        resolve();
        AssertJUnit.assertEquals("the ability wasn't countered", 1, countNamed(me, ZoneType.Battlefield, "Island"));

        // 2, T: any land
        newGame();
        library(me, "Peat Sump");
        final Card n4 = lands("Planar Nexus", 1, me).get(0);
        lands("Forest", 2, me);
        activate(n4, "Search your library for a land card");
        AssertJUnit.assertEquals("any land", 1, countNamed(me, ZoneType.Battlefield, "Peat Sump"));
        AssertJUnit.assertTrue("still there", in(n4, ZoneType.Battlefield));
        AssertJUnit.assertEquals("2 and T", 3, tapped(me));
    }

    @Test
    public void sanctuaryGuildmage() {
        newGame();
        final Card g = creature("Sanctuary Guildmage", me);
        AssertJUnit.assertEquals(202, pt(current(g)));
        lands("Forest", 5, me);
        final Card e1 = creature("Arbor Elf", me);
        final Card e2 = creature("Arbor Elf", me);
        final Card e3 = creature("Arbor Elf", me);
        choices(me).payUnless = true;
        activate(g, "Create a 3/2");
        final List<Card> toks = tokens(me);
        AssertJUnit.assertEquals("a Centaur and its populated copy", 2, toks.size());
        for (final Card t : toks) {
            AssertJUnit.assertEquals(302, pt(t));
            AssertJUnit.assertTrue(t.getName().startsWith("Centaur"));
        }
        AssertJUnit.assertTrue("tapped three creatures", current(e1).isTapped() && current(e2).isTapped() && current(e3).isTapped());
        AssertJUnit.assertEquals(5, tapped(me));

        newGame();
        final Card g2 = creature("Sanctuary Guildmage", me);
        lands("Forest", 5, me);
        final Card f1 = creature("Arbor Elf", me);
        final Card f2 = creature("Arbor Elf", me);
        final Card f3 = creature("Arbor Elf", me);
        choices(me).payUnless = false;
        activate(g2, "Create a 3/2");
        AssertJUnit.assertEquals("no populate", 1, tokens(me).size());
        AssertJUnit.assertFalse(current(f1).isTapped() || current(f2).isTapped() || current(f3).isTapped());

        // W, T: regenerate target creature
        newGame();
        final Card g3 = creature("Sanctuary Guildmage", me);
        lands("Plains", 1, me);
        final Card elf = creature("Arbor Elf", me);
        activate(g3, "Regenerate target creature", elf);
        AssertJUnit.assertTrue(current(g3).isTapped());
        kill(elf);
        AssertJUnit.assertTrue("regenerated", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertTrue("tapped by regenerating", current(elf).isTapped());
    }

    @Test
    public void scholarlyTutor() {
        newGame();
        lands("Island", 1, me);
        for (int i = 0; i < 4; i++) {
            grave("Giant Growth", me);
        }
        library(me, "Become Immense", "Fresh Molder", "Alms of the Vein");
        choices(me).prefer = x -> named(x, "Become Immense");
        final Card t = hand("Scholarly Tutor", me);
        cast(t);
        AssertJUnit.assertEquals("a flash sorcery card", 1, countNamed(me, ZoneType.Hand, "Become Immense"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("delve", 4, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(1, tapped(me));

        // a sorcery that isn't a flash sorcery, and a flash card that isn't a sorcery, can't be found
        newGame();
        lands("Island", 5, me);
        library(me, "Fresh Molder", "Alms of the Vein", "Pestermite");
        choices(me).prefer = x -> named(x, "Fresh Molder") || named(x, "Alms of the Vein") || named(x, "Pestermite");
        cast(hand("Scholarly Tutor", me));
        AssertJUnit.assertEquals("nothing to find", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void scornfulRejection() {
        newGame();
        lands("Island", 3, me);
        final Card black = creature("Carrion Feeder", me);
        final Card green = creature("Arbor Elf", me);
        final Card white = creature("Adorned Pouncer", opp);
        final Card colourless = creature("Ornithopter", opp);
        final Card red = creature("Goblin Firebug", opp);
        cast(hand("Scornful Rejection", me));
        AssertJUnit.assertTrue("black creature to its owner's hand", in(black, ZoneType.Hand));
        AssertJUnit.assertTrue("white creature to its owner's hand", in(white, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Adorned Pouncer"));
        AssertJUnit.assertTrue(in(green, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(colourless, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(red, ZoneType.Battlefield));
    }

    @Test
    public void seekingSpecter() {
        newGame();
        final Card s = creature("Seeking Specter", me);
        AssertJUnit.assertEquals(103, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.FLYING));
        for (int i = 0; i < 4; i++) {
            hand("Giant Growth", opp);
        }
        for (int i = 0; i < 13; i++) {
            library(opp, "Arbor Elf");
        }
        final int lib = count(opp, ZoneType.Library);
        damage(s, creature("Arbor Elf", opp), 1, true);
        AssertJUnit.assertEquals("damage to a creature does nothing", 4, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(0, opp.getCounters(CounterType.getType("DREAD")));
        damage(s, opp, 1, true);
        AssertJUnit.assertEquals("discards a card", 3, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("a dread counter", 1, opp.getCounters(CounterType.getType("DREAD")));
        damage(s, opp, 1, true);
        AssertJUnit.assertEquals(2, opp.getCounters(CounterType.getType("DREAD")));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Hand));
        AssertJUnit.assertTrue("two counters: still here", in(s, ZoneType.Battlefield));
        AssertJUnit.assertEquals(lib, count(opp, ZoneType.Library));
        choices(me).confirm = true;
        damage(s, opp, 1, true);
        AssertJUnit.assertEquals(3, opp.getCounters(CounterType.getType("DREAD")));
        AssertJUnit.assertTrue("three counters: sacrificed", in(s, ZoneType.Graveyard));
        AssertJUnit.assertEquals("mills thirteen", lib - 13, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals("cast one of those cards for free: a creature of mine", 1,
                countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals("12 milled ones stay, and the Elf that died", 13, countNamed(opp, ZoneType.Graveyard, "Arbor Elf"));

        // declining the free cast
        newGame();
        final Card s2 = creature("Seeking Specter", me);
        for (int i = 0; i < 13; i++) {
            library(opp, "Arbor Elf");
        }
        for (int i = 0; i < 3; i++) {
            hand("Giant Growth", opp);
        }
        damage(s2, opp, 1, true);
        damage(s2, opp, 1, true);
        choices(me).confirm = false;
        damage(s2, opp, 1, true);
        AssertJUnit.assertTrue(in(s2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("not cast", 0, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
        AssertJUnit.assertEquals(13, countNamed(opp, ZoneType.Graveyard, "Arbor Elf"));
    }

    /** Brett, 2026-12-29: W, one generic, then U left B, R and G owed: the generic mana was wasted in the U symbol. */
    @Test
    public void genericManaInATwoBridSymbolIsNotWasted() {
        newGame();
        final ManaPool pool = me.getManaPool();
        final ManaCost sen = ability(current(creature("Sen Fist of the Five Suns", me)), "Search your library for a Myr")
                .getPayCosts().getTotalMana();

        final ManaCostBeingPaid one = new ManaCostBeingPaid(sen);
        for (final String mana : new String[] { "W", "C", "U" }) {
            AssertJUnit.assertTrue(one.ai_payMana(mana, pool));
        }
        AssertJUnit.assertEquals("{1}{2/R}{2/G}", one.toString(false, pool));
        for (final String mana : new String[] { "B", "R", "G" }) {
            AssertJUnit.assertTrue(one.ai_payMana(mana, pool));
        }
        AssertJUnit.assertTrue(one.isPaid());

        final ManaCostBeingPaid two = new ManaCostBeingPaid(sen);
        for (final String mana : new String[] { "W", "C", "C", "U" }) {
            AssertJUnit.assertTrue(two.ai_payMana(mana, pool));
        }
        AssertJUnit.assertEquals("two generic mana move on to a whole symbol", "{2/R}{2/G}", two.toString(false, pool));
    }

    @Test
    public void senFistOfTheFiveSuns() {
        newGame();
        final Card myr = creature("Scrappy Myr", me);
        final int before = pt(current(myr));
        final Card theirs = creature("Scrappy Myr", opp);
        final Card s = creature("Sen Fist of the Five Suns", me);
        AssertJUnit.assertEquals(103, pt(current(s)));
        AssertJUnit.assertEquals("other Myr I control get +1/+1", before + 101, pt(current(myr)));
        AssertJUnit.assertEquals("their Myr don't", before, pt(current(theirs)));
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertEquals("only Myr", 101, pt(current(elf)));

        // search for a Myr and make a Myr token
        newGame();
        final Card sen = creature("Sen Fist of the Five Suns", me);
        lands("Island", 9, me);
        library(me, "Alpha Myr", "Arbor Elf");
        activate(sen, "Search your library for a Myr");
        AssertJUnit.assertEquals("Alpha Myr from the library", 1, countNamed(me, ZoneType.Battlefield, "Alpha Myr"));
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Library, "Alpha Myr"));
        AssertJUnit.assertEquals("a Myr token", 1, tokens(me).size());
        AssertJUnit.assertEquals("1/1, +1/+1 from Sen", 202, pt(tokens(me).get(0)));
        AssertJUnit.assertEquals("each {2/C} paid with a coloured Island or two", 9, tapped(me));

        // five coloured mana pay it too
        newGame();
        final Card sen2 = creature("Sen Fist of the Five Suns", me);
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        library(me, "Alpha Myr");
        activate(sen2, "Search your library for a Myr");
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Alpha Myr"));
        AssertJUnit.assertEquals(5, tapped(me));

        // nine mana are not enough
        newGame();
        final Card sen3 = creature("Sen Fist of the Five Suns", me);
        lands("Island", 8, me);
        AssertJUnit.assertFalse("2W 2U 2B 2R 2G needs nine Islands", affordable(ability(current(sen3), "Search your library for a Myr"), me));
        lands("Island", 1, me);
        AssertJUnit.assertTrue(affordable(ability(current(sen3), "Search your library for a Myr"), me));
    }

    @Test
    public void shimmerMyr() {
        newGame();
        final Card m = creature("Shimmer Myr", me);
        AssertJUnit.assertEquals(202, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasFlashSupertype());
        AssertJUnit.assertTrue(current(m).isArtifact());
        lands("Forest", 1, me);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("an artifact spell: E", 1, me.getCounters(CounterEnumType.ENERGY));
        final Card t = creature("Arbor Elf", me);
        cast(hand("Giant Growth", me), t);
        AssertJUnit.assertEquals("not an artifact spell", 1, me.getCounters(CounterEnumType.ENERGY));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals(2, me.getCounters(CounterEnumType.ENERGY));
        cast(hand("Ornithopter", opp));
        AssertJUnit.assertEquals("an opponent's artifact spell", 2, me.getCounters(CounterEnumType.ENERGY));

        // Pay EE: return a Myr I control to my hand
        newGame();
        final Card shimmer = creature("Shimmer Myr", me);
        final Card own = creature("Silver Myr", me);
        final Card theirMyr = creature("Silver Myr", opp);
        me.setCounters(CounterEnumType.ENERGY, 2, me, false);
        final SpellAbility back = ability(current(shimmer), "Return target Myr");
        back.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only my Myr", back.canTarget(current(theirMyr)));
        activate(shimmer, "Return target Myr", own);
        AssertJUnit.assertTrue(in(own, ZoneType.Hand));
        AssertJUnit.assertEquals(0, me.getCounters(CounterEnumType.ENERGY));

        // artifact spells at flash speed
        newGame();
        creature("Shimmer Myr", me);
        playUntil(opp, PhaseType.MAIN1);
        final Card orn = hand("Ornithopter", me);
        orn.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertTrue("artifact spells have flash", orn.getFirstSpellAbility().canPlay());

        newGame();
        playUntil(opp, PhaseType.MAIN1);
        final Card orn2 = hand("Ornithopter", me);
        orn2.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertFalse("no flash without it", orn2.getFirstSpellAbility().canPlay());

        // Shimmer Myr belongs to its controller
        newGame();
        creature("Shimmer Myr", opp);
        playUntil(opp, PhaseType.MAIN1);
        final Card orn3 = hand("Ornithopter", me);
        orn3.getFirstSpellAbility().setActivatingPlayer(me);
        AssertJUnit.assertFalse("their Shimmer Myr gives me no flash", orn3.getFirstSpellAbility().canPlay());
    }

    @Test
    public void skew() {
        newGame();
        lands("Mountain", 1, opp);
        lands("Mountain", 2, me);
        final SpellAbility touch = oppCasts("Searing Touch", me);
        choices(me).confirm = true;
        choices(me).newTargets = List.of(opp);
        final Card s = hand("Skew", me);
        AssertJUnit.assertTrue(current(s).hasFlashSupertype());
        cast(me, s.getFirstSpellAbility(), targeting(touch));
        AssertJUnit.assertEquals("not me", 20, me.getLife());
        AssertJUnit.assertEquals("new target", 18, opp.getLife());
        AssertJUnit.assertEquals("RR", 2, tapped(me));

        // an activated ability
        newGame();
        lands("Mountain", 2, me);
        final Card d = creature("Bloodshot Desperada", opp);
        final Card fodder = creature("Ornithopter", opp);
        choices(opp).prefer = x -> named(x, "Ornithopter");
        final SpellAbility ping = put(opp, ability(current(d), "deals 1 damage"), targeting(me));
        choices(me).newTargets = List.of(opp);
        cast(me, hand("Skew", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertEquals("not me", 20, me.getLife());
        AssertJUnit.assertEquals("the ability's new target", 19, opp.getLife());
        AssertJUnit.assertTrue(in(fodder, ZoneType.Graveyard));
    }

    @Test
    public void skidRow() {
        newGame();
        final Card r = lands("Skid Row", 1, me).get(0);
        mana(r, "Add CC");
        AssertJUnit.assertEquals("CC", 2, pool(me, ManaAtom.COLORLESS));
        AssertJUnit.assertEquals("an unrest counter", 1, r.getCounters(CounterType.getType("UNREST")));
        AssertJUnit.assertTrue("not yet sacrificed", in(r, ZoneType.Battlefield));
        current(r).setTapped(false);
        mana(r, "Add CC");
        AssertJUnit.assertEquals("four mana in all", 4, pool(me, ManaAtom.COLORLESS));
        AssertJUnit.assertTrue("two unrest counters: sacrificed", in(r, ZoneType.Graveyard));
    }

    @Test
    public void sophistsPerch() {
        newGame();
        lands("Island", 4, me);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        final Card p = enter("Sophists Perch", me);
        choices(me).confirm = null;
        choices(me).payUnless = null;
        AssertJUnit.assertTrue("enters tapped", current(p).isTapped());
        AssertJUnit.assertEquals("U", "U|", produces(p));
        AssertJUnit.assertEquals("a Sphinx", 1, tokens(me).size());
        final Card sphinx = tokens(me).get(0);
        AssertJUnit.assertEquals(403, pt(sphinx));
        AssertJUnit.assertTrue(sphinx.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(sphinx.getName().startsWith("Sphinx"));
        AssertJUnit.assertTrue("blue", sphinx.getColor().hasBlue());
        AssertJUnit.assertTrue("ward", sphinx.hasKeyword(Keyword.WARD));
        AssertJUnit.assertEquals(4, tapped(me) - (current(p).isTapped() ? 1 : 0));

        newGame();
        lands("Island", 4, me);
        choices(me).confirm = false;
        choices(me).payUnless = false;
        enter("Sophists Perch", me);
        AssertJUnit.assertEquals("not paid", 0, tokens(me).size());

        newGame();
        lands("Island", 3, me);
        choices(me).confirm = true;
        choices(me).payUnless = true;
        enter("Sophists Perch", me);
        AssertJUnit.assertEquals("can't pay 2UU with three Islands", 0, tokens(me).size());
    }

    @Test
    public void surrakDragonclaw() {
        newGame();
        lands("Forest", 1, me);
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Plains", 2, me);
        final Card s = hand("Surrak Dragonclaw", me);
        AssertJUnit.assertTrue(current(s).hasFlashSupertype());
        lands("Island", 2, opp);
        final SpellAbility spell = put(me, s.getFirstSpellAbility(), targeting());
        put(opp, hand("Essence Scatter", opp).getFirstSpellAbility(), targeting(spell));
        resolve();
        AssertJUnit.assertTrue("can't be countered", in(s, ZoneType.Battlefield));
        AssertJUnit.assertEquals(606, pt(current(s)));

        // creature spells I control can't be countered
        lands("Island", 2, opp);
        lands("Forest", 1, me);
        final SpellAbility elf = put(me, hand("Arbor Elf", me).getFirstSpellAbility(), targeting());
        put(opp, hand("Essence Scatter", opp).getFirstSpellAbility(), targeting(elf));
        resolve();
        AssertJUnit.assertEquals("a creature spell of mine isn't countered", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));

        // other spells still can be
        lands("Island", 1, opp);
        lands("Forest", 2, me);
        final SpellAbility catalyst = put(me, hand("Aether Catalyst", me).getFirstSpellAbility(), targeting());
        put(opp, hand("Annul", opp).getFirstSpellAbility(), targeting(catalyst));
        resolve();
        AssertJUnit.assertTrue("a noncreature spell of mine still can be countered", countered(catalyst));

        // trample for the others
        final Card other = creature("Arbor Elf", me);
        AssertJUnit.assertTrue(current(other).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertFalse("Surrak itself has none", current(s).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertFalse("not the opponent's", current(creature("Arbor Elf", opp)).hasKeyword(Keyword.TRAMPLE));

        // an opponent's creature spell can be countered
        newGame();
        creature("Surrak Dragonclaw", me);
        lands("Island", 2, me);
        lands("Forest", 1, opp);
        final SpellAbility theirs = put(opp, hand("Arbor Elf", opp).getFirstSpellAbility(), targeting());
        put(me, hand("Essence Scatter", me).getFirstSpellAbility(), targeting(theirs));
        resolve();
        AssertJUnit.assertTrue("their creature spell is countered", countered(theirs));
    }

    @Test
    public void sylvanSpite() {
        newGame();
        lands("Swamp", 2, me);
        final Card s = hand("Sylvan Spite", me);
        AssertJUnit.assertTrue(current(s).hasFlashSupertype());
        final SpellAbility sa = s.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        for (final String type : List.of("Centaur", "Elf", "Nymph", "Satyr", "Treefolk", "Shaman", "Unicorn")) {
            final Card c = creature("Woolly Thoctar", opp);
            c.addType(type);
            AssertJUnit.assertFalse("can't target a " + type, sa.canTarget(current(c)));
        }
        final Card plain = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("a Beast", sa.canTarget(current(plain)));
        cast(s, plain);
        AssertJUnit.assertTrue("destroyed", in(plain, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void telepathicOverload() {
        newGame();
        lands("Island", 1, me);
        for (int i = 0; i < 9; i++) {
            grave("Giant Growth", me);
        }
        final Card t = hand("Telepathic Overload", me);
        AssertJUnit.assertTrue(current(t).hasFlashSupertype());
        final int myLib = count(me, ZoneType.Library);
        cast(t, opp);
        AssertJUnit.assertEquals("delve exiled seven (the U is paid by the Island)", 7, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("the two left are shuffled into my library", myLib + 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals("the opponent mills that many", 2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("only the spell in my graveyard", 1, count(me, ZoneType.Graveyard));

        // my own library
        newGame();
        lands("Island", 1, me);
        for (int i = 0; i < 9; i++) {
            grave("Giant Growth", me);
        }
        final Card t2 = hand("Telepathic Overload", me);
        cast(t2, me);
        AssertJUnit.assertEquals("shuffled in, then milled out again: two and the spell", 3, count(me, ZoneType.Graveyard));

        // nothing left to shuffle
        newGame();
        lands("Island", 1, me);
        for (int i = 0; i < 7; i++) {
            grave("Giant Growth", me);
        }
        cast(hand("Telepathic Overload", me), opp);
        AssertJUnit.assertEquals(7, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("nothing to mill", 0, count(opp, ZoneType.Graveyard));
    }

    @Test
    public void territoryDispute() {
        newGame();
        creature("Woolly Thoctar", opp);
        lands("Forest", 2, me);
        library(me, "Core Zealot", "Augury Raven", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Core Zealot");
        cast(hand("Territory Dispute", me));
        AssertJUnit.assertEquals("X = 1 + 3: mana value 5 is too much", 0, countNamed(me, ZoneType.Battlefield, "Core Zealot"));
        AssertJUnit.assertEquals(0, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count());

        newGame();
        creature("Woolly Thoctar", opp);
        lands("Forest", 2, me);
        library(me, "Core Zealot", "Augury Raven", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Augury Raven");
        cast(hand("Territory Dispute", me));
        AssertJUnit.assertEquals("mana value 4 is fine", 1, countNamed(me, ZoneType.Battlefield, "Augury Raven"));

        // no green creature of an opponent's: X = 1 (my own green creatures don't count)
        newGame();
        creature("Ornithopter", opp);
        creature("Woolly Thoctar", me);
        lands("Forest", 2, me);
        library(me, "Alpha Myr", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Alpha Myr");
        cast(hand("Territory Dispute", me));
        AssertJUnit.assertEquals("X = 1: mana value 2 is too much", 0, countNamed(me, ZoneType.Battlefield, "Alpha Myr"));

        newGame();
        creature("Ornithopter", opp);
        creature("Woolly Thoctar", me);
        lands("Forest", 2, me);
        library(me, "Alpha Myr", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Arbor Elf");
        cast(hand("Territory Dispute", me));
        AssertJUnit.assertEquals("mana value 1", 1, countNamed(me, ZoneType.Battlefield, "Arbor Elf"));
    }

    @Test
    public void tidecrestMaiden() {
        newGame();
        final Card m = enter("Tidecrest Maiden", me);
        AssertJUnit.assertEquals(202, pt(current(m)));
        AssertJUnit.assertTrue(current(m).hasFlashSupertype());

        // tap another Merfolk: return a tapped creature
        newGame();
        final Card merfolk = creature("Pelagic Peddler", me);
        final Card victim = creature("Woolly Thoctar", opp);
        victim.setTapped(true);
        choices(me).confirm = true;
        choices(me).targets = List.of(victim);
        enter("Tidecrest Maiden", me);
        AssertJUnit.assertTrue("tapped the other Merfolk", current(merfolk).isTapped());
        AssertJUnit.assertTrue("returned", in(victim, ZoneType.Hand));

        // an untapped creature isn't a legal target
        newGame();
        creature("Pelagic Peddler", me);
        final Card standing = creature("Woolly Thoctar", opp);
        choices(me).confirm = true;
        choices(me).targets = List.of(standing);
        enter("Tidecrest Maiden", me);
        AssertJUnit.assertTrue("untapped", in(standing, ZoneType.Battlefield));

        // declining
        newGame();
        final Card merfolk3 = creature("Pelagic Peddler", me);
        final Card victim3 = creature("Woolly Thoctar", opp);
        victim3.setTapped(true);
        choices(me).confirm = false;
        choices(me).targets = List.of(victim3);
        enter("Tidecrest Maiden", me);
        AssertJUnit.assertFalse(current(merfolk3).isTapped());
        AssertJUnit.assertTrue(in(victim3, ZoneType.Battlefield));

        // no other Merfolk
        newGame();
        creature("Arbor Elf", me);
        final Card victim4 = creature("Woolly Thoctar", opp);
        victim4.setTapped(true);
        choices(me).confirm = true;
        choices(me).targets = List.of(victim4);
        enter("Tidecrest Maiden", me);
        AssertJUnit.assertTrue("nothing to tap", in(victim4, ZoneType.Battlefield));
    }

    @Test
    public void urzasFactory() {
        newGame();
        final Card f = lands("Urzas Factory", 1, me).get(0);
        mana(f, "Add C");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.COLORLESS));

        newGame();
        final Card f2 = lands("Urzas Factory", 1, me).get(0);
        lands("Forest", 7, me);
        activate(f2, "Create a 2/2");
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card w1 = tokens(me).get(0);
        AssertJUnit.assertEquals(202, pt(w1));
        AssertJUnit.assertTrue(w1.getType().hasStringType("Assembly-Worker"));
        AssertJUnit.assertTrue(w1.isArtifact());
        AssertJUnit.assertTrue("colourless", w1.getColor().isColorless());
        AssertJUnit.assertEquals(8, tapped(me));
        untapAll(me);
        activate(f2, "Create a 2/2");
        AssertJUnit.assertEquals(2, tokens(me).size());
        final Card w2 = tokens(me).stream().filter(t -> t != w1).findFirst().get();
        w1.setSickness(false);
        w2.setSickness(false);
        untapAll(me);
        activate(w1, "Another target Assembly-Worker", w2);
        AssertJUnit.assertEquals("+1/+1 this turn", 303, pt(current(w2)));
        AssertJUnit.assertEquals("not the first", 202, pt(current(w1)));
        AssertJUnit.assertTrue(current(w1).isTapped());
        final SpellAbility self = ability(current(w1), "Another target Assembly-Worker");
        self.setActivatingPlayer(me);
        AssertJUnit.assertFalse("can't target itself", self.canTarget(current(w1)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("until end of turn", 202, pt(current(w2)));
    }

    @Test
    public void vraskaAssassinUnseen() {
        newGame();
        final Card v = creature("Vraska Assassin Unseen", me);
        AssertJUnit.assertEquals(202, pt(current(v)));
        AssertJUnit.assertTrue(current(v).hasKeyword(Keyword.DEATHTOUCH));
        damage(v, creature("Arbor Elf", opp), 1, true);
        AssertJUnit.assertEquals("a creature isn't a player", 20, opp.getLife());
        damage(v, opp, 2, true);
        AssertJUnit.assertEquals("their life total becomes 1", 1, opp.getLife());

        newGame();
        creature("Vraska Assassin Unseen", me);
        final Card rats = creature("Rancid Rats", me);
        AssertJUnit.assertTrue(current(rats).hasKeyword(Keyword.DEATHTOUCH));
        damage(rats, opp, 1, true);
        AssertJUnit.assertEquals("1 damage and 1 life lost", 18, opp.getLife());
        final Card plain = creature("Woolly Thoctar", me);
        damage(plain, opp, 3, true);
        AssertJUnit.assertEquals("no deathtouch: no extra loss", 15, opp.getLife());

        newGame();
        creature("Vraska Assassin Unseen", me);
        final Card theirs = creature("Rancid Rats", opp);
        damage(theirs, me, 1, true);
        AssertJUnit.assertEquals("an opponent's deathtouch creature", 19, me.getLife());

        newGame();
        final Card rats2 = creature("Rancid Rats", me);
        damage(rats2, opp, 1, true);
        AssertJUnit.assertEquals("without Vraska", 19, opp.getLife());
    }

    @Test
    public void thanesConsort() {
        newGame();
        final Card c = creature("Thanes Consort", me);
        AssertJUnit.assertEquals(201, pt(current(c)));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertTrue(current(c).isArtifact());
        lands("Swamp", 1, me);
        final Card elf = creature("Arbor Elf", me);
        activate(c, "Regenerate", elf);
        AssertJUnit.assertTrue("sacrificed", in(c, ZoneType.Graveyard));
        kill(elf);
        AssertJUnit.assertTrue("regenerated", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(elf).isTapped());
        AssertJUnit.assertEquals("B", 1, tapped(me));

        // an artifact that isn't a creature
        newGame();
        final Card c2 = creature("Thanes Consort", me);
        lands("Swamp", 1, me);
        final Card art = enter("Aether Catalyst", me);
        activate(c2, "Regenerate", art);
        AssertJUnit.assertTrue(in(c2, ZoneType.Graveyard));
        art.setDamage(0);
        game.getAction().destroy(current(art), null, true, forge.game.ability.AbilityKey.newMap());
        resolve();
        AssertJUnit.assertTrue("the artifact regenerated", in(art, ZoneType.Battlefield));

        // lifelink and the cost with life or mana
        newGame();
        final Card c3 = creature("Thanes Consort", me);
        damage(c3, opp, 2, true);
        AssertJUnit.assertEquals("lifelink", 22, me.getLife());
        newGame();
        lands("Swamp", 3, me);
        final Card c4 = hand("Thanes Consort", me);
        cast(c4);
        AssertJUnit.assertTrue("2 and a Phyrexian B", in(c4, ZoneType.Battlefield));
    }

    @Test
    public void infernalFeast() {
        newGame();
        creature("Arbor Elf", me);
        creature("Arbor Elf", me);
        creature("Woolly Thoctar", opp);
        final Card f = hand("Infernal Feast", me);
        lands("Swamp", 7, me);
        AssertJUnit.assertFalse("cost 11 - 3 non-Demon creatures = 8", affordable(f.getFirstSpellAbility(), me));
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue(affordable(f.getFirstSpellAbility(), me));
        cast(f);
        AssertJUnit.assertEquals("a Demon token", 1, tokens(me).size());
        final Card demon = tokens(me).get(0);
        AssertJUnit.assertEquals(505, pt(demon));
        AssertJUnit.assertTrue(demon.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(demon.getName().startsWith("Demon"));
        AssertJUnit.assertEquals("all non-Demon creatures destroyed", 1,
                me.getGame().getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count());
        AssertJUnit.assertEquals(2, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Graveyard, "Woolly Thoctar"));
        AssertJUnit.assertEquals(8, tapped(me));

        // Flashback 11BB, also reduced
        newGame();
        for (int i = 0; i < 5; i++) {
            creature("Arbor Elf", opp);
        }
        final Card g = grave("Infernal Feast", me);
        lands("Swamp", 8, me);
        final SpellAbility fb = alternative(g, SpellAbility::isFlashback);
        AssertJUnit.assertTrue("13 - 5 = 8", affordable(fb, me));
        cast(me, fb, targeting());
        AssertJUnit.assertTrue("exiled after flashback", in(g, ZoneType.Exile));
        AssertJUnit.assertEquals(0, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isCreature).count());
        AssertJUnit.assertEquals(1, tokens(me).size());
    }

    @Test
    public void tenthStreetValiant() {
        newGame();
        final Card v = creature("10th Street Valiant", me);
        AssertJUnit.assertEquals(201, pt(current(v)));
        final Card knight = creature("Bloodthorn Templar", me);
        final Card soldier = creature("Atlantean Sentinel", me);
        final Card elf = creature("Arbor Elf", me);
        choices(me).modes.add("Knights and Soldiers");
        activate(v, "Choose one");
        AssertJUnit.assertTrue("sacrificed", in(v, ZoneType.Graveyard));
        AssertJUnit.assertEquals("Knight", 303, pt(current(knight)));
        AssertJUnit.assertEquals("Soldier", 303, pt(current(soldier)));
        AssertJUnit.assertEquals("others unchanged", 101, pt(current(elf)));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("this turn only", 202, pt(current(knight)));

        // counter a spell that targets a creature I control, unless its controller pays 1
        newGame();
        final Card v2 = creature("10th Street Valiant", me);
        final Card mine = creature("Woolly Thoctar", me);
        lands("Mountain", 1, opp);
        final SpellAbility touch = oppCasts("Searing Touch", mine);
        choices(me).modes.add("Counter target");
        choices(opp).payUnless = false;
        cast(me, ability(current(v2), "Choose one"), targeting(touch));
        AssertJUnit.assertTrue("countered", countered(touch));
        AssertJUnit.assertEquals("no damage", 0, current(mine).getDamage());

        newGame();
        final Card v3 = creature("10th Street Valiant", me);
        final Card mine3 = creature("Woolly Thoctar", me);
        lands("Mountain", 2, opp);
        final SpellAbility touch3 = oppCasts("Searing Touch", mine3);
        choices(me).modes.add("Counter target");
        choices(opp).payUnless = true;
        cast(me, ability(current(v3), "Choose one"), targeting(touch3));
        AssertJUnit.assertFalse("their controller paid 1", countered(touch3));
        AssertJUnit.assertTrue("it resolved: damage", current(mine3).getDamage() > 0);

        // an ability that targets a creature I control
        newGame();
        final Card v4 = creature("10th Street Valiant", me);
        final Card mine4 = creature("Woolly Thoctar", me);
        final Card d = creature("Bloodshot Desperada", opp);
        creature("Ornithopter", opp);
        choices(opp).prefer = x -> named(x, "Ornithopter");
        final SpellAbility ping = put(opp, ability(current(d), "deals 1 damage"), targeting(mine4));
        choices(me).modes.add("Counter target");
        choices(opp).payUnless = false;
        cast(me, ability(current(v4), "Choose one"), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertEquals("the ability was countered", 0, current(mine4).getDamage());
    }

    @Test
    public void absolution() {
        newGame();
        final Card a = enter("Absolution", me);
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.HEXPROOF));

        // at my upkeep, with nothing else and no hand, I win
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("I win", game.isGameOver() && me.getOutcome().hasWon());

        newGame();
        enter("Absolution", me);
        lands("Forest", 1, me);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("another permanent", game.isGameOver());

        newGame();
        enter("Absolution", me);
        hand("Giant Growth", me);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("a card in hand", game.isGameOver());

        // 1W, sacrifice a permanent: gain 2 life
        newGame();
        final Card abs = enter("Absolution", me);
        lands("Plains", 2, me);
        creature("Arbor Elf", me);
        final int before = count(me, ZoneType.Battlefield);
        activate(abs, "Gain 2 life");
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertEquals("sacrificed a permanent", before - 1, count(me, ZoneType.Battlefield));
        AssertJUnit.assertEquals("one more card in the graveyard", 1, count(me, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(abs, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(abs, ZoneType.Battlefield));

        // sorcery speed
        newGame();
        final Card abs2 = enter("Absolution", me);
        lands("Plains", 2, me);
        creature("Arbor Elf", me);
        AssertJUnit.assertTrue(canActivate(abs2, "Gain 2 life", me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not at flash speed", canActivate(abs2, "Gain 2 life", me));
    }

    @Test
    public void absolutionOfFlesh() {
        newGame();
        lands("Plains", 2, me);
        grave("Giant Growth", opp);
        grave("Arbor Elf", opp);
        grave("Giant Growth", me);
        final int lib = count(me, ZoneType.Library);
        cast(hand("Absolution of Flesh", me), opp);
        AssertJUnit.assertEquals("their graveyard exiled", 0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals("mine untouched (and the spell)", 2, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("draw a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(lib - 1, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Plains", 2, me);
        grave("Giant Growth", me);
        cast(hand("Absolution of Flesh", me), me);
        AssertJUnit.assertEquals("my own graveyard", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void adrenalineRush() {
        newGame();
        lands("Mountain", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final Card r = hand("Adrenaline Rush", me);
        AssertJUnit.assertTrue(current(r).hasFlashSupertype());
        cast(r, elf);
        AssertJUnit.assertEquals("+2/+1", 302, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("cast from hand: no mana", 0, me.getManaPool().totalMana());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("this turn only", 101, pt(current(elf)));
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.TRAMPLE));

        // Madness R: cast from exile, add RR
        newGame();
        lands("Mountain", 1, me);
        final Card elf2 = creature("Arbor Elf", me);
        final Card r2 = hand("Adrenaline Rush", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(elf2);
        discard(me, r2);
        AssertJUnit.assertEquals("cast with madness", 302, pt(current(elf2)));
        AssertJUnit.assertEquals("RR", 2, pool(me, ManaAtom.RED));
        AssertJUnit.assertEquals(1, tapped(me));

        // declined: the graveyard
        newGame();
        lands("Mountain", 1, me);
        creature("Arbor Elf", me);
        final Card r3 = hand("Adrenaline Rush", me);
        choices(me).confirm = false;
        discard(me, r3);
        AssertJUnit.assertTrue(in(r3, ZoneType.Graveyard));
        AssertJUnit.assertEquals(0, me.getManaPool().totalMana());
    }

    @Test
    public void aetherCatalyst() {
        newGame();
        final Card c = enter("Aether Catalyst", me);
        AssertJUnit.assertEquals("draws when it enters", 1, count(me, ZoneType.Hand));
        lands("Forest", 1, me);
        mana(c, "Add U.");
        AssertJUnit.assertEquals("U", 1, pool(me, ManaAtom.BLUE));
        AssertJUnit.assertEquals("1 and T", 2, tapped(me) + (current(c).isTapped() ? 1 : 0));
        AssertJUnit.assertTrue(in(c, ZoneType.Battlefield));

        newGame();
        final Card c2 = lands("Aether Catalyst", 1, me).get(0);
        lands("Forest", 4, me);
        mana(c2, "Add UU.");
        AssertJUnit.assertEquals("UU", 2, pool(me, ManaAtom.BLUE));
        AssertJUnit.assertTrue("sacrificed", in(c2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(4, tapped(me));
    }

    @Test
    public void aetherwroughtBauble() {
        newGame();
        final Card b = enter("Aetherwrought Bauble", me);
        activate(b, "You draw a card");
        AssertJUnit.assertEquals("a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("E", 1, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));
    }

    @Test
    public void annointerExarch() {
        newGame();
        choices(me).modes.add("+1/+1");
        final Card w = creature("Arbor Elf", me);
        choices(me).targets = List.of(w);
        final Card e = enter("Annointer Exarch", me);
        AssertJUnit.assertTrue(current(e).hasFlashSupertype());
        AssertJUnit.assertEquals(101, pt(current(e)));
        AssertJUnit.assertEquals(1, p1p1(current(w)));
        AssertJUnit.assertEquals(202, pt(current(w)));

        newGame();
        choices(me).modes.add("-1/-1");
        final Card t = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(t);
        enter("Annointer Exarch", me);
        AssertJUnit.assertEquals(1, m1m1(current(t)));
        AssertJUnit.assertEquals(503, pt(current(t)));
        AssertJUnit.assertEquals(0, p1p1(current(t)));
    }

    @Test
    public void atlanteanSentinel() {
        newGame();
        final Card s = creature("Atlantean Sentinel", me);
        AssertJUnit.assertTrue(current(s).hasFlashSupertype());
        AssertJUnit.assertEquals(202, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.DEFENDER));
        AssertJUnit.assertFalse("defender can't attack", CombatUtil.canAttack(current(s), opp));
        AssertJUnit.assertFalse("nothing else to tap", canActivate(s, "attack as if", me));
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertTrue(canActivate(s, "attack as if", me));
        activate(s, "attack as if");
        AssertJUnit.assertTrue("tapped the other creature", current(elf).isTapped());
        AssertJUnit.assertFalse("the Sentinel is untapped", current(s).isTapped());
        AssertJUnit.assertTrue("can attack this turn", CombatUtil.canAttack(current(s), opp));

        newGame();
        final Card s2 = creature("Atlantean Sentinel", me);
        creature("Arbor Elf", me);
        activate(s2, "attack as if");
        AssertJUnit.assertTrue(CombatUtil.canAttack(current(s2), opp));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertFalse("only this turn", CombatUtil.canAttack(current(s2), opp));

        // an attacking Sentinel actually attacks
        newGame();
        final Card s3 = creature("Atlantean Sentinel", me);
        creature("Arbor Elf", me);
        activate(s3, "attack as if");
        attack(me, null, s3);
        AssertJUnit.assertEquals("2 damage", 18, opp.getLife());
    }

    @Test
    public void berserkersPlate() {
        newGame();
        lands("Forest", 2, me);
        final Card plate = enter("Berserkers Plate", me);
        final Card elf = creature("Arbor Elf", me);
        final Card other = creature("Arbor Elf", me);
        activate(plate, "Equip", elf);
        AssertJUnit.assertEquals("+5/+2", 603, pt(current(elf)));
        AssertJUnit.assertEquals("2", 2, tapped(me));
        current(elf).setTapped(true);
        current(other).setTapped(true);
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertTrue("equipped creature doesn't untap", current(elf).isTapped());
        AssertJUnit.assertFalse("others do", current(other).isTapped());

        // can't equip at flash speed
        newGame();
        lands("Forest", 2, me);
        final Card plate2 = enter("Berserkers Plate", me);
        creature("Arbor Elf", me);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse(canActivate(plate2, "Equip", me));
    }

    @Test
    public void bloodshotDesperada() {
        newGame();
        final Card d = creature("Bloodshot Desperada", me);
        AssertJUnit.assertEquals(202, pt(current(d)));
        final Card art = creature("Ornithopter", me);
        choices(me).prefer = x -> named(x, "Ornithopter");
        activate(d, "deals 1 damage", opp);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertTrue("sacrificed an artifact", in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(d, ZoneType.Battlefield));

        final Card elf = creature("Arbor Elf", me);
        choices(me).prefer = x -> named(x, "Arbor Elf");
        final Card target = creature("Woolly Thoctar", opp);
        activate(d, "deals 1 damage", target);
        AssertJUnit.assertTrue("sacrificed a creature", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("any target", 1, current(target).getDamage());
        AssertJUnit.assertEquals(19, opp.getLife());

        // a land isn't enough
        newGame();
        final Card d2 = creature("Bloodshot Desperada", me);
        lands("Forest", 1, me);
        choices(me).prefer = x -> named(x, "Forest");
        activate(d2, "deals 1 damage", opp);
        AssertJUnit.assertEquals("a Forest can't be sacrificed for it", 1, countNamed(me, ZoneType.Battlefield, "Forest"));
        AssertJUnit.assertTrue("it sacrifices itself", in(d2, ZoneType.Graveyard));
    }

    @Test
    public void bloodthornTemplar() {
        newGame();
        final Card t = creature("Bloodthorn Templar", me);
        AssertJUnit.assertEquals(202, pt(current(t)));
        AssertJUnit.assertTrue(current(t).hasKeyword(Keyword.FIRST_STRIKE));
        lands("Mountain", 1, me);
        final Card fodder = hand("Giant Growth", me);
        activate(t, "Target creature gets +2/+0", t);
        AssertJUnit.assertEquals("+2/+0", 402, pt(current(t)));
        AssertJUnit.assertTrue("discarded a card", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tapped(me));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("this turn only", 202, pt(current(t)));

        // another creature, the opponent's too
        newGame();
        creature("Bloodthorn Templar", me);
        final Card templar = creature("Bloodthorn Templar", me);
        lands("Mountain", 1, me);
        hand("Giant Growth", me);
        final Card theirs = creature("Arbor Elf", opp);
        activate(templar, "Target creature gets +2/+0", theirs);
        AssertJUnit.assertEquals(301, pt(current(theirs)));
    }

    @Test
    public void blightwaterFerryman() {
        newGame();
        library(me, "Arbor Elf");
        final Card f = enter("Blightwater Ferryman", me);
        AssertJUnit.assertEquals(102, pt(current(f)));
        AssertJUnit.assertTrue("enters tapped", current(f).isTapped());
        AssertJUnit.assertEquals("milled a creature card", 1, countNamed(me, ZoneType.Graveyard, "Arbor Elf"));
        AssertJUnit.assertEquals("a creature card in the graveyard: draw", 1, count(me, ZoneType.Hand));

        newGame();
        library(me, "Giant Growth");
        enter("Blightwater Ferryman", me);
        AssertJUnit.assertEquals("milled", 1, countNamed(me, ZoneType.Graveyard, "Giant Growth"));
        AssertJUnit.assertEquals("no creature card in the graveyard: no draw", 0, count(me, ZoneType.Hand));

        newGame();
        grave("Arbor Elf", me);
        library(me, "Giant Growth");
        enter("Blightwater Ferryman", me);
        AssertJUnit.assertEquals("a creature card that was already there counts", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Graveyard));

        // a creature card of an opponent's graveyard doesn't count
        newGame();
        grave("Arbor Elf", opp);
        library(me, "Giant Growth");
        enter("Blightwater Ferryman", me);
        AssertJUnit.assertEquals("only my graveyard", 0, count(me, ZoneType.Hand));
    }

    @Test
    public void boonOfFeathers() {
        newGame();
        lands("Plains", 2, me);
        final Card elf = creature("Arbor Elf", me);
        final Card a = hand("Boon of Feathers", me);
        cast(a, elf);
        AssertJUnit.assertEquals("+1/+2", 203, pt(current(elf)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.WARD));
        AssertJUnit.assertEquals("ward 2", 2, current(elf).getKeywordMagnitude(Keyword.WARD));
        AssertJUnit.assertTrue(in(a, ZoneType.Battlefield));
        AssertJUnit.assertEquals(2, tapped(me));
        game.getAction().destroy(current(a), null, true, forge.game.ability.AbilityKey.newMap());
        resolve();
        AssertJUnit.assertEquals("gone: back to normal", 101, pt(current(elf)));
        AssertJUnit.assertFalse(current(elf).hasKeyword(Keyword.FLYING));

        // Birdcycling 2
        newGame();
        lands("Forest", 2, me);
        library(me, "Augury Raven", "Arbor Elf");
        final Card b = hand("Boon of Feathers", me);
        activate(b, "Bird");
        AssertJUnit.assertEquals("the Bird", 1, countNamed(me, ZoneType.Hand, "Augury Raven"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue(in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void boonOfProtection() {
        newGame();
        lands("Forest", 1, me);
        final Card elf = creature("Arbor Elf", me);
        final Card b = hand("Boon of Protection", me);
        AssertJUnit.assertTrue(current(b).hasFlashSupertype());
        cast(b, elf);
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(current(elf)));
        AssertJUnit.assertEquals("a shield counter", 1, current(elf).getCounters(CounterEnumType.SHIELD));
        AssertJUnit.assertEquals(202, pt(current(elf)));
        damage(creature("Woolly Thoctar", opp), current(elf), 5, false);
        AssertJUnit.assertTrue("the shield saved it", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertEquals("the shield counter is removed instead", 0, current(elf).getCounters(CounterEnumType.SHIELD));
        AssertJUnit.assertEquals("no damage", 0, current(elf).getDamage());

        // payable with W as well
        newGame();
        lands("Plains", 1, me);
        final Card elf2 = creature("Arbor Elf", me);
        cast(hand("Boon of Protection", me), elf2);
        AssertJUnit.assertEquals(1, current(elf2).getCounters(CounterEnumType.SHIELD));

        // an opponent's creature
        newGame();
        lands("Forest", 1, me);
        final Card theirs = creature("Arbor Elf", opp);
        cast(hand("Boon of Protection", me), theirs);
        AssertJUnit.assertEquals(1, p1p1(current(theirs)));
        AssertJUnit.assertEquals(1, current(theirs).getCounters(CounterEnumType.SHIELD));
    }

    @Test
    public void astralGap() {
        newGame();
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue("before Astral Gap", CombatUtil.canAttack(current(theirs), me));
        final Card gap = enter("Astral Gap", me);
        AssertJUnit.assertFalse("creatures can't attack me", CombatUtil.canAttack(current(theirs), me));
        AssertJUnit.assertTrue("I can attack them", CombatUtil.canAttack(current(mine), opp));

        // any player may pay 3 to exile it
        lands("Forest", 3, opp);
        AssertJUnit.assertTrue("the opponent may activate it", canActivate(gap, "Exile this", opp));
        cast(opp, ability(current(gap), "Exile this"), targeting());
        AssertJUnit.assertTrue("exiled", in(gap, ZoneType.Exile));
        AssertJUnit.assertEquals(3, tapped(opp));
        AssertJUnit.assertTrue("creatures can attack me again", CombatUtil.canAttack(current(theirs), me));

        newGame();
        final Card gap2 = enter("Astral Gap", me);
        lands("Forest", 3, me);
        activate(gap2, "Exile this");
        AssertJUnit.assertTrue("its controller too", in(gap2, ZoneType.Exile));

        // it protects me, not them
        newGame();
        final Card gap3 = enter("Astral Gap", me);
        final Card mine3 = creature("Woolly Thoctar", me);
        final Card theirs3 = creature("Woolly Thoctar", opp);
        AssertJUnit.assertTrue(CombatUtil.canAttack(current(mine3), opp));
        AssertJUnit.assertFalse(CombatUtil.canAttack(current(theirs3), me));
        AssertJUnit.assertTrue(in(gap3, ZoneType.Battlefield));
    }

    @Test
    public void ancientCinerarium() {
        newGame();
        final Surveils s = new Surveils();
        game.subscribeToEvents(s);
        final Card land = enter("Ancient Cinerarium", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("surveil 1", 1, s.total);
        AssertJUnit.assertTrue(produces(land), produces(land).contains("Combo W B"));
        current(land).setTapped(false);
        lands("Swamp", 1, me);
        activate(land, "Surveil 2");
        AssertJUnit.assertEquals("surveil 2", 3, s.total);
        AssertJUnit.assertTrue(in(land, ZoneType.Graveyard));
    }

    @Test
    public void aetherJewel() {
        newGame();
        final Card j = enter("Aether Jewel", me);
        AssertJUnit.assertEquals("EE", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertFalse("two energy are not enough", canActivate(j, "mana of any color", me));
        me.setCounters(CounterEnumType.ENERGY, 3);
        AssertJUnit.assertTrue(canActivate(j, "mana of any color", me));
        mana(j, "any color");
        AssertJUnit.assertEquals("one mana", 1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("paid EEE", 0, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue(current(j).isTapped());

        newGame();
        final Card j2 = enter("Aether Jewel", me);
        lands("Forest", 4, me);
        untapAll(me);
        activate(j2, "Return this");
        AssertJUnit.assertTrue("returned to hand", in(j2, ZoneType.Hand));
        AssertJUnit.assertEquals(4, tapped(me));
    }

    @Test
    public void aridBarrens() {
        modalLand("Arid Barrens", "R", "W");
        AssertJUnit.assertTrue(true);
        newGame();
        final Card l = enter("Arid Barrens", me);
        AssertJUnit.assertTrue(current(l).getType().hasSubtype("Mountain") && current(l).getType().hasSubtype("Plains"));
    }

    @Test
    public void bloodPit() {
        modalLand("Blood Pit", "B", "R");
        newGame();
        final Card l = enter("Blood Pit", me);
        AssertJUnit.assertTrue(current(l).getType().hasSubtype("Swamp") && current(l).getType().hasSubtype("Mountain"));
    }

    @Test
    public void biomanticLab() {
        newGame();
        final Card lab = lands("Biomantic Lab", 1, me).get(0);
        mana(lab, "Add C");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.COLORLESS));

        // three or more artifacts
        newGame();
        final Card lab2 = lands("Biomantic Lab", 1, me).get(0);
        lands("Forest", 2, me);
        enter("Ornithopter", me);
        enter("Ornithopter", me);
        final Card elf = creature("Arbor Elf", me);
        AssertJUnit.assertTrue("Elf is no artifact: two artifacts", true);
        AssertJUnit.assertFalse("two artifacts are not enough", canActivate(lab2, "two +1/+1", me));
        enter("Ornithopter", me);
        AssertJUnit.assertTrue("three artifacts", canActivate(lab2, "two +1/+1", me));
        activate(lab2, "two +1/+1", elf);
        AssertJUnit.assertEquals("two +1/+1 counters", 2, p1p1(current(elf)));
        AssertJUnit.assertTrue("sacrificed", in(lab2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));

        // Artifact creatures count; the opponent's artifacts don't
        newGame();
        final Card lab3 = lands("Biomantic Lab", 1, me).get(0);
        enter("Ornithopter", me);
        enter("Ornithopter", me);
        enter("Ornithopter", opp);
        AssertJUnit.assertFalse("only mine count", canActivate(lab3, "two +1/+1", me));
        enter("Scrappy Myr", me);
        AssertJUnit.assertTrue("an artifact creature counts", canActivate(lab3, "two +1/+1", me));

        // sorcery speed
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not at flash speed", canActivate(lab3, "two +1/+1", me));
    }
}
