package forge.tbld;

import forge.ai.ComputerUtil;
import forge.ai.MyrPilotAi;
import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;

/** Brett, 2026-12-31: with nothing left to do, TumbleBot tapped a Silver Myr and untapped it with a Galvanizer for ever. */
public class TbldLastUntapEndsTest extends TbldCardTest {

    @Test
    public void theLastUntapBeforeCombatEnds() {
        newGame();
        MyrPilotAi.forceMyrDecklist(me, true);
        creature("Myr Galvanizer", me);
        creature("Myr Galvanizer", me);
        creature("Myr Dabblers", me);
        final Card silver = creature("Silver Myr", me);
        creature("Silver Myr", me);
        me.setCounters(CounterEnumType.ENERGY, 13);
        game.getPhaseHandler().addExtraTurn(me); // fifteen floating mana are enough with an extra turn banked
        for (int i = 0; i < 16; i++) {
            me.getManaPool().addMana(new forge.game.mana.Mana((byte) forge.card.mana.ManaAtom.BLUE, silver, null, me));
        }
        boolean passed = false;
        final StringBuilder done = new StringBuilder();
        for (int i = 0; i < 60 && !passed; i++) {
            final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
            passed = chosen == null || chosen.isEmpty();
            if (!passed) {
                for (final SpellAbility sa : chosen) {
                    done.append(sa.getHostCard()).append(", ");
                    ComputerUtil.handlePlayingSpellAbility(me, sa, null);
                }
                resolve();
            }
        }
        MyrPilotAi.forceMyrDecklist(me, false);
        AssertJUnit.assertTrue("still going: " + done, passed);
    }
}
