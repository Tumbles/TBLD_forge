package forge.ai;

import forge.game.Game;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** CR 508.8: when no creature attacks, nobody gets priority in the declare attackers step and the rest of combat is skipped. */
public class NoAttackersCombatTest extends AITest {

    @Test
    public void noAttackersMeansNoPriorityAndNoEndOfCombat() {
        final Game game = initAndCreateGame();
        final Player p = game.getPlayers().get(1);
        for (int i = 0; i < 10; i++) {
            addCardToZone("Mountain", p, ZoneType.Library);
            addCardToZone("Plains", game.getPlayers().get(0), ZoneType.Library);
        }
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, p);
        game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_DECLARE_ATTACKERS);
        AssertJUnit.assertEquals(PhaseType.COMBAT_DECLARE_ATTACKERS, game.getPhaseHandler().getPhase());
        AssertJUnit.assertFalse("no priority when nobody attacked", game.getPhaseHandler().isPriorityPending());

        game.getPhaseHandler().devAdvanceToPhase(PhaseType.COMBAT_END);
        AssertJUnit.assertFalse("no priority in end of combat either", game.getPhaseHandler().isPriorityPending());
    }
}
