package forge.tbld.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.game.card.Card;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.tbld.TbldCardTest;
import forge.trackable.TrackableCollection;
import io.netty.channel.embedded.EmbeddedChannel;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** A spectator is sent only what every player sees (Brett, 2026-12-30): never a hand, a library or a face-down card. */
public class TbldSpectatorTest extends TbldCardTest {

    @Test
    public void aSpectatorSeesNoHiddenCard() {
        newGame();
        hand("Searing Touch", me);
        hand("Stand Together", opp);
        final Card faceDown = creature("Arbor Elf", opp);
        faceDown.turnFaceDown(true);
        creature("Woolly Thoctar", me);

        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        gui.openView(new TrackableCollection<>(me.getView()));
        final BrowserSeat spectator = BrowserSeat.spectator(() -> seat, () -> me.getId());

        final String sent = spectator.spectatorState();
        AssertJUnit.assertNotNull(sent);
        final JsonObject state = JsonParser.parseString(sent).getAsJsonObject().getAsJsonObject("state");
        AssertJUnit.assertTrue(state.get("spectator").getAsBoolean());
        AssertJUnit.assertEquals(me.getId(), state.get("bottom").getAsInt());
        AssertJUnit.assertFalse("no player's settings", state.has("toggles"));
        // Both hands are counts only, and no library is listed
        for (final JsonElement e : state.getAsJsonArray("players")) {
            final JsonObject p = e.getAsJsonObject();
            AssertJUnit.assertTrue(p.get("hand").isJsonPrimitive());
            AssertJUnit.assertFalse(p.has("handKnown"));
            AssertJUnit.assertFalse(p.has("libraryCards"));
            AssertJUnit.assertFalse(p.has("libraryTop"));
        }
        // Nothing names a card in a hand or the face-down creature (the game log is the one both players read: this test
        // put the creature into play face up before turning it face down)
        state.remove("log");
        final String board = state.toString();
        AssertJUnit.assertFalse(board, board.contains("Searing Touch"));
        AssertJUnit.assertFalse(board, board.contains("Stand Together"));
        AssertJUnit.assertFalse(board, board.contains("Arbor Elf"));
        // What everyone sees is there
        AssertJUnit.assertTrue(board.contains("Woolly Thoctar"));

        // The seat's own player still sees their hand
        AssertJUnit.assertTrue(seat.state().toString().contains("Searing Touch"));
    }

    /** TumbleBot against itself: no person's seat to read through, so the spectator reads the game's view (Brett, 2026-12-30). */
    @Test
    public void aGameWithoutPeopleCanBeWatched() {
        newGame();
        hand("Searing Touch", me);
        creature("Woolly Thoctar", me);
        final BrowserSeat spectator = BrowserSeat.spectator(() -> null, () -> me.getId(), () -> game.getView());
        final String sent = spectator.spectatorState();
        AssertJUnit.assertNotNull(sent);
        final JsonObject state = JsonParser.parseString(sent).getAsJsonObject().getAsJsonObject("state");
        state.remove("log");
        AssertJUnit.assertTrue(state.toString().contains("Woolly Thoctar"));
        AssertJUnit.assertFalse(state.toString().contains("Searing Touch"));
        AssertJUnit.assertNull(BrowserSeat.spectator(() -> null, () -> null, () -> null).spectatorState());
    }

    /** In TumbleBot against itself, Bestial Uprising's Wolves showed another card's Wolf picture (Brett, 2026-12-30). */
    @Test
    public void tokensShowTheirMakersArtInAGameWithoutPeople() {
        newGame();
        lands("Forest", 5, me);
        choices(me).modes.add("Create two");
        cast(hand("Bestial Uprising", me));
        final BrowserSeat spectator = BrowserSeat.spectator(() -> null, () -> me.getId(), () -> game.getView());
        final JsonObject state = JsonParser.parseString(spectator.spectatorState()).getAsJsonObject().getAsJsonObject("state");
        state.remove("log");
        final String board = state.toString();
        AssertJUnit.assertTrue(board, board.contains("/pics/TBLD%20Wolf3.jpg"));
        AssertJUnit.assertFalse(board, board.contains("/pics/TBLD%20Wolf.jpg"));
    }

    /**
     * The same game is drawn the same whether or not a person plays in it (Brett, 2026-12-31): the board, Day/Night, and
     * the log with its reveals and choices, which the game writes itself. What is hidden stays hidden.
     */
    @Test
    public void aGameIsDrawnTheSameWithAndWithoutAPerson() {
        newGame();
        game.setDayTime(true);
        lands("Forest", 5, me);
        choices(me).modes.add("Create two");
        cast(hand("Bestial Uprising", me));
        hand("Searing Touch", me);
        hand("Arbor Elf", opp);
        game.getAction().reveal(new forge.game.card.CardCollection(hand("Stand Together", opp)), opp);
        game.getAction().revealTo(new forge.game.card.CardCollection(hand("Overclock", opp)), me);
        game.getAction().notifyOfValue(null, null, "A choice was made", null);

        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        gui.openView(new TrackableCollection<>(me.getView()));
        final JsonObject with = JsonParser.parseString(BrowserSeat.spectator(() -> seat, () -> me.getId()).spectatorState())
                .getAsJsonObject().getAsJsonObject("state");
        final JsonObject without = JsonParser.parseString(
                BrowserSeat.spectator(() -> null, () -> me.getId(), () -> game.getView()).spectatorState())
                .getAsJsonObject().getAsJsonObject("state");

        AssertJUnit.assertEquals(with.toString(), without.toString());
        AssertJUnit.assertEquals("Night", without.get("daytime").getAsString());
        final String log = without.get("log").toString();
        AssertJUnit.assertTrue(log, log.contains("Stand Together"));
        AssertJUnit.assertTrue(log, log.contains("A choice was made"));
        AssertJUnit.assertFalse("a look one player got", log.contains("Overclock"));
        without.remove("log");
        final String board = without.toString();
        for (final String hidden : new String[] {"Searing Touch", "Arbor Elf", "Overclock"}) {
            AssertJUnit.assertFalse(board, board.contains(hidden));
        }
    }
}
