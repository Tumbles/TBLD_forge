package forge.tbld.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.game.tbld.TbldReplay;
import forge.gamemodes.match.input.InputPassPriority;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.player.PlayerControllerHuman;
import forge.tbld.TbldCardTest;
import forge.trackable.TrackableCollection;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.concurrent.CountDownLatch;

/**
 * Brett, 2026-12-31: a toggle clicked while the game was between two priority prompts stayed "switching" although the player
 * then had priority; only switching it off and on again carried it out.
 */
public class TbldPendingToggleTest extends TbldCardTest {

    @Test
    public void aToggleClickedBeforeThePromptOpensIsCarriedOutWhenItOpens() throws Exception {
        newGame();
        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final TbldReplay replay = new TbldReplay(1);
        seat.setReplay(replay);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        person.setGui(gui);
        gui.setOriginalGameController(me.getView(), person);
        gui.openView(new TrackableCollection<>(me.getView()));
        Thread.sleep(300);
        replay.beforePriority(); // the game's first step; the prompt isn't open yet
        drain(ch);

        seat.receive(JsonParser.parseString("{\"t\":\"pref\",\"autoPay\":true}").getAsJsonObject());
        Thread.sleep(300);
        // the prompt opens and the player has priority
        person.getInputQueue().setInput(new InputPassPriority(person));
        final CountDownLatch done = new CountDownLatch(1);
        final Thread waiter = new Thread(() -> {
            try {
                gui.awaitInput(done);
            } catch (final InterruptedException e) {
                // ended
            }
        }, "Game-test");
        waiter.start();
        Thread.sleep(1500);
        final JsonObject t = lastToggles(ch);
        done.countDown();
        waiter.join(2000);
        AssertJUnit.assertFalse("Autopay is still switching while the player has priority: " + t, t.get("pending").toString().contains("autoPay"));
    }

    private static void drain(final EmbeddedChannel ch) {
        while (ch.readOutbound() != null) {
            // earlier messages
        }
    }

    private static JsonObject lastToggles(final EmbeddedChannel ch) {
        JsonObject last = null;
        for (Object o; (o = ch.readOutbound()) != null; ) {
            if (o instanceof TextWebSocketFrame f) {
                final JsonObject m = JsonParser.parseString(f.text()).getAsJsonObject();
                if (m.has("t") && "toggles".equals(m.get("t").getAsString())) {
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
