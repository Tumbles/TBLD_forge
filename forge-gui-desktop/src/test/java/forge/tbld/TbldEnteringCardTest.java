package forge.tbld;

import forge.game.card.Card;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;

/** A card whose "as this enters" choice is pending counts as entering, so the browser can show it in play meanwhile. */
public class TbldEnteringCardTest extends TbldCardTest {

    @Test
    public void landIsEnteringWhileItsChoiceIsAsked() {
        newGame();
        final Card gate = hand("Eldritch Gate", me);
        final List<Card> seen = new ArrayList<>();
        choices(opp).confirm = true;
        choices(opp).onConfirm = () -> seen.addAll(game.getReplacementHandler().getCardsEntering());
        me.playLand(gate, null);
        Assert.assertEquals(seen.size(), 1, "the question was asked while the land was entering");
        Assert.assertEquals(seen.get(0).getName(), "Eldritch Gate");
        Assert.assertTrue(game.getReplacementHandler().getCardsEntering().isEmpty(), "the land entered");
        Assert.assertTrue(me.getCardsIn(forge.game.zone.ZoneType.Battlefield).anyMatch(c -> c.getName().equals("Eldritch Gate")));
    }
}
