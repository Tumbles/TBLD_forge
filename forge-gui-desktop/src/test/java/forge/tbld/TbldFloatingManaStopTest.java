package forge.tbld;

import forge.ai.AITest;
import forge.card.mana.ManaAtom;
import forge.game.Game;
import forge.game.card.Card;
import forge.game.mana.Mana;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.player.PlayerControllerHuman;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Mana in a player's pool is a stop in the current step: no auto-pass or yield skips the player's priority while it floats
 * (Brett, 2026-12-14), and passing resumes once the pool is empty.
 */
public class TbldFloatingManaStopTest extends AITest {

    @Test
    public void floatingManaStopsAutoPass() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "false");
        person.getYieldController().setAutoPassUntilEndOfTurn(true);
        AssertJUnit.assertTrue("yielding with an empty pool passes", person.mayAutoPass());

        final Card src = addCardToZone("Plains", me, ZoneType.Battlefield);
        me.getManaPool().addMana(new Mana((byte) ManaAtom.WHITE, src, null, me));
        AssertJUnit.assertTrue(person.stopsInThisStep());
        AssertJUnit.assertFalse("a yield passed priority with mana floating", person.mayAutoPass());

        me.getManaPool().clearPool(false);
        AssertJUnit.assertFalse(person.stopsInThisStep());
        AssertJUnit.assertTrue("passing did not resume once the pool was empty", person.mayAutoPass());
    }

    @Test
    public void holdPriorityStopsLikeFloatingMana() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        person.getYieldController().setAutoPassUntilEndOfTurn(true);
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "true");
        AssertJUnit.assertFalse("a yield passed priority with Hold priority on", person.mayAutoPass());
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "false");
        AssertJUnit.assertTrue(person.mayAutoPass());
    }

    /** Yield all ends with the turn even when a stop (Hold priority, floating mana) was in force at cleanup (Brett, 2026-12-16). */
    @Test
    public void yieldAllEndsWithTheTurnDespiteAStop() {
        final Game game = initAndCreateGame();
        final Player me = game.getPlayers().get(1);
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        person.getYieldController().setPref(forge.localinstance.properties.ForgePreferences.FPref.YIELD_HOLD_PRIORITY, "true");
        person.getYieldController().setAutoPassUntilEndOfTurn(true);
        person.autoPassCancel();
        AssertJUnit.assertFalse("Yield all stayed on into the next turn", person.getYieldController().autoPassUntilEndOfTurn());
    }
}
