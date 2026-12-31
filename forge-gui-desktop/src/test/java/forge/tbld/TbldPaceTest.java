package forge.tbld;

import java.util.List;

import forge.ai.MyrComboAi;
import forge.ai.TbldTimedControllerAi;
import forge.ai.TumbleBotPace;
import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** TumbleBot's own rules for its slowdown (Brett, 2026-12-30). */
public class TbldPaceTest extends TbldCardTest {

    private static SpellAbility ability(final Card c, final boolean mana) {
        for (final SpellAbility sa : c.getSpellAbilities()) {
            if (sa.isActivatedAbility() && sa.isManaAbility() == mana) {
                return sa;
            }
        }
        throw new AssertionError("no such ability on " + c);
    }

    @Test
    public void rules() {
        newGame();
        final Card galvanizer = creature("Myr Galvanizer", me);
        final Card silver = creature("Silver Myr", me);
        creature("Palladium Myr", me);
        final List<SpellAbility> play = List.of(ability(galvanizer, false));
        final List<SpellAbility> mana = List.of(ability(silver, true));
        final List<SpellAbility> pass = List.of();

        AssertJUnit.assertEquals(125, TumbleBotPace.millisBefore(me, play, false));
        AssertJUnit.assertEquals("after a pass", 250, TumbleBotPace.millisBefore(me, play, true));
        AssertJUnit.assertEquals("a pass itself", 0, TumbleBotPace.millisBefore(me, pass, false));
        AssertJUnit.assertEquals("a pass in the next phase", 250, TumbleBotPace.millisBefore(me, pass, true));
        AssertJUnit.assertEquals("tapping for mana", 0, TumbleBotPace.millisBefore(me, mana, false));
        AssertJUnit.assertEquals("tapping for mana after a pass", 0, TumbleBotPace.millisBefore(me, mana, true));

        creature("Myr Galvanizer", me);
        AssertJUnit.assertTrue(MyrComboAi.galvanizerPairReady(me));
        AssertJUnit.assertEquals("no exception for the Galvanizer combo", 125, TumbleBotPace.millisBefore(me, play, false));
    }

    @Test
    public void anObservedGamePassesLikeAPerson() {
        newGame();
        forge.ai.PlayerControllerAi.ONLY_MANA_ABILITIES_PASS = false; // this is about the passes TumbleBot decides on itself
        me.dangerouslySetController(new TbldTimedControllerAi(game, me, me.getLobbyPlayer(), me));
        TumbleBotPace.waits = true;
        try {
            final long plain = System.nanoTime();
            me.getController().chooseSpellAbilityToPlay(); // a pass with nothing on the stack: no wait in an ordinary game
            AssertJUnit.assertTrue("waited " + (System.nanoTime() - plain), System.nanoTime() - plain < 150_000_000L);
            game.setTbldObserved(true);
            me.dangerouslySetController(new TbldTimedControllerAi(game, me, me.getLobbyPlayer(), me)); // a first pass, not one after a pass
            final long start = System.nanoTime();
            me.getController().chooseSpellAbilityToPlay(); // an observed game: the 0.2 seconds a person is passed for automatically
            final long took = System.nanoTime() - start;
            AssertJUnit.assertTrue("waited " + took, took >= 195_000_000L);
        } finally {
            TumbleBotPace.waits = false;
            forge.ai.PlayerControllerAi.ONLY_MANA_ABILITIES_PASS = true;
        }
    }

    /** TumbleBot always has "Auto-pass: If only mana abilities" on (Brett, 2026-12-31): passed for with only a mana ability left, with the person's pause. */
    @Test
    public void passedForWhenOnlyManaAbilitiesAreLeft() {
        newGame();
        lands("Forest", 2, me); // nothing in hand, nothing but mana abilities in play
        me.dangerouslySetController(new TbldTimedControllerAi(game, me, me.getLobbyPlayer(), me));
        TumbleBotPace.waits = true;
        try {
            final long start = System.nanoTime();
            AssertJUnit.assertNull("a pass", me.getController().chooseSpellAbilityToPlay());
            AssertJUnit.assertTrue("the person's 0.2 seconds, waited " + (System.nanoTime() - start), System.nanoTime() - start >= 195_000_000L);
        } finally {
            TumbleBotPace.waits = false;
        }
    }

    /** The game never cuts a player off; TumbleBot itself passes after many actions in a row (2026-12-31). */
    @Test
    public void onlyTumbleBotStopsItselfAfterManyActions() {
        newGame();
        final int[] asked = {0};
        // a person's prompt can come back many times without a pass (each an empty list of actions)
        me.dangerouslySetController(new forge.ai.PlayerControllerAi(game, me, me.getLobbyPlayer()) {
            @Override
            public List<SpellAbility> chooseSpellAbilityToPlay() {
                return ++asked[0] <= 1500 ? new java.util.ArrayList<>() : null;
            }
        });
        opp.dangerouslySetController(new forge.ai.PlayerControllerAi(game, opp, opp.getLobbyPlayer()) {
            @Override
            public List<SpellAbility> chooseSpellAbilityToPlay() {
                return null;
            }
        });
        game.getPhaseHandler().devModeSet(forge.game.phase.PhaseType.MAIN1, me);
        game.getPhaseHandler().mainLoopStep();
        AssertJUnit.assertEquals("cut off", 1501, asked[0]);

        newGame();
        final java.util.List<String> reports = new java.util.ArrayList<>(); // each such pass files a bug report
        game.setTbldBugSink((message, details) -> reports.add(message));
        hand("Forest", me); // TumbleBot always wants to play a land
        game.getPhaseHandler().devModeSet(forge.game.phase.PhaseType.MAIN1, me);
        forge.ai.PlayerControllerAi.maxActionsInARow = 1;
        try {
            final forge.ai.PlayerControllerAi bot = new forge.ai.PlayerControllerAi(game, me, me.getLobbyPlayer());
            me.dangerouslySetController(bot);
            AssertJUnit.assertNotNull("an action", bot.chooseSpellAbilityToPlay());
            AssertJUnit.assertNull("then its own pass", bot.chooseSpellAbilityToPlay());
            AssertJUnit.assertEquals("filed as a bug: " + reports, 1, reports.size());
        } finally {
            forge.ai.PlayerControllerAi.maxActionsInARow = 999;
        }
    }

    @Test
    public void theTimerRunsDuringTheWait() {
        newGame();
        forge.ai.PlayerControllerAi.ONLY_MANA_ABILITIES_PASS = false;
        me.dangerouslySetController(new TbldTimedControllerAi(game, me, me.getLobbyPlayer(), me));
        TumbleBotPace.waits = true;
        try {
            me.getController().chooseSpellAbilityToPlay(); // nothing to do: a pass
            game.getTbldDecisionClock().drain();
            final long start = System.nanoTime();
            me.getController().chooseSpellAbilityToPlay(); // the pass after it waits a quarter second, thinking included
            final long took = System.nanoTime() - start;
            AssertJUnit.assertTrue("waited " + took, took >= 245_000_000L);
            AssertJUnit.assertTrue(game.getTbldDecisionClock().drain().get(me) >= 245_000_000L);
        } finally {
            TumbleBotPace.waits = false;
            forge.ai.PlayerControllerAi.ONLY_MANA_ABILITIES_PASS = true;
        }
    }
}
