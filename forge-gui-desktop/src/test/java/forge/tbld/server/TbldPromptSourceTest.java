package forge.tbld.server;

import com.google.gson.JsonObject;
import forge.game.card.Card;
import forge.player.PlayerControllerHuman;
import forge.tbld.TbldCardTest;
import java.util.List;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * A question about a choice says which card and ability it comes from, and what the choice is for (Brett, 2026-11-28: Lazav's
 * Clue trigger asked "Choose a card" among three creatures, with a "Cancel" button).
 */
public class TbldPromptSourceTest extends TbldCardTest {

    /** Lazav's Clue trigger: the choice of a creature card exiled with him says what it is for, and declining says "Don't copy". */
    @Test
    public void lazavsCloneChoiceNamesItsCardAndWhatItIsFor() {
        newGame();
        final Card lazav = creature("Lazav Wearer of Faces", me);
        final Card victim = grave("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim);
        attack(me, null, lazav);
        final Card clue = tokens(me).get(0);
        lands("Swamp", 2, me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c instanceof Card card && card.getName().equals("Woolly Thoctar");
        activate(clue, "Scan");

        final Choices c = choices(me);
        AssertJUnit.assertEquals("Choose a creature card for Lazav Wearer of Faces to become a copy of", c.lastChoiceTitle.trim());
        final JsonObject source = c.lastChoiceSource;
        AssertJUnit.assertNotNull("no source: the ability wasn't resolving", source);
        AssertJUnit.assertEquals("Lazav Wearer of Faces", source.get("name").getAsString());
        AssertJUnit.assertEquals("Triggered ability", source.get("kind").getAsString());
        final String text = source.get("text").getAsString();
        AssertJUnit.assertTrue("the ability's text isn't given: " + text, text.contains("become a copy of a creature card exiled by"));
        AssertJUnit.assertFalse("the trigger's context is left on: " + text, text.contains("["));
        AssertJUnit.assertEquals("Don't copy", PlayerControllerHuman.declineLabel(c.lastChoiceAsker));
    }

    /** While Lazav is a copy of a creature he is marked as a copy of it (the client shows a clone chip); when it ends he isn't (Brett, 2026-11-28). */
    @Test
    public void aPermanentThatCopiesACreatureIsMarkedAsACopyOfIt() {
        newGame();
        final Card lazav = creature("Lazav Wearer of Faces", me);
        AssertJUnit.assertNull("a plain permanent is marked a copy", BrowserSeat.copiedName(lazav));
        final Card victim = grave("Woolly Thoctar", opp);
        choices(me).targets = List.of(victim);
        attack(me, null, lazav);
        final Card clue = tokens(me).get(0);
        lands("Swamp", 2, me);
        choices(me).confirm = true;
        choices(me).prefer = c -> c instanceof Card card && card.getName().equals("Woolly Thoctar");
        activate(clue, "Scan");
        AssertJUnit.assertEquals("Woolly Thoctar", current(lazav).getName());
        AssertJUnit.assertEquals("Woolly Thoctar", BrowserSeat.copiedName(current(lazav)));
        playUntil(opp, forge.game.phase.PhaseType.MAIN1);
        AssertJUnit.assertEquals("Lazav Wearer of Faces", current(lazav).getName());
        AssertJUnit.assertNull("still marked a copy after the effect ended", BrowserSeat.copiedName(current(lazav)));
    }

    /** With nothing resolving there is no source to name. */
    @Test
    public void withNothingResolvingThereIsNoSource() {
        newGame();
        AssertJUnit.assertNull(BrowserSeat.promptSource(game.getStack().getResolvingAbility()));
    }
}
