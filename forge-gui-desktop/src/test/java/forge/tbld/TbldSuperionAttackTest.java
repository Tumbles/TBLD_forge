package forge.tbld;

import forge.ai.ComputerUtil;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** Brett, 2026-12-31: Myr Superion attacks with a ready Galvanizer, and the last Galvanizer untap ends any main phase. */
public class TbldSuperionAttackTest extends TbldCardTest {

    private boolean superionAttacks(final boolean galvanizer, final String theirs) {
        newGame();
        final Card superion = creature("Myr Superion", me);
        if (galvanizer) {
            creature("Myr Galvanizer", me);
            lands("Island", 2, me);
        }
        creature(theirs, opp);
        creature(theirs, opp);
        for (int i = 0; i < 3; i++) {
            creature("Woolly Thoctar", opp).setTapped(true); // attacks next turn, so the Superion would stay home
        }
        me.setLife(8, null);
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, me);
        final Combat combat = new Combat(me);
        new forge.ai.PlayerControllerAi(game, me, me.getOriginalLobbyPlayer()).declareAttackers(me, combat);
        return combat.isAttacking(superion);
    }

    @Test
    public void superionAttacksWithAReadyGalvanizer() {
        AssertJUnit.assertTrue("ready Galvanizer, small blockers", superionAttacks(true, "Iron Myr"));
        AssertJUnit.assertFalse("control: no Galvanizer", superionAttacks(false, "Iron Myr"));
    }

    @Test
    public void theLastUntapAlsoEndsTheSecondMainPhase() {
        newGame();
        creature("Myr Galvanizer", me);
        creature("Iron Myr", me);
        creature("Iron Myr", me);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, me);
        boolean passed = false;
        final StringBuilder done = new StringBuilder();
        for (int i = 0; i < 20 && !passed; i++) {
            final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
            passed = chosen == null || chosen.isEmpty();
            if (!passed) {
                for (final SpellAbility sa : chosen) {
                    done.append(sa.getHostCard().getName()).append(", ");
                    ComputerUtil.handlePlayingSpellAbility(me, sa, null);
                }
                resolve();
            }
        }
        AssertJUnit.assertTrue("ends: " + done, passed);
        AssertJUnit.assertTrue("untaps: " + done, done.toString().contains("Myr Galvanizer"));
    }
}
