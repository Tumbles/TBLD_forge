package forge.tbld;

import forge.ai.AvailableActions;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Brett, 2026-12-16: untapped Dewy Bramble and Rosy Oldwood with Graceful Changeling ({1}{G}) in hand counted as nothing to do,
 *  so auto-pass skipped his main phase: the AI's mana planner tried Bramble's {2},{T} filter first. */
public class TbldMainPhasePriorityTest extends TbldCardTest {
    @Test
    public void aLandWithAFilterAbilityStillPaysForASpellOnItsOwnMana() {
        newGame();
        addCardToZone("Rosy Oldwood", me, ZoneType.Battlefield);
        addCardToZone("Dewy Bramble", me, ZoneType.Battlefield);
        hand("Graceful Changeling", me);
        AssertJUnit.assertTrue(AvailableActions.compute(me, 5000));
    }
}
