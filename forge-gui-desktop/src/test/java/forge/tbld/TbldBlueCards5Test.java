package forge.tbld;

import forge.ai.ComputerUtilMana;
import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.AlternativeCost;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;

/** Blue TBLD cards, fifth batch (the blue cards whose pictures came later): abilities played in an engine game. */
public class TbldBlueCards5Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Academy Loremaster", "Cleaver Skaab", "Days Undoing", "Ghostly Flicker", "Hullbreaker Horror",
            "Jin-Gitaxias Progress Tyrant", "March of Progress", "Master of Predicaments", "Part the Waterveil", "Rescind",
            "Retract", "Sidisis Faithful", "Steady Progress", "Talrand Sky Summoner", "Thassas Rebuff");

    private List<Card> islands(final int n) {
        return lands("Island", n, me);
    }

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
        sa.setActivatingPlayer(sa.getHostCard().getController());
        return ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, sa.getHostCard().getController(), 0, false);
    }

    @Test
    public void academyLoremaster() {
        // I take the extra card on my own draw step: two cards, and my spells cost 2 more
        newGame();
        final Card lm = creature("Academy Loremaster", me);
        AssertJUnit.assertEquals(203, pt(lm));
        choices(me).payUnless = true;
        choices(opp).payUnless = false;
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("draw step card and the additional card", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("the opponent declined: one card", 1, count(opp, ZoneType.Hand));
        lands("Island", 1, me);
        final Card orn = hand("Ornithopter", me);
        resolve();
        AssertJUnit.assertFalse("2 more: a land can't pay for Ornithopter", canPay(orn.getFirstSpellAbility()));
        lands("Island", 1, me);
        AssertJUnit.assertTrue("2 lands can", canPay(orn.getFirstSpellAbility()));

        // Declined: one card, no tax
        newGame();
        creature("Academy Loremaster", me);
        choices(me).payUnless = false;
        choices(opp).payUnless = false;
        playUntil(me, PhaseType.MAIN1);
        AssertJUnit.assertEquals("one card", 1, count(me, ZoneType.Hand));
        final Card orn2 = hand("Ornithopter", me);
        resolve();
        AssertJUnit.assertTrue("no tax", canPay(orn2.getFirstSpellAbility()));

        // The opponent's draw step: they draw the extra card and pay 2 more; my spells don't
        newGame();
        creature("Academy Loremaster", me);
        choices(opp).payUnless = true;
        choices(me).payUnless = false;
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertEquals("the opponent drew two", 2, count(opp, ZoneType.Hand));
        lands("Island", 1, opp);
        final Card orn3 = hand("Ornithopter", opp);
        resolve();
        AssertJUnit.assertFalse("the opponent's spells cost 2 more", canPay(orn3.getFirstSpellAbility()));
        final Card orn4 = hand("Ornithopter", me);
        resolve();
        AssertJUnit.assertTrue("mine don't", canPay(orn4.getFirstSpellAbility()));
    }

    @Test
    public void cleaverSkaab() {
        newGame();
        islands(3);
        final Card skaab = creature("Cleaver Skaab", me);
        AssertJUnit.assertEquals(204, pt(skaab));
        final Card feeder = creature("Arbor Elf", me);
        final SpellAbility ab = ability(current(skaab), "Create two tokens");
        ab.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only a Zombie can be sacrificed", ab.canPlay());
        final Card zombie = creature("Seagraf Skaab", me);
        AssertJUnit.assertTrue(ab.canPlay());
        activate(skaab, "Create two tokens");
        AssertJUnit.assertTrue("sacrificed the Zombie", in(zombie, ZoneType.Graveyard));
        AssertJUnit.assertTrue("the Feeder stays", in(feeder, ZoneType.Battlefield));
        AssertJUnit.assertTrue("tapped", current(skaab).isTapped());
        AssertJUnit.assertEquals("3 mana", 3, tapped(me.getCardsIn(ZoneType.Battlefield)) - 1);
        final List<Card> copies = tokens(me);
        AssertJUnit.assertEquals("two tokens", 2, copies.size());
        for (final Card t : copies) {
            AssertJUnit.assertEquals("copies of the Zombie", "Seagraf Skaab", t.getName());
            AssertJUnit.assertEquals(103, pt(t));
        }

        // Another Zombie, not itself
        newGame();
        islands(3);
        final Card alone = creature("Cleaver Skaab", me);
        final SpellAbility ab2 = ability(current(alone), "Create two tokens");
        ab2.setActivatingPlayer(me);
        AssertJUnit.assertFalse("it can't sacrifice itself", ab2.canPlay());
    }

    @Test
    public void daysUndoing() {
        newGame();
        islands(2);
        hand("Ornithopter", me);
        hand("Carrion Feeder", me);
        grave("Arbor Elf", me);
        hand("Ornithopter", opp);
        grave("Carrion Feeder", opp);
        grave("Ornithopter", opp);
        final int meLib = count(me, ZoneType.Library);
        final int oppLib = count(opp, ZoneType.Library);
        final int turn = game.getPhaseHandler().getTurn();
        final Card days = hand("Days Undoing", me);
        cast(days);
        AssertJUnit.assertEquals("I draw seven", 7, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("they draw seven", 7, count(opp, ZoneType.Hand));
        AssertJUnit.assertEquals("my graveyard went into my library", 0, count(me, ZoneType.Graveyard));
        AssertJUnit.assertEquals("theirs too", 0, count(opp, ZoneType.Graveyard));
        AssertJUnit.assertEquals("hand and graveyard shuffled in, seven drawn", meLib + 3 - 7, count(me, ZoneType.Library));
        AssertJUnit.assertEquals(oppLib + 3 - 7, count(opp, ZoneType.Library));
        AssertJUnit.assertTrue("this turn ended", game.getPhaseHandler().getTurn() > turn
                || game.getPhaseHandler().is(PhaseType.CLEANUP) || game.getPhaseHandler().is(PhaseType.END_OF_TURN));
    }

    @Test
    public void ghostlyFlicker() {
        newGame();
        islands(3);
        final Card feeder = creature("Carrion Feeder", me);
        feeder.addCounterInternal(forge.game.card.CounterEnumType.P1P1, 2, me, false, null, null);
        final Card guard = creature("Elite Guardmage", me);
        final Card land = lands("Forest", 1, me).get(0);
        land.setTapped(true);
        final Card theirs = creature("Ornithopter", opp);
        final Card flicker = hand("Ghostly Flicker", me);
        AssertJUnit.assertTrue("flash", flicker.hasFlashSupertype());
        final SpellAbility sa = flicker.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("only mine", sa.canTarget(theirs));
        final int life = me.getLife();
        final int hand0 = count(me, ZoneType.Hand);
        cast(flicker, feeder, guard);
        AssertJUnit.assertEquals("returned: the counters are gone", 0, p1p1(current(feeder)));
        AssertJUnit.assertTrue("back on the battlefield", in(guard, ZoneType.Battlefield) && in(feeder, ZoneType.Battlefield));
        AssertJUnit.assertEquals("Elite Guardmage entered again: gain 3", life + 3, me.getLife());
        AssertJUnit.assertEquals("and drew a card", hand0, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("the opponent's Ornithopter is untouched", in(theirs, ZoneType.Battlefield));

        // A land comes back untapped
        newGame();
        islands(3);
        final Card f = lands("Forest", 1, me).get(0);
        f.setTapped(true);
        final Card orn = creature("Ornithopter", me);
        cast(hand("Ghostly Flicker", me), f, orn);
        AssertJUnit.assertTrue("a land is returned too", in(f, ZoneType.Battlefield));
        AssertJUnit.assertFalse("untapped, a new object", current(f).isTapped());
        AssertJUnit.assertEquals("3 Islands tapped for it", 3, tapped(me.getCardsIn(ZoneType.Battlefield)));
    }

    @Test
    public void hullbreakerHorror() {
        // 7/8 flash creature that can't be countered
        newGame();
        islands(7);
        lands("Island", 2, opp);
        final Card h = hand("Hullbreaker Horror", me);
        AssertJUnit.assertTrue(h.hasFlashSupertype());
        final SpellAbility spell = put(me, h.getFirstSpellAbility(), targeting());
        final SpellAbility counter = oppCasts("Spectral Interference", spell);
        AssertJUnit.assertTrue("the counterspell targets it", com.google.common.collect.Iterables.contains(counter.getTargets().getTargetSpells(), spell));
        resolve();
        AssertJUnit.assertTrue("not countered", in(h, ZoneType.Battlefield));
        AssertJUnit.assertEquals(708, pt(current(h)));

        // Whenever you cast a spell: bounce a nonland permanent
        newGame();
        enter("Hullbreaker Horror", me);
        final Card t = creature("Woolly Thoctar", opp);
        final Card forest = lands("Forest", 1, opp).get(0);
        AssertJUnit.assertFalse("not a land", t == forest);
        choices(me).modes.add("nonland permanent");
        choices(me).targets = List.of(t);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertTrue("bounced", in(t, ZoneType.Hand));
        AssertJUnit.assertTrue("a land isn't a target", in(forest, ZoneType.Battlefield));

        // It can bounce my own permanent too
        newGame();
        enter("Hullbreaker Horror", me);
        final Card mine = creature("Carrion Feeder", me);
        choices(me).modes.add("nonland permanent");
        choices(me).targets = List.of(mine);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertTrue(in(mine, ZoneType.Hand));

        // Return a spell I don't control
        newGame();
        enter("Hullbreaker Horror", me);
        lands("Swamp", 1, opp);
        final SpellAbility feeder = oppCasts("Carrion Feeder");
        choices(me).modes.add("target spell");
        choices(me).targets = List.of(feeder);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertTrue("returned to its owner's hand", in(feeder.getHostCard(), ZoneType.Hand));
        AssertJUnit.assertTrue("not countered", !countered(feeder));

        // Not when the opponent casts
        newGame();
        enter("Hullbreaker Horror", me);
        final Card mine2 = creature("Carrion Feeder", me);
        choices(me).modes.add("nonland permanent");
        choices(me).targets = List.of(mine2);
        oppCasts("Ornithopter");
        resolve();
        AssertJUnit.assertTrue("only when I cast", in(mine2, ZoneType.Battlefield));
    }

    @Test
    public void jinGitaxiasProgressTyrant() {
        newGame();
        islands(8);
        final Card jin = creature("Jin-Gitaxias Progress Tyrant", me);
        AssertJUnit.assertEquals(403, pt(jin));
        // Sorcery: copied once each turn
        cast(hand("Seers Divination", me), me);
        AssertJUnit.assertEquals("the copy draws two more", 4, count(me, ZoneType.Hand));
        cast(hand("Seers Divination", me), me);
        AssertJUnit.assertEquals("only once each turn: this one isn't copied (4 + 1 - 1 + 2)", 6, count(me, ZoneType.Hand));
        // Artifact spell: copied (the first this turn is the sorcery, so next turn)
        playUntil(me, PhaseType.MAIN1);
        islands(2);
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("Ornithopter and its copy", 2, countNamed(me, ZoneType.Battlefield, "Ornithopter"));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("not a second time", 3, countNamed(me, ZoneType.Battlefield, "Ornithopter"));

        // Other spells aren't copied
        newGame();
        lands("Swamp", 1, me);
        creature("Jin-Gitaxias Progress Tyrant", me);
        cast(hand("Carrion Feeder", me));
        AssertJUnit.assertEquals(1, countNamed(me, ZoneType.Battlefield, "Carrion Feeder"));

        // An opponent's artifact or sorcery spell is countered, once each turn
        newGame();
        creature("Jin-Gitaxias Progress Tyrant", me);
        lands("Island", 3, opp);
        final SpellAbility orn = oppCasts("Ornithopter");
        resolve();
        AssertJUnit.assertTrue("countered", countered(orn));
        final SpellAbility orn2 = oppCasts("Ornithopter");
        resolve();
        AssertJUnit.assertTrue("once each turn: the second resolves", in(orn2.getHostCard(), ZoneType.Battlefield));
        lands("Swamp", 1, opp);
        final SpellAbility feeder = oppCasts("Carrion Feeder");
        resolve();
        AssertJUnit.assertTrue("a creature spell isn't countered", in(feeder.getHostCard(), ZoneType.Battlefield));
        final int before = count(opp, ZoneType.Hand);
        oppCasts("Seers Divination", opp);
        resolve();
        AssertJUnit.assertEquals("the limit is shared by artifacts and sorceries: Divination drew two", before + 2, count(opp, ZoneType.Hand));
    }

    @Test
    public void marchOfProgress() {
        newGame();
        islands(3);
        final Card orn = creature("Ornithopter", me);
        final Card feeder = creature("Carrion Feeder", me);
        final Card theirs = creature("Ornithopter", opp);
        final Card march = hand("March of Progress", me);
        final SpellAbility sa = march.getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("an artifact creature", sa.canTarget(feeder));
        AssertJUnit.assertFalse("you control", sa.canTarget(theirs));
        cast(march, orn);
        AssertJUnit.assertEquals("a token copy", 1, tokens(me).size());
        AssertJUnit.assertEquals("Ornithopter", tokens(me).get(0).getName());
        AssertJUnit.assertEquals(3, tapped(me.getCardsIn(ZoneType.Battlefield)));

        // Overload 6U: each artifact creature you control
        newGame();
        islands(7);
        creature("Ornithopter", me);
        creature("Ornithopter", me);
        creature("Carrion Feeder", me);
        creature("Ornithopter", opp);
        final Card m2 = hand("March of Progress", me);
        cast(me, alternative(m2, sa2 -> sa2.isAlternativeCost(AlternativeCost.Overload)), null);
        AssertJUnit.assertEquals("a copy of each of my two", 2, tokens(me).size());
        AssertJUnit.assertEquals("not theirs", 0, tokens(opp).size());
        AssertJUnit.assertEquals("7 mana", 7, tapped(me.getCardsIn(ZoneType.Battlefield)));
    }

    @Test
    public void masterOfPredicaments() {
        // Guessing "greater than 4" for a card of mana value 3 is wrong: cast it free
        newGame();
        final Card m = creature("Master of Predicaments", me);
        AssertJUnit.assertTrue(m.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(404, pt(m));

        newGame();
        final Card m1 = creature("Master of Predicaments", me);
        final Card t1 = hand("Woolly Thoctar", me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == t1;
        choices(opp).modes.add("is greater than 4");
        attack(me, null, m1);
        AssertJUnit.assertEquals("4 damage", 16, opp.getLife());
        AssertJUnit.assertTrue("wrong guess: cast without paying", in(t1, ZoneType.Battlefield));

        // A right guess: nothing is cast
        newGame();
        final Card m2 = creature("Master of Predicaments", me);
        final Card t2 = hand("Woolly Thoctar", me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == t2;
        choices(opp).modes.add("not greater than 4");
        attack(me, null, m2);
        AssertJUnit.assertTrue("right guess", in(t2, ZoneType.Hand));

        // Mana value 7: guessing "not greater" is wrong
        newGame();
        final Card m3 = creature("Master of Predicaments", me);
        final Card big = hand("Resolute Archangel", me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == big;
        choices(opp).modes.add("not greater than 4");
        attack(me, null, m3);
        AssertJUnit.assertTrue("wrong guess", in(big, ZoneType.Battlefield));

        newGame();
        final Card m4 = creature("Master of Predicaments", me);
        final Card big2 = hand("Resolute Archangel", me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == big2;
        choices(opp).modes.add("is greater than 4");
        attack(me, null, m4);
        AssertJUnit.assertTrue("right guess", in(big2, ZoneType.Hand));

        // "May": I can decline
        newGame();
        final Card m5 = creature("Master of Predicaments", me);
        final Card t5 = hand("Woolly Thoctar", me);
        choices(me).confirm = false;
        choices(me).prefer = c -> c == t5;
        choices(opp).modes.add("is greater than 4");
        attack(me, null, m5);
        AssertJUnit.assertTrue("declined", in(t5, ZoneType.Hand));
    }

    @Test
    public void partTheWaterveil() {
        newGame();
        islands(4);
        final int turn = game.getPhaseHandler().getTurn();
        final Card spell = hand("Part the Waterveil", me);
        cast(spell);
        AssertJUnit.assertEquals("two lands returned", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, count(me, ZoneType.Battlefield));
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("my extra turn comes next", turn + 1, game.getPhaseHandler().getTurn());

        // Awaken 6-6UU
        newGame();
        islands(8);
        final Card forest = lands("Forest", 1, me).get(0);
        choices(me).prefer = c -> named(c, "Island");
        final Card pw = hand("Part the Waterveil", me);
        cast(me, alternative(pw, sa -> sa.isAlternativeCost(AlternativeCost.Awaken)), targeting(forest));
        AssertJUnit.assertEquals("six counters", 6, p1p1(current(forest)));
        AssertJUnit.assertTrue("a creature", current(forest).isCreature());
        AssertJUnit.assertTrue("still a land", current(forest).isLand());
        AssertJUnit.assertTrue("an Elemental", current(forest).getType().hasCreatureType("Elemental"));
        AssertJUnit.assertTrue("haste", current(forest).hasKeyword(Keyword.HASTE));
        AssertJUnit.assertEquals("0/0 with six counters", 606, pt(current(forest)));
        AssertJUnit.assertEquals("the two lands returned", 2, count(me, ZoneType.Hand));
    }

    @Test
    public void rescind() {
        // Return target permanent to its owner's hand
        newGame();
        islands(3);
        final Card t = creature("Woolly Thoctar", opp);
        final Card r = hand("Rescind", me);
        AssertJUnit.assertTrue(r.hasFlashSupertype());
        cast(r, t);
        AssertJUnit.assertTrue(in(t, ZoneType.Hand));
        AssertJUnit.assertEquals("3 mana", 3, tapped(me.getCardsIn(ZoneType.Battlefield)));

        // Kicked (1U more): on top of the library
        newGame();
        islands(5);
        final Card t2 = creature("Woolly Thoctar", opp);
        final Card r2 = hand("Rescind", me);
        cast(me, withOptionalCosts(r2), targeting(t2));
        AssertJUnit.assertTrue("on top of its owner's library", in(t2, ZoneType.Library));
        AssertJUnit.assertEquals(t2, opp.getZone(ZoneType.Library).get(0));
        AssertJUnit.assertEquals("5 mana", 5, tapped(me.getCardsIn(ZoneType.Battlefield)));

        // My own permanent: back to my hand
        newGame();
        islands(3);
        final Card mine = creature("Carrion Feeder", me);
        cast(hand("Rescind", me), mine);
        AssertJUnit.assertTrue(in(mine, ZoneType.Hand));

        // Wizardcycling 2
        newGame();
        islands(2);
        library(me, "Ornithopter", "Magus of the Bazaar", "Scroll Thief");
        final Card rc = hand("Rescind", me);
        final List<String> offered = new ArrayList<>();
        choices(me).prefer = c -> {
            offered.add(((Card) c).getName());
            return named(c, "Scroll Thief");
        };
        final SpellAbility cyc = current(rc).getAllPossibleAbilities(me, true).stream().filter(SpellAbility::isCycling).findFirst()
                .orElseThrow(() -> new AssertionError("no cycling"));
        cast(me, cyc, null);
        AssertJUnit.assertTrue("a Wizard is fetched", countNamed(me, ZoneType.Hand, "Scroll Thief") == 1);
        AssertJUnit.assertEquals("one card", 1, count(me, ZoneType.Hand));
        AssertJUnit.assertTrue("discarded", in(rc, ZoneType.Graveyard));
        AssertJUnit.assertTrue("only Wizards offered: " + offered, offered.contains("Magus of the Bazaar") && offered.contains("Scroll Thief")
                && !offered.contains("Ornithopter") && !offered.contains("Woolly Thoctar"));
        AssertJUnit.assertEquals("cycling costs 2", 2, tapped(me.getCardsIn(ZoneType.Battlefield)));
    }

    @Test
    public void retract() {
        newGame();
        islands(1);
        final Card a = creature("Ornithopter", me);
        final Card b = creature("Ornithopter", me);
        final Card feeder = creature("Carrion Feeder", me);
        final Card theirs = creature("Ornithopter", opp);
        final Card r = hand("Retract", me);
        AssertJUnit.assertTrue(r.hasFlashSupertype());
        cast(r);
        AssertJUnit.assertTrue("both my artifacts returned", in(a, ZoneType.Hand) && in(b, ZoneType.Hand));
        AssertJUnit.assertTrue("not a nonartifact", in(feeder, ZoneType.Battlefield));
        AssertJUnit.assertTrue("not theirs", in(theirs, ZoneType.Battlefield));
        AssertJUnit.assertEquals("one U", 1, tapped(me.getCardsIn(ZoneType.Battlefield)));
    }

    @Test
    public void sidisisFaithful() {
        newGame();
        final Card fodder = creature("Carrion Feeder", me);
        final Card t = creature("Woolly Thoctar", opp);
        choices(me).confirm = true;
        choices(me).prefer = c -> c == fodder;
        choices(me).targets = List.of(t);
        final Card sf = enter("Sidisis Faithful", me);
        AssertJUnit.assertEquals(precise(sf), 4, sf.getNetToughness());
        AssertJUnit.assertEquals(0, sf.getNetPower());
        AssertJUnit.assertTrue("exploited", in(fodder, ZoneType.Graveyard));
        AssertJUnit.assertTrue("returned the target creature", in(t, ZoneType.Hand));
        AssertJUnit.assertTrue("Faithful stays", in(sf, ZoneType.Battlefield));
        // Spells with the same name can't be cast until my next turn: by anyone
        final Card inHand = current(t);
        final SpellAbility theirSpell = inHand.getFirstSpellAbility();
        theirSpell.setActivatingPlayer(opp);
        inHand.setCastFrom(game.getZoneOf(inHand));
        AssertJUnit.assertFalse("the opponent can't cast it", theirSpell.checkRestrictions(inHand, opp));
        final Card mine = hand("Woolly Thoctar", me);
        mine.setCastFrom(game.getZoneOf(mine));
        final SpellAbility mySpell = mine.getFirstSpellAbility();
        mySpell.setActivatingPlayer(me);
        AssertJUnit.assertFalse("nor I", mySpell.checkRestrictions(mine, me));
        final Card other = hand("Ornithopter", opp);
        other.setCastFrom(game.getZoneOf(other));
        final SpellAbility otherSpell = other.getFirstSpellAbility();
        otherSpell.setActivatingPlayer(opp);
        AssertJUnit.assertTrue("another name is fine", otherSpell.checkRestrictions(other, opp));
        // Until my next turn
        playUntil(me, PhaseType.UPKEEP);
        final Card inHand2 = current(t);
        final SpellAbility again = inHand2.getFirstSpellAbility();
        again.setActivatingPlayer(opp);
        inHand2.setCastFrom(game.getZoneOf(inHand2));
        AssertJUnit.assertTrue("it ended", again.checkRestrictions(inHand2, opp));

        // May exploit: no sacrifice, no trigger
        newGame();
        final Card keep = creature("Carrion Feeder", me);
        final Card t2 = creature("Woolly Thoctar", opp);
        choices(me).confirm = false;
        choices(me).targets = List.of(t2);
        enter("Sidisis Faithful", me);
        AssertJUnit.assertTrue(in(keep, ZoneType.Battlefield));
        AssertJUnit.assertTrue("no trigger", in(t2, ZoneType.Battlefield));

        // It can exploit itself
        newGame();
        final Card t3 = creature("Woolly Thoctar", opp);
        choices(me).confirm = true;
        choices(me).targets = List.of(t3);
        final Card sf3 = enter("Sidisis Faithful", me);
        AssertJUnit.assertTrue("sacrificed itself", in(sf3, ZoneType.Graveyard));
        AssertJUnit.assertTrue("still returns", in(t3, ZoneType.Hand));
    }

    private static String precise(final Card c) {
        return c.getName() + " " + c.getNetPower() + "/" + c.getNetToughness();
    }

    @Test
    public void steadyProgress() {
        newGame();
        islands(4);
        final Card c = creature("Carrion Feeder", me);
        c.addCounterInternal(forge.game.card.CounterEnumType.P1P1, 1, me, false, null, null);
        final Card sp = hand("Steady Progress", me);
        AssertJUnit.assertTrue(sp.hasFlashSupertype());
        choices(me).prefer = x -> x == c;
        cast(sp);
        AssertJUnit.assertEquals("draw two", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("proliferate: another +1/+1 counter", 2, p1p1(current(c)));
        AssertJUnit.assertEquals("paid with mana: 4 lands", 4, tapped(me.getCardsIn(ZoneType.Battlefield)));
        AssertJUnit.assertEquals(20, me.getLife());

        // The Phyrexian symbol can be paid with 2 life
        newGame();
        lands("Wastes", 3, me);
        final Card c2 = creature("Carrion Feeder", me);
        c2.addCounterInternal(forge.game.card.CounterEnumType.P1P1, 1, me, false, null, null);
        choices(me).prefer = x -> x == c2;
        cast(hand("Steady Progress", me));
        AssertJUnit.assertEquals("2 life for the U", 18, me.getLife());
        AssertJUnit.assertEquals(2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(2, p1p1(current(c2)));
    }

    @Test
    public void talrandSkySummoner() {
        newGame();
        islands(3);
        final Card talrand = creature("Talrand Sky Summoner", me);
        AssertJUnit.assertEquals(202, pt(talrand));
        cast(hand("Retract", me));
        AssertJUnit.assertEquals("a sorcery spell: a Drake", 1, tokens(me).size());
        final Card drake = tokens(me).get(0);
        AssertJUnit.assertTrue(drake.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertEquals(202, pt(drake));
        AssertJUnit.assertTrue("blue", drake.getColor().hasBlue());
        AssertJUnit.assertTrue("a Drake", drake.getType().hasCreatureType("Drake"));
        cast(hand("Ornithopter", me));
        AssertJUnit.assertEquals("an artifact spell: no Drake", 1, tokens(me).size());
        cast(hand("Retract", me));
        AssertJUnit.assertEquals("another one", 2, tokens(me).size());

        // The opponent's sorcery doesn't
        newGame();
        creature("Talrand Sky Summoner", me);
        lands("Island", 1, opp);
        oppCasts("Retract");
        resolve();
        AssertJUnit.assertEquals(0, tokens(me).size());
    }

    @Test
    public void thassasRebuff() {
        // Devotion to blue 2 (Academy Loremaster, UU): the opponent must pay 4
        newGame();
        islands(2);
        creature("Academy Loremaster", me);
        lands("Swamp", 4, opp);
        final SpellAbility spell = oppCasts("Carrion Feeder");
        final Card rebuff = hand("Thassas Rebuff", me);
        AssertJUnit.assertTrue(rebuff.hasFlashSupertype());
        choices(opp).payUnless = true;
        cast(rebuff, spell);
        AssertJUnit.assertTrue("3 lands left: can't pay 4", countered(spell));

        newGame();
        islands(2);
        creature("Academy Loremaster", me);
        final List<Card> oppLands = lands("Swamp", 5, opp);
        final SpellAbility spell2 = oppCasts("Carrion Feeder");
        choices(opp).payUnless = true;
        cast(hand("Thassas Rebuff", me), spell2);
        AssertJUnit.assertTrue("5 lands: 1 for the spell and 4 for X", in(spell2.getHostCard(), ZoneType.Battlefield));
        AssertJUnit.assertEquals(5, tapped(oppLands));

        // Devotion 4: X is 8
        newGame();
        islands(2);
        creature("Academy Loremaster", me);
        creature("Academy Loremaster", me);
        lands("Swamp", 5, opp);
        final SpellAbility spell3 = oppCasts("Carrion Feeder");
        choices(opp).payUnless = true;
        cast(hand("Thassas Rebuff", me), spell3);
        AssertJUnit.assertTrue("twice devotion 4: 8 can't be paid", countered(spell3));

        // No devotion: X is 0
        newGame();
        islands(2);
        lands("Swamp", 1, opp);
        final SpellAbility spell4 = oppCasts("Carrion Feeder");
        choices(opp).payUnless = true;
        cast(hand("Thassas Rebuff", me), spell4);
        AssertJUnit.assertTrue("X = 0", in(spell4.getHostCard(), ZoneType.Battlefield));
    }
}
