package forge.tbld;

import java.util.Set;

import forge.ai.AvailableActions;
import forge.game.card.CardView;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Brett, 2026-12-27: with a big hand during the Myr combo every click took seconds. Before each priority prompt the server works
 * out which cards can be used now, and it worked out the player's mana sources again for every card in hand: with 45 cards in
 * hand and 30 Myr out that took about 1.5 seconds on Brett's PC. The sources are now worked out once for all the cards.
 */
public class TbldBigHandSpeedTest extends TbldCardTest {

    @Test
    public void usableCardsInABigHandAreFoundQuickly() {
        newGame();
        final String[] hand = {"Copper Myr", "Silver Myr", "Palladium Myr", "Myr Galvanizer", "Overclock", "Bestial Uprising",
            "Back to Roots", "Myr Dabblers", "Clockwork Portal"};
        for (int i = 0; i < 45; i++) {
            hand(hand[i % hand.length], me);
        }
        for (int i = 0; i < 4; i++) {
            enter("Forest", me);
            enter("Island", me);
        }
        final String[] myr = {"Silver Myr", "Palladium Myr", "Copper Myr", "Myr Galvanizer"};
        for (int i = 0; i < 30; i++) {
            creature(myr[i % myr.length], me).setSickness(false);
        }
        resolve();
        long best = Long.MAX_VALUE;
        Set<CardView> usable = null;
        for (int i = 0; i < 3; i++) {
            final long t = System.nanoTime();
            usable = AvailableActions.collectActionable(me, 60000);
            best = Math.min(best, (System.nanoTime() - t) / 1000000);
        }
        // every card in hand can be cast (or played) with eight lands and thirty Myr, and the Galvanizers' abilities can be used
        AssertJUnit.assertTrue("usable: " + usable.size(), usable.size() >= 45);
        AssertJUnit.assertTrue("finding the usable cards took " + best + " ms", best < 700);
    }
}
