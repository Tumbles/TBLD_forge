package forge.tbld.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.game.tbld.TbldReplay;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.tbld.TbldCardTest;
import forge.trackable.TrackableCollection;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Brett, 2026-12-17: toggles looked on while they were off and the other way round, because the page switched them itself
 * (on a click, at a new step, at a new game) apart from the server. Now the server reports every toggle, at once for a
 * request (as switching until it is in force) and again once it is, and resets them itself for a new game.
 */
public class TbldTogglesTest extends TbldCardTest {

    @Test
    public void theServerReportsARequestAsSwitchingThenInForce() throws Exception {
        newGame();
        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final TbldReplay replay = new TbldReplay(1);
        seat.setReplay(replay);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        gui.openView(new TrackableCollection<>(me.getView()));
        Thread.sleep(300);
        replay.beforePriority(); // the game's first step
        drain(ch);

        seat.receive(JsonParser.parseString("{\"t\":\"pref\",\"autoPay\":true}").getAsJsonObject());
        JsonObject t = lastToggles(ch);
        AssertJUnit.assertTrue("Autopay shows as wanted: " + t, t.get("autoPay").getAsBoolean());
        AssertJUnit.assertTrue("and as switching until the game takes it: " + t, t.get("pending").toString().contains("autoPay"));

        Thread.sleep(300); // the request waits on the seat's thread for the next step
        replay.beforePriority();
        t = lastToggles(ch);
        AssertJUnit.assertTrue("Autopay on: " + t, t.get("autoPay").getAsBoolean());
        AssertJUnit.assertFalse("and in force: " + t, t.get("pending").toString().contains("autoPay"));

        seat.setReplay(new TbldReplay(2)); // the next game
        t = lastToggles(ch);
        AssertJUnit.assertFalse("a new game starts with Autopay off: " + t, t.get("autoPay").getAsBoolean());
        AssertJUnit.assertFalse(t.get("pending").toString().contains("autoPay"));
    }

    private static void drain(final EmbeddedChannel ch) {
        while (ch.readOutbound() != null) {
            // earlier messages
        }
    }

    /** The newest toggles report the seat has sent. */
    private static JsonObject lastToggles(final EmbeddedChannel ch) {
        JsonObject last = null;
        for (Object o; (o = ch.readOutbound()) != null; ) {
            if (o instanceof TextWebSocketFrame f) {
                final JsonObject m = JsonParser.parseString(f.text()).getAsJsonObject();
                if ("toggles".equals(m.get("t").getAsString())) {
                    last = m.getAsJsonObject("toggles");
                } else if (m.has("state") && m.getAsJsonObject("state").has("toggles")) {
                    last = m.getAsJsonObject("state").getAsJsonObject("toggles");
                }
                f.release();
            }
        }
        AssertJUnit.assertNotNull("no toggles were reported", last);
        return last;
    }
}
