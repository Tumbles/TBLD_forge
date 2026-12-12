package forge.tbld;

import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Brett, 2026-12-12: the log said Bazaar of Urshad sacrificed itself and made Treasures when the discards weren't all lands. */
public class TbldBazaarLogTest extends TbldCardTest {

    @Test
    public void logStatesTheTreasureClauseAsAConditionAndNotAsAnEvent() {
        newGame();
        final Card bazaar = enter("Bazaar of Urshad", me);
        final SpellAbility sa = ability(bazaar, "Draw two cards");
        sa.setActivatingPlayer(me);
        final String text = sa.getStackDescription();
        AssertJUnit.assertTrue(text, text.contains("If " + me.getName() + " discarded three land cards"));
        AssertJUnit.assertFalse(text, text.contains(". You sacrifice"));
    }

    @Test
    public void nonLandDiscardsKeepTheBazaarAndMakeNoTreasures() {
        newGame();
        final Card bazaar = enter("Bazaar of Urshad", me);
        hand("Ornithopter", me);
        hand("Ornithopter", me);
        hand("Ornithopter", me);
        library(me, "Ornithopter", "Ornithopter");
        activate(bazaar, "Draw two cards");
        resolve();
        AssertJUnit.assertTrue(in(bazaar, forge.game.zone.ZoneType.Battlefield));
        AssertJUnit.assertTrue(tokens(me).isEmpty());
    }
}
