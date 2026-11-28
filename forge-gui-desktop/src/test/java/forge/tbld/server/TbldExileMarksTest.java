package forge.tbld.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import forge.game.card.Card;
import forge.game.zone.ZoneType;
import forge.tbld.TbldCardTest;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * A card in exile that comes back or can still be used is marked, so the client can show it (Brett, 2026-11-28): a rebound card
 * says what will happen to it at the upkeep, a foretold card says it is foretold.
 */
public class TbldExileMarksTest extends TbldCardTest {

    private static boolean has(final JsonArray marks, final String kind, final String labelPart) {
        for (final JsonElement e : marks) {
            if (kind.equals(e.getAsJsonObject().get("kind").getAsString()) && e.getAsJsonObject().get("label").getAsString().contains(labelPart)) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void aReboundCardInExileSaysItIsCastAtTheUpkeep() {
        newGame();
        final Card target = creature("Woolly Thoctar", me);
        lands("Plains", 1, me);
        final Card maneuver = hand("Artful Maneuver", me); // Rebound
        cast(maneuver, target);
        final Card exiled = me.getCardsIn(ZoneType.Exile).getFirst();
        AssertJUnit.assertEquals("Artful Maneuver", exiled.getName());
        final JsonArray marks = ExileMarks.of(exiled);
        AssertJUnit.assertTrue("a rebound card in exile isn't marked: " + marks, has(marks, "delayed", "upkeep"));
    }

    @Test
    public void aForetoldCardIsMarkedAndAPlainExiledCardIsNot() {
        newGame();
        final Card foretold = addCardToZone("Augury Raven", me, ZoneType.Exile);
        foretold.setForetold(true);
        AssertJUnit.assertTrue(has(ExileMarks.of(foretold), "foretold", "foretell cost"));
        final Card plain = addCardToZone("Woolly Thoctar", opp, ZoneType.Exile);
        AssertJUnit.assertEquals("a card that is just gone was marked", 0, ExileMarks.of(plain).size());
    }
}
