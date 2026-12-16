package forge.tbld;

import java.util.List;

import forge.ai.ComputerUtil;
import forge.ai.MyrComboAi;
import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * TumbleBot's Myr combo rules (Brett, 2026-12-16): the card choices, and the Myr Galvanizer loop played by the AI's
 * own main-phase choice until the opponent's life plus their creatures plus seven Myr are in play, thirty mana floats and the Myr are untapped again.
 */
public class TbldMyrComboAiTest extends TbldCardTest {

    @Test
    public void tumbleBotPilotsTheMyrCombo() {
        newGame();
        // no mana Myr: one to the hand, but not over a mana value 5+ card onto the battlefield
        final Card silver = addCardToZone("Silver Myr", me, ZoneType.Library);
        final Card emrakul = addCardToZone("Emrakul Unfathomable Will", me, ZoneType.Library);
        final Card galvanizer = addCardToZone("Myr Galvanizer", me, ZoneType.Library);
        AssertJUnit.assertEquals(silver, MyrComboAi.pick(me, List.of(silver, emrakul, galvanizer), ZoneType.Hand));
        AssertJUnit.assertNull(MyrComboAi.pick(me, List.of(silver, emrakul, galvanizer), ZoneType.Battlefield));
        // with a mana Myr in hand and no Galvanizer: a Galvanizer
        final Card inHand = hand("Palladium Myr", me);
        AssertJUnit.assertEquals(galvanizer, MyrComboAi.pick(me, List.of(silver, emrakul, galvanizer), ZoneType.Hand));
        me.getZone(ZoneType.Hand).remove(inHand);

        // the loop: two Galvanizers, Palladium Myr, Silver Myr and a Propagator, no lands
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Palladium Myr", me);
        creature("Silver Myr", me);
        creature("Myr Propagator", me);
        AssertJUnit.assertTrue(MyrComboAi.infiniteReady(me));
        for (int i = 0; i < 3000; i++) {
            final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
            if (chosen == null || chosen.isEmpty()) {
                break;
            }
            for (final SpellAbility sa : chosen) {
                ComputerUtil.handlePlayingSpellAbility(me, sa, null);
            }
            resolve();
        }
        int myr = 0;
        for (final Card c : me.getCardsIn(ZoneType.Battlefield)) {
            if (MyrComboAi.isMyr(c)) {
                myr++;
                if (!MyrComboAi.GALVANIZER.equals(c.getName())) {
                    AssertJUnit.assertFalse("a Myr was left tapped: " + c, c.isTapped());
                }
            }
        }
        // the opponent's 20 life, no creatures, plus seven
        AssertJUnit.assertEquals("Myr in play", opp.getLife() + opp.getCreaturesInPlay().size() + 7, myr);
        AssertJUnit.assertTrue("mana floating: " + me.getManaPool().totalMana(), me.getManaPool().totalMana() >= 30);
    }
}
