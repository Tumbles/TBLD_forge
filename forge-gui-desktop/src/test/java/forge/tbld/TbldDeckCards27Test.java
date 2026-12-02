package forge.tbld;

import forge.ai.ComputerUtilMana;
import forge.card.MagicColor;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CounterEnumType;
import forge.game.card.CounterType;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/**
 * TBLD lucid, amp it up, Harness, Crescendo, bifurcate, colour counters and Curse of Malware's dice table, and the cards
 * that use them.
 */
public class TbldDeckCards27Test extends TbldCardTest {

    /** The cards whose abilities this test plays. */
    public static final List<String> VERIFIED = List.of(
            "Anulling Authority", "Arizoa Tender", "Breakbot", "Curse of Malware", "Darkened Learner", "Emphatic Beat",
            "Flying Crane Technique", "Homunculus Blade", "Ivory Pillar", "Wipe Away");

    private static final CounterType VIRUS = CounterType.getType("VIRUS");

    private void scry(final Player p) {
        game.getAction().scry(List.of(p), 1, null);
    }

    private void castSpells(final Player p, final int n) {
        for (int i = 0; i < n; i++) {
            cast(hand("Ornithopter", p));
        }
    }

    private boolean affordable(final Card spell, final Player p) {
        final SpellAbility sa = current(spell).getFirstSpellAbility();
        sa.setActivatingPlayer(p);
        return ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, p, 0, false);
    }

    private SpellAbility crescendo(final Card c) {
        return current(c).getAllSpellAbilities().stream().filter(SpellAbility::isCrescendo).findFirst()
                .orElseThrow(() -> new AssertionError(c + " has no crescendo"));
    }

    // ---------------------------------------------------------------- lucid

    @Test
    public void testLucidTracking() {
        newGame();
        AssertJUnit.assertFalse(me.isLucid());
        playUntil(me, PhaseType.MAIN2); // drawing and playing are not looking
        AssertJUnit.assertFalse("not lucid without looking", me.isLucid());
        scry(me);
        AssertJUnit.assertTrue("scry looks at a card of your library", me.isLucid());
        AssertJUnit.assertFalse("the other player isn't", opp.isLucid());
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertFalse("lucid ends with the turn", me.isLucid());

        final Card c = hand("Ornithopter", opp);
        game.getAction().reveal(new CardCollection(c), opp);
        AssertJUnit.assertTrue("revealing a card from the hand", opp.isLucid());
        AssertJUnit.assertFalse("seeing it isn't", me.isLucid());

        game.getAction().revealTo(new CardCollection(me.getCardsIn(ZoneType.Library).get(0)), opp);
        AssertJUnit.assertFalse("looking at another player's library isn't", me.isLucid());
        game.getAction().revealTo(new CardCollection(me.getCardsIn(ZoneType.Library).get(0)), me);
        AssertJUnit.assertTrue("looking at a card of your own library", me.isLucid());
    }

    @Test
    public void testArizoaTender() {
        newGame();
        enter("Arizoa Tender", me);
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals("not lucid: no token", 0, tokens(me).size());

        newGame();
        enter("Arizoa Tender", me);
        scry(me);
        playUntil(me, PhaseType.MAIN2);
        AssertJUnit.assertEquals(1, tokens(me).size());
        final Card t = tokens(me).get(0);
        AssertJUnit.assertEquals("Elemental Token", t.getName());
        AssertJUnit.assertTrue(t.getType().hasCreatureType("Elemental"));
        AssertJUnit.assertTrue(t.hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(t.isBlue() && t.getColor().isMonoColor());
        AssertJUnit.assertEquals(1, t.getNetPower());
        AssertJUnit.assertEquals(1, t.getNetToughness());

        playUntil(opp, PhaseType.MAIN2);
        AssertJUnit.assertEquals("only at your own combat", 1, tokens(me).size());
    }

    @Test
    public void testDarkenedLearner() {
        newGame();
        final Card c = enter("Darkened Learner", me);
        AssertJUnit.assertTrue(c.hasKeyword(Keyword.MENACE));
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not lucid: no draw", 0, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals(20, me.getLife());

        newGame();
        enter("Darkened Learner", me);
        playUntil(me, PhaseType.MAIN2);
        final Card shown = hand("Woolly Thoctar", me);
        game.getAction().reveal(new CardCollection(shown), me); // a reveal from anywhere
        playUntil(opp, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("lucid: drew a card", 2, count(me, ZoneType.Hand));
        AssertJUnit.assertEquals("and lost 1 life", 19, me.getLife());
        playUntil(me, PhaseType.UPKEEP);
        AssertJUnit.assertEquals("not at the opponent's end step", 1, count(opp, ZoneType.Hand));
    }

    // ---------------------------------------------------------------- amp it up

    @Test
    public void testBreakbotSecondSpell() {
        newGame();
        final Card bot = enter("Breakbot", me);
        AssertJUnit.assertTrue(bot.hasKeyword(Keyword.HASTE));
        castSpells(me, 1);
        AssertJUnit.assertEquals("first spell: nothing", 0, p1p1(bot));
        castSpells(me, 1);
        AssertJUnit.assertEquals("second spell: amped", 1, p1p1(bot));
        AssertJUnit.assertTrue(current(bot).hasKeyword(Keyword.FIRST_STRIKE));
        castSpells(me, 1);
        AssertJUnit.assertEquals("third spell: nothing", 1, p1p1(bot));
        castSpells(opp, 2);
        AssertJUnit.assertEquals("the opponent's spells don't amp you", 1, p1p1(bot));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("first strike this turn", current(bot).hasKeyword(Keyword.FIRST_STRIKE));
    }

    @Test
    public void testBreakbotAttack() {
        newGame();
        final Card bot = enter("Breakbot", me);
        final Card a = creature("Akki Rockspeaker", me);
        creature("Akki Rockspeaker", me);
        attack(me, null, bot, a);
        AssertJUnit.assertEquals("two attackers: nothing", 0, p1p1(bot));

        newGame();
        final Card bot2 = enter("Breakbot", me);
        final Card c = creature("Akki Rockspeaker", me);
        final Card d = creature("Akki Rockspeaker", me);
        attack(me, null, bot2, c, d);
        AssertJUnit.assertEquals("three attackers: amped", 1, p1p1(bot2));
        AssertJUnit.assertTrue(current(bot2).hasKeyword(Keyword.FIRST_STRIKE));
        AssertJUnit.assertEquals("3/2 first strike + 1 + 1", 20 - 5, opp.getLife());
    }

    @Test
    public void testEmphaticBeat() {
        newGame();
        enter("Emphatic Beat", me);
        final Card a = creature("Akki Rockspeaker", me);
        final Card o = creature("Akki Rockspeaker", opp);
        castSpells(me, 1);
        AssertJUnit.assertEquals(1, current(a).getNetPower());
        castSpells(me, 1);
        AssertJUnit.assertEquals("second spell: +1/+0", 2, current(a).getNetPower());
        AssertJUnit.assertEquals(1, current(a).getNetToughness());
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.TRAMPLE));
        AssertJUnit.assertEquals("only yours", 1, current(o).getNetPower());

        newGame();
        enter("Emphatic Beat", me);
        final Card x = creature("Akki Rockspeaker", me);
        final Card y = creature("Akki Rockspeaker", me);
        final Card z = creature("Akki Rockspeaker", me);
        attack(me, null, x, y, z);
        AssertJUnit.assertEquals("three attackers: each 2 power", 20 - 6, opp.getLife());
        AssertJUnit.assertTrue(current(x).hasKeyword(Keyword.TRAMPLE));
    }

    // ---------------------------------------------------------------- Harness

    @Test
    public void testAnullingAuthorityHarness() {
        newGame();
        lands("Island", 1, me);
        final Card big = creature("Akki Rockspeaker", me);
        final Card power2 = creature("Satyr Rambler", me);
        lands("Mountain", 1, opp);
        final SpellAbility touch = put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
        final Card aa = hand("Anulling Authority", me);
        choices(me).prefer = x -> x instanceof Card cc && cc.equals(power2);
        choices(opp).payUnless = false;
        final SpellAbility sa = current(aa).getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, targeting(game.getStack().peekAbility()));
        AssertJUnit.assertTrue("harnessed creature tapped", current(power2).isTapped());
        AssertJUnit.assertFalse(current(big).isTapped());
        AssertJUnit.assertEquals("Searing Touch countered", 20, me.getLife());
        AssertJUnit.assertTrue(in(touch.getHostCard(), ZoneType.Graveyard));
        AssertJUnit.assertTrue(in(aa, ZoneType.Graveyard));
    }

    @Test
    public void testAnullingAuthorityPaysX() {
        // X is not reduced away: with X = 2 and a 2-power creature harnessed, the opponent still has to pay 2
        newGame();
        lands("Island", 1, me);
        final Card power2 = creature("Satyr Rambler", me);
        lands("Mountain", 3, opp);
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
        choices(me).prefer = x -> x instanceof Card cc && cc.equals(power2);
        choices(opp).payUnless = true;
        final SpellAbility sa = hand("Anulling Authority", me).getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        cast(me, sa, targeting(game.getStack().peekAbility()));
        AssertJUnit.assertEquals("the opponent paid 2 and Searing Touch resolved", 18, me.getLife());
        AssertJUnit.assertEquals("two Mountains for X, one for Searing Touch",
                3, opp.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isTapped).count());
    }

    @Test
    public void testAnullingAuthorityNoncreatureOnly() {
        newGame();
        lands("Mountain", 2, opp);
        put(opp, hand("Akki Rockspeaker", opp).getFirstSpellAbility(), x -> { });
        final SpellAbility creatureSpell = game.getStack().peekAbility();
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
        final SpellAbility touch = game.getStack().peekAbility();
        final SpellAbility sa = hand("Anulling Authority", me).getFirstSpellAbility();
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("not a creature spell", sa.canTargetSpellAbility(creatureSpell));
        AssertJUnit.assertTrue(sa.canTargetSpellAbility(touch));
    }

    @Test
    public void testAnullingAuthorityWithoutHarness() {
        newGame();
        lands("Island", 1, me);
        final Card power2 = creature("Satyr Rambler", me);
        lands("Mountain", 1, opp);
        put(opp, hand("Searing Touch", opp).getFirstSpellAbility(), targeting(me));
        final SpellAbility sa = hand("Anulling Authority", me).getFirstSpellAbility();
        sa.setXManaCostPaid(2);
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("payable with the harness", ComputerUtilMana.canPayManaCost(sa.getPayCosts(), sa, me, 0, false)
                || forge.ai.ComputerUtilCost.canPayCost(sa, me, false));
        current(power2).setTapped(true);
        lands("Island", 2, me);
        choices(me).prefer = x -> false; // declines to harness
        choices(opp).payUnless = false;
        cast(me, sa, targeting(game.getStack().peekAbility()));
        AssertJUnit.assertEquals("three Islands paid XU", 3,
                me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.isLand() && c.isTapped()).count());
        AssertJUnit.assertEquals(20, me.getLife());
    }

    // ---------------------------------------------------------------- Crescendo

    @Test
    public void testFlyingCraneTechnique() {
        newGame();
        final Card fct = hand("Flying Crane Technique", me);
        final Card a = creature("Akki Rockspeaker", me);
        castSpells(me, 1);
        castSpells(opp, 1);
        resolve();
        SpellAbility sa = crescendo(fct);
        sa.setActivatingPlayer(me);
        AssertJUnit.assertFalse("two other spells: no crescendo", sa.canPlay());
        castSpells(me, 1);
        sa = crescendo(fct);
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue("three other spells (one an opponent's): crescendo", sa.canPlay());
        current(a).setTapped(true);
        final int hand = count(me, ZoneType.Hand);
        cast(me, sa, x -> { });
        AssertJUnit.assertEquals("cast for 0, drew two", hand - 1 + 2, count(me, ZoneType.Hand));
        AssertJUnit.assertFalse("untapped", current(a).isTapped());
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.FLYING));
        AssertJUnit.assertTrue(current(a).hasKeyword(Keyword.DOUBLE_STRIKE));
        playUntil(opp, PhaseType.MAIN1);
        AssertJUnit.assertFalse("this turn", current(a).hasKeyword(Keyword.DOUBLE_STRIKE));
    }

    @Test
    public void testWipeAway() {
        newGame();
        final Card target = creature("Akki Rockspeaker", opp);
        final Card wa = hand("Wipe Away", me);
        castSpells(me, 3);
        final SpellAbility sa = crescendo(wa);
        sa.setActivatingPlayer(me);
        AssertJUnit.assertTrue(sa.canPlay());
        put(me, sa, targeting(target));
        AssertJUnit.assertTrue("split second", game.getStack().isSplitSecondOnStack());
        lands("Mountain", 1, opp);
        final Card touch = hand("Searing Touch", opp);
        final SpellAbility ts = current(touch).getFirstSpellAbility();
        ts.setActivatingPlayer(opp);
        AssertJUnit.assertFalse("can't respond", ts.canPlay());
        resolve();
        AssertJUnit.assertTrue("returned to its owner's hand", in(target, ZoneType.Hand));
        AssertJUnit.assertEquals("cast for 0", 0, me.getCardsIn(ZoneType.Battlefield).stream().filter(Card::isLand).count());
    }

    // ---------------------------------------------------------------- bifurcate

    @Test
    public void testHomunculusBlade() {
        newGame();
        final Card blade = enter("Homunculus Blade", me);
        final Card c = creature("Akki Rockspeaker", me);
        lands("Plains", 1, me);
        activate(blade, "Equip", c);
        AssertJUnit.assertEquals("+1/+1", 2, current(c).getNetPower());
        AssertJUnit.assertEquals(2, current(c).getNetToughness());
        attack(me, null, c);
        AssertJUnit.assertEquals(18, opp.getLife());
        AssertJUnit.assertTrue("sacrificed", in(c, ZoneType.Graveyard));
        final List<Card> toks = tokens(me);
        AssertJUnit.assertEquals("two copies", 2, toks.size());
        for (final Card t : toks) {
            AssertJUnit.assertEquals("Akki Rockspeaker", t.getName());
            AssertJUnit.assertTrue("tapped", t.isTapped());
            AssertJUnit.assertTrue(t.getType().hasCreatureType("Homunculus"));
            AssertJUnit.assertTrue(t.getType().hasCreatureType("Goblin"));
            AssertJUnit.assertEquals("unequipped copies are 1/1", 1, t.getNetPower());
        }

        // a token isn't bifurcated
        untapAll(me);
        playUntil(me, PhaseType.MAIN1);
        final Card tok = current(toks.get(0));
        tok.setTapped(false);
        activate(blade, "Equip", tok);
        attack(me, null, tok);
        AssertJUnit.assertTrue("the token stays", in(tok, ZoneType.Battlefield));
        AssertJUnit.assertEquals("no new tokens", 2, tokens(me).size());
    }

    // ---------------------------------------------------------------- colour counters

    @Test
    public void testIvoryPillar() {
        newGame();
        choices(me).counterType = "BLUE";
        final Card pillar = enter("Ivory Pillar", me);
        AssertJUnit.assertEquals(1, current(pillar).getCounters(CounterType.getType("BLUE")));
        AssertJUnit.assertTrue(choices(me).offeredCounters.containsAll(List.of("WHITE", "BLUE", "BLACK", "RED", "GREEN")));
        AssertJUnit.assertEquals("five colours offered", 5, choices(me).offeredCounters.size());
        AssertJUnit.assertTrue("blue", current(pillar).isBlue());
        AssertJUnit.assertTrue(current(pillar).getColor().isMonoColor());

        final Card touch = hand("Searing Touch", me);
        AssertJUnit.assertFalse("no red permanent: no red mana", affordable(touch, me));
        creature("Akki Rockspeaker", me);
        AssertJUnit.assertTrue("a red permanent: red mana for a noncreature spell", affordable(touch, me));
        final Card redCreature = hand("Akki Rockspeaker", me);
        AssertJUnit.assertFalse("not for a creature spell", affordable(redCreature, me));
        final Card blueCreature = hand("Faerie Miscreant", me);
        AssertJUnit.assertFalse("not for a creature spell", affordable(blueCreature, me));

        newGame();
        choices(me).counterType = "RED";
        final Card red = enter("Ivory Pillar", me);
        AssertJUnit.assertTrue("red", current(red).isRed());
        AssertJUnit.assertFalse(current(red).isBlue());
        AssertJUnit.assertTrue("its own colour counts", affordable(hand("Searing Touch", me), me));
        mana(red, null);
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(MagicColor.RED));
    }

    // ---------------------------------------------------------------- Curse of Malware

    @Test
    public void testCurseOfMalware() {
        newGame();
        lands("Mountain", 2, me);
        final Card curse = hand("Curse of Malware", me);
        cast(curse, opp);
        AssertJUnit.assertEquals(opp, current(curse).getEntityAttachedTo());

        // X = 3, rolls 5, 6, 2: two virus counters, one removed; no 1, so the one left is removed for 2 damage
        me.addCounterInternal(CounterEnumType.LUCK, 3, me, true, null, null);
        choices(me).number = 3;
        choices(me).luck.addAll(List.of(5, 6, 2));
        playUntil(opp, PhaseType.DRAW);
        AssertJUnit.assertEquals("all three rolls made", 0, me.getCounters(CounterEnumType.LUCK));
        AssertJUnit.assertEquals("twice one counter", 18, opp.getLife());
        AssertJUnit.assertEquals("counters removed", 0, current(curse).getCounters(VIRUS));
        AssertJUnit.assertEquals(20, me.getLife());

        // X = 4, rolls 4, 6, 1: two counters, then a 1: 4 damage to me, stop; counters stay
        me.addCounterInternal(CounterEnumType.LUCK, 4, me, true, null, null);
        choices(me).number = 4;
        choices(me).luck.clear();
        choices(me).luck.addAll(List.of(4, 6, 1, 5));
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(opp, PhaseType.DRAW);
        AssertJUnit.assertEquals("stopped at the 1: one luck counter left", 1, me.getCounters(CounterEnumType.LUCK));
        AssertJUnit.assertEquals("X damage to the curse's controller", 16, me.getLife());
        AssertJUnit.assertEquals("a 1 was rolled: counters stay", 2, current(curse).getCounters(VIRUS));
        AssertJUnit.assertEquals(18, opp.getLife());

        // X = 0: no rolls, so each roll was 2 or higher: both counters go for 4 damage
        choices(me).number = 0;
        choices(me).luck.clear();
        playUntil(opp, PhaseType.UPKEEP);
        playUntil(opp, PhaseType.DRAW);
        AssertJUnit.assertEquals(14, opp.getLife());
        AssertJUnit.assertEquals(0, current(curse).getCounters(VIRUS));
        AssertJUnit.assertEquals(1, me.getCounters(CounterEnumType.LUCK));
    }
}
