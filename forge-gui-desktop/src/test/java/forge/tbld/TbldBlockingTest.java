package forge.tbld;

import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatUtil;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/**
 * A player with no legal block isn't asked to declare blockers (Brett, 2026-11-28, after a single creature with menace
 * attacked into a single possible blocker): the engine only asks a defender who can block.
 */
public class TbldBlockingTest extends TbldCardTest {

    private Card menaceAttacker() {
        final Card attacker = creature("Woolly Thoctar", me);
        attacker.addChangedCardKeywords(List.of("Menace"), List.of(), false, game.getNextTimestamp(), null);
        return attacker;
    }

    @Test
    public void aSingleCreatureCantBlockAMenaceAttacker() {
        newGame();
        final Card attacker = menaceAttacker();
        creature("Woolly Thoctar", opp);
        final Combat combat = new Combat(me);
        combat.addAttacker(attacker, opp);
        AssertJUnit.assertFalse("a lone creature was asked to block a creature with menace", CombatUtil.canBlock(opp, combat));
    }

    @Test
    public void twoCreaturesCanBlockAMenaceAttacker() {
        newGame();
        final Card attacker = menaceAttacker();
        creature("Woolly Thoctar", opp);
        creature("Woolly Thoctar", opp);
        final Combat combat = new Combat(me);
        combat.addAttacker(attacker, opp);
        AssertJUnit.assertTrue("two creatures can block a creature with menace", CombatUtil.canBlock(opp, combat));
    }

    @Test
    public void aSingleCreatureCanBlockAnAttackerWithoutMenace() {
        newGame();
        final Card attacker = creature("Woolly Thoctar", me);
        creature("Woolly Thoctar", opp);
        final Combat combat = new Combat(me);
        combat.addAttacker(attacker, opp);
        AssertJUnit.assertTrue("a creature can block an ordinary attacker", CombatUtil.canBlock(opp, combat));
    }

    @Test
    public void aSingleCreatureCanBlockTheOtherAttackerWhenOneHasMenace() {
        newGame();
        final Card menace = menaceAttacker();
        final Card plain = creature("Woolly Thoctar", me);
        creature("Woolly Thoctar", opp);
        final Combat combat = new Combat(me);
        combat.addAttacker(menace, opp);
        combat.addAttacker(plain, opp);
        AssertJUnit.assertTrue("the plain attacker can still be blocked", CombatUtil.canBlock(opp, combat));
    }
}
