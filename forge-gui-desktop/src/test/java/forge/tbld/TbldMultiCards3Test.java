package forge.tbld;

import forge.ai.ComputerUtilMana;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Multicolour TBLD cards, third batch (the multicolour cards whose pictures came later): abilities played in an engine game. */
public class TbldMultiCards3Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Anafenza the Foremost", "Death Frenzy", "Deflecting Palm", "Extract Brain", "Fleshtaker", "Fulminator Mage",
            "Furious Spinesplitter", "Karlov of the Ghost Council", "Rafiq of the Many", "Rise to Glory", "Savage Knuckleblade",
            "Tainted Indulgence", "Targ Nar Demon-Fang Gnoll", "Tower Gargoyle", "Utter End", "Vexing Shusher", "Worldsouls Rage");

    private static boolean named(final Object c, final String name) {
        return c instanceof Card && ((Card) c).getName().equals(name);
    }

    private SpellAbility oppCasts(final String name, final GameObject... targets) {
        return put(opp, hand(name, opp).getFirstSpellAbility(), targeting(targets));
    }

    private boolean countered(final SpellAbility spell) {
        return in(spell.getHostCard(), ZoneType.Graveyard);
    }

    private static int pt(final Card c) {
        return c.getNetPower() * 100 + c.getNetToughness();
    }

    private long tapped(final Iterable<Card> cards) {
        long n = 0;
        for (final Card c : cards) {
            if (c.isTapped()) {
                n++;
            }
        }
        return n;
    }

    private long countNamed(final Player p, final ZoneType z, final String name) {
        return p.getCardsIn(z).stream().filter(c -> named(c, name)).count();
    }

    private boolean canPay(final SpellAbility sa) {
        final Player p = sa.getHostCard().getController() == null ? me : sa.getHostCard().getController();
        sa.setActivatingPlayer(p);
        return ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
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

    @Test
    public void anafenzaTheForemost() {
        newGame();
        final Card a = creature("Anafenza the Foremost", me);
        AssertJUnit.assertEquals(404, pt(a));
        final Card elf = creature("Arbor Elf", me);
        final Card stay = creature("Carrion Feeder", me);
        choices(me).targets = List.of(stay, elf);
        attack(me, null, a, elf);
        AssertJUnit.assertEquals("another tapped creature: the attacking Elf", 1, p1p1(current(elf)));
        AssertJUnit.assertEquals("not an untapped one", 0, p1p1(current(stay)));
        AssertJUnit.assertEquals("not itself", 0, p1p1(current(a)));

        // Opponent's creature cards go to exile instead of the graveyard
        newGame();
        creature("Anafenza the Foremost", me);
        final Card theirs = creature("Arbor Elf", opp);
        kill(theirs);
        AssertJUnit.assertTrue("a dying creature of the opponent is exiled", in(theirs, ZoneType.Exile));
        final Card mine = creature("Arbor Elf", me);
        kill(mine);
        AssertJUnit.assertTrue("mine go to the graveyard", in(mine, ZoneType.Graveyard));
        final Card discarded = hand("Carrion Feeder", opp);
        discard(opp, discarded);
        AssertJUnit.assertTrue("from anywhere: a discarded creature card", in(discarded, ZoneType.Exile));
        final Card sorcery = hand("Retract", opp);
        discard(opp, sorcery);
        AssertJUnit.assertTrue("a noncreature card goes to the graveyard", in(sorcery, ZoneType.Graveyard));
        final Card mineDiscard = hand("Carrion Feeder", me);
        discard(me, mineDiscard);
        AssertJUnit.assertTrue("my own creature card", in(mineDiscard, ZoneType.Graveyard));
    }

    @Test
    public void deathFrenzy() {
        newGame();
        lands("Swamp", 2, me);
        lands("Forest", 2, me);
        final Card big = creature("Woolly Thoctar", opp);
        creature("Arbor Elf", opp);
        creature("Carrion Feeder", me);
        final Card df = hand("Death Frenzy", me);
        df.getFirstSpellAbility().setXManaCostPaid(2);
        cast(df);
        AssertJUnit.assertEquals("two 1/1s die: gain 2", 22, me.getLife());
        AssertJUnit.assertEquals("-2/-2 until end of turn", 402, pt(current(big)));
        AssertJUnit.assertEquals(4, tapped(me.getCardsIn(ZoneType.Battlefield)));
        kill(big);
        AssertJUnit.assertEquals("whenever a creature dies this turn", 23, me.getLife());

        // X = 0: no creature dies and nothing is gained
        newGame();
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        creature("Arbor Elf", opp);
        final Card df0 = hand("Death Frenzy", me);
        df0.getFirstSpellAbility().setXManaCostPaid(0);
        cast(df0);
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals(101, pt(opp.getCardsIn(ZoneType.Battlefield).get(0)));
    }

    @Test
    public void deflectingPalm() {
        newGame();
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        final Card big = creature("Woolly Thoctar", opp);
        final Card small = creature("Arbor Elf", opp);
        choices(opp).attackers = List.of(big, small);
        playUntil(opp, PhaseType.COMBAT_DECLARE_BLOCKERS);
        AssertJUnit.assertTrue(current(big).isAttacking());
        final Card palm = hand("Deflecting Palm", me);
        AssertJUnit.assertTrue(palm.hasFlashSupertype());
        choices(me).prefer = c -> c == big || (c instanceof Card && ((Card) c).getName().equals("Woolly Thoctar"));
        cast(palm);
        choices(opp).attackers = List.of();
        playUntil(opp, PhaseType.MAIN2);
        AssertJUnit.assertEquals("the chosen source's 6 damage was prevented; the other source's 1 was not", 19, me.getLife());
        AssertJUnit.assertEquals("Palm deals that much damage to the source's controller", 14, opp.getLife());
        AssertJUnit.assertEquals(2, tapped(me.getCardsIn(ZoneType.Battlefield)));
    }

    @Test
    public void extractBrain() {
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 3, me);
        final Card orn = hand("Ornithopter", opp);
        final Card feeder = hand("Carrion Feeder", opp);
        final Card thoctar = hand("Woolly Thoctar", opp);
        final List<Card> seen = new ArrayList<>();
        choices(opp).prefer = c -> c != thoctar;
        choices(me).confirm = true;
        choices(me).prefer = c -> {
            seen.add((Card) c);
            return c == feeder;
        };
        final Card eb = hand("Extract Brain", me);
        eb.getFirstSpellAbility().setXManaCostPaid(2);
        cast(eb, opp);
        AssertJUnit.assertEquals("X = 2: two cards, 4 mana", 4, tapped(me.getCardsIn(ZoneType.Battlefield)));
        AssertJUnit.assertTrue("a spell from among them was cast without paying", in(feeder, ZoneType.Battlefield));
        AssertJUnit.assertEquals("I could only choose from the two the opponent chose: " + seen, 2, seen.size());
        AssertJUnit.assertTrue(seen.contains(orn) && seen.contains(feeder));
        AssertJUnit.assertTrue("the third card stays in their hand", in(thoctar, ZoneType.Hand));
        AssertJUnit.assertTrue("so does the other chosen card", in(orn, ZoneType.Hand));

        // X = 1: one card is chosen
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 1, me);
        final Card t = hand("Woolly Thoctar", opp);
        final Card o = hand("Carrion Feeder", opp);
        final List<Card> seen2 = new ArrayList<>();
        choices(opp).prefer = c -> c == o;
        choices(me).confirm = true;
        choices(me).prefer = c -> {
            seen2.add((Card) c);
            return true;
        };
        final Card eb2 = hand("Extract Brain", me);
        eb2.getFirstSpellAbility().setXManaCostPaid(1);
        cast(eb2, opp);
        AssertJUnit.assertEquals("one card to choose from: " + seen2, 1, seen2.size());
        AssertJUnit.assertTrue(in(o, ZoneType.Battlefield));
        AssertJUnit.assertTrue(in(t, ZoneType.Hand));

        // May: I can decline
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card o3 = hand("Ornithopter", opp);
        choices(opp).prefer = c -> true;
        choices(me).confirm = false;
        final Card eb3 = hand("Extract Brain", me);
        eb3.getFirstSpellAbility().setXManaCostPaid(0);
        cast(eb3, opp);
        AssertJUnit.assertTrue("X = 0 and nothing cast", in(o3, ZoneType.Hand));
    }

    @Test
    public void fleshtaker() {
        newGame();
        lands("Swamp", 1, me);
        final Card f = creature("Fleshtaker", me);
        AssertJUnit.assertEquals(202, pt(f));
        final Card fodder = creature("Carrion Feeder", me);
        final Scries scry = scries();
        activate(f, "Sacrifice another creature");
        AssertJUnit.assertTrue("sacrificed the other creature", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertEquals("+2/+2 this turn", 404, pt(current(f)));
        AssertJUnit.assertEquals("gain 1 life", 21, me.getLife());
        AssertJUnit.assertEquals("scry 1", 1, scry.total);
        AssertJUnit.assertEquals("1 mana", 1, tapped(me.getCardsIn(ZoneType.Battlefield)));

        // Any sacrifice of another creature: Liliana's Steward sacrificing itself
        newGame();
        final Card f2 = creature("Fleshtaker", me);
        final Card steward = creature("Lilianas Steward", me);
        final Scries scry2 = scries();
        activate(steward, "Target player discards", opp);
        AssertJUnit.assertTrue(in(steward, ZoneType.Graveyard));
        AssertJUnit.assertEquals("gain 1 life", 21, me.getLife());
        AssertJUnit.assertEquals(1, scry2.total);
        AssertJUnit.assertEquals("no pump from the trigger", 202, pt(current(f2)));

        // The opponent's sacrifice doesn't count
        newGame();
        creature("Fleshtaker", me);
        final Card oppSteward = creature("Lilianas Steward", opp);
        final Scries scry3 = scries();
        activate(oppSteward, "Target player discards", me);
        AssertJUnit.assertEquals(20, me.getLife());
        AssertJUnit.assertEquals(0, scry3.total);

        // It can't sacrifice itself to its own ability
        newGame();
        lands("Swamp", 1, me);
        final Card f4 = creature("Fleshtaker", me);
        final SpellAbility ab = ability(current(f4), "Sacrifice another creature");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse(ab.canPlay());
    }

    @Test
    public void fulminatorMage() {
        newGame();
        final Card fm = creature("Fulminator Mage", me);
        AssertJUnit.assertEquals(202, pt(fm));
        final Card odd = lands("Frontier Bivouac", 1, opp).get(0);
        final Card forest = lands("Forest", 1, opp).get(0);
        final Card typed = lands("Frontier Bivouac", 1, opp).get(0);
        typed.addType("Forest");
        final SpellAbility ab = ability(current(fm), "Destroy target non-basic-typed land");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse("a Forest is basic-typed", ab.canTarget(forest));
        AssertJUnit.assertFalse("so is a land with a basic land type", ab.canTarget(typed));
        AssertJUnit.assertTrue(ab.canTarget(odd));
        activate(fm, "Destroy target non-basic-typed land", odd);
        AssertJUnit.assertTrue("sacrificed", in(fm, ZoneType.Graveyard));
        AssertJUnit.assertTrue("destroyed", in(odd, ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(forest, ZoneType.Battlefield) && in(typed, ZoneType.Battlefield));

        // 1 and two hybrid B/R
        newGame();
        lands("Swamp", 3, me);
        AssertJUnit.assertTrue("BBB", canPay(hand("Fulminator Mage", me).getFirstSpellAbility()));
        newGame();
        lands("Mountain", 3, me);
        AssertJUnit.assertTrue("RRR", canPay(hand("Fulminator Mage", me).getFirstSpellAbility()));
        newGame();
        lands("Swamp", 1, me);
        lands("Mountain", 1, me);
        lands("Plains", 1, me);
        AssertJUnit.assertTrue("1 + B + R", canPay(hand("Fulminator Mage", me).getFirstSpellAbility()));
        newGame();
        lands("Plains", 3, me);
        AssertJUnit.assertFalse("needs black or red mana", canPay(hand("Fulminator Mage", me).getFirstSpellAbility()));
        newGame();
        lands("Swamp", 1, me);
        lands("Plains", 2, me);
        AssertJUnit.assertFalse("two hybrid symbols", canPay(hand("Fulminator Mage", me).getFirstSpellAbility()));
    }

    @Test
    public void furiousSpinesplitter() {
        newGame();
        final Card s = creature("Furious Spinesplitter", me);
        AssertJUnit.assertEquals(404, pt(s));
        AssertJUnit.assertTrue(s.hasKeyword(Keyword.TRAMPLE));
        attack(me, null, s);
        AssertJUnit.assertEquals(16, opp.getLife());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("one opponent was dealt damage: one counter", 1, p1p1(current(s)));
        AssertJUnit.assertEquals(505, pt(current(s)));

        // Trample damage through a blocker counts
        newGame();
        final Card s2 = creature("Furious Spinesplitter", me);
        final Card blocker = creature("Ornithopter", opp);
        attack(me, Map.of(blocker, s2), s2);
        AssertJUnit.assertEquals("4 trample damage, 2 to the blocker", 18, opp.getLife());
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(1, p1p1(current(s2)));

        // No damage, no counter
        newGame();
        final Card s3 = creature("Furious Spinesplitter", me);
        playUntil(me, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(0, p1p1(current(s3)));
    }

    @Test
    public void karlovOfTheGhostCouncil() {
        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        final Card k = creature("Karlov of the Ghost Council", me);
        AssertJUnit.assertEquals(202, pt(k));
        final Card t = creature("Woolly Thoctar", opp);
        me.gainLife(3, null, null);
        resolve();
        AssertJUnit.assertEquals("two counters whatever the amount", 2, p1p1(current(k)));
        opp.gainLife(5, null, null);
        resolve();
        AssertJUnit.assertEquals("only when I gain life", 2, p1p1(current(k)));
        final SpellAbility ab = ability(current(k), "Exile target creature");
        ab.setActivatingPlayer(me);
        me.gainLife(1, null, null);
        resolve();
        AssertJUnit.assertEquals(4, p1p1(current(k)));
        AssertJUnit.assertFalse("four counters: can't remove six", ab.canPlay());
        me.gainLife(1, null, null);
        resolve();
        AssertJUnit.assertEquals(6, p1p1(current(k)));
        AssertJUnit.assertEquals(808, pt(current(k)));
        activate(k, "Exile target creature", t);
        AssertJUnit.assertTrue("exiled, not destroyed", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals("six counters removed", 0, p1p1(current(k)));
        AssertJUnit.assertEquals("WB", 2, tapped(me.getCardsIn(ZoneType.Battlefield)));
    }

    @Test
    public void rafiqOfTheMany() {
        newGame();
        final Card r = creature("Rafiq of the Many", me);
        AssertJUnit.assertEquals(303, pt(r));
        AssertJUnit.assertTrue(r.hasKeyword(Keyword.EXALTED));
        attack(me, null, r);
        AssertJUnit.assertEquals("alone: exalted 4 power with double strike", 12, opp.getLife());

        newGame();
        final Card r2 = creature("Rafiq of the Many", me);
        final Card f2 = creature("Carrion Feeder", me);
        attack(me, null, r2, f2);
        AssertJUnit.assertEquals("two attackers: 3 + 1", 16, opp.getLife());

        // Another creature of mine alone: exalted and double strike
        newGame();
        creature("Rafiq of the Many", me);
        final Card f3 = creature("Carrion Feeder", me);
        attack(me, null, f3);
        AssertJUnit.assertEquals("2 power with double strike", 16, opp.getLife());

        // A creature of the opponent isn't mine
        newGame();
        creature("Rafiq of the Many", me);
        final Card t = creature("Woolly Thoctar", opp);
        attack(opp, null, t);
        AssertJUnit.assertEquals("6 damage, once", 14, me.getLife());
    }

    @Test
    public void riseToGlory() {
        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 2, me);
        final Card rise = hand("Rise to Glory", me);
        AssertJUnit.assertFalse(rise.hasFlashSupertype());
        final Card dead = grave("Woolly Thoctar", me);
        final Card aura = grave("Arrest", me);
        final Card theirsDead = grave("Arbor Elf", opp);
        final Card victim = creature("Carrion Feeder", opp);
        choices(me).modes.add("creature card");
        choices(me).prefer = c -> c == victim;
        cast(rise, dead);
        AssertJUnit.assertTrue("returned the creature card", in(dead, ZoneType.Battlefield));
        AssertJUnit.assertTrue("only that mode", in(aura, ZoneType.Graveyard));
        AssertJUnit.assertEquals("4 mana", 4, tapped(me.getCardsIn(ZoneType.Battlefield)) - (in(dead, ZoneType.Battlefield) ? 0 : 0));
        AssertJUnit.assertTrue("not from their graveyard", in(theirsDead, ZoneType.Graveyard));

        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 2, me);
        final Card dead2 = grave("Woolly Thoctar", me);
        final Card aura2 = grave("Arrest", me);
        final Card victim2 = creature("Carrion Feeder", opp);
        choices(me).modes.add("Aura card");
        choices(me).prefer = c -> c == victim2;
        cast(hand("Rise to Glory", me), aura2);
        AssertJUnit.assertTrue("the Aura came back", in(aura2, ZoneType.Battlefield));
        AssertJUnit.assertTrue("the creature stays", in(dead2, ZoneType.Graveyard));
        AssertJUnit.assertEquals("attached to a creature", victim2, current(aura2).getEnchantingCard());

        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 2, me);
        final Card dead3 = grave("Woolly Thoctar", me);
        final Card aura3 = grave("Arrest", me);
        final Card victim3 = creature("Carrion Feeder", opp);
        choices(me).modes.add("creature card");
        choices(me).modes.add("Aura card");
        choices(me).prefer = c -> c == victim3;
        cast(hand("Rise to Glory", me), dead3, aura3);
        AssertJUnit.assertTrue("both", in(dead3, ZoneType.Battlefield) && in(aura3, ZoneType.Battlefield));
    }

    @Test
    public void savageKnuckleblade() {
        newGame();
        lands("Forest", 3, me);
        final Card k = creature("Savage Knuckleblade", me);
        AssertJUnit.assertEquals(404, pt(k));
        activate(k, "gets +2/+2");
        AssertJUnit.assertEquals(606, pt(current(k)));
        AssertJUnit.assertEquals("2G", 3, tapped(me.getCardsIn(ZoneType.Battlefield)) - 0);
        lands("Forest", 3, me);
        final SpellAbility again = ability(current(k), "gets +2/+2");
        again.setActivatingPlayer(me);
        AssertJUnit.assertFalse("once each turn", again.canPlay());

        newGame();
        lands("Island", 3, me);
        final Card k2 = creature("Savage Knuckleblade", me);
        activate(k2, "Return");
        AssertJUnit.assertTrue("returned to hand", in(k2, ZoneType.Hand));
        AssertJUnit.assertEquals("2U", 3, tapped(me.getCardsIn(ZoneType.Battlefield)));

        newGame();
        lands("Mountain", 1, me);
        final Card k3 = enter("Savage Knuckleblade", me);
        AssertJUnit.assertFalse(current(k3).hasKeyword(Keyword.HASTE));
        activate(k3, "haste");
        AssertJUnit.assertTrue("R: haste", current(k3).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals(1, tapped(me.getCardsIn(ZoneType.Battlefield)));

        // Needs each colour
        newGame();
        lands("Forest", 3, me);
        final SpellAbility needsU = ability(current(creature("Savage Knuckleblade", me)), "Return");
        needsU.setActivatingPlayer(me);
        AssertJUnit.assertFalse("no blue mana", canPay(needsU));
    }

    @Test
    public void taintedIndulgence() {
        // Four different mana values in my graveyard: draw two, discard one
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        grave("Ornithopter", me);
        grave("Carrion Feeder", me);
        grave("Arbor Elf", me);
        grave("Scroll Thief", me);
        grave("Woolly Thoctar", me);
        final Card ti = hand("Tainted Indulgence", me);
        AssertJUnit.assertTrue(ti.hasFlashSupertype());
        choices(me).prefer = c -> true;
        cast(ti);
        AssertJUnit.assertEquals("drew two", 2, me.getNumDrawnThisTurn());
        AssertJUnit.assertEquals("0, 1, 2 and 3: discard a card", 1, count(me, ZoneType.Hand));

        // Five different mana values: keep both
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        grave("Ornithopter", me);
        grave("Carrion Feeder", me);
        grave("Scroll Thief", me);
        grave("Woolly Thoctar", me);
        grave("Talrand Sky Summoner", me);
        choices(me).prefer = c -> true;
        cast(hand("Tainted Indulgence", me));
        AssertJUnit.assertEquals("0, 1, 2, 3 and 4: no discard", 2, count(me, ZoneType.Hand));

        // The same value twice counts once
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        grave("Ornithopter", me);
        grave("Carrion Feeder", me);
        grave("Arbor Elf", me);
        grave("Scroll Thief", me);
        grave("Woolly Thoctar", me);
        grave("Talrand Sky Summoner", me);
        grave("Carrion Feeder", me);
        choices(me).prefer = c -> true;
        cast(hand("Tainted Indulgence", me));
        AssertJUnit.assertEquals("five values (0, 1, 2, 3, 4)", 2, count(me, ZoneType.Hand));

        // An empty graveyard
        newGame();
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        choices(me).prefer = c -> true;
        cast(hand("Tainted Indulgence", me));
        AssertJUnit.assertEquals(1, count(me, ZoneType.Hand));
    }

    @Test
    public void targNarDemonFangGnoll() {
        newGame();
        final Card t = creature("Targ Nar Demon-Fang Gnoll", me);
        AssertJUnit.assertEquals(202, pt(t));
        attack(me, null, t);
        AssertJUnit.assertEquals("total power 2: no bonus", 18, opp.getLife());

        // Total power 5
        newGame();
        final Card t2 = creature("Targ Nar Demon-Fang Gnoll", me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Carrion Feeder", me);
        final Card c = creature("Arbor Elf", me);
        attack(me, null, t2, a, b, c);
        AssertJUnit.assertEquals("2 + 1 + 1 + 1 = 5: no bonus", 15, opp.getLife());

        // Total power 6
        newGame();
        final Card t3 = creature("Targ Nar Demon-Fang Gnoll", me);
        final Card a3 = creature("Arbor Elf", me);
        final Card b3 = creature("Carrion Feeder", me);
        final Card c3 = creature("Arbor Elf", me);
        final Card d3 = creature("Carrion Feeder", me);
        attack(me, null, t3, a3, b3, c3, d3);
        AssertJUnit.assertEquals("total 6: attacking creatures get +1/+0, 3 + 4 * 2", 9, opp.getLife());
        AssertJUnit.assertEquals(302, pt(current(t3)));

        // Not the creatures that didn't attack
        newGame();
        final Card t4 = creature("Targ Nar Demon-Fang Gnoll", me);
        final Card big = creature("Woolly Thoctar", me);
        final Card home = creature("Arbor Elf", me);
        attack(me, null, t4, big);
        AssertJUnit.assertEquals("2 + 6 = 8: 3 + 7", 10, opp.getLife());
        AssertJUnit.assertEquals("a creature that stayed home", 101, pt(current(home)));

        // 2RG: double power and toughness
        newGame();
        lands("Forest", 4, me);
        lands("Mountain", 4, me);
        final Card t5 = creature("Targ Nar Demon-Fang Gnoll", me);
        activate(t5, "Double");
        AssertJUnit.assertEquals(404, pt(current(t5)));
        activate(t5, "Double");
        AssertJUnit.assertEquals(808, pt(current(t5)));
        AssertJUnit.assertEquals("8 mana", 8, tapped(me.getCardsIn(ZoneType.Battlefield)));
    }

    @Test
    public void towerGargoyle() {
        newGame();
        lands("Plains", 1, me);
        lands("Island", 1, me);
        lands("Swamp", 1, me);
        final Card g = hand("Tower Gargoyle", me);
        AssertJUnit.assertTrue(canPay(g.getFirstSpellAbility()));
        cast(g);
        AssertJUnit.assertTrue(in(g, ZoneType.Battlefield));
        final Card c = current(g);
        AssertJUnit.assertTrue("an artifact creature", c.isArtifact() && c.isCreature());
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(404, pt(c));
        AssertJUnit.assertTrue("white, blue and black", c.getColor().hasWhite() && c.getColor().hasBlue() && c.getColor().hasBlack());
        AssertJUnit.assertEquals(3, tapped(me.getCardsIn(ZoneType.Battlefield)));

        newGame();
        lands("Plains", 3, me);
        AssertJUnit.assertFalse("needs all three colours", canPay(hand("Tower Gargoyle", me).getFirstSpellAbility()));
    }

    @Test
    public void utterEnd() {
        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 2, me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card land = lands("Island", 1, opp).get(0);
        final Card ue = hand("Utter End", me);
        AssertJUnit.assertTrue(ue.hasFlashSupertype());
        final SpellAbility sa = ue.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("nonland", sa.canTarget(land));
        AssertJUnit.assertTrue(sa.canTarget(t));
        cast(ue, t);
        AssertJUnit.assertTrue("exiled", in(t, ZoneType.Exile));
        AssertJUnit.assertEquals(4, tapped(me.getCardsIn(ZoneType.Battlefield)));

        // Any nonland permanent, mine too
        newGame();
        lands("Plains", 1, me);
        lands("Swamp", 1, me);
        lands("Forest", 2, me);
        final Card orn = creature("Ornithopter", me);
        cast(hand("Utter End", me), orn);
        AssertJUnit.assertTrue(in(orn, ZoneType.Exile));
    }

    @Test
    public void vexingShusher() {
        // This spell can't be countered
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        lands("Island", 2, opp);
        final Card sh = hand("Vexing Shusher", me);
        final SpellAbility spell = put(me, sh.getFirstSpellAbility(), targeting());
        oppCasts("Spectral Interference", spell);
        resolve();
        AssertJUnit.assertTrue("not countered", in(sh, ZoneType.Battlefield));
        AssertJUnit.assertEquals(202, pt(current(sh)));

        // R/G: target spell can't be countered
        newGame();
        lands("Forest", 1, me);
        lands("Swamp", 1, me);
        lands("Island", 2, opp);
        final Card shusher = creature("Vexing Shusher", me);
        final Card feeder = hand("Carrion Feeder", me);
        final SpellAbility mine = put(me, feeder.getFirstSpellAbility(), targeting());
        oppCasts("Spectral Interference", mine);
        final SpellAbility prot = ability(current(shusher), "can't be countered");
        put(me, prot, targeting(mine));
        resolve();
        AssertJUnit.assertTrue("protected: not countered", in(feeder, ZoneType.Battlefield));
        AssertJUnit.assertEquals("one mana for the spell and one for the ability", 2, tapped(me.getCardsIn(ZoneType.Battlefield)));

        // Control: without it the spell is countered
        newGame();
        lands("Swamp", 1, me);
        lands("Island", 2, opp);
        creature("Vexing Shusher", me);
        final Card feeder2 = hand("Carrion Feeder", me);
        final SpellAbility mine2 = put(me, feeder2.getFirstSpellAbility(), targeting());
        oppCasts("Spectral Interference", mine2);
        resolve();
        AssertJUnit.assertTrue("countered", countered(mine2));

        // Only the targeted spell
        newGame();
        lands("Forest", 1, me);
        lands("Mountain", 1, me);
        lands("Swamp", 2, me);
        lands("Island", 4, opp);
        final Card shusher3 = creature("Vexing Shusher", me);
        final SpellAbility a = put(me, hand("Carrion Feeder", me).getFirstSpellAbility(), targeting());
        final SpellAbility b = put(me, hand("Arbor Elf", me).getFirstSpellAbility(), targeting());
        oppCasts("Spectral Interference", a);
        oppCasts("Spectral Interference", b);
        put(me, ability(current(shusher3), "can't be countered"), targeting(a));
        resolve();
        AssertJUnit.assertTrue("a protected", in(a.getHostCard(), ZoneType.Battlefield));
        AssertJUnit.assertTrue("b not", countered(b));
    }

    @Test
    public void worldsoulsRage() {
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 3, me);
        final Card f1 = hand("Forest", me);
        final Card f2 = hand("Mountain", me);
        final Card f3 = hand("Forest", me);
        final Card g = grave("Mountain", me);
        choices(me).prefer = c -> c == f1 || c == f2 || c == g || c == f3;
        final Card wr = hand("Worldsouls Rage", me);
        wr.getFirstSpellAbility().setXManaCostPaid(2);
        cast(wr, opp);
        AssertJUnit.assertEquals("X damage", 18, opp.getLife());
        final long fromHandOrYard = me.getCardsIn(ZoneType.Battlefield).size() - 4;
        AssertJUnit.assertEquals("up to X = 2 land cards", 2, fromHandOrYard);
        AssertJUnit.assertEquals("they enter tapped", 4 + 2, tapped(me.getCardsIn(ZoneType.Battlefield)));

        // From the graveyard too
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 3, me);
        final Card g1 = grave("Mountain", me);
        final Card g2 = grave("Forest", me);
        final Card g3 = grave("Forest", me);
        choices(me).prefer = c -> c == g1 || c == g2 || c == g3;
        final Card wr2 = hand("Worldsouls Rage", me);
        wr2.getFirstSpellAbility().setXManaCostPaid(2);
        final Card target = creature("Woolly Thoctar", opp);
        cast(wr2, target);
        AssertJUnit.assertEquals("two lands of three from the graveyard", 1, countNamed(me, ZoneType.Graveyard, "Forest") + countNamed(me, ZoneType.Graveyard, "Mountain"));
        AssertJUnit.assertEquals(6, me.getCardsIn(ZoneType.Battlefield).size());
        AssertJUnit.assertEquals("damage to a creature (6/4 takes 2)", 2, current(target).getDamage());

        // Fewer lands than X
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 4, me);
        final Card only = hand("Forest", me);
        choices(me).prefer = c -> true;
        final Card wr3 = hand("Worldsouls Rage", me);
        wr3.getFirstSpellAbility().setXManaCostPaid(3);
        cast(wr3, opp);
        AssertJUnit.assertEquals(17, opp.getLife());
        AssertJUnit.assertTrue("the only land card", in(only, ZoneType.Battlefield));

        // X = 0
        newGame();
        lands("Mountain", 1, me);
        lands("Forest", 1, me);
        final Card stay = hand("Forest", me);
        choices(me).prefer = c -> true;
        final Card wr0 = hand("Worldsouls Rage", me);
        wr0.getFirstSpellAbility().setXManaCostPaid(0);
        cast(wr0, opp);
        AssertJUnit.assertEquals(20, opp.getLife());
        AssertJUnit.assertTrue(in(stay, ZoneType.Hand));
    }
}
