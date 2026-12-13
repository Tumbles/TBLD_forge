package forge.tbld.server;

import forge.game.card.Card;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.spellability.StackItemView;
import forge.tbld.TbldCardTest;
import java.util.List;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** What a stack item's source shows each player (Brett, 2026-12-02: Rosy Oldwood's delayed trigger showed a card back to her opponent). */
public class TbldStackSourceTest extends TbldCardTest {

    /** Steps the game until the delayed end-step trigger of the land is on the stack. */
    private StackItemView delayedTriggerOnStack() {
        final PhaseHandler ph = game.getPhaseHandler();
        for (int i = 0; i < 4000 && !(ph.is(PhaseType.END_OF_TURN) && !game.getStack().isEmpty()); i++) {
            ph.mainLoopStep();
        }
        AssertJUnit.assertFalse("the delayed trigger never reached the stack", game.getStack().isEmpty());
        return StackItemView.get(game.getStack().iterator().next());
    }

    @Test
    public void aDelayedTriggersSourceIsShownToBothPlayers() {
        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = true;
        final Card land = enter("Rosy Oldwood", me);
        final StackItemView si = delayedTriggerOnStack();
        AssertJUnit.assertEquals(land.getName(), si.getSourceCard().getName());
        AssertJUnit.assertTrue("zone " + si.getSourceCard().getZone(), BrowserSeat.stackSourceVisible(si.getSourceCard(), opp.getView()));
        AssertJUnit.assertTrue(BrowserSeat.stackSourceVisible(si.getSourceCard(), me.getView()));
    }

    @Test
    public void aSourceThatLeftTheBattlefieldForAHiddenZoneIsStillShown() {
        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = true;
        final Card land = enter("Rosy Oldwood", me);
        game.getAction().moveToHand(land, null);
        final StackItemView si = delayedTriggerOnStack();
        AssertJUnit.assertTrue("zone " + si.getSourceCard().getZone(), BrowserSeat.stackSourceVisible(si.getSourceCard(), opp.getView()));
    }

    /** Brett, 2026-12-12: declining Rosy Oldwood's draw left its trigger shown on the stack. */
    @Test
    public void aDeclinedMayDrawLeavesNothingInTheStackView() {
        newGame();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = false;
        enter("Rosy Oldwood", me);
        AssertJUnit.assertTrue(game.getStack().isEmpty());
        AssertJUnit.assertEquals("view stack " + game.getView().getStack(), 0,
                game.getView().getStack() == null ? 0 : game.getView().getStack().size());
    }
}
