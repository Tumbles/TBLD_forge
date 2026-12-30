package forge.tbld;

import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import forge.game.tbld.TbldDecisionClock;
import forge.game.tbld.TbldStackPauses;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * The pause before a player is passed for with something on the stack (Brett, 2026-12-30): 0.4 seconds once per turn for the
 * same spell or ability, 0.3 after that, on the timer that ran last. The examples are his.
 */
public class TbldStackPausesTest extends TbldCardTest {

    private TbldStackPauses pauses;

    private void start() {
        newGame();
        pauses = game.getTbldStackPauses();
    }

    /** Puts the card's spell on the stack; it stays there. */
    private void onStack(final Card c) {
        final SpellAbility sa = c.getFirstSpellAbility();
        sa.setActivatingPlayer(c.getController());
        sa.setHostCard(game.getAction().moveToStack(c, sa));
        game.getStack().add(sa);
    }

    /** Player A casts Spell A, Player B casts Spell B on it, and Spell B resolves. */
    @Test
    public void aSpellSeenBeforeAResponse() {
        start();
        onStack(hand("Silver Myr", me));
        pauses.noPause(game, me); // its caster, before anybody else
        pauses.noPause(game, opp); // asked: this was the first time
        onStack(hand("Copper Myr", opp));
        pauses.noPause(game, opp);
        AssertJUnit.assertEquals("Spell B is new to Player A", 400, pauses.pause(game));
        game.getStack().resolveStack();
        AssertJUnit.assertEquals("Spell A, Player A", 300, pauses.pause(game));
        AssertJUnit.assertEquals("Spell A, Player B", 300, pauses.pause(game));
    }

    /** Three of the same card one after another; the next turn it is new again. */
    @Test
    public void theSameCardAgain() {
        start();
        for (int i = 0; i < 3; i++) {
            onStack(hand("Silver Myr", me));
            pauses.noPause(game, me);
            AssertJUnit.assertEquals("cast " + i, i == 0 ? 400 : 300, pauses.pause(game));
            game.getStack().resolveStack();
        }
        onStack(hand("Copper Myr", me));
        AssertJUnit.assertEquals("another card", 400, pauses.pause(game));
        game.getStack().resolveStack();
        playUntil(opp, forge.game.phase.PhaseType.MAIN1);
        onStack(hand("Silver Myr", me));
        AssertJUnit.assertEquals("the next turn", 400, pauses.pause(game));
    }

    /** Each player's spells have their own first time, also of the same card. */
    @Test
    public void theOtherPlayersSameCardIsNew() {
        start();
        onStack(hand("Silver Myr", me));
        AssertJUnit.assertEquals(400, pauses.pause(game));
        onStack(hand("Silver Myr", opp));
        AssertJUnit.assertEquals("the opponent's", 400, pauses.pause(game));
        AssertJUnit.assertEquals("the opponent's again", 300, pauses.pause(game));
        game.getStack().resolveStack();
        AssertJUnit.assertEquals("mine again", 300, pauses.pause(game));
    }

    /** A spell with storm: the first copy, then the rest. */
    @Test
    public void stormCopies() {
        start();
        final Card spell = hand("Silver Myr", me);
        onStack(spell);
        final SpellAbility original = game.getStack().peekAbility();
        for (int i = 0; i < 3; i++) {
            final SpellAbility copy = forge.game.card.CardFactory.copySpellAbilityAndPossiblyHost(original, original, me);
            game.getStack().add(copy);
        }
        AssertJUnit.assertEquals(4, game.getStack().size());
        for (int i = 0; i < 4; i++) {
            AssertJUnit.assertEquals("copy " + i, i == 0 ? 400 : 300, pauses.pause(game));
            game.getStack().resolveStack();
        }
    }

    @Test
    public void theTimerThatRanLastRunsDuringAPause() throws InterruptedException {
        start();
        final TbldDecisionClock clock = game.getTbldDecisionClock();
        clock.enter(opp);
        clock.exit();
        clock.drain();
        clock.pause(60);
        AssertJUnit.assertTrue("an AI decided last", clock.drain().get(opp) >= 55_000_000L);
        clock.personDecides(me);
        clock.pause(60);
        final var spent = clock.drain();
        AssertJUnit.assertTrue("a person decided last", spent.get(me) >= 55_000_000L);
        AssertJUnit.assertFalse(spent.containsKey(opp));
        AssertJUnit.assertNull(clock.deciding());
    }
}
