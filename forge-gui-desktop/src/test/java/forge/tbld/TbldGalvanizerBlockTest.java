package forge.tbld;

import forge.ai.AiBlockController;
import forge.ai.MyrPilotAi;
import forge.game.card.Card;
import forge.game.combat.Combat;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Brett, 2026-12-21: a Galvanizer Combo decklist does not block with a Myr Galvanizer that would die, unless that avoids lethal or it has three. */
public class TbldGalvanizerBlockTest extends TbldCardTest {

    private boolean galvanizerBlocks(final boolean galvanizerComboDecklist, final int galvanizers, final int life) {
        newGame();
        me.setLife(life, null);
        MyrPilotAi.forceGalvanizerComboDecklist(me, galvanizerComboDecklist);
        Card blocker = null;
        for (int i = 0; i < galvanizers; i++) {
            blocker = creature("Myr Galvanizer", me);
            blocker.setSickness(false);
        }
        final Card attacker = creature("Myr Galvanizer", opp);
        attacker.setSickness(false);
        final forge.game.player.PlayerController testController = me.getController();
        me.dangerouslySetController(new forge.ai.PlayerControllerAi(game, me, me.getLobbyPlayer()));
        final Combat combat = new Combat(opp);
        game.getPhaseHandler().devModeSet(forge.game.phase.PhaseType.COMBAT_DECLARE_BLOCKERS, opp);
        combat.addAttacker(attacker, (forge.game.GameEntity) me);
        game.getPhaseHandler().setCombat(combat);
        new AiBlockController(me, false).assignBlockersForCombat(combat);
        final boolean blocked = !combat.getBlockers(attacker).isEmpty();
        me.dangerouslySetController(testController);
        MyrPilotAi.forceGalvanizerComboDecklist(me, false);
        return blocked;
    }

    @Test
    public void aGalvanizerThatWouldDieStaysOutOfTheBlock() {
        AssertJUnit.assertFalse("a Galvanizer Combo decklist keeps its Galvanizer out", galvanizerBlocks(true, 1, 20));
        AssertJUnit.assertTrue("control: no Galvanizer Combo decklist, life 2", galvanizerBlocks(false, 1, 2));
        AssertJUnit.assertTrue("unless the block avoids lethal damage", galvanizerBlocks(true, 1, 2));
    }
}
