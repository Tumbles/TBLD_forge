package forge.tbld;

import forge.game.phase.PhaseType;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** Brett, 2027-01-01: TumbleBot casts Glowing Sunrise with high priority while nobody has one in play. */
public class TbldSunrisePriorityTest extends TbldCardTest {

    private String firstPlay(final boolean opponentHasOne) {
        newGame();
        lands("Mountain", 3, me);
        if (opponentHasOne) {
            enter("Glowing Sunrise", opp);
        }
        hand("Iron Myr", me);
        hand("Glowing Sunrise", me);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, me);
        game.getAction().checkStateEffects(true);
        final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
        return chosen == null || chosen.isEmpty() ? "" : chosen.get(0).getHostCard().getName();
    }

    @Test
    public void castFirstUnlessOneIsInPlay() {
        AssertJUnit.assertEquals("Glowing Sunrise", firstPlay(false));
        AssertJUnit.assertFalse("Glowing Sunrise".equals(firstPlay(true)));
    }
}
