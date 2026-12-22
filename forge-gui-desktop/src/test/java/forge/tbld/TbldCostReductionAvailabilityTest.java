package forge.tbld;

import forge.ai.AvailableActions;
import forge.game.card.Card;
import forge.game.card.CardView;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.Set;

/**
 * A spell that is affordable only with a cost reduction that depends on its targets (Battlefield Thaumaturge: "Spells you cast
 * cost 1 less for each creature they target") counts as a play: it is highlighted, and auto-pass doesn't pass over it
 * (Brett, 2026-11-28). Without the reduction, the same lands can't pay for it.
 */
public class TbldCostReductionAvailabilityTest extends TbldCardTest {

    @Test
    public void aSpellAffordableWithATargetDependentReductionIsAPlay() {
        newGame();
        creature("Battlefield Thaumaturge", me);
        lands("Mountain", 2, me);
        final Card arcbond = hand("Arcbond", me); // {2}{R}, targets a creature
        final Set<CardView> plays = AvailableActions.collectActionable(me, 10000);
        AssertJUnit.assertTrue("Arcbond costs {1}{R} with the Thaumaturge when it targets a creature, but wasn't counted as a play",
                plays.contains(arcbond.getView()));
    }

    /** Brett, 2026-12-22: Submerged Tower pays a foretell's {2} by being sacrificed, so auto-pass mustn't pass. */
    @Test
    public void foretellPaidBySacrificingSubmergedTowerIsAPlay() {
        newGame();
        lands("Submerged Tower", 1, me);
        final Card uprising = hand("Bestial Uprising", me);
        AssertJUnit.assertTrue("foretelling Bestial Uprising wasn't counted as a play",
                AvailableActions.collectActionable(me, 10000).contains(uprising.getView()));
    }

    @Test
    public void withoutTheReductionTheSameLandsCantPayForIt() {
        newGame();
        creature("Woolly Thoctar", me);
        lands("Mountain", 2, me);
        final Card arcbond = hand("Arcbond", me);
        final Set<CardView> plays = AvailableActions.collectActionable(me, 10000);
        AssertJUnit.assertFalse("two Mountains can't pay {2}{R}", plays.contains(arcbond.getView()));
    }
}
