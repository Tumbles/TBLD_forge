package forge.tbld;

import forge.ai.ComputerUtil;
import forge.card.MagicColor;
import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Brett, 2027-01-01: TumbleBot pays generic costs with the colour it floats most of, not its scarce one (a Myr loop). */
public class TbldGenericManaTest extends TbldCardTest {

    private void tap(final Card myr) {
        final SpellAbility mana = myr.getManaAbilities().getFirst();
        mana.setActivatingPlayer(me);
        ComputerUtil.handlePlayingSpellAbility(me, mana, null);
    }

    @Test
    public void genericComesOutOfTheBiggestColour() {
        newGame();
        final Card galvanizer = creature("Myr Galvanizer", me);
        tap(creature("Copper Myr", me));
        for (int i = 0; i < 3; i++) {
            tap(creature("Silver Myr", me));
        }
        for (final SpellAbility sa : galvanizer.getSpellAbilities()) {
            if (sa.isActivatedAbility()) {
                sa.setActivatingPlayer(me);
                ComputerUtil.handlePlayingSpellAbility(me, sa, null);
                break;
            }
        }
        AssertJUnit.assertEquals(1, me.getManaPool().getAmountOfColor(MagicColor.GREEN));
        AssertJUnit.assertEquals(2, me.getManaPool().getAmountOfColor(MagicColor.BLUE));
    }
}
