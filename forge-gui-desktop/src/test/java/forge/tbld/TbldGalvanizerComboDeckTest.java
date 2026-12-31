package forge.tbld;

import forge.ai.MyrPilotAi;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.model.FModel;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Brett, 2026-12-31: a Galvanizer Combo decklist needs four Myr Galvanizers or an Isochron Scepter. */
public class TbldGalvanizerComboDeckTest extends TbldCardTest {

    private static boolean counts(final int galvanizers, final int scepters) {
        final Deck deck = new Deck("test");
        deck.getMain().add(FModel.getMagicDb().getCommonCards().getCard("Iron Myr"), 10);
        deck.getMain().add(FModel.getMagicDb().getCommonCards().getCard("Myr Galvanizer"), galvanizers);
        if (scepters > 0) {
            deck.getOrCreate(DeckSection.Sideboard).add(FModel.getMagicDb().getCommonCards().getCard("Isochron Scepter"), scepters);
        }
        return MyrPilotAi.isGalvanizerComboDeck(deck);
    }

    @Test
    public void needsFourGalvanizersOrAScepter() {
        newGame();
        AssertJUnit.assertFalse(counts(3, 0));
        AssertJUnit.assertTrue(counts(4, 0));
        AssertJUnit.assertTrue(counts(2, 1));
        AssertJUnit.assertFalse(counts(1, 1));
    }
}
