package forge.tbld;

import java.util.List;

import forge.ai.PlayerControllerAi;
import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Brett, 2026-12-28: before a spell that untaps all its lands resolves, the AI taps every land for mana (Bestial Uprising's Wolves). */
public class TbldTapLandsBeforeUntapTest extends TbldCardTest {

    @Test
    public void landsAreTappedBeforeTheWolvesUntapThem() {
        newGame();
        lands("Forest", 8, me);
        final Card uprising = addCardToZone("Bestial Uprising", me, ZoneType.Hand);
        choices(me).modes.add("Wolf");
        put(me, uprising.getFirstSpellAbility(), null);
        AssertJUnit.assertFalse(game.getStack().isEmpty());
        me.dangerouslySetController(new PlayerControllerAi(game, me, me.getLobbyPlayer()));
        // the AI's own priority choice, which used to pass at once with its own spell on the stack
        final List<SpellAbility> chosen = me.getController().chooseSpellAbilityToPlay();
        AssertJUnit.assertTrue("an untapped land is tapped for mana first: " + chosen,
                chosen != null && !chosen.isEmpty() && chosen.get(0).isManaAbility());
    }
}
