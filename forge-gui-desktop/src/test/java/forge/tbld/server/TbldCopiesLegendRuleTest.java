package forge.tbld.server;

import forge.game.card.Card;
import forge.game.zone.ZoneType;
import forge.tbld.TbldCardTest;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * In TBLD a permanent that is a copy doesn't interact with the legend rule (Brett, 2026-11-28), and token copies are marked as
 * copies like any other (the client's clone chip).
 */
public class TbldCopiesLegendRuleTest extends TbldCardTest {

    private long lazavs() {
        return me.getCardsIn(ZoneType.Battlefield).stream().filter(c -> c.getName().equals("Lazav Wearer of Faces")).count();
    }

    @Test
    public void aTokenCopyOfALegendaryCreatureLivesAlongsideIt() {
        newGame();
        game.getRules().setTbldCopiesIgnoreLegendRule(true);
        lands("Island", 3, me);
        final Card lazav = creature("Lazav Wearer of Faces", me);
        cast(hand("Quasiduplicate", me), lazav);
        AssertJUnit.assertEquals("the copy wasn't made", 1, tokens(me).size());
        AssertJUnit.assertEquals("the legend rule took one of them", 2, lazavs());
        AssertJUnit.assertEquals("the token isn't marked as a copy", "Lazav Wearer of Faces", BrowserSeat.copiedName(tokens(me).get(0)));
        AssertJUnit.assertNull("the original is marked as a copy", BrowserSeat.copiedName(current(lazav)));
    }

    @Test
    public void withoutTheTbldRuleTheLegendRuleTakesOne() {
        newGame();
        lands("Island", 3, me);
        final Card lazav = creature("Lazav Wearer of Faces", me);
        cast(hand("Quasiduplicate", me), lazav);
        AssertJUnit.assertEquals("the legend rule didn't apply", 1, lazavs());
    }

    @Test
    public void twoLegendaryPermanentsThatAreNotCopiesStillTriggerIt() {
        newGame();
        game.getRules().setTbldCopiesIgnoreLegendRule(true);
        creature("Lazav Wearer of Faces", me);
        creature("Lazav Wearer of Faces", me);
        resolve();
        AssertJUnit.assertEquals("the legend rule didn't apply", 1, lazavs());
    }
}
