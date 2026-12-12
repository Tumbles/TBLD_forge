package forge.tbld;

import forge.game.GameLogClean;
import forge.game.card.Card;
import forge.game.zone.ZoneType;
import java.util.List;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** The game log reads for people: no engine tails or card ids, and the choices made while an ability resolves are in it (Brett, 2026-12-12). */
public class TbldGameLogTest extends TbldCardTest {

    private List<String> lines() {
        return GameLogClean.humanLines(game.getGameLog().getAllEntries(), 0);
    }

    private static String joined(final List<String> lines) {
        return String.join("\n", lines);
    }

    @Test
    public void rosyOldwoodLogsTheChoicesAndNothingFromTheEngine() {
        newGame();
        enter("Rosy Oldwood", me);
        final String log = joined(lines());
        AssertJUnit.assertFalse("engine tail in the log:\n" + log, log.contains("Zone Changer") || log.contains("Targeting:") || log.contains("[Phase"));
        AssertJUnit.assertFalse("a card id in the log:\n" + log, log.matches("(?s).*\\(\\d+\\).*"));
        AssertJUnit.assertTrue("the opponent's answer is missing:\n" + log, log.contains(opp + " chose y") || log.contains(opp + " chose no"));
        AssertJUnit.assertFalse("a bare battlefield:\n" + log, log.contains("battlefield"));
    }

    @Test
    public void cardsLeavingTheHandAreNamedAndDrawsAreNot() {
        newGame();
        final Card exiled = addCardToZone("Forest", opp, ZoneType.Hand);
        game.getAction().exile(exiled, null, null);
        final Card discarded = addCardToZone("Island", opp, ZoneType.Hand);
        game.getAction().moveToGraveyard(discarded, null);
        opp.drawCards(1);
        final String log = joined(lines());
        AssertJUnit.assertTrue(log, log.contains(opp + " exiled Forest from their hand."));
        AssertJUnit.assertTrue(log, log.contains(opp + " discarded Island."));
        AssertJUnit.assertFalse("a draw named its card:\n" + log, log.contains("Woolly Thoctar"));
    }

    @Test
    public void aSearchedLandPutIntoPlayIsNamed() {
        newGame();
        final Card forest = addCardToZone("Forest", me, ZoneType.Library);
        game.getAction().moveToPlay(forest, null, null);
        final String log = joined(lines());
        AssertJUnit.assertTrue(log, log.contains("Forest was put into play from " + me + "'s library."));
    }

    @Test
    public void counterCodesReadAsPeopleWriteThem() {
        AssertJUnit.assertEquals("Put a +1/+1 counter and a -1/-1 counter", GameLogClean.clean("Put a P1P1 counter and a M1M1 counter"));
    }

    @Test
    public void headingsOfEmptyStepsAreLeftOut() {
        final String log = GameLogClean.clean("Quiet Space (41) was put into the battlefield (Targeting: [[Forge AI]]) [Zone Changer: Rosy Oldwood (43)]");
        AssertJUnit.assertEquals("Quiet Space was put into play", log);
    }
}
