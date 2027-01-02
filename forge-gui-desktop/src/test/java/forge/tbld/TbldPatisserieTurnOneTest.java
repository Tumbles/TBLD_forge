package forge.tbld;

import forge.ai.AiController;
import forge.ai.MyrPilotAi;
import forge.ai.PlayerControllerAi;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.lang.reflect.Method;
import java.util.List;

/** Brett, 2027-01-02: a Myr Tribal decklist counts Extravagant Patisserie as a tapped land when choosing its turn 1 land. */
public class TbldPatisserieTurnOneTest extends TbldCardTest {

    @Test
    public void patisserieRanksWithTappedLandsOnTurnOne() throws Exception {
        newGame();
        MyrPilotAi.forceMyrTribalDecklist(me, true);
        final Card patisserie = hand("Extravagant Patisserie", me);
        final Card generator = hand("Aetheric Generator", me);
        final Method first = AiController.class.getDeclaredMethod("tappedLandsFirstOnTurnOne", CardCollection.class);
        first.setAccessible(true);
        final Object kept = first.invoke(((PlayerControllerAi) me.getController()).getAi(), new CardCollection(List.of(patisserie, generator)));
        AssertJUnit.assertEquals(new CardCollection(List.of(patisserie, generator)), kept);
    }
}
