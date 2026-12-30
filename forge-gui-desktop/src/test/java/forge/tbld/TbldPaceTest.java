package forge.tbld;

import java.util.ArrayList;
import java.util.List;

import forge.ai.MyrComboAi;
import forge.ai.PlayerControllerAi;
import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Brett, 2026-12-29: TumbleBot's plays are paced, except in its own main phase while it qualifies for the Myr Galvanizer combo. */
public class TbldPaceTest extends TbldCardTest {

    @Test
    public void playsArePacedExceptInTheGalvanizerCombo() {
        newGame();
        final List<Integer> pauses = new ArrayList<>();
        game.onPauseBeforeAiPlay(pauses::add);
        creature("Myr Galvanizer", me);
        creature("Palladium Myr", me);
        creature("Silver Myr", me);
        creature("Myr Propagator", me);
        me.dangerouslySetController(new PlayerControllerAi(game, me, me.getLobbyPlayer()));

        AssertJUnit.assertFalse(MyrComboAi.galvanizerPairReady(me));
        me.getController().chooseSpellAbilityToPlay();
        me.getController().chooseSpellAbilityToPlay(); // a play, or a second pass: both are paced
        AssertJUnit.assertFalse("one Galvanizer: paced", pauses.isEmpty());

        pauses.clear();
        final Card second = creature("Myr Galvanizer", me);
        AssertJUnit.assertTrue(MyrComboAi.galvanizerPairReady(me));
        final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
        AssertJUnit.assertTrue("the loop has begun", chosen != null && !chosen.isEmpty());
        AssertJUnit.assertTrue("two Galvanizers (" + second + "): no pause", pauses.isEmpty());
    }
}
