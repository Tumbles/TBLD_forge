package forge.tbld.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import forge.game.card.Card;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.tbld.TbldCardTest;
import forge.trackable.TrackableCollection;
import io.netty.channel.embedded.EmbeddedChannel;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** What a seat's snapshot tells the browser about the stack and the players. */
public class TbldSnapshotTest extends TbldCardTest {

    private JsonObject snapshot() {
        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        gui.openView(new TrackableCollection<>(me.getView()));
        return seat.state();
    }

    /** Stand Together's second target is on its sub-ability; the stack item still lists both, so both get a line. */
    @Test
    public void everyTargetOfASpellIsListed() {
        newGame();
        lands("Forest", 3, me);
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", me);
        put(me, hand("Stand Together", me).getFirstSpellAbility(), targeting(a, b));
        final JsonObject item = snapshot().getAsJsonArray("stack").get(0).getAsJsonObject();
        AssertJUnit.assertEquals("[" + a.getId() + "," + b.getId() + "]", item.getAsJsonArray("targetCards").toString());
    }

    /** Servant of the Conduit's energy is in the snapshot, so the client can show it. */
    @Test
    public void playerEnergyIsListed() {
        newGame();
        enter("Servant of the Conduit", me);
        for (final JsonElement e : snapshot().getAsJsonArray("players")) {
            final JsonObject p = e.getAsJsonObject();
            if (p.get("id").getAsInt() == me.getId()) {
                AssertJUnit.assertEquals(2, p.getAsJsonObject("counters").get("Energy").getAsInt());
                return;
            }
        }
        AssertJUnit.fail("the player isn't in the snapshot");
    }
}
