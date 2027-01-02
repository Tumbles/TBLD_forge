package forge.tbld.server;

import com.google.gson.JsonObject;
import forge.game.card.Card;
import forge.game.zone.ZoneType;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.tbld.TbldCardTest;
import forge.trackable.TrackableCollection;
import io.netty.channel.embedded.EmbeddedChannel;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** The board the browsers are sent when a game ends is the board as it stood (Brett, 2027-01-02). */
public class TbldFrozenBoardTest extends TbldCardTest {

    /**
     * Holders, attachments and token art are as they were once the game is over, also for the player who lost: a player who
     * has lost drops out of the engine's list of players, and the snapshot couldn't find their cards any more.
     */
    @Test
    public void theBoardIsTheSameOnceTheGameIsOver() {
        newGame();
        final Card elf = creature("Arbor Elf", me);
        final Card gear = enter("Bloodshiv", me);
        gear.attachToEntity(elf, null);
        final Card uploaded = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        uploaded.setUploaded(true);
        addToken("c_a_food_sac", me);
        game.getAction().checkStateEffects(true);

        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        gui.openView(new TrackableCollection<>(me.getView()));

        final JsonObject before = seat.state();
        AssertJUnit.assertTrue("no attachment in the snapshot, so this test says nothing", before.toString().contains("attachedTo"));
        AssertJUnit.assertTrue("no holder in the snapshot, so this test says nothing", before.toString().contains("holder"));
        me.concede();
        game.getAction().checkGameOverCondition();
        AssertJUnit.assertTrue(game.isGameOver());
        final JsonObject after = seat.state();
        before.addProperty("gameOver", true);
        before.remove("toggles");
        before.remove("log");
        after.remove("log");
        after.remove("toggles");
        final String a = before.toString(), b = after.toString();
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) {
            i++;
        }
        AssertJUnit.assertTrue("differs at " + i + ": before ..." + a.substring(Math.max(0, i - 150), Math.min(a.length(), i + 250))
                + "... after ..." + b.substring(Math.max(0, i - 150), Math.min(b.length(), i + 250)), a.equals(b));
    }
}
