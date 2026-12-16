package forge.tbld;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.undo.UndoManager;
import forge.game.zone.ZoneType;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** Lines of Brett's priority rulebook (CLAUDE.md, "Priority and auto-pass rules") that no game between bots shows. */
public class TbldPriorityRulesTest extends AITest {

    /** Always yield is per controller: yielding to the opponent's Myr Galvanizer ability isn't yielding to my own (2026-12-16). */
    @Test
    public void alwaysYieldIsPerController() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Player opp = game.getPlayers().get(0);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, new forge.player.LobbyPlayerHuman("Me"));
        final String theirs = PlayerControllerHuman.yieldNameKey("Myr Galvanizer", opp, "Myr Galvanizer (12): Untap each other Myr you control.");
        final String mine = PlayerControllerHuman.yieldNameKey("Myr Galvanizer", me, "Myr Galvanizer (13): Untap each other Myr you control.");
        AssertJUnit.assertFalse(theirs.equals(mine));
        person.getYieldController().setShouldAutoYield(theirs, true, false);
        AssertJUnit.assertTrue(person.shouldAutoYield(theirs));
        AssertJUnit.assertFalse("yielding to the opponent's ability yielded to my own", person.shouldAutoYield(mine));
    }

    /** Undo is lost when the player sees a card they couldn't see before, and only then (2026-12-16). */
    @Test
    public void seeingAHiddenCardEndsUndo() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final Player opp = game.getPlayers().get(0);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        final Card theirHand = addCardToZone("Plains", opp, ZoneType.Hand);
        final Card myHand = addCardToZone("Plains", me, ZoneType.Hand);
        final Card myLibrary = addCardToZone("Plains", me, ZoneType.Library);
        final UndoManager undo = game.getUndoManager();
        undo.setMode(UndoManager.Mode.FREE);

        undoable(game, me);
        person.tempShowCards(List.of(myHand));
        person.endTempShowCards();
        AssertJUnit.assertTrue("a card in my own hand ended undo", undo.canUndo(me));

        person.tempShowCards(List.of(theirHand));
        person.endTempShowCards();
        AssertJUnit.assertFalse("a card from the opponent's hand didn't end undo", undo.canUndo(me));

        undoable(game, me);
        person.tempShowCards(List.of(theirHand));
        person.endTempShowCards();
        AssertJUnit.assertTrue("a card from the opponent's hand seen before ended undo", undo.canUndo(me));

        person.tempShowCards(List.of(myLibrary));
        person.endTempShowCards();
        AssertJUnit.assertFalse("a card from my library didn't end undo", undo.canUndo(me));
    }

    /** Two priority checkpoints, so there is a step to undo. */
    private static void undoable(final Game game, final Player me) {
        final UndoManager undo = game.getUndoManager();
        undo.checkpoint(game, me);
        me.setLife(me.getLife() - 1, null);
        undo.checkpoint(game, me);
        AssertJUnit.assertTrue("nothing to undo: " + undo.whyNot(), undo.canUndo(me));
    }
}
