package forge.tbld;

import forge.card.mana.ManaAtom;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.card.CounterType;
import forge.game.combat.Combat;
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
 * Placeholder cards from the old-decklist ranking, thirteenth batch (1-deck and unused cards of every colour): each
 * card's abilities played in an engine game and checked against its text.
 */
public class TbldDeckCards13Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Aetherworks Reactor",
            "Ageless Prince",
            "Archdemon of Murmers",
            "Bastion Buster",
            "Brain Drain",
            "Brass Hart",
            "Bridge Brute",
            "Brine Drinker",
            "Bustling Port",
            "Cackling Toady",
            "Call of Duty",
            "Call of the Clocktower",
            "Carnarium Guildmage",
            "Celestial Purification",
            "Celestial Tutor",
            "Civic Spires",
            "Coldwater Paladin",
            "Clutching Gloom",
            "Condenser Depot",
            "Conversion Module",
            "Court Guildmage",
            "Crushing Assault",
            "Crystal Prism",
            "Cursory Glance",
            "Deeproot Guerrilla",
            "Deliver from Death",
            "Denmother Beast",
            "Disconnect",
            "Divine Mishap",
            "Dream Rupture",
            "Dregwater Tempest",
            "Duplicate",
            "Dwarven Alchemist",
            "Earthen Bauble",
            "Eddy Shaman",
            "Electrostatic Converter",
            "Enchanters Bauble",
            "Forger of Glory",
            "Formidable Chimera",
            "Fortress Institute",
            "Gallant Charge",
            "Garrison Guildmage",
            "Geo Survey",
            "Ghastly Spirit",
            "Graceful Seraph",
            "Grassland Stretch",
            "Graviton Pummeler",
            "Greenkeeper Congregation",
            "Gutsy Muskrat");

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

    /** The opponent targets the creature with Searing Touch (R); true if ward countered it and it took no damage. */
    private boolean wardCounters(final Card target, final int spareLands) {
        lands("Mountain", 1 + spareLands, opp);
        choices(opp).payUnless = true;
        final SpellAbility st = oppCasts("Searing Touch", current(target));
        resolve();
        return countered(st) && current(target).getDamage() == 0;
    }

    private static final java.util.function.Consumer<SpellAbility> EVERY_PART_AT(final forge.game.GameObject t) {
        return sa -> {
            for (SpellAbility s = sa; s != null; s = s.getSubAbility()) {
                if (s.usesTargeting() && s.canTarget(t) && s.getTargets().size() < s.getMaxTargets()) {
                    s.getTargets().add(t);
                }
            }
        };
    }

    // ---- tests ----------------------------------------------------------------------------------------------

    @Test
    public void aetherworksReactor() {
        newGame();
        final Card r = enter("Aetherworks Reactor", me);
        AssertJUnit.assertTrue(current(r).hasKeyword(Keyword.IMPROVISE));
        mana(r, "Add");
        AssertJUnit.assertEquals("CC", 2, me.getManaPool().getAmountOfColor((byte) ManaAtom.COLORLESS));
        me.getManaPool().clearPool(false);
        untapAll(me);
        lands("Swamp", 2, me);
        activate(r, "You get");
        AssertJUnit.assertEquals("two energy", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertTrue("taps", current(r).isTapped());
        AssertJUnit.assertEquals("pays 2", 2, tapped(me));
    }

    @Test
    public void coldwaterPaladin() {
        newGame();
        final Card p = creature("Coldwater Paladin", me);
        final Card o = creature("Arbor Elf", me);
        current(p).setSickness(false);
        current(o).setSickness(false);
        final Combat alone = new Combat(me);
        alone.addAttacker(current(p), opp);
        AssertJUnit.assertTrue("may attack alone", CombatUtil.validateAttackers(alone));
        final Combat together = new Combat(me);
        together.addAttacker(current(p), opp);
        together.addAttacker(current(o), opp);
        AssertJUnit.assertFalse("cannot attack with another", CombatUtil.validateAttackers(together));
        // blocking: alone only
        final Card a1 = creature("Woolly Thoctar", opp);
        final Card a2 = creature("Woolly Thoctar", opp);
        final Card b2 = creature("Arbor Elf", me);
        final Combat one = new Combat(opp);
        one.addAttacker(current(a1), me);
        one.addBlocker(current(a1), current(p));
        AssertJUnit.assertNull("may block alone", CombatUtil.validateBlocks(one, me));
        final Combat two = new Combat(opp);
        two.addAttacker(current(a1), me);
        two.addAttacker(current(a2), me);
        two.addBlocker(current(a1), current(p));
        two.addBlocker(current(a2), current(b2));
        AssertJUnit.assertNotNull("cannot block with another blocker", CombatUtil.validateBlocks(two, me));
        // landfall
        AssertJUnit.assertEquals(1, current(p).getNetPower());
        enter("Forest", me);
        AssertJUnit.assertEquals(1, p1p1(current(p)));
        enter("Forest", opp);
        AssertJUnit.assertEquals("only my lands", 1, p1p1(current(p)));
    }

    @Test
    public void agelessPrince() {
        newGame();
        lands("Mountain", 2, me);
        final Card p = creature("Ageless Prince", me);
        AssertJUnit.assertEquals(101, pt(current(p)));
        AssertJUnit.assertFalse("no menace yet", current(p).hasKeyword(Keyword.MENACE));
        AssertJUnit.assertFalse("the ability needs it renowned", canActivate(p, "Put a +1/+1 counter", me));
        attack(me, null, p);
        AssertJUnit.assertEquals("renown 1", 1, p1p1(current(p)));
        AssertJUnit.assertTrue(current(p).isRenowned());
        AssertJUnit.assertTrue("menace while renowned", current(p).hasKeyword(Keyword.MENACE));
        current(p).setTapped(false);
        hand("Ornithopter", me);
        AssertJUnit.assertTrue(canActivate(p, "Put a +1/+1 counter", me));
        activate(p, "Put a +1/+1 counter");
        AssertJUnit.assertEquals(2, p1p1(current(p)));
        AssertJUnit.assertEquals(303, pt(current(p)));
        AssertJUnit.assertTrue("first strike this turn", current(p).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals("discarded the card", 0, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Graveyard, "Ornithopter"));
        AssertJUnit.assertEquals("1R", 2, tapped(me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("first strike ends with the turn", current(p).hasKeyword(Keyword.FIRST_STRIKE));
    }

    @Test
    public void archdemonOfMurmers() {
        newGame();
        final Card a = creature("Archdemon of Murmers", me);
        AssertJUnit.assertEquals(606, pt(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.LIFELINK));
        AssertJUnit.assertFalse("can't block", CombatUtil.canBlock(creature("Arbor Elf", opp), current(a)));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("+1/+1 counter", 1, p1p1(current(a)));
        AssertJUnit.assertEquals("draws two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("loses 2 life", 18, me.getLife());
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals(2, p1p1(current(a)));
        AssertJUnit.assertEquals(16, me.getLife());

        // an opponent's spell doesn't trigger it
        newGame();
        final Card a2 = creature("Archdemon of Murmers", me);
        cast(hand("Ornithopter", opp));
        AssertJUnit.assertEquals(0, p1p1(current(a2)));
        AssertJUnit.assertEquals(20, me.getLife());

        // transmute BB: a card with mana value 6
        newGame();
        lands("Swamp", 2, me);
        final Card c = hand("Archdemon of Murmers", me);
        library(me, "Woolly Thoctar", "Brine Giant", "Ornithopter");
        choices(me).prefer = x -> named(x, "Brine Giant");
        activate(c, "Transmute");
        AssertJUnit.assertTrue("exiled from the hand", in(c, ZoneType.Exile));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Brine Giant"));
        AssertJUnit.assertEquals("BB", 2, tapped(me));
    }

    @Test
    public void bastionBuster() {
        newGame();
        final Card b = creature("Bastion Buster", me);
        AssertJUnit.assertEquals("no revolt: no counters", 204, pt(current(b)));
        final Card small = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("power 1 can't block it", CombatUtil.canBlock(current(b), current(small)));
        AssertJUnit.assertTrue("power 5 can", CombatUtil.canBlock(current(b), current(big)));

        newGame();
        final Card elf = creature("Arbor Elf", me);
        kill(elf);
        final Card b2 = enter("Bastion Buster", me);
        AssertJUnit.assertEquals("revolt: three counters", 3, p1p1(current(b2)));
        AssertJUnit.assertEquals(507, pt(current(b2)));

        // an opponent's permanent leaving doesn't count
        newGame();
        final Card oe = creature("Arbor Elf", opp);
        kill(oe);
        final Card b3 = enter("Bastion Buster", me);
        AssertJUnit.assertEquals(0, p1p1(current(b3)));
    }

    @Test
    public void brainDrain() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 3, me);
        hand("Ornithopter", opp);
        final Card chosen = hand("Woolly Thoctar", opp);
        hand("Arbor Elf", opp);
        choices(me).prefer = x -> x == chosen || named(x, "Woolly Thoctar");
        cast(hand("Brain Drain", me), opp);
        AssertJUnit.assertEquals("two cards discarded, one left", 1, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the card of my choice", in(chosen, ZoneType.Graveyard));
        AssertJUnit.assertEquals("2UB", 4, tapped(me));

        // one card: only that one
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 3, me);
        hand("Ornithopter", opp);
        cast(hand("Brain Drain", me), opp);
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Graveyard));

        // transmute UB: mana value 4
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card c = hand("Brain Drain", me);
        library(me, "Woolly Thoctar", "Akroan Conscriptor", "Ornithopter");
        choices(me).prefer = x -> named(x, "Akroan Conscriptor");
        activate(c, "Transmute");
        AssertJUnit.assertTrue(in(c, ZoneType.Exile));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Akroan Conscriptor"));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void brassHart() {
        newGame();
        final Card h = creature("Brass Hart", me);
        AssertJUnit.assertEquals(3, pt(current(h)) % 100);
        AssertJUnit.assertTrue(current(h).getType().hasSubtype("Elk"));
        AssertJUnit.assertTrue(current(h).isArtifact() && current(h).isCreature());
        mana(h, "any color");
        AssertJUnit.assertEquals("one mana", 1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue("taps", current(h).isTapped());
    }

    @Test
    public void bridgeBrute() {
        newGame();
        lands("Forest", 1, me);
        final Card b = creature("Bridge Brute", me);
        AssertJUnit.assertEquals(101, pt(current(b)));
        AssertJUnit.assertTrue(current(b).hasKeyword(Keyword.TRAMPLE));
        // regeneration for G
        activate(b, "Regenerate");
        kill(b);
        AssertJUnit.assertTrue("regenerated", in(b, ZoneType.Battlefield));
        AssertJUnit.assertTrue(current(b).isTapped());
        AssertJUnit.assertEquals(1, tapped(me));
        // without the shield it dies
        newGame();
        final Card b2 = creature("Bridge Brute", me);
        kill(b2);
        AssertJUnit.assertTrue(in(b2, ZoneType.Graveyard));
        // renown 2
        newGame();
        final Card b3 = creature("Bridge Brute", me);
        attack(me, null, b3);
        AssertJUnit.assertEquals("renown 2", 2, p1p1(current(b3)));
        AssertJUnit.assertEquals(303, pt(current(b3)));
        AssertJUnit.assertEquals(19, opp.getLife());
    }

    @Test
    public void brineDrinker() {
        newGame();
        final Card d = creature("Brine Drinker", me);
        AssertJUnit.assertEquals(101, pt(current(d)));
        AssertJUnit.assertTrue("ward 2: not paid with one spare land", wardCounters(d, 1));
        newGame();
        final Card d2 = creature("Brine Drinker", me);
        AssertJUnit.assertFalse("ward 2: paid with two spare lands", wardCounters(d2, 2));

        newGame();
        final Card a = creature("Brine Drinker", me);
        final Card b = creature("Brine Drinker", me);
        choices(me).targets = List.of(b);
        me.drawCards(1);
        resolve();
        AssertJUnit.assertEquals("each Drinker triggers: +1/+1 twice", 303, pt(current(b)));
        AssertJUnit.assertEquals(101, pt(current(a)));
        // an opponent drawing does nothing
        opp.drawCards(1);
        resolve();
        AssertJUnit.assertEquals(303, pt(current(b)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(b)));
    }

    @Test
    public void bustlingPort() {
        newGame();
        final Card port = lands("Bustling Port", 1, me).get(0);
        mana(port, "Add C");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.COLORLESS));
        newGame();
        final Card port2 = lands("Bustling Port", 1, me).get(0);
        lands("Island", 2, me);
        final Card theirs = lands("Forest", 1, opp).get(0);
        activate(port2, "Tap target land", theirs);
        AssertJUnit.assertTrue("their land is tapped", current(theirs).isTapped());
        AssertJUnit.assertEquals("one stun counter on it", 1, stun(current(theirs)));
        AssertJUnit.assertEquals("one stun counter on the Port", 1, stun(current(port2)));
        AssertJUnit.assertTrue(current(port2).isTapped());
        AssertJUnit.assertEquals("2 and T", 3, tapped(me));
    }

    @Test
    public void cacklingToady() {
        newGame();
        final Card ornithopter = hand("Ornithopter", me);
        final Card t = enter("Cackling Toady", me);
        AssertJUnit.assertEquals(101, pt(current(t)));
        AssertJUnit.assertTrue("discarded the only card at random", in(ornithopter, ZoneType.Graveyard));
        AssertJUnit.assertEquals("then drew", 1, count(me, ZoneType.Hand));
        // an empty hand: only the draw
        newGame();
        enter("Cackling Toady", me);
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard));
        // dies: 1 damage to any target
        newGame();
        final Card t2 = enter("Cackling Toady", me);
        choices(me).targets = List.of(opp);
        kill(t2);
        AssertJUnit.assertEquals(19, opp.getLife());
        newGame();
        final Card t3 = enter("Cackling Toady", me);
        final Card elf = creature("Arbor Elf", opp);
        choices(me).targets = List.of(elf);
        kill(t3);
        AssertJUnit.assertTrue("1 damage kills the Elf", in(elf, ZoneType.Graveyard));
    }

    @Test
    public void callOfDuty() {
        newGame();
        lands("Plains", 2, me);
        final Card c = hand("Call of Duty", me);
        cast(c);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card k = tokens(me).get(0);
        AssertJUnit.assertEquals(202, pt(k));
        AssertJUnit.assertTrue(k.getType().hasSubtype("Human") && k.getType().hasSubtype("Knight"));
        AssertJUnit.assertTrue("exalted", k.hasKeyword(Keyword.EXALTED));
        AssertJUnit.assertTrue("without buyback it goes to the graveyard", in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Plains", 5, me);
        final Card c2 = hand("Call of Duty", me);
        cast(me, withOptionalCosts(c2), targeting());
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue("buyback 2W: back in the hand", in(c2, ZoneType.Hand));
        AssertJUnit.assertEquals("1W and 2W", 5, tapped(me));
    }

    @Test
    public void callOfTheClocktower() {
        newGame();
        lands("Island", 2, me);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        creature("Ornithopter", opp);
        final int lib = count(opp, ZoneType.Library);
        cast(hand("Call of the Clocktower", me), opp);
        AssertJUnit.assertEquals("four cards for each of my two artifacts", lib - 8, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(8, count(opp, ZoneType.Graveyard));

        newGame();
        lands("Island", 2, me);
        creature("Ornithopter", opp);
        cast(hand("Call of the Clocktower", me), opp);
        AssertJUnit.assertEquals("no artifacts of mine: nothing", 10, count(opp, ZoneType.Library));

        newGame();
        lands("Island", 2, me);
        creature("Ornithopter", me);
        final int mine = count(me, ZoneType.Library);
        cast(hand("Call of the Clocktower", me), me);
        AssertJUnit.assertEquals("it can target me", mine - 4, count(me, ZoneType.Library));
    }

    @Test
    public void carnariumGuildmage() {
        newGame();
        lands("Swamp", 1, me);
        final Card g = creature("Carnarium Guildmage", me);
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals(202, pt(current(g)));
        activate(g, "loses 3 life", opp);
        AssertJUnit.assertEquals("target player loses 3 life", 17, opp.getLife());
        AssertJUnit.assertEquals("a creature was sacrificed", 1, me.getCreaturesInPlay().size());
        AssertJUnit.assertEquals(1, tapped(me));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Graveyard));

        // a player of my choice, including me
        newGame();
        lands("Swamp", 1, me);
        final Card g2 = creature("Carnarium Guildmage", me);
        creature("Arbor Elf", me);
        activate(g2, "loses 3 life", me);
        AssertJUnit.assertEquals(17, me.getLife());

        // sorcery speed
        newGame();
        lands("Swamp", 1, me);
        final Card g3 = creature("Carnarium Guildmage", me);
        creature("Arbor Elf", me);
        AssertJUnit.assertTrue(canActivate(g3, "loses 3 life", me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not on the opponent's turn", canActivate(g3, "loses 3 life", me));

        // 1R, T, exile two cards from a graveyard: 2 damage to a creature, if an opponent lost life this turn
        newGame();
        lands("Mountain", 2, me);
        final Card g4 = creature("Carnarium Guildmage", me);
        final Card victim = creature("Woolly Thoctar", opp);
        grave("Ornithopter", me);
        grave("Ornithopter", me);
        AssertJUnit.assertFalse("an opponent hasn't lost life", canActivate(g4, "deals 2 damage", me));
        damage(creature("Arbor Elf", me), opp, 1, false);
        AssertJUnit.assertTrue("now they have", canActivate(g4, "deals 2 damage", me));
        activate(g4, "deals 2 damage", victim);
        AssertJUnit.assertEquals(2, current(victim).getDamage());
        AssertJUnit.assertEquals("two cards exiled from the graveyard", 0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("1R", 2, tapped(me));

        // my own life loss doesn't count
        newGame();
        lands("Mountain", 2, me);
        final Card g5 = creature("Carnarium Guildmage", me);
        grave("Ornithopter", me);
        grave("Ornithopter", me);
        damage(creature("Arbor Elf", opp), me, 1, false);
        AssertJUnit.assertFalse("I lost life, not an opponent", canActivate(g5, "deals 2 damage", me));
    }

    @Test
    public void celestialPurification() {
        newGame();
        lands("Plains", 6, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card art = creature("Ornithopter", opp);
        final Card land = lands("Forest", 1, opp).get(0);
        cast(hand("Celestial Purification", me));
        AssertJUnit.assertTrue(in(mine, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(theirs, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue("lands stay", in(land, ZoneType.Battlefield));
        AssertJUnit.assertEquals(6, tapped(me));
        AssertJUnit.assertEquals(23, me.getLife());
        AssertJUnit.assertEquals(23, opp.getLife());
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(1, count(opp, ZoneType.Hand));
    }

    @Test
    public void celestialTutor() {
        newGame();
        lands("Swamp", 1, me);
        library(me, "Brine Giant", "Woolly Thoctar", "Woolly Thoctar");
        choices(me).prefer = x -> named(x, "Brine Giant");
        cast(hand("Celestial Tutor", me));
        AssertJUnit.assertEquals("on top of the library", "Brine Giant", me.getZone(ZoneType.Library).get(0).getName());
        AssertJUnit.assertEquals("lose 4 life", 16, me.getLife());
        AssertJUnit.assertEquals("not drawn", 0, countNamed(me, ZoneType.Hand, "Brine Giant"));

        newGame();
        lands("Swamp", 1, me);
        enter("Astral Slide", me);
        library(me, "Brine Giant", "Woolly Thoctar", "Woolly Thoctar");
        choices(me).prefer = x -> named(x, "Brine Giant");
        cast(hand("Celestial Tutor", me));
        AssertJUnit.assertEquals("an enchantment: no life lost", 20, me.getLife());
        AssertJUnit.assertEquals("Brine Giant", me.getZone(ZoneType.Library).get(0).getName());

        // an opponent's enchantment doesn't count
        newGame();
        lands("Swamp", 1, me);
        enter("Astral Slide", opp);
        cast(hand("Celestial Tutor", me));
        AssertJUnit.assertEquals(16, me.getLife());
    }

    @Test
    public void civicSpires() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        final Card land = enter("Civic Spires", me);
        AssertJUnit.assertTrue("enters tapped", current(land).isTapped());
        AssertJUnit.assertEquals("+2/+2 when it enters", 303, pt(current(elf)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 101, pt(current(elf)));

        newGame();
        final Card l2 = lands("Civic Spires", 1, me).get(0);
        AssertJUnit.assertTrue(produces(l2), produces(l2).contains("Combo W U"));
        final Card e2 = creature("Arbor Elf", me);
        lands("Swamp", 1, me);
        AssertJUnit.assertTrue("can't be activated at flash speed",
                ability(current(l2), "Put a +1/+1 counter").getRestrictions().isSorcerySpeed());
        activate(l2, "Put a +1/+1 counter", e2);
        AssertJUnit.assertEquals(1, p1p1(current(e2)));
        AssertJUnit.assertTrue("sacrificed", in(l2, ZoneType.Graveyard));
    }

    @Test
    public void clutchingGloom() {
        newGame();
        lands("Swamp", 2, me);
        final Card elf = creature("Arbor Elf", opp);
        final Card big = creature("Woolly Thoctar", opp);
        final Card mine = creature("Woolly Thoctar", me);
        final int base = pt(current(big));
        final Card c = hand("Clutching Gloom", me);
        AssertJUnit.assertTrue(current(c).hasFlashSupertype());
        cast(c, opp);
        AssertJUnit.assertTrue("the Elf dies", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("-1/-1 this turn", base - 101, pt(current(big)));
        AssertJUnit.assertEquals("mine are unaffected", base, pt(current(mine)));
        AssertJUnit.assertEquals("BB", 2, tapped(me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", base, pt(current(big)));

        newGame();
        lands("Swamp", 2, me);
        final Card c2 = hand("Clutching Gloom", me);
        activate(c2, "Cycling");
        AssertJUnit.assertTrue(in(c2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void condenserDepot() {
        newGame();
        final Card d = enter("Condenser Depot", me);
        AssertJUnit.assertTrue("enters tapped", current(d).isTapped());
        AssertJUnit.assertTrue(current(d).getType().hasSubtype("Station"));
        current(d).setTapped(false);
        mana(d, "Add C");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.COLORLESS));

        newGame();
        final Card d2 = lands("Condenser Depot", 1, me).get(0);
        lands("Forest", 3, me);
        activate(d2, "Gain 2 life");
        AssertJUnit.assertEquals(22, me.getLife());
        AssertJUnit.assertEquals("3 and T", 4, tapped(me));
    }

    @Test
    public void conversionModule() {
        newGame();
        lands("Island", 1, me);
        // Spirited: activate "You get EE" for free as it enters (no tap, no life paid).
        choices(me).confirm = true;
        choices(me).modes.add("You get EE");
        final Card m = enter("Conversion Module", me);
        choices(me).confirm = null;
        AssertJUnit.assertTrue("the spirited choice was used", choices(me).modes.isEmpty());
        AssertJUnit.assertEquals("spirited gave EE for free", 2, energy(me));
        AssertJUnit.assertEquals("no life paid for the spirited ability", 20, me.getLife());
        AssertJUnit.assertFalse("not tapped by the free ability", current(m).isTapped());
        activate(m, "You get EE");
        AssertJUnit.assertEquals("two more", 4, energy(me));
        AssertJUnit.assertEquals("pay 3 life", 17, me.getLife());
        AssertJUnit.assertTrue(current(m).isTapped());
        activate(m, "Untap this");
        AssertJUnit.assertFalse("untapped for 1", current(m).isTapped());
        AssertJUnit.assertEquals(1, tapped(me));
        activate(m, "Gain 2 life");
        AssertJUnit.assertEquals("pay EEE", 1, energy(me));
        AssertJUnit.assertEquals(19, me.getLife());
        AssertJUnit.assertTrue(current(m).isTapped());
    }

    @Test
    public void courtGuildmage() {
        newGame();
        lands("Plains", 1, me);
        final Card g = creature("Court Guildmage", me);
        final Card hit = creature("Woolly Thoctar", opp);
        final Card other = creature("Arbor Elf", opp);
        damage(hit, me, 5, true);
        final SpellAbility exile = ability(current(g), "Exile target creature");
        exile.setActivatingPlayer(me);
        AssertJUnit.assertTrue(exile.canTarget(current(hit)));
        AssertJUnit.assertFalse("one that didn't damage me", exile.canTarget(current(other)));
        activate(g, "Exile target creature", hit);
        AssertJUnit.assertTrue("exiled", in(hit, ZoneType.Exile));
        AssertJUnit.assertEquals("W", 1, tapped(me));

        // counter target ability, not a spell
        newGame();
        lands("Island", 2, me);
        final Card g2 = creature("Court Guildmage", me);
        final Card d = creature("Bloodshot Desperada", opp);
        final Card fodder = creature("Ornithopter", opp);
        choices(opp).prefer = x -> named(x, "Ornithopter");
        put(opp, ability(current(d), "deals 1 damage"), targeting(me));
        activate(g2, "Counter target ability", game.getStack().peekAbility());
        AssertJUnit.assertEquals("the ability was countered", 20, me.getLife());
        AssertJUnit.assertTrue("its cost was paid", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertEquals("1U", 2, tapped(me));

        newGame();
        lands("Island", 2, me);
        final Card g3 = creature("Court Guildmage", me);
        lands("Forest", 1, opp);
        final SpellAbility spell = oppCasts("Arbor Elf");
        final SpellAbility counter = ability(current(g3), "Counter target ability");
        counter.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a spell isn't an ability", counter.canTarget(game.getStack().peekAbility()));
        AssertJUnit.assertNotNull(spell);
    }

    @Test
    public void crushingAssault() {
        newGame();
        lands("Mountain", 2, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Woolly Thoctar", opp);
        final Card c3 = creature("Arbor Elf", opp);
        final int baseB = pt(current(b));
        final Card spell = hand("Crushing Assault", me);
        AssertJUnit.assertTrue(current(spell).hasFlashSupertype());
        final SpellAbility sa = spell.getFirstSpellAbility();
        AssertJUnit.assertEquals(2, sa.getMaxTargets());
        AssertJUnit.assertEquals(0, sa.getMinTargets());
        cast(me, sa, targeting(a, b, c3));
        AssertJUnit.assertEquals("+2/+1", 302, pt(current(a)));
        AssertJUnit.assertEquals("+2/+1", baseB + 201, pt(current(b)));
        AssertJUnit.assertTrue("trample", current(a).hasKeyword(Keyword.TRAMPLE) && current(b).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("a third target is refused", 101, pt(current(c3)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(a)));
        AssertJUnit.assertFalse(current(a).hasKeyword(Keyword.TRAMPLE));

        newGame();
        lands("Mountain", 2, me);
        final Card one = creature("Arbor Elf", me);
        cast(hand("Crushing Assault", me), one);
        AssertJUnit.assertEquals("one target is fine", 302, pt(current(one)));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void crystalPrism() {
        newGame();
        final Card p = enter("Crystal Prism", me);
        AssertJUnit.assertEquals("draws a card when it enters", 1, count(me, ZoneType.Hand));
        lands("Forest", 3, me);
        mana(p, "two mana");
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        int colours = 0;
        for (final int c : new int[] {ManaAtom.WHITE, ManaAtom.BLUE, ManaAtom.BLACK, ManaAtom.RED, ManaAtom.GREEN}) {
            if (pool(me, c) == 2) {
                colours++;
            }
        }
        AssertJUnit.assertEquals("two mana of one colour", 1, colours);
        AssertJUnit.assertEquals("3", 3, tapped(me));
        AssertJUnit.assertTrue(current(p).isTapped());
    }

    @Test
    public void cursoryGlance() {
        newGame();
        lands("Island", 2, me);
        lands("Mountain", 1, opp);
        lands("Forest", 1, opp);
        lands("Plains", 1, opp);
        final Card glance = hand("Cursory Glance", me);
        AssertJUnit.assertTrue(current(glance).hasFlashSupertype());
        final SpellAbility three = oppCasts("Woolly Thoctar");
        cast(me, glance.getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("mana value 3 is countered", countered(three));
        AssertJUnit.assertEquals(2, tapped(me));

        newGame();
        lands("Island", 2, me);
        lands("Mountain", 4, opp);
        final SpellAbility four = oppCasts("Akroan Conscriptor");
        final SpellAbility counter = hand("Cursory Glance", me).getFirstSpellAbility();
        counter.setActivatingPlayer(me);
        AssertJUnit.assertFalse("mana value 4 can't be targeted", counter.canTarget(game.getStack().peekAbility()));
        AssertJUnit.assertNotNull(four);
    }

    @Test
    public void deeprootGuerrilla() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        choices(me).targets = List.of(elf);
        final Card g = enter("Deeproot Guerrilla", me);
        AssertJUnit.assertEquals(302, pt(current(g)));
        AssertJUnit.assertTrue(current(g).getType().hasSubtype("Merfolk") && current(g).getType().hasSubtype("Warrior"));
        AssertJUnit.assertEquals("a trample counter", 1, current(elf).getCounters(CounterType.getType("Trample")));
        AssertJUnit.assertTrue("it has trample", current(elf).hasKeyword(Keyword.TRAMPLE));

        newGame();
        final Card theirs = creature("Arbor Elf", opp);
        choices(me).targets = List.of(theirs);
        enter("Deeproot Guerrilla", me);
        AssertJUnit.assertEquals("any creature", 1, current(theirs).getCounters(CounterType.getType("Trample")));
    }

    @Test
    public void deliverFromDeath() {
        newGame();
        lands("Plains", 1, me);
        creature("Arbor Elf", me);
        final Card dead = grave("Arbor Elf", me);
        cast(hand("Deliver from Death", me), dead);
        AssertJUnit.assertTrue("shares a creature type: returned", in(dead, ZoneType.Battlefield));
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        lands("Plains", 1, me);
        creature("Arbor Elf", me);
        final Card dead2 = grave("Ornithopter", me);
        final Card spell = hand("Deliver from Death", me);
        cast(spell, dead2);
        AssertJUnit.assertTrue("no shared type: stays in the graveyard", in(dead2, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the spell was cast", in(spell, ZoneType.Graveyard));

        newGame();
        lands("Plains", 1, me);
        final Card dead3 = grave("Arbor Elf", me);
        cast(hand("Deliver from Death", me), dead3);
        AssertJUnit.assertTrue("no creature of mine at all", in(dead3, ZoneType.Graveyard));
    }

    @Test
    public void denmotherBeast() {
        newGame();
        final Card d = enter("Denmother Beast", me);
        AssertJUnit.assertEquals(202, pt(current(d)));
        AssertJUnit.assertTrue(current(d).hasKeyword(Keyword.DEFENDER));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card beast = tokens(me).get(0);
        AssertJUnit.assertEquals(303, pt(beast));
        AssertJUnit.assertTrue(beast.getType().hasSubtype("Beast"));
        kill(beast);
        AssertJUnit.assertEquals("three +1/+1 counters", 3, p1p1(current(d)));
        AssertJUnit.assertEquals(505, pt(current(d)));
        AssertJUnit.assertFalse("loses defender", current(d).hasKeyword(Keyword.DEFENDER));
        AssertJUnit.assertTrue("gains trample", current(d).hasKeyword(Keyword.TRAMPLE));
        // no longer defender: another Beast dying does nothing
        final Card other = enter("Denmother Beast", me);
        for (final Card t : tokens(me)) {
            kill(t);
        }
        AssertJUnit.assertEquals(3, p1p1(current(d)));
        AssertJUnit.assertNotNull(other);

        newGame();
        final Card mine = enter("Denmother Beast", me);
        enter("Denmother Beast", opp);
        kill(tokens(opp).get(0));
        AssertJUnit.assertEquals("an opponent's Beast", 0, p1p1(current(mine)));
        AssertJUnit.assertTrue(current(mine).hasKeyword(Keyword.DEFENDER));
    }

    @Test
    public void disconnect() {
        newGame();
        lands("Island", 3, me);
        lands("Forest", 0, opp);
        final SpellAbility theirs = oppCasts("Ornithopter");
        hand("Arbor Elf", me);
        final Card dc = hand("Disconnect", me);
        AssertJUnit.assertTrue(current(dc).hasFlashSupertype());
        cast(me, dc.getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("not in the graveyard", !in(theirs.getHostCard(), ZoneType.Graveyard));
        AssertJUnit.assertTrue("exiled instead", in(theirs.getHostCard(), ZoneType.Exile));
        AssertJUnit.assertEquals("drew two, discarded two", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Disconnect and the two discards", 3, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals(3, tapped(me));
    }

    @Test
    public void divineMishap() {
        newGame();
        lands("Island", 3, me);
        creature("Kwitz the Red Rector", me);
        final SpellAbility theirs = oppCasts("Ornithopter");
        final Card m = hand("Divine Mishap", me);
        AssertJUnit.assertTrue(current(m).hasFlashSupertype());
        cast(me, m.getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue(countered(theirs));
        AssertJUnit.assertEquals("a legendary permanent: draw a card", 1, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 3, me);
        creature("Arbor Elf", me);
        final SpellAbility t2 = oppCasts("Ornithopter");
        cast(me, hand("Divine Mishap", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue(countered(t2));
        AssertJUnit.assertEquals("no legendary permanent", 0, count(me, ZoneType.Hand));

        newGame();
        lands("Island", 3, me);
        creature("Kwitz the Red Rector", opp);
        final SpellAbility t3 = oppCasts("Ornithopter");
        cast(me, hand("Divine Mishap", me).getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertEquals("an opponent's doesn't count", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertNotNull(t3);
    }

    @Test
    public void dreamRupture() {
        newGame();
        lands("Swamp", 5, me);
        for (int i = 0; i < 3; i++) {
            hand("Ornithopter", opp);
        }
        choices(me).modes.add("discards");
        choices(me).modes.add("draws");
        final SpellAbility sa = hand("Dream Rupture", me).getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, EVERY_PART_AT(opp));
        AssertJUnit.assertEquals("discarded 2, then drew 2", 3, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("lost 2 life", 18, opp.getLife());
        AssertJUnit.assertEquals("XBBB", 5, tapped(me));

        newGame();
        lands("Swamp", 4, me);
        for (int i = 0; i < 3; i++) {
            hand("Ornithopter", opp);
        }
        choices(me).modes.add("discards");
        final SpellAbility sa2 = hand("Dream Rupture", me).getFirstSpellAbility();
        sa2.setXManaCostPaid(1);
        cast(me, sa2, EVERY_PART_AT(opp));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(20, opp.getLife());

        newGame();
        lands("Swamp", 6, me);
        choices(me).modes.add("draws");
        final SpellAbility sa3 = hand("Dream Rupture", me).getFirstSpellAbility();
        sa3.setXManaCostPaid(3);
        cast(me, sa3, EVERY_PART_AT(me));
        AssertJUnit.assertEquals("target player: me", 3, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(17, me.getLife());
    }

    @Test
    public void dregwaterTempest() {
        newGame();
        lands("Island", 5, me);
        final Card mine = creature("Woolly Thoctar", me);
        final Card theirs = creature("Arbor Elf", opp);
        final Card art = creature("Ornithopter", opp);
        final Card c = hand("Dregwater Tempest", me);
        AssertJUnit.assertTrue(current(c).hasFlashSupertype());
        cast(c);
        AssertJUnit.assertTrue(in(mine, ZoneType.Hand));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Arbor Elf"));
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals(5, tapped(me));
        AssertJUnit.assertNotNull(theirs);
        AssertJUnit.assertNotNull(art);

        newGame();
        lands("Island", 2, me);
        final Card t = hand("Dregwater Tempest", me);
        library(me, "Woolly Thoctar", "Ghastly Spirit", "Ornithopter");
        choices(me).prefer = x -> named(x, "Ghastly Spirit");
        activate(t, "Transmute");
        AssertJUnit.assertTrue(in(t, ZoneType.Exile));
        AssertJUnit.assertEquals("a card with mana value 5", 1, countNamed(me, ZoneType.Hand, "Ghastly Spirit"));
        AssertJUnit.assertEquals(2, tapped(me));
    }

    @Test
    public void duplicate() {
        newGame();
        lands("Island", 1, me);
        lands("Mountain", 1, me);
        lands("Forest", 1, opp);
        final Card elf = creature("Woolly Thoctar", opp);
        final int before = pt(current(elf));
        final SpellAbility growth = oppCasts("Giant Growth", current(elf));
        final Card d = hand("Duplicate", me);
        AssertJUnit.assertTrue(current(d).hasFlashSupertype());
        cast(me, d.getFirstSpellAbility(), targeting(game.getStack().peekAbility()));
        AssertJUnit.assertEquals("the spell and its copy: +3/+3 twice", before + 606, pt(current(elf)));
        AssertJUnit.assertEquals(2, tapped(me));
        AssertJUnit.assertNotNull(growth);
    }

    @Test
    public void dwarvenAlchemist() {
        newGame();
        final Card a = creature("Dwarven Alchemist", me);
        final Card art = creature("Ornithopter", me);
        AssertJUnit.assertEquals(103, pt(current(a)));
        activate(a, "deals 2 damage", opp);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue("sacrificed the artifact", in(art, ZoneType.Graveyard));
        AssertJUnit.assertTrue(current(a).isTapped());

        newGame();
        lands("Mountain", 2, me);
        final Card a2 = creature("Dwarven Alchemist", me);
        activate(a2, "Create a Vial token");
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card vial = tokens(me).get(0);
        AssertJUnit.assertEquals("Vial Token", vial.getName());
        AssertJUnit.assertTrue(vial.isArtifact());
        AssertJUnit.assertEquals("1R", 2, tapped(me));

        // the Vial: 1, T, sacrifice this and an artifact, creature, or land: draw a card
        newGame();
        lands("Island", 2, me);
        final Card v = addToken("tbld_c_a_vial", me);
        creature("Arbor Elf", me);
        final int perms = me.getCardsIn(ZoneType.Battlefield).size();
        activate(v, "Draw a card");
        AssertJUnit.assertEquals("drew", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the Vial and one more permanent are gone", perms - 2, me.getCardsIn(ZoneType.Battlefield).size());
        AssertJUnit.assertFalse(in(v, ZoneType.Battlefield));
    }

    @Test
    public void earthenBauble() {
        newGame();
        final Card b = enter("Earthen Bauble", me);
        AssertJUnit.assertTrue("enters tapped", current(b).isTapped());
        current(b).setTapped(false);
        lands("Island", 1, me);
        library(me, "Plains", "Wastes", "Island");
        choices(me).prefer = x -> named(x, "Plains");
        activate(b, "basic-typed land");
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Plains"));
        final Card plains = me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> named(c, "Plains")).findFirst().get();
        AssertJUnit.assertFalse("enters untapped", plains.isTapped());
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("only the Island used to pay is tapped", 1, tapped(me));

        // Wastes aren't basic-typed
        newGame();
        final Card b2 = creature("Earthen Bauble", me);
        current(b2).setTapped(false);
        lands("Island", 1, me);
        library(me, "Wastes");
        choices(me).prefer = x -> named(x, "Wastes");
        activate(b2, "basic-typed land");
        AssertJUnit.assertEquals("Wastes not found", 0, countNamed(me, ZoneType.Battlefield, "Wastes"));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Library, "Wastes"));
    }

    @Test
    public void eddyShaman() {
        newGame();
        final Card e = creature("Eddy Shaman", me);
        final Card other = creature("Brine Drinker", me);
        AssertJUnit.assertEquals(101, pt(current(e)));
        activate(e, "Target Merfolk", other);
        AssertJUnit.assertEquals("+2/+2", 303, pt(current(other)));
        AssertJUnit.assertTrue(current(e).isTapped());
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals(101, pt(current(other)));
        // only Merfolk
        newGame();
        final Card e2 = creature("Eddy Shaman", me);
        final SpellAbility sa = ability(current(e2), "Target Merfolk");
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse(sa.canTarget(creature("Arbor Elf", me)));
        AssertJUnit.assertTrue("itself", sa.canTarget(current(e2)));
        // sorcery speed
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("not on the opponent's turn", canActivate(e2, "Target Merfolk", me));
    }

    @Test
    public void electrostaticConverter() {
        newGame();
        final Card c = creature("Electrostatic Converter", me);
        AssertJUnit.assertEquals(3, pt(current(c)) % 100);
        AssertJUnit.assertTrue(current(c).hasKeyword(Keyword.DEFENDER));
        final Card src = creature("Arbor Elf", me);
        choices(me).targets = List.of(opp);
        damage(src, current(c), 2, false);
        AssertJUnit.assertEquals("twice that much damage to target player", 16, opp.getLife());
        // a source an opponent controls: nothing
        newGame();
        final Card c2 = creature("Electrostatic Converter", me);
        final Card theirs = creature("Arbor Elf", opp);
        choices(me).targets = List.of(opp);
        damage(theirs, current(c2), 1, false);
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertEquals(20, me.getLife());
        // damage dealt to something else
        damage(creature("Arbor Elf", me), theirs, 1, false);
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void enchantersBauble() {
        newGame();
        lands("Island", 1, me);
        final Card b = creature("Enchanters Bauble", me);
        final Card a = creature("Arbor Elf", opp);
        final Card dest = creature("Woolly Thoctar", opp);
        final Card aura = hand("Arrest", me);
        lands("Plains", 2, me);
        cast(aura, a);
        AssertJUnit.assertEquals(current(a), current(aura).getAttachedTo());
        choices(me).prefer = x -> x == current(dest) || x == dest;
        activate(b, "attach up to one target aura", current(aura));
        AssertJUnit.assertEquals("drew a card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("sacrificed", in(b, ZoneType.Graveyard));
        AssertJUnit.assertEquals("moved to something else", current(dest), current(aura).getAttachedTo());
        AssertJUnit.assertFalse(current(a).isEnchanted());
    }

    @Test
    public void forgerOfGlory() {
        newGame();
        final Card f = creature("Forger of Glory", me);
        AssertJUnit.assertEquals(203, pt(current(f)));
        AssertJUnit.assertTrue(current(f).hasKeyword(Keyword.TRAMPLE) && current(f).hasKeyword(Keyword.HASTE));
        library(me, "Ornithopter");
        choices(me).confirm = true;
        damage(f, opp, 2, true);
        AssertJUnit.assertEquals("cast it", 1, countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        AssertJUnit.assertEquals("no Glory token", 0, tokens(me).size());

        newGame();
        final Card f2 = creature("Forger of Glory", me);
        library(me, "Ornithopter");
        choices(me).confirm = false;
        damage(f2, opp, 2, true);
        AssertJUnit.assertEquals("not cast", 0, countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        AssertJUnit.assertEquals("exiled", 1, countNamed(me, ZoneType.Exile, "Ornithopter"));
        AssertJUnit.assertEquals("a Glory token", 1, tokens(me).size());
        final Card glory = tokens(me).get(0);
        AssertJUnit.assertEquals("Glory Token", glory.getName());
        AssertJUnit.assertTrue(glory.isEnchantment());
        AssertJUnit.assertTrue(glory.hasKeyword(Keyword.EXALTED));

        // a land can't be cast
        newGame();
        final Card f3 = creature("Forger of Glory", me);
        library(me, "Island");
        choices(me).confirm = true;
        damage(f3, opp, 2, true);
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Exile, "Island"));
        AssertJUnit.assertEquals("a land: Glory token", 1, tokens(me).size());

        // damage to a creature does nothing
        newGame();
        final Card f4 = creature("Forger of Glory", me);
        library(me, "Ornithopter");
        damage(f4, creature("Arbor Elf", opp), 1, true);
        AssertJUnit.assertEquals(0, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void formidableChimera() {
        newGame();
        final Card c = creature("Formidable Chimera", me);
        AssertJUnit.assertEquals(402, pt(current(c)));
        AssertJUnit.assertFalse("power 1 can't block", CombatUtil.canBlock(current(c), creature("Arbor Elf", opp)));
        AssertJUnit.assertTrue("power 5 can", CombatUtil.canBlock(current(c), creature("Woolly Thoctar", opp)));
        kill(c);
        AssertJUnit.assertEquals("two Glory tokens", 2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals("Glory Token", t.getName());
            AssertJUnit.assertTrue(t.isEnchantment());
            AssertJUnit.assertTrue(t.hasKeyword(Keyword.EXALTED));
        }
    }

    @Test
    public void fortressInstitute() {
        newGame();
        final Card f = lands("Fortress Institute", 1, me).get(0);
        mana(f, "Add C");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.COLORLESS));
        newGame();
        final Card f2 = lands("Fortress Institute", 1, me).get(0);
        lands("Forest", 2, me);
        mana(f2, "Add RWU");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.RED));
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.WHITE));
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.BLUE));
        AssertJUnit.assertEquals(3, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("2 and T", 3, tapped(me));
    }

    @Test
    public void gallantCharge() {
        newGame();
        lands("Plains", 3, me);
        final Card c = hand("Gallant Charge", me);
        cast(c);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card k = tokens(me).get(0);
        AssertJUnit.assertEquals(202, pt(k));
        AssertJUnit.assertTrue(k.hasKeyword(Keyword.EXALTED));
        AssertJUnit.assertTrue("rebound: exiled as it resolves", in(c, ZoneType.Exile));
        AssertJUnit.assertEquals(3, tapped(me));
        choices(me).confirm = true;
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("cast again at my next upkeep", 2, tokens(me).size());
        AssertJUnit.assertTrue("then in the graveyard", in(c, ZoneType.Graveyard));
    }

    @Test
    public void garrisonGuildmage() {
        newGame();
        lands("Mountain", 2, me);
        final Card g = creature("Garrison Guildmage", me);
        final Card elf = creature("Arbor Elf", me);
        final Card theirs = creature("Arbor Elf", opp);
        AssertJUnit.assertEquals(202, pt(current(g)));
        activate(g, "+2/+0");
        AssertJUnit.assertEquals("+2/+0", 301, pt(current(elf)));
        AssertJUnit.assertEquals(402, pt(current(g)));
        AssertJUnit.assertTrue(current(elf).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals("not theirs", 101, pt(current(theirs)));
        AssertJUnit.assertFalse(current(theirs).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals("1R", 2, tapped(me));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("until end of turn", 101, pt(current(elf)));

        newGame();
        lands("Plains", 1, me);
        final Card g2 = creature("Garrison Guildmage", me);
        activate(g2, "Create a 1/1");
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card s = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(s));
        AssertJUnit.assertTrue(s.getType().hasSubtype("Soldier"));
        AssertJUnit.assertTrue(s.getColor().hasWhite());
        AssertJUnit.assertEquals("W", 1, tapped(me));
    }

    @Test
    public void geoSurvey() {
        newGame();
        lands("Forest", 1, me);
        library(me, "Plains", "Ornithopter", "Arbor Elf");
        final int lib = count(me, ZoneType.Library);
        final Card c = hand("Geo Survey", me);
        AssertJUnit.assertTrue(current(c).hasFlashSupertype());
        cast(c);
        AssertJUnit.assertEquals("the land card is in my hand", 1, countNamed(me, ZoneType.Hand, "Plains"));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("Elf and Ornithopter went to the bottom", 1, countNamed(me, ZoneType.Library, "Arbor Elf"));
        final List<Card> lib2 = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        final String b1 = lib2.get(lib2.size() - 1).getName();
        final String b2 = lib2.get(lib2.size() - 2).getName();
        AssertJUnit.assertTrue("the revealed cards are the last two", java.util.Set.of(b1, b2).equals(java.util.Set.of("Arbor Elf", "Ornithopter")));
        AssertJUnit.assertEquals("scan exiled one card", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals("revealed 3, two back, scan 1", lib - 2, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(1, tapped(me));
    }

    @Test
    public void ghastlySpirit() {
        newGame();
        library(me, "Island", "Island", "Island", "Ornithopter");
        choices(me).prefer = x -> named(x, "Ornithopter");
        final Card s = enter("Ghastly Spirit", me);
        AssertJUnit.assertEquals(302, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("milled four, returned the nonland card", 1, countNamed(me, ZoneType.Hand, "Ornithopter"));
        AssertJUnit.assertEquals("three lands in the graveyard", 3, countNamed(me, ZoneType.Graveyard, "Island"));

        // only lands: nothing to return
        newGame();
        library(me, "Island", "Island", "Island", "Island");
        enter("Ghastly Spirit", me);
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(4, count(me, ZoneType.Graveyard));

        // a nonland card that was already there can be returned
        newGame();
        grave("Ornithopter", me);
        library(me, "Island", "Island", "Island", "Island");
        choices(me).prefer = x -> named(x, "Ornithopter");
        enter("Ghastly Spirit", me);
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Hand, "Ornithopter"));
    }

    @Test
    public void gracefulSeraph() {
        newGame();
        final Card s = creature("Graceful Seraph", me);
        AssertJUnit.assertEquals(302, pt(current(s)));
        AssertJUnit.assertTrue(current(s).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals("no Angel in the top three: gain 3", 23, me.getLife());

        newGame();
        library(me, "Arbor Elf", "Resolute Archangel", "Ornithopter");
        choices(me).prefer = x -> named(x, "Resolute Archangel");
        final int lib = count(me, ZoneType.Library);
        enter("Graceful Seraph", me);
        AssertJUnit.assertEquals("the Angel is in my hand", 1, countNamed(me, ZoneType.Hand, "Resolute Archangel"));
        AssertJUnit.assertEquals("no life gained", 20, me.getLife());
        AssertJUnit.assertEquals("the other two went to the bottom", lib - 1, count(me, ZoneType.Library));
        final List<Card> l = new java.util.ArrayList<>(me.getCardsIn(ZoneType.Library));
        AssertJUnit.assertEquals(java.util.Set.of("Arbor Elf", "Ornithopter"),
                java.util.Set.of(l.get(l.size() - 1).getName(), l.get(l.size() - 2).getName()));

        // an Angel there, but not revealed: gain 3
        newGame();
        library(me, "Arbor Elf", "Resolute Archangel", "Ornithopter");
        choices(me).prefer = x -> false;
        enter("Graceful Seraph", me);
        AssertJUnit.assertEquals(0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(23, me.getLife());

        // only the top three are looked at
        newGame();
        library(me, "Resolute Archangel", "Arbor Elf", "Arbor Elf", "Arbor Elf");
        choices(me).prefer = x -> named(x, "Resolute Archangel");
        enter("Graceful Seraph", me);
        AssertJUnit.assertEquals(0, countNamed(me, ZoneType.Hand, "Resolute Archangel"));
        AssertJUnit.assertEquals(23, me.getLife());
    }

    @Test
    public void grasslandStretch() {
        newGame();
        final Card l = enter("Grassland Stretch", me);
        AssertJUnit.assertTrue("no basic-typed lands: tapped", current(l).isTapped());
        AssertJUnit.assertEquals("no life gained when it enters", 20, me.getLife());
        AssertJUnit.assertTrue(produces(l), produces(l).contains("Combo G W"));

        newGame();
        lands("Forest", 1, me);
        final Card l2 = enter("Grassland Stretch", me);
        AssertJUnit.assertTrue("one basic-typed land: tapped", current(l2).isTapped());

        newGame();
        lands("Forest", 1, me);
        lands("Plains", 1, me);
        final Card l3 = enter("Grassland Stretch", me);
        AssertJUnit.assertFalse("two basic-typed lands: untapped", current(l3).isTapped());
        AssertJUnit.assertEquals(20, me.getLife());
        activate(current(l3), "Gain 2 life");
        AssertJUnit.assertEquals("T, Sacrifice this: Gain 2 life", 22, me.getLife());
        AssertJUnit.assertTrue("sacrificed", in(l3, ZoneType.Graveyard));

        // an opponent's lands don't count; Wastes aren't basic-typed
        newGame();
        lands("Forest", 2, opp);
        lands("Wastes", 2, me);
        final Card l4 = enter("Grassland Stretch", me);
        AssertJUnit.assertTrue(current(l4).isTapped());
    }

    @Test
    public void gravitonPummeler() {
        newGame();
        lands("Island", 1, me);
        final Card p = creature("Graviton Pummeler", me);
        AssertJUnit.assertEquals(404, pt(current(p)));
        choices(me).payUnless = true;
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("paid U: not tapped", current(p).isTapped());
        AssertJUnit.assertEquals(0, stun(current(p)));
        AssertJUnit.assertEquals(1, tapped(me));

        newGame();
        lands("Island", 1, me);
        final Card p2 = creature("Graviton Pummeler", me);
        choices(me).payUnless = false;
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("didn't pay: tapped", current(p2).isTapped());
        AssertJUnit.assertEquals("and a stun counter", 1, stun(current(p2)));
        AssertJUnit.assertEquals(0, tapped(me));

        // not at the opponent's upkeep
        newGame();
        final Card p3 = creature("Graviton Pummeler", me);
        choices(me).payUnless = false;
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals(0, stun(current(p3)));
    }

    @Test
    public void greenkeeperCongregation() {
        newGame();
        lands("Forest", 3, me);
        final Card c = hand("Greenkeeper Congregation", me);
        cast(c);
        AssertJUnit.assertEquals("two Elf Shaman tokens", 2, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.getType().hasSubtype("Elf") && t.getType().hasSubtype("Shaman"));
            AssertJUnit.assertTrue(t.getColor().hasGreen());
        }
        AssertJUnit.assertEquals("a land was sacrificed", 2, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        final Card tok = tokens(me).get(0);
        tok.setSickness(false);
        mana(tok, "Add");
        AssertJUnit.assertEquals(1, pool(me, ManaAtom.GREEN));

        // flashback 1G, sacrificing a land again
        lands("Forest", 1, me);
        cast(me, alternative(c, SpellAbility::isFlashback), targeting());
        AssertJUnit.assertEquals("four tokens", 4, tokens(me).size());
        AssertJUnit.assertTrue("exiled after flashback", in(c, ZoneType.Exile));
        AssertJUnit.assertEquals("another land sacrificed", 1, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
    }

    @Test
    public void gutsyMuskrat() {
        newGame();
        lands("Forest", 2, me);
        final Card m = creature("Gutsy Muskrat", me);
        AssertJUnit.assertEquals(2, pt(current(m)));
        AssertJUnit.assertFalse(current(m).hasKeyword(Keyword.VIGILANCE));
        AssertJUnit.assertTrue(current(m).hasKeyword(Keyword.BUSHIDO));
        cast(hand("Giant Growth", me), m);
        AssertJUnit.assertEquals("heroic: a +1/+1 counter", 1, p1p1(current(m)));
        AssertJUnit.assertEquals("0/2, +3/+3 and a counter", 406, pt(current(m)));
        cast(hand("Giant Growth", me), m);
        AssertJUnit.assertEquals(2, p1p1(current(m)));

        // a spell of mine that targets another creature, and an opponent's spell
        newGame();
        lands("Forest", 2, me);
        lands("Forest", 1, opp);
        final Card m2 = creature("Gutsy Muskrat", me);
        final Card other = creature("Arbor Elf", me);
        cast(hand("Giant Growth", me), other);
        AssertJUnit.assertEquals(0, p1p1(current(m2)));
        oppCasts("Giant Growth", current(m2));
        resolve();
        AssertJUnit.assertEquals("an opponent's spell doesn't trigger it", 0, p1p1(current(m2)));

        // bushido 1: blocked, it gets +1/+1
        newGame();
        final Card m3 = creature("Gutsy Muskrat", me);
        final Card blocker = creature("Woolly Thoctar", opp);
        choices(me).attackers = List.of(m3);
        choices(opp).blocks = java.util.Map.of(blocker, m3);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        resolve();
        AssertJUnit.assertEquals("bushido: 1/3", 103, pt(current(m3)));
    }
}
