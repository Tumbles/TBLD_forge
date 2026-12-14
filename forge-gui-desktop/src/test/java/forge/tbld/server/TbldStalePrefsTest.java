package forge.tbld.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.game.tbld.TbldReplay;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.tbld.TbldCardTest;
import forge.trackable.TrackableCollection;
import io.netty.channel.embedded.EmbeddedChannel;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * The seat queued its settings when the game opened, before the browser had sent them; the browser's own settings then
 * came while the mulligan was asked and were applied, and the old copy was applied after them at the first priority
 * step: auto-pass off and hold priority on for the whole game (Brett, 2026-12-14, given priority on the opponent's end
 * step with "If only mana abilities" chosen).
 */
public class TbldStalePrefsTest extends TbldCardTest {

    @Test
    public void waitingSettingsAreTheLatest() throws Exception {
        newGame();
        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final TbldReplay replay = new TbldReplay(1);
        seat.setReplay(replay);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        gui.openView(new TrackableCollection<>(me.getView())); // queues the settings as they are: never sent yet
        final JsonObject pref = JsonParser.parseString(
                "{\"t\":\"pref\",\"autoPass\":\"manaOnly\",\"holdPriority\":false,\"autoStack\":true}").getAsJsonObject();
        seat.receive(pref);
        Thread.sleep(500); // both wait on the seat's thread

        replay.beforePriority();
        int applied = 0;
        for (final TbldReplay.Entry e : replay.entries()) {
            if ("set".equals(e.kind())) {
                applied++;
                final JsonObject o = JsonParser.parseString(e.data()).getAsJsonObject();
                AssertJUnit.assertTrue("auto-pass on: " + e.data(), o.get("autoPass").getAsBoolean());
                AssertJUnit.assertFalse("hold priority off: " + e.data(), o.get("holdPriority").getAsBoolean());
            }
        }
        AssertJUnit.assertEquals("the settings applied once", 1, applied);
    }
}
