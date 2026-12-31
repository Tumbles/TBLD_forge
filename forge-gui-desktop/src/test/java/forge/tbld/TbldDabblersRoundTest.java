package forge.tbld;

import forge.ai.ComputerUtil;
import forge.ai.MyrPilotAi;
import forge.card.MagicColor;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** Brett, 2026-12-31: TumbleBot had a Myr Dabblers tap a sick mana Myr and untapped it with a Galvanizer, over and over. */
public class TbldDabblersRoundTest extends TbldCardTest {

    @Test
    public void theOtherMyrTapForTheColourBeforeTheUntap() {
        newGame();
        MyrPilotAi.forceGalvanizerComboDecklist(me, true);
        for (final String name : new String[] {"Myr Galvanizer", "Myr Galvanizer", "Palladium Myr", "Palladium Myr", "Myr Superion", "Myr Superion"}) {
            creature(name, me).setSickness(false);
        }
        enter("Copper Myr", me).setSickness(true);
        creature("Myr Dabblers", me);
        for (int i = 0; i < 60 && me.getManaPool().getAmountOfColor(MagicColor.GREEN) < 6; i++) {
            final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
            if (chosen == null || chosen.isEmpty()) {
                break;
            }
            for (final SpellAbility sa : chosen) {
                ComputerUtil.handlePlayingSpellAbility(me, sa, null);
            }
            resolve();
        }
        final int green = me.getManaPool().getAmountOfColor(MagicColor.GREEN);
        MyrPilotAi.forceGalvanizerComboDecklist(me, false);
        AssertJUnit.assertTrue("green floating: " + green, green >= 6);
    }
}
