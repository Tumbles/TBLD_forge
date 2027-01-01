package forge.tbld;

import forge.ai.MyrPilotAi;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** Brett, 2027-01-01: the Sacrifice List of a Galvanizer Combo decklist. */
public class TbldSacrificeListTest extends TbldCardTest {

    private List<Card> order(final int amount) {
        final CardCollection all = new CardCollection(me.getCardsIn(forge.game.zone.ZoneType.Battlefield));
        return MyrPilotAi.orderSacrifices(me, all, amount, null);
    }

    @Test
    public void onlyAnArtifactLandGoesBeforeALoneServitor() {
        newGame();
        final Card servitor = creature("Myr Servitor", me);
        final Card island = lands("Island", 1, me).get(0);
        creature("Iron Myr", me);
        final Card cache = lands("Desert Cache", 1, me).get(0);
        final List<Card> all = order(4);
        AssertJUnit.assertEquals("with a mana Myr the artifact land goes first", cache, all.get(0));
        AssertJUnit.assertTrue("another land goes after the Servitor", all.indexOf(servitor) < all.indexOf(island));
    }

    @Test
    public void oneOfTwoServitorsStays() {
        newGame();
        creature("Myr Servitor", me);
        creature("Myr Servitor", me);
        final Card sire = creature("Myr Sire", me);
        final List<Card> two = order(2);
        AssertJUnit.assertEquals("Myr Servitor", two.get(0).getName());
        AssertJUnit.assertEquals(sire, two.get(1));
    }

    /** Thirteen Myr cards make a Myr Tribal decklist, with or without the Galvanizer Combo. */
    @Test
    public void thirteenMyrCardsMakeAMyrTribalDecklist() {
        newGame();
        final forge.deck.Deck deck = new forge.deck.Deck("test");
        deck.getMain().add(forge.model.FModel.getMagicDb().getCommonCards().getCard("Iron Myr"), 12);
        AssertJUnit.assertFalse(MyrPilotAi.isMyrTribalDeck(deck));
        deck.getMain().add(forge.model.FModel.getMagicDb().getCommonCards().getCard("Iron Myr"), 1);
        AssertJUnit.assertTrue(MyrPilotAi.isMyrTribalDeck(deck));
        AssertJUnit.assertFalse(MyrPilotAi.isGalvanizerComboDeck(deck));
    }
}
