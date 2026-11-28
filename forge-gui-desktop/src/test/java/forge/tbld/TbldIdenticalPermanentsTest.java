package forge.tbld;

import forge.game.card.Card;
import forge.tbld.server.BrowserSeat;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/**
 * The web client stacks identical permanents and splits a stack when its copies differ; it relies on the
 * snapshot's `fx` for what a card has been given. The fingerprint is the same for identical copies and
 * differs once one of them has gained a keyword.
 */
public class TbldIdenticalPermanentsTest extends TbldCardTest {

    @Test
    public void fingerprintIsEqualForIdenticalCopiesAndDiffersOnceOneGainsAKeyword() {
        newGame();
        final Card a = creature("Woolly Thoctar", me);
        final Card b = creature("Woolly Thoctar", me);
        final String before = BrowserSeat.effectsKey(a.getView());
        AssertJUnit.assertEquals("identical copies have different fingerprints", before, BrowserSeat.effectsKey(b.getView()));

        b.addChangedCardKeywords(List.of("Flying"), List.of(), false, game.getNextTimestamp(), null);
        AssertJUnit.assertEquals("an unchanged copy's fingerprint changed", before, BrowserSeat.effectsKey(a.getView()));
        AssertJUnit.assertTrue("gaining flying did not change the fingerprint",
                !before.equals(BrowserSeat.effectsKey(b.getView())));
    }

    /** Keywords an effect gives a creature (Lord of the Accursed's menace) are listed for the client; printed ones are not. */
    @Test
    public void keywordsGivenByAnEffectAreListedAndPrintedOnesAreNot() {
        newGame();
        final Card vanilla = creature("Woolly Thoctar", me);
        final Card flyer = creature("Ornithopter", me);
        AssertJUnit.assertEquals("a vanilla creature has nothing given", "[]", BrowserSeat.grantedKeywords(vanilla.getView()).toString());
        AssertJUnit.assertEquals("a printed keyword was listed as given", "[]", BrowserSeat.grantedKeywords(flyer.getView()).toString());

        vanilla.addChangedCardKeywords(List.of("Menace"), List.of(), false, game.getNextTimestamp(), null);
        flyer.addChangedCardKeywords(List.of("Menace"), List.of(), false, game.getNextTimestamp(), null);
        AssertJUnit.assertEquals("[\"Menace\"]", BrowserSeat.grantedKeywords(vanilla.getView()).toString());
        AssertJUnit.assertEquals("only the given keyword is listed, not the printed one", "[\"Menace\"]", BrowserSeat.grantedKeywords(flyer.getView()).toString());
    }

    /** Augury Raven prints "Foretell U"; its keyword is "Foretell {U}". That is not a keyword an effect gave it (Brett, 2026-11-28). */
    @Test
    public void aPrintedKeywordWithACostIsNotListedAsGiven() {
        newGame();
        final Card raven = creature("Augury Raven", me);
        AssertJUnit.assertEquals("a keyword with a cost was listed as given", "[]", BrowserSeat.grantedKeywords(raven.getView()).toString());
        raven.addChangedCardKeywords(List.of("Menace"), List.of(), false, game.getNextTimestamp(), null);
        AssertJUnit.assertEquals("[\"Menace\"]", BrowserSeat.grantedKeywords(raven.getView()).toString());
    }
}
