package forge.tbld;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.game.card.Card;
import forge.game.zone.ZoneType;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.gui.control.GameEventForwarder;
import forge.tbld.server.BrowserSeat;
import forge.trackable.TrackableCollection;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The client shows the cards a player knows in another player's hand face up. A browser seat for {@code opp} watches
 * {@code me}'s hand: a card that comes to the hand from a zone everyone sees is known, as is a card revealed while in
 * the hand (with no popup) and a card seen in the library that then goes to the hand before a shuffle; a known card that
 * leaves the hand is forgotten, even when it comes back through the library.
 */
public class TbldKnownHandCardsTest extends TbldCardTest {

    private BrowserSeat seat;
    private GameEventForwarder forwarder;
    /** The messages the seat sent to its browser. */
    private final Queue<String> sent = new ConcurrentLinkedQueue<>();

    private void watchAsOpponent() {
        final EmbeddedChannel channel = new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(final ChannelHandlerContext ctx, final Object msg, final ChannelPromise promise) {
                sent.add(((TextWebSocketFrame) msg).text());
                ((TextWebSocketFrame) msg).release();
                promise.setSuccess();
            }
        });
        seat = new BrowserSeat(2, () -> channel);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        forwarder = new GameEventForwarder(gui);
        gui.setForwarder(forwarder);
        game.subscribeToEvents(forwarder);
        gui.openView(new TrackableCollection<>(opp.getView()));
    }

    /** The cards of {@code me}'s hand that {@code opp}'s seat shows face up. */
    private JsonArray knownCards() {
        forwarder.flush();
        final JsonObject state = seat.state();
        for (final JsonElement p : state.getAsJsonArray("players")) {
            final JsonObject o = p.getAsJsonObject();
            if (o.get("id").getAsInt() == me.getId()) {
                AssertJUnit.assertEquals("the hand's size", me.getCardsIn(ZoneType.Hand).size(), o.get("hand").getAsInt());
                return o.has("handKnown") ? o.getAsJsonArray("handKnown") : new JsonArray();
            }
        }
        throw new AssertionError("no state for the hand's owner");
    }

    /** The cards of {@code me}'s hand that {@code opp}'s seat shows face up, as "place:name". */
    private List<String> known() {
        final List<String> result = new ArrayList<>();
        for (final JsonElement c : knownCards()) {
            result.add(c.getAsJsonObject().get("pos").getAsInt() + ":" + c.getAsJsonObject().get("name").getAsString());
        }
        return result;
    }

    private boolean popupSent() {
        return sent.stream().anyMatch(m -> m.contains("\"m\":\"getChoices\""));
    }

    @Test(timeOut = 60000)
    public void aCardReturnedFromTheGraveyardIsKnownUntilItLeaves() {
        newGame();
        hand("Woolly Thoctar", me);
        grave("Sightless Ghoul", me);
        watchAsOpponent();
        AssertJUnit.assertEquals(List.of(), known());

        // Ghoulraiser returns the Zombie card at random: everyone saw it in the graveyard
        enter("Ghoulraiser", me);
        AssertJUnit.assertEquals(List.of("1:Sightless Ghoul"), known());
        AssertJUnit.assertTrue("the known card has no picture", knownCards().get(0).getAsJsonObject().has("img"));

        me.drawCard();
        AssertJUnit.assertEquals("a drawn card is not known", List.of("1:Sightless Ghoul"), known());

        // Back to the library and drawn again: no longer known
        final Card ghoul = me.getCardsIn(ZoneType.Hand).stream().filter(c -> c.getName().equals("Sightless Ghoul")).findFirst().orElseThrow();
        game.getAction().moveToLibrary(ghoul, 0, null);
        me.drawCard();
        AssertJUnit.assertEquals(List.of(), known());
    }

    @Test(timeOut = 60000)
    public void aCardRevealedFromTheHandIsKnownWithoutAPopup() {
        newGame();
        hand("Woolly Thoctar", me);
        final Card revealed = hand("Sightless Ghoul", me);
        watchAsOpponent();

        seat.getGui().reveal("Revealed", List.of(revealed.getView()));
        AssertJUnit.assertFalse("a reveal from the hand opened a popup", popupSent());
        AssertJUnit.assertEquals(List.of("1:Sightless Ghoul"), known());

        // Discarded, it leaves the hand; returned from the graveyard, everyone saw it
        discard(me, revealed);
        AssertJUnit.assertEquals(List.of(), known());
        game.getAction().moveToHand(me.getCardsIn(ZoneType.Graveyard).getFirst(), null);
        AssertJUnit.assertEquals(List.of("1:Sightless Ghoul"), known());
    }

    @Test(timeOut = 60000)
    public void aCardSeenInTheLibraryIsKnownWhenDrawnUnlessTheLibraryWasShuffled() throws Exception {
        newGame();
        library(me, "Sightless Ghoul");
        watchAsOpponent();

        showTopOfLibrary();
        me.drawCard();
        AssertJUnit.assertEquals(List.of("0:Sightless Ghoul"), known());

        library(me, "Ghoulraiser");
        final Card raiser = me.getCardsIn(ZoneType.Library).getFirst();
        showTopOfLibrary();
        me.shuffle(null);
        game.getAction().moveToHand(raiser, null);
        AssertJUnit.assertEquals("a card seen before a shuffle is known", List.of("0:Sightless Ghoul"), known());
    }

    /** Reveals the top card of {@code me}'s library to {@code opp}'s seat, as a popup that the test closes. */
    private void showTopOfLibrary() throws Exception {
        final Card top = me.getCardsIn(ZoneType.Library).getFirst();
        top.addMayLookTemp(opp);
        sent.clear();
        final Thread t = new Thread(() -> seat.getGui().reveal("Top of library", List.of(top.getView())));
        t.start();
        String call = null;
        while (call == null) {
            Thread.sleep(20);
            call = sent.stream().filter(m -> m.contains("\"m\":\"getChoices\"")).findFirst().orElse(null);
        }
        final JsonObject reply = new JsonObject();
        reply.addProperty("t", "reply");
        reply.addProperty("rid", JsonParser.parseString(call).getAsJsonObject().get("rid").getAsInt());
        seat.receive(reply);
        t.join();
        top.removeMayLookTemp(opp);
    }
}
