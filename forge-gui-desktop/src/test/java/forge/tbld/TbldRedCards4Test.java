package forge.tbld;

import forge.card.MagicColor;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Random;

/** Red TBLD cards, fourth batch: each card's abilities played in an engine game and checked against its text. */
public class TbldRedCards4Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Rift Bolt", "Roast", "Rodeo Pyromancers", "Rush of Blood", "Satyr Hoplite", "Satyr Rambler",
            "Scrap Mastery", "Searing Spear", "Seething Song", "Seismic Spike", "Seize the Spoils",
            "Shocking Sharpshooter", "Siege-Gang Commander", "Silverclad Ferocidons", "Skarrgan Firebird",
            "Skinbrand Goblin", "Skirk Prospector", "Slice and Dice", "Slobad Iron Goblin", "Sowing Salt",
            "Spikeshot Elder", "Spitebellows", "Staggershock", "Stone Rain", "Strafe", "Surtland Flinger",
            "Survey the Wreckage", "Thatcher Revolt", "Thrill of Possibility", "Thriving Grubs",
            "Tin Street Market", "Titans Strength", "Total War", "Touch of the Void", "Twinflame",
            "Underworld Rage-Hound", "Unexpected Windfall", "Urabrask Heretic Praetor", "Viashino Fangtail",
            "Vile Aggregate", "Wild Wasteland", "Wildfire", "Wish", "World at War", "Zo-Zu the Punisher");

    private List<Card> mountains(final int n) {
        return lands("Mountain", n, me);
    }

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private long tappedLands(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && current(c).isTapped()).count();
    }

    private long landsInPlay(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count();
    }

    private long goblins(final Player p) {
        return p.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getType().hasSubtype("Goblin")).count();
    }

    private long treasures(final Player p) {
        return tokens(p).stream().filter(c -> c.getType().hasSubtype("Treasure")).count();
    }

    private Card top(final Player p) {
        return p.getCardsIn(ZoneType.Library).get(0);
    }

    private void addCounters(final Card c, final CounterEnumType type, final int n) {
        current(c).addCounterInternal(type, n, me, false, null, null);
    }

    private int red(final Player p) {
        return p.getManaPool().getAmountOfColor(MagicColor.RED);
    }

    private SpellAbility suspend(final Card c) {
        return alternative(c, sa -> sa.getDescription().startsWith("Suspend"));
    }

    /** Whether the card can be cast now (timing, additional costs and "can't be cast" effects, not mana). */
    private boolean canCast(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canPlay() && sa.checkRestrictions(current(spell), p);
    }

    /** Whether the player's lands can pay the card's mana cost. */
    private boolean canPay(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return forge.ai.ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    private boolean canActivate(final Player p, final Card c, final String text) {
        return current(c).getAllPossibleAbilities(p, true).stream().anyMatch(sa -> sa.getDescription().contains(text));
    }

    private static boolean canTarget(final Card spell, final Player p, final GameObject target) {
        final SpellAbility sa = spell.getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return sa.canTarget(target);
    }

    /** Casts the card from the hand with exactly this many new Mountains, which must all be tapped: the spell's whole cost. */
    private Card castPaying(final String name, final int mountains, final GameObject... targets) {
        mountains(mountains);
        final Card c = hand(name, me);
        cast(c, targets);
        AssertJUnit.assertEquals(name + " costs " + mountains, mountains, tappedLands(me));
        return current(c);
    }

    private boolean mayPlay(final Card c, final Player p) {
        return !current(c).mayPlay(p).isEmpty();
    }

    private static boolean attackable(final Player attacker, final Player defender, final Card... cs) {
        final Combat combat = new Combat(attacker);
        for (final Card c : cs) {
            combat.addAttacker(c, defender);
        }
        return CombatUtil.validateAttackers(combat);
    }

    /** Attacks with the creature, then stops in the declare blockers step. */
    private void attackThen(final Card attacker) {
        choices(me).attackers = List.of(attacker);
        playUntil(me, PhaseType.COMBAT_DECLARE_BLOCKERS);
        choices(me).attackers = List.of();
    }

    /** Runs the action with every die roll coming up as this result. */
    private static void rolling(final int result, final Runnable action) {
        MyRandom.setRandom(new Random() {
            @Override
            public int nextInt() {
                return (result - 1) << 1;
            }
        });
        try {
            action.run();
        } finally {
            MyRandom.setRandom(new Random());
        }
    }

    // ---------------------------------------------------------------- cards

    @Test
    public void riftBolt() {
        newGame();
        final Card spell = castPaying("Rift Bolt", 3, opp);
        AssertJUnit.assertEquals("2R: 3 damage", 17, opp.getLife());
        AssertJUnit.assertTrue(in(spell, ZoneType.Graveyard));

        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        castPaying("Rift Bolt", 3, t);
        AssertJUnit.assertEquals("any target: a creature", 3, current(t).getDamage());

        // A sorcery
        newGame();
        mountains(3);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse(canCast(hand("Rift Bolt", me), me));

        // Suspend 1-R
        newGame();
        mountains(3);
        final Card rb = hand("Rift Bolt", me);
        cast(me, suspend(rb), null);
        AssertJUnit.assertTrue("suspended", in(rb, ZoneType.Exile));
        AssertJUnit.assertEquals("one time counter", 1, current(rb).getCounters(CounterEnumType.TIME));
        AssertJUnit.assertEquals("suspend costs R", 1, tappedLands(me));
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("cast when the last counter is removed", in(rb, ZoneType.Graveyard));
        AssertJUnit.assertEquals(17, opp.getLife());
    }

    @Test
    public void roast() {
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        final Card flyer = creature("Ornithopter", opp);
        final Card roast = hand("Roast", me);
        AssertJUnit.assertFalse("without flying", canTarget(roast, me, current(flyer)));
        AssertJUnit.assertTrue(canTarget(roast, me, current(t)));
        AssertJUnit.assertFalse("a creature only", canTarget(roast, me, opp));
        mountains(2);
        cast(roast, t);
        AssertJUnit.assertEquals("1R", 2, tappedLands(me));
        AssertJUnit.assertTrue("5 damage kills a 6/4", in(t, ZoneType.Graveyard));

        newGame();
        final Card big = creature("Woolly Thoctar", opp);
        addCounters(big, CounterEnumType.P1P1, 2);
        castPaying("Roast", 2, big);
        AssertJUnit.assertEquals("5 damage to an 8/6", 5, current(big).getDamage());
        AssertJUnit.assertTrue(in(big, ZoneType.Battlefield));

        // A regeneration shield works against ordinary lethal damage...
        newGame();
        lands("Swamp", 2, opp);
        final Card ink = creature("Ink-Eyes Servant of Oni", opp);
        activate(ink, "Regenerate");
        kill(ink);
        AssertJUnit.assertTrue("regenerated", in(ink, ZoneType.Battlefield));

        // ...but not against Roast
        newGame();
        lands("Swamp", 2, opp);
        final Card ink2 = creature("Ink-Eyes Servant of Oni", opp);
        activate(ink2, "Regenerate");
        castPaying("Roast", 2, ink2);
        AssertJUnit.assertTrue("can't be regenerated", in(ink2, ZoneType.Graveyard));
    }

    @Test
    public void rodeoPyromancers() {
        newGame();
        final Card p = creature("Rodeo Pyromancers", me);
        AssertJUnit.assertEquals(204, pt(p));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("RR for the first spell", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(2, red(me));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("not for the second", 2, me.getManaPool().totalMana());

        // Only spells I cast
        newGame();
        creature("Rodeo Pyromancers", me);
        put(opp, hand("Ornithopter", opp).getFirstSpellAbility(), null);
        resolve();
        AssertJUnit.assertEquals(0, me.getManaPool().totalMana());

        // Again at the next turn
        newGame();
        creature("Rodeo Pyromancers", me);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals(0, me.getManaPool().totalMana());
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("the first spell of a new turn", 2, me.getManaPool().totalMana());
    }

    @Test
    public void rushOfBlood() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card rush = hand("Rush of Blood", me);
        AssertJUnit.assertTrue("flash", current(rush).hasFlashSupertype());
        mountains(3);
        cast(rush, elf);
        AssertJUnit.assertEquals("1RR", 3, tappedLands(me));
        AssertJUnit.assertEquals("triple the power: 1 becomes 3", 301, pt(current(elf)));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn only", 101, pt(current(elf)));

        newGame();
        final Card big = creature("Woolly Thoctar", opp);
        castPaying("Rush of Blood", 3, big);
        AssertJUnit.assertEquals("6 becomes 18", 1804, pt(current(big)));

        // Madness R
        newGame();
        mountains(1);
        final Card elf2 = creature("Arbor Elf", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(elf2);
        final Card rush2 = hand("Rush of Blood", me);
        discard(me, rush2);
        AssertJUnit.assertEquals("cast for its madness cost, R", 1, tappedLands(me));
        AssertJUnit.assertEquals(301, pt(current(elf2)));
        AssertJUnit.assertTrue(in(rush2, ZoneType.Graveyard));
    }

    @Test
    public void satyrHoplite() {
        newGame();
        mountains(4);
        final Card hop = creature("Satyr Hoplite", me);
        AssertJUnit.assertEquals(101, pt(hop));
        AssertJUnit.assertTrue(hop.hasKeyword(Keyword.TRAMPLE));
        final Card ram = creature("Satyr Rambler", me);
        final Card feeder = creature("Carrion Feeder", me);
        final Card theirs = creature("Satyr Rambler", opp);
        cast(hand("Titans Strength", me), feeder);
        AssertJUnit.assertEquals("a spell that targets another creature", 0, p1p1(current(hop)));
        cast(hand("Titans Strength", me), hop);
        AssertJUnit.assertEquals("heroic: itself", 1, p1p1(current(hop)));
        AssertJUnit.assertEquals("each Satyr I control", 1, p1p1(current(ram)));
        AssertJUnit.assertEquals("not other creatures", 0, p1p1(current(feeder)));
        AssertJUnit.assertEquals("not the opponent's Satyr", 0, p1p1(current(theirs)));
        cast(hand("Titans Strength", me), hop);
        AssertJUnit.assertEquals("each time", 2, p1p1(current(hop)));
        AssertJUnit.assertEquals(2, p1p1(current(ram)));

        // Only spells I cast
        newGame();
        final Card hop2 = creature("Satyr Hoplite", me);
        lands("Mountain", 1, opp);
        put(opp, hand("Titans Strength", opp).getFirstSpellAbility(), targeting(hop2));
        resolve();
        AssertJUnit.assertEquals(0, p1p1(current(hop2)));
    }

    @Test
    public void satyrRambler() {
        newGame();
        final Card r = creature("Satyr Rambler", me);
        AssertJUnit.assertEquals(201, pt(r));
        AssertJUnit.assertTrue(r.hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertFalse("can't block", canBlock(current(r)));
        AssertJUnit.assertTrue("another creature can", canBlock(creature("Arbor Elf", me)));
        castPaying("Satyr Rambler", 1);
    }

    @Test
    public void scrapMastery() {
        newGame();
        mountains(5);
        final Card myGrave = grave("Ornithopter", me);
        final Card myGraveCreature = grave("Carrion Feeder", me);
        final Card theirGrave = grave("Ornithopter", opp);
        final Card myArt = creature("Ornithopter", me);
        final Card theirArt = creature("Ornithopter", opp);
        final Card myElf = creature("Arbor Elf", me);
        final Card theirElf = creature("Arbor Elf", opp);
        cast(hand("Scrap Mastery", me));
        AssertJUnit.assertEquals("3RR", 5, tappedLands(me));
        AssertJUnit.assertTrue("my exiled artifact returns", in(myGrave, ZoneType.Battlefield));
        AssertJUnit.assertEquals(me, current(myGrave).getController());
        AssertJUnit.assertTrue("their exiled artifact returns", in(theirGrave, ZoneType.Battlefield));
        AssertJUnit.assertEquals(opp, current(theirGrave).getController());
        AssertJUnit.assertTrue("my artifact is sacrificed", in(myArt, ZoneType.Graveyard));
        AssertJUnit.assertTrue("theirs too", in(theirArt, ZoneType.Graveyard));
        AssertJUnit.assertTrue("a card that isn't an artifact stays", in(myGraveCreature, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(myElf, ZoneType.Battlefield) && in(theirElf, ZoneType.Battlefield));
        AssertJUnit.assertEquals("nothing left in exile", 0, count(me, ZoneType.Exile) + count(opp, ZoneType.Exile));
    }

    @Test
    public void searingSpear() {
        newGame();
        final Card s = hand("Searing Spear", me);
        AssertJUnit.assertTrue("flash", current(s).hasFlashSupertype());
        mountains(2);
        cast(s, opp);
        AssertJUnit.assertEquals("1R", 2, tappedLands(me));
        AssertJUnit.assertEquals(17, opp.getLife());

        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        castPaying("Searing Spear", 2, t);
        AssertJUnit.assertEquals(3, current(t).getDamage());

        // Cycling 1
        newGame();
        mountains(1);
        final Card c = hand("Searing Spear", me);
        activate(c, "Cycling");
        AssertJUnit.assertEquals("cycling costs 1", 1, tappedLands(me));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(20, opp.getLife());
    }

    @Test
    public void seethingSong() {
        newGame();
        mountains(3);
        final Card s = hand("Seething Song", me);
        AssertJUnit.assertTrue("flash", current(s).hasFlashSupertype());
        cast(s);
        AssertJUnit.assertEquals("2R", 3, tappedLands(me));
        AssertJUnit.assertEquals("RRRRR", 5, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(5, red(me));
    }

    @Test
    public void seismicSpike() {
        newGame();
        final Card spike = hand("Seismic Spike", me);
        AssertJUnit.assertEquals("mana value 6", 6, current(spike).getCMC());
        mountains(3);
        final Card land = lands("Mountain", 1, opp).get(0);
        AssertJUnit.assertTrue("any land", canTarget(spike, me, current(land)));
        cast(spike, land);
        AssertJUnit.assertEquals("three hybrid symbols paid with R each", 3, tappedLands(me));
        AssertJUnit.assertTrue("destroyed", in(land, ZoneType.Graveyard));
        AssertJUnit.assertEquals("RR", 2, me.getManaPool().totalMana());
        AssertJUnit.assertEquals(2, red(me));

        // 2 for each symbol: six Plains
        newGame();
        lands("Plains", 6, me);
        final Card s2 = hand("Seismic Spike", me);
        AssertJUnit.assertTrue(canPay(s2, me));
        cast(s2, lands("Mountain", 1, opp).get(0));
        AssertJUnit.assertEquals(6, tappedLands(me));

        // R and two 2s: a Mountain and four Plains
        newGame();
        mountains(1);
        lands("Plains", 4, me);
        final Card s3 = hand("Seismic Spike", me);
        AssertJUnit.assertTrue(canPay(s3, me));
        cast(s3, lands("Mountain", 1, opp).get(0));
        AssertJUnit.assertEquals(5, tappedLands(me));

        // Five Plains aren't enough
        newGame();
        lands("Plains", 5, me);
        AssertJUnit.assertFalse(canPay(hand("Seismic Spike", me), me));

        // A land only
        newGame();
        final Card sp = hand("Seismic Spike", me);
        AssertJUnit.assertFalse(canTarget(sp, me, current(creature("Arbor Elf", opp))));
    }

    @Test
    public void seizeTheSpoils() {
        newGame();
        mountains(3);
        final Card junk = hand("Ornithopter", me);
        final Card seize = hand("Seize the Spoils", me);
        AssertJUnit.assertFalse("a sorcery", current(seize).hasFlashSupertype());
        cast(seize);
        AssertJUnit.assertEquals("2R", 3, tappedLands(me));
        AssertJUnit.assertTrue("discarded as an additional cost", in(junk, ZoneType.Graveyard));
        AssertJUnit.assertEquals("draw two cards", 2, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("a Treasure", 1, treasures(me));
        final Card t = tokens(me).get(0);
        mana(t, null);
        AssertJUnit.assertEquals("any color", 1, me.getManaPool().totalMana());

        // Nothing to discard: can't be cast
        newGame();
        mountains(3);
        AssertJUnit.assertFalse(canCast(hand("Seize the Spoils", me), me));
    }

    @Test
    public void shockingSharpshooter() {
        newGame();
        final Card s = creature("Shocking Sharpshooter", me);
        AssertJUnit.assertEquals(103, pt(s));
        AssertJUnit.assertTrue(s.hasKeyword(Keyword.REACH));
        creature("Carrion Feeder", me);
        AssertJUnit.assertEquals("another creature I control enters", 19, opp.getLife());
        creature("Arbor Elf", me);
        AssertJUnit.assertEquals(18, opp.getLife());
        creature("Arbor Elf", opp);
        AssertJUnit.assertEquals("not the opponent's creature", 18, opp.getLife());
        AssertJUnit.assertEquals("never me", 20, me.getLife());

        // Itself entering doesn't count
        newGame();
        castPaying("Shocking Sharpshooter", 2);
        AssertJUnit.assertEquals(20, opp.getLife());

        // Dash R
        newGame();
        mountains(1);
        final Card d = hand("Shocking Sharpshooter", me);
        cast(me, alternative(d, SpellAbility::isDash), null);
        AssertJUnit.assertEquals("dash R", 1, tappedLands(me));
        AssertJUnit.assertTrue("haste", current(d).hasKeyword(Keyword.HASTE));
        creature("Carrion Feeder", me);
        AssertJUnit.assertEquals(19, opp.getLife());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("returned to my hand", in(d, ZoneType.Hand));
    }

    @Test
    public void siegeGangCommander() {
        newGame();
        final Card sgc = castPaying("Siege-Gang Commander", 5);
        AssertJUnit.assertEquals(202, pt(sgc));
        AssertJUnit.assertEquals("three Goblin tokens", 3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.getType().hasSubtype("Goblin"));
            AssertJUnit.assertTrue("red", t.getColor().hasAnyColor(MagicColor.RED));
            t.setSickness(false);
        }
        final Card one = tokens(me).get(0);
        final Card two = tokens(me).get(1);
        AssertJUnit.assertFalse("can't attack alone", attackable(me, opp, current(one)));
        AssertJUnit.assertTrue("with another creature", attackable(me, opp, current(one), current(two)));

        // 1R, sacrifice a Goblin: 2 damage to any target
        lands("Mountain", 2, me);
        AssertJUnit.assertEquals(4, goblins(me));
        activate(sgc, "deals 2 damage", opp);
        AssertJUnit.assertEquals(2, tappedLands(me) - 5);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertEquals("a Goblin sacrificed", 3, goblins(me));
        untapAll(me);
        final Card t2 = creature("Woolly Thoctar", opp);
        activate(sgc, "deals 2 damage", t2);
        AssertJUnit.assertEquals(2, current(t2).getDamage());
        AssertJUnit.assertEquals(2, goblins(me));

        // Only a Goblin can be sacrificed
        newGame();
        mountains(2);
        final Card thoc = creature("Woolly Thoctar", me);
        final Card lone = creature("Siege-Gang Commander", me);
        activate(lone, "deals 2 damage", opp);
        AssertJUnit.assertTrue("a Goblin was sacrificed, not the Thoctar", in(thoc, ZoneType.Battlefield));
        AssertJUnit.assertEquals(3, goblins(me));
        AssertJUnit.assertEquals(18, opp.getLife());
    }

    @Test
    public void silverCladFerocidons() {
        newGame();
        final Card f = creature("Silverclad Ferocidons", me);
        AssertJUnit.assertEquals(805, pt(f));
        final Card myLand = lands("Mountain", 1, me).get(0);
        final Card theirLand = lands("Mountain", 1, opp).get(0);
        final Card theirElf = creature("Arbor Elf", opp);
        final Card src = creature("Carrion Feeder", opp);
        choices(opp).prefer = c -> named(c, "Mountain");
        damage(src, current(f), 1, false);
        AssertJUnit.assertTrue("each opponent sacrifices a permanent of their choice", in(theirLand, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(theirElf, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not me", in(myLand, ZoneType.Battlefield));
        choices(opp).prefer = c -> named(c, "Arbor Elf");
        damage(src, current(f), 1, false);
        AssertJUnit.assertTrue("each time it is dealt damage", in(theirElf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("only the opponent's permanents", 2, count(me, ZoneType.Battlefield));

        // In combat: dealt damage by a blocker
        newGame();
        final Card f2 = creature("Silverclad Ferocidons", me);
        final Card blocker = creature("Arbor Elf", opp);
        final Card theirLand2 = lands("Mountain", 1, opp).get(0);
        choices(opp).prefer = c -> named(c, "Mountain");
        attack(me, java.util.Map.of(blocker, f2), f2);
        AssertJUnit.assertEquals("the blocker dealt it damage", 1, current(f2).getDamage());
        AssertJUnit.assertTrue("they sacrificed a permanent", in(theirLand2, ZoneType.Graveyard));
    }

    @Test
    public void skarrganFirebird() {
        newGame();
        final Card b = castPaying("Skarrgan Firebird", 5);
        AssertJUnit.assertEquals("no bloodthirst without damage", 303, pt(b));
        AssertJUnit.assertTrue(b.hasKeyword(Keyword.FLYING));

        newGame();
        mountains(5);
        damage(creature("Carrion Feeder", me), opp, 1, false);
        final Card b2 = hand("Skarrgan Firebird", me);
        cast(b2);
        AssertJUnit.assertEquals("bloodthirst 3", 606, pt(current(b2)));
        AssertJUnit.assertEquals(3, p1p1(current(b2)));

        // Damage to me doesn't count
        newGame();
        mountains(5);
        damage(creature("Carrion Feeder", opp), me, 1, false);
        final Card b3 = hand("Skarrgan Firebird", me);
        cast(b3);
        AssertJUnit.assertEquals(303, pt(current(b3)));

        // R: return from the graveyard, if an opponent was dealt damage this turn
        newGame();
        mountains(1);
        final Card g = grave("Skarrgan Firebird", me);
        AssertJUnit.assertFalse("no damage yet", canActivate(me, g, "Return"));
        damage(creature("Carrion Feeder", me), me, 1, false);
        AssertJUnit.assertFalse("damage to me doesn't count", canActivate(me, g, "Return"));
        damage(creature("Arbor Elf", me), opp, 1, false);
        AssertJUnit.assertTrue(canActivate(me, g, "Return"));
        activate(g, "Return");
        AssertJUnit.assertEquals("R", 1, tappedLands(me));
        AssertJUnit.assertTrue("returned to my hand", in(g, ZoneType.Hand));
    }

    @Test
    public void skinbrandGoblin() {
        newGame();
        final Card g = castPaying("Skinbrand Goblin", 2);
        AssertJUnit.assertEquals(201, pt(g));
        AssertJUnit.assertTrue(g.hasKeyword(Keyword.FIRST_STRIKE));

        // Bloodrush
        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card idle = creature("Carrion Feeder", me);
        final Card land = lands("Mountain", 1, me).get(0);
        attackThen(a);
        final Card gob = hand("Skinbrand Goblin", me);
        final SpellAbility br = ability(current(gob), "Target attacking creature");
        br.setActivatingPlayer(me);
        AssertJUnit.assertFalse("an attacking creature only", br.canTarget(current(idle)));
        activate(gob, "Target attacking creature", a);
        AssertJUnit.assertTrue("discarded", in(gob, ZoneType.Graveyard));
        AssertJUnit.assertTrue("a land returned to my hand", in(land, ZoneType.Hand));
        AssertJUnit.assertEquals("+2/+1", 302, pt(current(a)));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.FIRST_STRIKE));
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("3 combat damage", 17, opp.getLife());

        // No land to return: can't
        newGame();
        final Card a2 = creature("Arbor Elf", me);
        attackThen(a2);
        AssertJUnit.assertFalse(canActivate(me, hand("Skinbrand Goblin", me), "Target attacking creature"));
    }

    @Test
    public void skirkProspector() {
        newGame();
        final Card p = creature("Skirk Prospector", me);
        AssertJUnit.assertEquals(101, pt(p));
        final forge.game.cost.CostSacrifice sac = (forge.game.cost.CostSacrifice) p.getManaAbilities().get(0).getPayCosts()
                .getCostParts().stream().filter(c -> c instanceof forge.game.cost.CostSacrifice).findFirst().orElseThrow();
        AssertJUnit.assertEquals("a Goblin, not any creature", "Goblin", sac.getType());
        mana(p, null);
        AssertJUnit.assertEquals("R", 1, red(me));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue("sacrificed itself, a Goblin", in(p, ZoneType.Graveyard));

        // Only a Goblin
        newGame();
        final Card p2 = creature("Skirk Prospector", me);
        final Card thoc = creature("Woolly Thoctar", me);
        mana(p2, null);
        AssertJUnit.assertTrue(in(thoc, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(p2, ZoneType.Graveyard));

        // A token Goblin
        newGame();
        final Card p3 = creature("Skirk Prospector", me);
        final Card tok = addToken("tbld_r_1_1_goblin_alone", me);
        mana(p3, null);
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertEquals("one Goblin left", 1, goblins(me));
        AssertJUnit.assertTrue(in(p3, ZoneType.Battlefield) || in(tok, ZoneType.Battlefield));
    }

    @Test
    public void sliceAndDice() {
        newGame();
        final Card sd = hand("Slice and Dice", me);
        AssertJUnit.assertEquals("4RR", 6, current(sd).getCMC());
        final Card t = creature("Woolly Thoctar", opp);
        final Card elf = creature("Arbor Elf", me);
        final Card orn = creature("Ornithopter", opp);
        final Card big = creature("Woolly Thoctar", me);
        addCounters(big, CounterEnumType.P1P1, 1);
        mountains(6);
        cast(sd);
        AssertJUnit.assertEquals(6, tappedLands(me));
        AssertJUnit.assertTrue("4 damage to each creature, theirs", in(t, ZoneType.Graveyard) && in(orn, ZoneType.Graveyard));
        AssertJUnit.assertTrue("and mine", in(elf, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a 7/5 survives with 4 damage", 4, current(big).getDamage());

        // Cycling 2R, and the discard trigger with a Mountain
        newGame();
        mountains(3);
        final Card elf2 = creature("Arbor Elf", me);
        final Card t2 = creature("Woolly Thoctar", opp);
        final Card c = hand("Slice and Dice", me);
        activate(c, "Cycling");
        AssertJUnit.assertEquals("cycling 2R", 3, tappedLands(me));
        AssertJUnit.assertEquals("drew a card", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertTrue("1 damage to each creature: the Elf dies", in(elf2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("theirs gets 1", 1, current(t2).getDamage());

        // Discarded some other way, with a Mountain
        newGame();
        mountains(1);
        final Card elf3 = creature("Arbor Elf", me);
        discard(me, hand("Slice and Dice", me));
        AssertJUnit.assertTrue(in(elf3, ZoneType.Graveyard));

        // Without a Mountain: nothing
        newGame();
        lands("Plains", 1, me);
        final Card elf4 = creature("Arbor Elf", me);
        discard(me, hand("Slice and Dice", me));
        AssertJUnit.assertTrue("no Mountain", in(elf4, ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, current(elf4).getDamage());
    }

    @Test
    public void slobadIronGoblin() {
        newGame();
        castPaying("Slobad Iron Goblin", 3);

        newGame();
        final Card s = creature("Slobad Iron Goblin", me);
        AssertJUnit.assertEquals(304, pt(s));
        AssertJUnit.assertTrue("legendary", s.getType().isLegendary());
        final SpellAbility ma = s.getManaAbilities().get(0);
        ma.setActivatingPlayer(me);
        AssertJUnit.assertFalse("no artifact to sacrifice", ma.canPlay());
        final Card orn = creature("Ornithopter", me);
        mana(s, null);
        AssertJUnit.assertEquals("one plus the mana value 0", 1, red(me));
        AssertJUnit.assertEquals(1, me.getManaPool().totalMana());
        AssertJUnit.assertTrue(in(orn, ZoneType.Graveyard));
        AssertJUnit.assertTrue("tapped", current(s).isTapped());

        newGame();
        final Card s2 = creature("Slobad Iron Goblin", me);
        enter("Reapers Talisman", me);
        mana(s2, null);
        AssertJUnit.assertEquals("one plus the mana value 1", 2, red(me));
        AssertJUnit.assertEquals(2, me.getManaPool().totalMana());
    }

    @Test
    public void sowingSalt() {
        newGame();
        mountains(4);
        final Card land = lands("Wastes", 1, opp).get(0);
        final Card g = grave("Wastes", opp);
        final Card h = hand("Wastes", opp);
        final Card keep = hand("Mountain", opp);
        library(opp, "Wastes", "Mountain", "Wastes");
        final Card mineGrave = grave("Wastes", me);
        final Card sowing = hand("Sowing Salt", me);
        AssertJUnit.assertFalse("a basic-typed land", canTarget(sowing, me, current(lands("Mountain", 1, opp).get(0))));
        AssertJUnit.assertTrue("Wastes has no basic land type", canTarget(sowing, me, current(land)));
        choices(me).prefer = c -> named(c, "Wastes");
        cast(sowing, land);
        AssertJUnit.assertEquals("2RR", 4, tappedLands(me));
        AssertJUnit.assertTrue(in(land, ZoneType.Exile));
        AssertJUnit.assertTrue("its controller's graveyard", in(g, ZoneType.Exile));
        AssertJUnit.assertTrue("hand", in(h, ZoneType.Exile));
        AssertJUnit.assertEquals("and library: all five", 5, countNamed(opp, ZoneType.Exile, "Wastes"));
        AssertJUnit.assertEquals("no Wastes left in their library", 0, countNamed(opp, ZoneType.Library, "Wastes"));
        AssertJUnit.assertTrue("other cards stay", in(keep, ZoneType.Hand));
        AssertJUnit.assertEquals("another player's card stays", ZoneType.Graveyard, current(mineGrave).getZone().getZoneType());
        AssertJUnit.assertEquals(1, countNamed(opp, ZoneType.Library, "Mountain"));
    }

    @Test
    public void spikeshotElder() {
        newGame();
        final Card e = creature("Spikeshot Elder", me);
        AssertJUnit.assertEquals(101, pt(e));
        mountains(3);
        activate(e, "damage equal to its power", opp);
        AssertJUnit.assertEquals("1RR", 3, tappedLands(me));
        AssertJUnit.assertEquals("power 1", 19, opp.getLife());
        addCounters(e, CounterEnumType.P1P1, 2);
        untapAll(me);
        activate(e, "damage equal to its power", opp);
        AssertJUnit.assertEquals("power 3", 16, opp.getLife());
        final Card t = creature("Woolly Thoctar", opp);
        untapAll(me);
        activate(e, "damage equal to its power", t);
        AssertJUnit.assertEquals("any target: a creature", 3, current(t).getDamage());
        // Power 6, toughness 4 after +3/+1 on a 3/3: damage is its power, not its toughness
        untapAll(me);
        lands("Mountain", 1, me);
        cast(hand("Titans Strength", me), e);
        AssertJUnit.assertEquals(604, pt(current(e)));
        activate(e, "damage equal to its power", opp);
        AssertJUnit.assertEquals("power 6", 10, opp.getLife());
        newGame();
        castPaying("Spikeshot Elder", 1);
    }

    @Test
    public void spitebellows() {
        newGame();
        mountains(6);
        final Card victim = creature("Woolly Thoctar", opp);
        addCounters(victim, CounterEnumType.P1P1, 2);
        choices(me).targets = List.of(victim);
        final Card s = hand("Spitebellows", me);
        cast(s);
        AssertJUnit.assertEquals("5R", 6, tappedLands(me));
        AssertJUnit.assertEquals(601, pt(current(s)));
        AssertJUnit.assertTrue(current(s).isEnchantment() && current(s).isCreature());
        AssertJUnit.assertTrue("6 damage kills an 8/6", in(victim, ZoneType.Graveyard));
        AssertJUnit.assertTrue("it stays", in(s, ZoneType.Battlefield));

        // A creature with toughness 7 survives 6 damage
        newGame();
        mountains(6);
        final Card v2 = creature("Woolly Thoctar", opp);
        addCounters(v2, CounterEnumType.P1P1, 3);
        choices(me).targets = List.of(v2);
        cast(hand("Spitebellows", me));
        AssertJUnit.assertEquals(6, current(v2).getDamage());
        AssertJUnit.assertTrue(in(v2, ZoneType.Battlefield));

        // Evoke 1RR
        newGame();
        mountains(3);
        final Card v3 = creature("Woolly Thoctar", opp);
        choices(me).targets = List.of(v3);
        final Card e = hand("Spitebellows", me);
        cast(me, alternative(e, SpellAbility::isEvoke), null);
        AssertJUnit.assertEquals("evoke 1RR", 3, tappedLands(me));
        AssertJUnit.assertTrue("sacrificed", in(e, ZoneType.Graveyard));
        AssertJUnit.assertTrue("still dealt its damage", in(v3, ZoneType.Graveyard));
    }

    @Test
    public void staggershock() {
        newGame();
        final Card sp = castPaying("Staggershock", 3, opp);
        AssertJUnit.assertTrue(sp.hasFlashSupertype());
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue("rebound: exiled as it resolves", in(sp, ZoneType.Exile));
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertEquals("cast again at the next upkeep", 16, opp.getLife());
        AssertJUnit.assertTrue(in(sp, ZoneType.Graveyard));

        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        castPaying("Staggershock", 3, t);
        AssertJUnit.assertEquals("any target: a creature", 2, current(t).getDamage());

        newGame();
        mountains(3);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertTrue("flash", canCast(hand("Staggershock", me), me));
    }

    @Test
    public void stoneRain() {
        newGame();
        final Card land = lands("Mountain", 1, opp).get(0);
        final Card sr = castPaying("Stone Rain", 3, land);
        AssertJUnit.assertTrue(sr.hasFlashSupertype());
        AssertJUnit.assertTrue("destroyed", in(land, ZoneType.Graveyard));
        AssertJUnit.assertFalse("a land only", canTarget(hand("Stone Rain", me), me, current(creature("Arbor Elf", opp))));

        // Cycling 2
        newGame();
        mountains(2);
        final Card c = hand("Stone Rain", me);
        activate(c, "Cycling");
        AssertJUnit.assertEquals("cycling 2", 2, tappedLands(me));
        AssertJUnit.assertTrue(in(c, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", 1, me.getNumDrawnThisTurn());
    }

    @Test
    public void strafe() {
        newGame();
        mountains(1);
        final Card thoc = creature("Woolly Thoctar", opp);
        final Card elf0 = creature("Arbor Elf", opp);
        final Card orn = creature("Arbor Elf", opp);
        addCounters(orn, CounterEnumType.P1P1, 2);
        final Card strafe = hand("Strafe", me);
        AssertJUnit.assertTrue("flash", current(strafe).hasFlashSupertype());
        AssertJUnit.assertFalse("nonred", canTarget(strafe, me, current(thoc)));
        AssertJUnit.assertTrue(canTarget(strafe, me, current(elf0)));
        AssertJUnit.assertFalse("a creature only", canTarget(strafe, me, opp));
        library(me, "Mountain", "Forest");
        final Card forest = top(me);
        choices(me).prefer = c -> c == forest;
        cast(strafe, orn);
        AssertJUnit.assertEquals("R", 1, tappedLands(me));
        AssertJUnit.assertEquals("3 damage kills a 3/3", ZoneType.Graveyard, current(orn).getZone().getZoneType());
        AssertJUnit.assertTrue("scan: the chosen card is exiled", in(forest, ZoneType.Exile));
        AssertJUnit.assertTrue("the other goes back on top", named(top(me), "Mountain"));
        AssertJUnit.assertEquals("one exiled, none drawn", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(0, me.getNumDrawnThisTurn());

        newGame();
        final Card big = creature("Woolly Thoctar", opp);
        final Card elf = creature("Arbor Elf", opp);
        castPaying("Strafe", 1, elf);
        AssertJUnit.assertEquals(ZoneType.Graveyard, current(elf).getZone().getZoneType());
        AssertJUnit.assertTrue(in(big, ZoneType.Battlefield));
    }

    @Test
    public void surtlandFlinger() {
        newGame();
        final Card fl = creature("Surtland Flinger", me);
        AssertJUnit.assertEquals(406, pt(fl));
        final Card fodder = creature("Woolly Thoctar", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        attack(me, null, fl);
        AssertJUnit.assertTrue("sacrificed another creature", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertEquals("its power 6 to any target, then 4 in combat", 10, opp.getLife());

        // A Giant: twice its power
        newGame();
        final Card fl2 = creature("Surtland Flinger", me);
        final Card giant = creature("Brine Giant", me);
        choices(me).confirm = true;
        choices(me).targets = List.of(opp);
        attack(me, null, fl2);
        AssertJUnit.assertTrue(in(giant, ZoneType.Graveyard));
        AssertJUnit.assertEquals("5 power doubled to 10, then 4 in combat", 6, opp.getLife());

        // A creature as the target
        newGame();
        final Card fl3 = creature("Surtland Flinger", me);
        final Card fodder3 = creature("Woolly Thoctar", me);
        final Card victim = creature("Woolly Thoctar", opp);
        choices(me).confirm = true;
        choices(me).targets = List.of(victim);
        attack(me, java.util.Map.of(), fl3);
        AssertJUnit.assertTrue(in(fodder3, ZoneType.Graveyard));
        AssertJUnit.assertTrue("6 damage to a 6/4", in(victim, ZoneType.Graveyard));

        // Declined
        newGame();
        final Card fl4 = creature("Surtland Flinger", me);
        final Card fodder4 = creature("Woolly Thoctar", me);
        choices(me).confirm = false;
        attack(me, null, fl4);
        AssertJUnit.assertTrue("not sacrificed", in(fodder4, ZoneType.Battlefield));
        AssertJUnit.assertEquals(16, opp.getLife());

        // Only on attack
        newGame();
        final Card fl5 = creature("Surtland Flinger", me);
        choices(me).confirm = true;
        final Card fodder5 = creature("Woolly Thoctar", me);
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertTrue("didn't attack", in(fodder5, ZoneType.Battlefield) && in(fl5, ZoneType.Battlefield));
    }

    @Test
    public void surveyTheWreckage() {
        newGame();
        mountains(5);
        final Card land = lands("Mountain", 1, opp).get(0);
        final Card s = hand("Survey the Wreckage", me);
        AssertJUnit.assertFalse("a sorcery, as its picture says", current(s).hasFlashSupertype());
        cast(s, land);
        AssertJUnit.assertEquals("4R", 5, tappedLands(me));
        AssertJUnit.assertTrue("destroyed", in(land, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card tok = tokens(me).get(0);
        AssertJUnit.assertEquals(101, pt(tok));
        AssertJUnit.assertTrue(tok.getType().hasSubtype("Goblin"));
        AssertJUnit.assertTrue(tok.getColor().hasAnyColor(MagicColor.RED));
        tok.setSickness(false);
        AssertJUnit.assertFalse("can't attack alone", attackable(me, opp, current(tok)));
        AssertJUnit.assertTrue("to the graveyard, flashback follows", in(s, ZoneType.Graveyard));

        // Flashback 1RR
        newGame();
        mountains(3);
        final Card land2 = lands("Mountain", 1, opp).get(0);
        final Card s2 = grave("Survey the Wreckage", me);
        cast(me, alternative(s2, SpellAbility::isFlashback), targeting(land2));
        AssertJUnit.assertEquals("flashback 1RR", 3, tappedLands(me));
        AssertJUnit.assertTrue(in(land2, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, tokens(me).size());
        AssertJUnit.assertTrue("exiled after flashback", in(s2, ZoneType.Exile));

        // Not at instant speed
        newGame();
        mountains(5);
        lands("Mountain", 1, opp);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse(canCast(hand("Survey the Wreckage", me), me));
    }

    @Test
    public void thatcherRevolt() {
        newGame();
        castPaying("Thatcher Revolt", 2);
        AssertJUnit.assertEquals(3, tokens(me).size());
        for (final Card t : tokens(me)) {
            AssertJUnit.assertEquals(101, pt(t));
            AssertJUnit.assertTrue(t.getName().startsWith("Peasant"));
            AssertJUnit.assertTrue("white", t.getColor().hasAnyColor(MagicColor.WHITE));
            AssertJUnit.assertTrue("haste", t.hasKeyword(Keyword.HASTE));
        }
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("sacrificed at the next end step", 0, tokens(me).size());
    }

    @Test
    public void thrillOfPossibility() {
        // Additional cost: discard a card
        newGame();
        mountains(2);
        final Card thrill = hand("Thrill of Possibility", me);
        AssertJUnit.assertTrue("flash", current(thrill).hasFlashSupertype());
        AssertJUnit.assertFalse("nothing to discard", canCast(thrill, me));

        // Roll, cards in hand, cards in the graveyard
        for (final int[] r : new int[][] {{1, 1, 3}, {2, 2, 2}, {5, 2, 2}, {6, 3, 2}}) {
            newGame();
            mountains(2);
            final Card junk = hand("Ornithopter", me);
            final Card t = hand("Thrill of Possibility", me);
            rolling(r[0], () -> cast(t));
            AssertJUnit.assertEquals("1R", 2, tappedLands(me));
            AssertJUnit.assertTrue("discarded as an additional cost", in(junk, ZoneType.Graveyard));
            AssertJUnit.assertEquals("rolled " + r[0] + ": cards drawn", r[0] == 6 ? 3 : 2, me.getNumDrawnThisTurn());
            AssertJUnit.assertEquals("rolled " + r[0] + ": cards in hand", r[1], count(me, ZoneType.Hand));
            AssertJUnit.assertEquals("rolled " + r[0] + ": graveyard", r[2], count(me, ZoneType.Graveyard));
        }
    }

    @Test
    public void thrivingGrubs() {
        newGame();
        final Card g = enter("Thriving Grubs", me);
        g.setSickness(false);
        AssertJUnit.assertEquals(101, pt(g));
        AssertJUnit.assertEquals("three energy counters", 3, me.getCounters(CounterEnumType.ENERGY));
        choices(me).confirm = true;
        attack(me, null, g);
        AssertJUnit.assertEquals("paid E", 2, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(current(g)));
        AssertJUnit.assertEquals("2 damage", 18, opp.getLife());

        newGame();
        final Card g2 = creature("Thriving Grubs", me);
        choices(me).confirm = false;
        attack(me, null, g2);
        AssertJUnit.assertEquals("didn't pay", 3, me.getCounters(CounterEnumType.ENERGY));
        AssertJUnit.assertEquals(0, p1p1(current(g2)));
        AssertJUnit.assertEquals(19, opp.getLife());

        newGame();
        castPaying("Thriving Grubs", 2);
        AssertJUnit.assertEquals("energy from casting it", 3, me.getCounters(CounterEnumType.ENERGY));
    }

    @Test
    public void tinStreetMarket() {
        newGame();
        final Card target = lands("Forest", 1, me).get(0);
        final Card other = lands("Forest", 1, me).get(0);
        final Card aura = castPaying("Tin Street Market", 1, target);
        AssertJUnit.assertEquals(current(target), aura.getEnchantingCard());
        AssertJUnit.assertFalse("only the enchanted land", canActivate(me, other, "Draw a card"));
        final Card junk = hand("Ornithopter", me);
        library(me, "Mountain");
        activate(target, "Draw a card");
        AssertJUnit.assertTrue("discarded", in(junk, ZoneType.Graveyard));
        AssertJUnit.assertEquals("drew a card", 1, me.getNumDrawnThisTurn());
        AssertJUnit.assertTrue("tapped", current(target).isTapped());
        AssertJUnit.assertFalse("T: once", canActivate(me, target, "Draw a card"));

        // An opponent's land: the land's controller gets the ability
        newGame();
        final Card theirs = lands("Forest", 1, opp).get(0);
        final Card theirJunk = hand("Ornithopter", opp);
        library(opp, "Mountain");
        castPaying("Tin Street Market", 1, theirs);
        AssertJUnit.assertFalse("not mine", canActivate(me, theirs, "Draw a card"));
        activate(theirs, "Draw a card");
        AssertJUnit.assertTrue(in(theirJunk, ZoneType.Graveyard));
        AssertJUnit.assertEquals(1, opp.getNumDrawnThisTurn());

        // A land only
        newGame();
        AssertJUnit.assertFalse(canTarget(hand("Tin Street Market", me), me, current(creature("Arbor Elf", me))));
    }

    @Test
    public void titansStrength() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final TbldGreenCards3Test.Scries s = new TbldGreenCards3Test.Scries();
        game.subscribeToEvents(s);
        library(me, "Mountain", "Forest");
        final Card spell = hand("Titans Strength", me);
        AssertJUnit.assertTrue("flash", current(spell).hasFlashSupertype());
        mountains(1);
        cast(spell, elf);
        AssertJUnit.assertEquals("R", 1, tappedLands(me));
        AssertJUnit.assertEquals("+3/+1", 402, pt(current(elf)));
        AssertJUnit.assertEquals("scry 2", 2, s.total);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("this turn", 101, pt(current(elf)));
    }

    @Test
    public void totalWar() {
        newGame();
        final Card tw = castPaying("Total War", 3);
        final Card a = creature("Arbor Elf", me);
        final Card sleeper = creature("Carrion Feeder", me);
        sleeper.setTapped(true);
        choices(me).attackers = List.of(a);
        playUntil(me, PhaseType.MAIN2);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertTrue("tapped from attacking", current(a).isTapped());
        lands("Mountain", 1, me);
        final Card junk = hand("Ornithopter", me);
        AssertJUnit.assertTrue(canActivate(me, tw, "Untap each creature"));
        activate(tw, "Untap each creature");
        AssertJUnit.assertEquals("R", 4, tappedLands(me));
        AssertJUnit.assertTrue("discarded", in(junk, ZoneType.Graveyard));
        AssertJUnit.assertFalse("untapped the creature that attacked", current(a).isTapped());
        AssertJUnit.assertTrue("not one that didn't", current(sleeper).isTapped());
        choices(me).attackers = List.of(a);
        playUntil(me, PhaseType.END_OF_TURN);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals("an additional combat phase", 18, opp.getLife());

        // Sorcery speed, and a card to discard
        newGame();
        final Card tw2 = enter("Total War", me);
        lands("Mountain", 1, me);
        AssertJUnit.assertFalse("no card to discard", canActivate(me, tw2, "Untap each creature"));
        hand("Ornithopter", me);
        AssertJUnit.assertTrue(canActivate(me, tw2, "Untap each creature"));
        playUntil(opp, PhaseType.MAIN1);
        hand("Ornithopter", me); // not earlier: the AI would cast it
        AssertJUnit.assertFalse("not at flash speed", canActivate(me, tw2, "Untap each creature"));
    }

    @Test
    public void touchOfTheVoid() {
        newGame();
        final Card spell = hand("Touch of the Void", me);
        resolve();
        AssertJUnit.assertTrue("devoid", current(spell).isColorless());
        mountains(3);
        cast(spell, opp);
        AssertJUnit.assertEquals("2R", 3, tappedLands(me));
        AssertJUnit.assertEquals("4 damage", 16, opp.getLife());

        // A creature that dies is exiled instead
        newGame();
        final Card t = creature("Woolly Thoctar", opp);
        castPaying("Touch of the Void", 3, t);
        AssertJUnit.assertTrue("exiled instead of dying", in(t, ZoneType.Exile));

        // Dealt damage this way, and dying later this turn
        newGame();
        final Card big = creature("Woolly Thoctar", opp);
        addCounters(big, CounterEnumType.P1P1, 2);
        final Card other = creature("Woolly Thoctar", opp);
        castPaying("Touch of the Void", 3, big);
        AssertJUnit.assertEquals(4, current(big).getDamage());
        kill(big);
        AssertJUnit.assertTrue("exiled instead", in(big, ZoneType.Exile));
        kill(other);
        AssertJUnit.assertTrue("a creature it didn't damage dies normally", in(other, ZoneType.Graveyard));

        // Loses indestructible
        newGame();
        final Card ind = creature("Woolly Thoctar", opp);
        ind.addChangedCardKeywords(List.of("Indestructible"), List.of(), false, game.getNextTimestamp(), null);
        resolve();
        kill(ind);
        AssertJUnit.assertTrue("indestructible survives lethal damage", in(ind, ZoneType.Battlefield));
        newGame();
        final Card ind2 = creature("Woolly Thoctar", opp);
        ind2.addChangedCardKeywords(List.of("Indestructible"), List.of(), false, game.getNextTimestamp(), null);
        resolve();
        castPaying("Touch of the Void", 3, ind2);
        AssertJUnit.assertTrue("it loses indestructible, so it dies (and is exiled)", in(ind2, ZoneType.Exile));

        // Can't be regenerated
        newGame();
        lands("Swamp", 2, opp);
        final Card ink = creature("Ink-Eyes Servant of Oni", opp);
        activate(ink, "Regenerate");
        castPaying("Touch of the Void", 3, ink);
        AssertJUnit.assertTrue("not regenerated", in(ink, ZoneType.Exile));
    }

    @Test
    public void twinflame() {
        newGame();
        mountains(4);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Carrion Feeder", me);
        final Card theirs = creature("Woolly Thoctar", opp);
        AssertJUnit.assertFalse("creatures I control", canTarget(hand("Twinflame", me), me, current(theirs)));
        cast(hand("Twinflame", me), a, b);
        AssertJUnit.assertEquals("1R, and 1R more for the second target", 4, tappedLands(me));
        AssertJUnit.assertEquals(2, tokens(me).size());
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Arbor Elf") - 1);
        for (final Card t : tokens(me)) {
            AssertJUnit.assertTrue("haste", t.hasKeyword(Keyword.HASTE));
        }
        AssertJUnit.assertTrue(tokens(me).stream().anyMatch(t -> named(t, "Arbor Elf")));
        AssertJUnit.assertTrue(tokens(me).stream().anyMatch(t -> named(t, "Carrion Feeder")));
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("exiled at the next end step", 0, tokens(me).size());
        AssertJUnit.assertTrue("the originals stay", in(a, ZoneType.Battlefield) && in(b, ZoneType.Battlefield));

        newGame();
        mountains(2);
        final Card c = creature("Arbor Elf", me);
        cast(hand("Twinflame", me), c);
        AssertJUnit.assertEquals("one target: 1R", 2, tappedLands(me));
        AssertJUnit.assertEquals(1, tokens(me).size());

        newGame();
        mountains(2);
        creature("Arbor Elf", me);
        cast(hand("Twinflame", me));
        AssertJUnit.assertEquals("any number of targets, even none", 2, tappedLands(me));
        AssertJUnit.assertEquals(0, tokens(me).size());

        newGame();
        mountains(6);
        final Card d1 = creature("Arbor Elf", me);
        final Card d2 = creature("Carrion Feeder", me);
        final Card d3 = creature("Ornithopter", me);
        cast(hand("Twinflame", me), d1, d2, d3);
        AssertJUnit.assertEquals("1R + 1R + 1R", 6, tappedLands(me));
        AssertJUnit.assertEquals(3, tokens(me).size());
    }

    @Test
    public void underworldRageHound() {
        newGame();
        final Card h = creature("Underworld Rage-Hound", me);
        AssertJUnit.assertEquals(301, pt(h));
        AssertJUnit.assertFalse("attacks each combat if able: no attackers is illegal", CombatUtil.validateAttackers(new Combat(me)));
        AssertJUnit.assertTrue(attackable(me, opp, current(h)));
        final Card other = creature("Arbor Elf", me);
        AssertJUnit.assertFalse("it must attack even with others", attackable(me, opp, current(other)));

        // Cast from my hand: no counter, no haste
        newGame();
        final Card c = castPaying("Underworld Rage-Hound", 2);
        AssertJUnit.assertEquals(301, pt(c));
        AssertJUnit.assertFalse(c.hasKeyword(Keyword.HASTE));

        // Escape 3R, exile four other cards
        newGame();
        mountains(4);
        final Card e = grave("Underworld Rage-Hound", me);
        final List<Card> fodder = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            fodder.add(grave("Ornithopter", me));
        }
        cast(me, alternative(e, SpellAbility::isEscape), null);
        AssertJUnit.assertEquals("escape 3R", 4, tappedLands(me));
        AssertJUnit.assertTrue(in(e, ZoneType.Battlefield));
        AssertJUnit.assertEquals("a +1/+1 counter", 1, p1p1(current(e)));
        AssertJUnit.assertEquals(402, pt(current(e)));
        AssertJUnit.assertTrue("haste", current(e).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("four other cards exiled", 4, count(me, ZoneType.Exile));
        AssertJUnit.assertEquals(0, count(me, ZoneType.Graveyard));

        // Three other cards aren't enough
        newGame();
        mountains(4);
        final Card e2 = grave("Underworld Rage-Hound", me);
        for (int i = 0; i < 3; i++) {
            grave("Ornithopter", me);
        }
        AssertJUnit.assertFalse(current(e2).getAllPossibleAbilities(me, true).stream().anyMatch(SpellAbility::isEscape));
    }

    @Test
    public void unexpectedWindfall() {
        newGame();
        mountains(4);
        final Card junk = hand("Ornithopter", me);
        final Card w = hand("Unexpected Windfall", me);
        AssertJUnit.assertTrue("flash", current(w).hasFlashSupertype());
        cast(w);
        AssertJUnit.assertEquals("2RR", 4, tappedLands(me));
        AssertJUnit.assertTrue("discarded as an additional cost", in(junk, ZoneType.Graveyard));
        AssertJUnit.assertEquals("draw two", 2, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("two Treasures", 2, treasures(me));

        newGame();
        mountains(4);
        AssertJUnit.assertFalse("nothing to discard", canCast(hand("Unexpected Windfall", me), me));
    }

    @Test
    public void urabraskHereticPraetor() {
        newGame();
        final Card u = creature("Urabrask Heretic Praetor", me);
        AssertJUnit.assertEquals(404, pt(u));
        AssertJUnit.assertTrue(u.hasKeyword(Keyword.HASTE));
        AssertJUnit.assertTrue("legendary", u.getType().isLegendary());
        final Card theirTop = top(opp);
        final Card myTop = top(me);
        final int theirLib = count(opp, ZoneType.Library);

        // At the opponent's upkeep their next draw becomes an exile they may play
        playUntil(opp, PhaseType.DRAW);
        AssertJUnit.assertTrue("exiled instead of drawn", in(theirTop, ZoneType.Exile));
        AssertJUnit.assertEquals("just one card", 1, count(opp, ZoneType.Exile));
        AssertJUnit.assertEquals("no draw", 0, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals(theirLib - 1, count(opp, ZoneType.Library));
        AssertJUnit.assertTrue("they may play it", mayPlay(theirTop, opp));
        AssertJUnit.assertFalse("not me", mayPlay(theirTop, me));
        // only the next time
        opp.drawCards(1);
        AssertJUnit.assertEquals("a second draw is a draw", 1, count(opp, ZoneType.Hand));

        // At my upkeep, my top card
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("they may no longer play theirs", mayPlay(theirTop, opp));
        AssertJUnit.assertTrue("exiled", in(myTop, ZoneType.Exile));
        AssertJUnit.assertEquals("just one card", 1, count(me, ZoneType.Exile));
        AssertJUnit.assertTrue("I may play it", mayPlay(myTop, me));
        playUntil(me, PhaseType.DRAW);
        AssertJUnit.assertEquals("my own draw is a draw", 1, me.getNumDrawnThisTurn());
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("only this turn", mayPlay(myTop, me));
    }

    @Test
    public void viashinoFangtail() {
        newGame();
        lands("Mountain", 2, me);
        lands("Plains", 1, me);
        AssertJUnit.assertFalse("RRR: a Plains can't pay", canPay(hand("Viashino Fangtail", me), me));
        newGame();
        mountains(3);
        AssertJUnit.assertTrue(canPay(hand("Viashino Fangtail", me), me));

        // Riot: a counter
        newGame();
        choices(me).payUnless = true;
        final Card f = castPaying("Viashino Fangtail", 3);
        AssertJUnit.assertEquals(303, pt(f));
        AssertJUnit.assertEquals(1, p1p1(f));
        AssertJUnit.assertFalse(f.hasKeyword(Keyword.HASTE));

        // Riot: haste, and T: 1 damage
        newGame();
        choices(me).payUnless = false;
        final Card f2 = castPaying("Viashino Fangtail", 3);
        AssertJUnit.assertEquals(202, pt(f2));
        AssertJUnit.assertTrue(f2.hasKeyword(Keyword.HASTE));
        activate(f2, "deals 1 damage", opp);
        AssertJUnit.assertEquals("1 damage without a counter", 19, opp.getLife());
        AssertJUnit.assertTrue("T", current(f2).isTapped());

        // With a +1/+1 counter: 2 damage
        newGame();
        choices(me).payUnless = false;
        final Card f3 = creature("Viashino Fangtail", me);
        addCounters(f3, CounterEnumType.P1P1, 1);
        final Card t = creature("Woolly Thoctar", opp);
        activate(f3, "deals 1 damage", t);
        AssertJUnit.assertEquals("2 damage with a counter", 2, current(t).getDamage());
    }

    @Test
    public void vileAggregate() {
        newGame();
        final Card v = creature("Vile Aggregate", me);
        AssertJUnit.assertTrue("devoid", v.isColorless());
        AssertJUnit.assertEquals("itself", 105, pt(v));
        AssertJUnit.assertTrue(v.hasKeyword(Keyword.TRAMPLE));
        creature("Ornithopter", me);
        AssertJUnit.assertEquals("a colorless creature I control", 205, pt(current(v)));
        creature("Arbor Elf", me);
        creature("Ornithopter", opp);
        AssertJUnit.assertEquals("not colored or theirs", 205, pt(current(v)));

        // Ingest
        final int lib = count(opp, ZoneType.Library);
        attack(me, null, v);
        AssertJUnit.assertEquals("2 combat damage", 18, opp.getLife());
        AssertJUnit.assertEquals("ingest exiles the top two cards", lib - 2, count(opp, ZoneType.Library));
        AssertJUnit.assertEquals(2, count(opp, ZoneType.Exile));
        castPaying("Vile Aggregate", 3);
    }

    @Test
    public void wildWasteland() {
        newGame();
        castPaying("Wild Wasteland", 3);
        library(me, "Mountain", "Forest");
        final Card first = top(me);
        final Card second = me.getCardsIn(ZoneType.Library).get(1);
        final int lib = count(me, ZoneType.Library);
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("their draw is normal", 1, opp.getNumDrawnThisTurn());
        AssertJUnit.assertEquals(0, count(opp, ZoneType.Exile));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertTrue("the top two cards exiled", in(first, ZoneType.Exile) && in(second, ZoneType.Exile));
        AssertJUnit.assertEquals(lib - 2, count(me, ZoneType.Library));
        AssertJUnit.assertTrue("I may play them", mayPlay(first, me) && mayPlay(second, me));
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("my draw is skipped", 0, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("nothing else drawn", lib - 2, count(me, ZoneType.Library));
    }

    @Test
    public void wildfire() {
        newGame();
        mountains(6);
        lands("Mountain", 5, opp);
        final Card dies = creature("Woolly Thoctar", opp);
        final Card orn = creature("Ornithopter", me);
        final Card big = creature("Woolly Thoctar", me);
        addCounters(big, CounterEnumType.P1P1, 1);
        final Card w = hand("Wildfire", me);
        cast(w);
        AssertJUnit.assertEquals("each player sacrifices four lands: 6 - 4", 2, landsInPlay(me));
        AssertJUnit.assertEquals("5 - 4", 1, landsInPlay(opp));
        AssertJUnit.assertTrue("4 damage to each creature", in(dies, ZoneType.Graveyard) && in(orn, ZoneType.Graveyard));
        AssertJUnit.assertEquals("a 7/5 survives", 4, current(big).getDamage());

        // Fewer than four lands
        newGame();
        mountains(6);
        lands("Mountain", 3, opp);
        cast(hand("Wildfire", me));
        AssertJUnit.assertEquals(0, landsInPlay(opp));
        AssertJUnit.assertEquals(2, landsInPlay(me));
    }

    @Test
    public void wish() {
        // A card that isn't a land is cast as Wish resolves
        newGame();
        mountains(3);
        lands("Forest", 1, me);
        final Card elf = addCardToZone("Arbor Elf", me, ZoneType.Sideboard);
        final Card land = addCardToZone("Mountain", me, ZoneType.Sideboard);
        final Card theirs = addCardToZone("Arbor Elf", opp, ZoneType.Sideboard);
        choices(me).prefer = c -> c == elf;
        choices(me).confirm = true;
        final Card w = hand("Wish", me);
        AssertJUnit.assertTrue("flash", current(w).hasFlashSupertype());
        cast(w);
        AssertJUnit.assertEquals("2R and the Elf's G", 4, tappedLands(me));
        AssertJUnit.assertTrue("cast it, and it resolved", in(elf, ZoneType.Battlefield));
        AssertJUnit.assertTrue("the other cards stay in the sideboard", in(land, ZoneType.Sideboard) && in(theirs, ZoneType.Sideboard));

        // Not cast: it stays in exile and can't be cast later
        newGame();
        mountains(3);
        lands("Forest", 1, me);
        final Card elf2 = addCardToZone("Arbor Elf", me, ZoneType.Sideboard);
        choices(me).prefer = c -> c == elf2;
        choices(me).confirm = false;
        cast(hand("Wish", me));
        AssertJUnit.assertTrue("exiled", in(elf2, ZoneType.Exile));
        AssertJUnit.assertFalse("not castable later", mayPlay(elf2, me));

        // A land card may be played this turn
        newGame();
        mountains(3);
        final Card land2 = addCardToZone("Mountain", me, ZoneType.Sideboard);
        choices(me).prefer = c -> c == land2;
        cast(hand("Wish", me));
        AssertJUnit.assertTrue("exiled", in(land2, ZoneType.Exile));
        AssertJUnit.assertTrue("I may play it this turn", mayPlay(land2, me));
        AssertJUnit.assertEquals("as an effect that lasts this turn", 1, count(me, ZoneType.Command));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("only this turn", 0, count(me, ZoneType.Command));

        // At instant speed too: a creature without flash is still cast as Wish resolves
        newGame();
        mountains(3);
        lands("Forest", 1, me);
        final Card elf3 = addCardToZone("Arbor Elf", me, ZoneType.Sideboard);
        choices(me).prefer = c -> c == elf3;
        choices(me).confirm = true;
        playUntil(opp, PhaseType.MAIN1);
        cast(hand("Wish", me));
        AssertJUnit.assertTrue(in(elf3, ZoneType.Battlefield));
    }

    @Test
    public void worldAtWar() {
        // Cast in main 1: an additional combat after the postcombat main phase
        newGame();
        mountains(4);
        final Card a = creature("Arbor Elf", me);
        final Card war = hand("World at War", me);
        cast(war);
        AssertJUnit.assertEquals("2RR", 4, tappedLands(me));
        AssertJUnit.assertTrue("rebound: exiled as it resolves", in(war, ZoneType.Exile));
        choices(me).attackers = List.of(a);
        playUntil(me, PhaseType.END_OF_TURN);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals("two combats: it was untapped for the second", 18, opp.getLife());

        // Rebound: cast again at the next upkeep, with the same effect that turn
        choices(me).confirm = true;
        playUntil(me, PhaseType.UPKEEP);
        resolve();
        AssertJUnit.assertTrue(in(war, ZoneType.Graveyard));
        choices(me).attackers = List.of(a);
        playUntil(me, PhaseType.END_OF_TURN);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals("two more combats", 16, opp.getLife());

        // Cast in main 2: the additional combat comes right after it
        newGame();
        mountains(4);
        final Card b = creature("Arbor Elf", me);
        attack(me, null, b);
        AssertJUnit.assertEquals(19, opp.getLife());
        AssertJUnit.assertTrue("tapped from attacking", current(b).isTapped());
        cast(hand("World at War", me));
        choices(me).attackers = List.of(b);
        playUntil(me, PhaseType.END_OF_TURN);
        choices(me).attackers = List.of();
        AssertJUnit.assertEquals("untapped at the beginning of that combat, attacked again", 18, opp.getLife());

        // Creatures that didn't attack stay tapped
        newGame();
        mountains(4);
        final Card c = creature("Arbor Elf", me);
        final Card sleeper = creature("Carrion Feeder", me);
        sleeper.setTapped(true);
        attack(me, null, c);
        cast(hand("World at War", me));
        choices(me).attackers = List.of(c);
        playUntil(me, PhaseType.END_OF_TURN);
        choices(me).attackers = List.of();
        AssertJUnit.assertTrue("it didn't attack, so it stays tapped", current(sleeper).isTapped());
        AssertJUnit.assertEquals(18, opp.getLife());
    }

    @Test
    public void zoZuThePunisher() {
        newGame();
        final Card z = creature("Zo-Zu the Punisher", me);
        AssertJUnit.assertEquals(202, pt(z));
        AssertJUnit.assertTrue("legendary", z.getType().isLegendary());
        enter("Mountain", me);
        AssertJUnit.assertEquals("a land I control enters: 2 damage to me", 18, me.getLife());
        enter("Mountain", opp);
        AssertJUnit.assertEquals("to that land's controller", 18, opp.getLife());
        AssertJUnit.assertEquals(18, me.getLife());
        final Card land = hand("Forest", me);
        me.playLand(land, null);
        resolve();
        AssertJUnit.assertEquals("playing a land too", 16, me.getLife());
        enter("Woolly Thoctar", me);
        AssertJUnit.assertEquals("a creature isn't a land", 16, me.getLife());
        castPaying("Zo-Zu the Punisher", 3);
    }
}
