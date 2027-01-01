package forge.tbld;

import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** Brett, 2026-12-31: with an extra turn or a later combat banked, TumbleBot does not stay home against a counterattack. */
public class TbldBankedAttackTest extends TbldCardTest {

    private int attackers(final boolean extraTurn, final boolean laterCombat) {
        newGame();
        creature("Iron Myr", me);
        creature("Iron Myr", me);
        for (int i = 0; i < 4; i++) {
            final Card c = creature("Woolly Thoctar", opp);
            c.setTapped(true); // it cannot block now and attacks next turn
        }
        me.setLife(6, null);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, me);
        if (extraTurn) {
            game.getPhaseHandler().addExtraTurn(me);
        }
        if (laterCombat) {
            game.getPhaseHandler().addExtraPhase(PhaseType.COMBAT_END, List.of(PhaseType.COMBAT_BEGIN,
                    PhaseType.COMBAT_DECLARE_ATTACKERS, PhaseType.COMBAT_DECLARE_BLOCKERS,
                    PhaseType.COMBAT_FIRST_STRIKE_DAMAGE, PhaseType.COMBAT_DAMAGE, PhaseType.COMBAT_END), PhaseType.MAIN2);
        }
        final Combat combat = new Combat(me);
        new forge.ai.PlayerControllerAi(game, me, me.getOriginalLobbyPlayer()).declareAttackers(me, combat);
        return combat.getAttackers().size();
    }

    @Test
    public void attacksWithEverything() {
        AssertJUnit.assertEquals("control", 0, attackers(false, false));
        AssertJUnit.assertEquals("extra turn banked", 2, attackers(true, false));
        AssertJUnit.assertEquals("combat banked", 2, attackers(false, true));
    }
}
