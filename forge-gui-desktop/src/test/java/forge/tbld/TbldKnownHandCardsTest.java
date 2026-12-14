package forge.tbld;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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

    /** {@code opp}'s seat, and {@code me}'s when a test watches both hands. */
    private BrowserSeat seat;
    private BrowserSeat ownerSeat;
    private final List<GameEventForwarder> forwarders = new ArrayList<>();
    /** The messages {@code opp}'s seat sent to its browser. */
    private final Queue<String> sent = new ConcurrentLinkedQueue<>();

    private void watchAsOpponent() {
        forwarders.clear();
        seat = seatFor(opp, 2, sent);
    }

    /** Seats for both players, which know of each other as in a match. */
    private void watchBothHands() {
        watchAsOpponent();
        ownerSeat = seatFor(me, 1, new ConcurrentLinkedQueue<>());
        seat.setPeers(List.of(ownerSeat, seat));
        ownerSeat.setPeers(List.of(ownerSeat, seat));
    }

    private BrowserSeat seatFor(final forge.game.player.Player p, final int index, final Queue<String> out) {
        final EmbeddedChannel channel = new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(final ChannelHandlerContext ctx, final Object msg, final ChannelPromise promise) {
                out.add(((TextWebSocketFrame) msg).text());
                ((TextWebSocketFrame) msg).release();
                promise.setSuccess();
            }
        });
        final BrowserSeat s = new BrowserSeat(index, () -> channel);
        final ProtocolGuiGame gui = (ProtocolGuiGame) s.getGui();
        gui.setGameView(game.getView());
        final GameEventForwarder forwarder = new GameEventForwarder(gui);
        gui.setForwarder(forwarder);
        game.subscribeToEvents(forwarder);
        forwarders.add(forwarder);
        gui.openView(new TrackableCollection<>(p.getView()));
        return s;
    }

    /** The cards of {@code me}'s own hand that its seat marks as known to the other player, by name. */
    private List<String> ownKnown() {
        forwarders.forEach(GameEventForwarder::flush);
        final List<String> result = new ArrayList<>();
        for (final JsonElement p : ownerSeat.state().getAsJsonArray("players")) {
            final JsonObject o = p.getAsJsonObject();
            if (o.get("id").getAsInt() == me.getId()) {
                for (final JsonElement c : o.getAsJsonArray("hand")) {
                    if (c.getAsJsonObject().has("known")) {
                        result.add(c.getAsJsonObject().get("name").getAsString());
                    }
                }
            }
        }
        return result;
    }

    /** The cards of {@code me}'s hand that {@code opp}'s seat shows face up. */
    private JsonArray knownCards() {
        forwarders.forEach(GameEventForwarder::flush);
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

    private boolean libraryTopShown() {
        for (final JsonElement p : seat.state().getAsJsonArray("players")) {
            if (p.getAsJsonObject().get("id").getAsInt() == me.getId()) {
                return p.getAsJsonObject().has("libraryTop");
            }
        }
        return false;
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
    public void aCardDrawnThroughTheOpponentsEffectIsFaceUpInYourHand() {
        newGame();
        hand("Woolly Thoctar", opp);
        watchAsOpponent();
        choices(me).targets = List.of(opp);
        choices(opp).confirm = true;
        game.getTracker().freeze();
        enter("Rosy Oldwood", me);
        forwarders.forEach(GameEventForwarder::flush);
        final JsonObject state = seat.state();
        game.getTracker().unfreeze();
        int shown = 0;
        for (final JsonElement p : state.getAsJsonArray("players")) {
            final JsonObject o = p.getAsJsonObject();
            if (o.get("id").getAsInt() == opp.getId()) {
                for (final JsonElement c : o.getAsJsonArray("hand")) {
                    shown++;
                    AssertJUnit.assertFalse("hidden card in own hand: " + c, c.getAsJsonObject().has("hidden"));
                    AssertJUnit.assertTrue("no picture: " + c, c.getAsJsonObject().has("img"));
                }
            }
        }
        AssertJUnit.assertEquals(2, shown);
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
    public void aCardSeenInTheLibraryIsKnownWhenDrawnUnlessTheLibraryWasShuffled() {
        newGame();
        library(me, "Sightless Ghoul");
        watchAsOpponent();

        showTopOfLibrary();
        // Shown to this player once, the top card stays face up on the library until it moves or the library is shuffled
        AssertJUnit.assertTrue("the seen top card is shown on the library", libraryTopShown());
        // Put back on top (Scan keeps one card there), it is still known
        game.getAction().moveToLibrary(me.getCardsIn(ZoneType.Library).getFirst(), 0, null);
        AssertJUnit.assertTrue("a card put back on top stays known", libraryTopShown());
        me.drawCard();
        AssertJUnit.assertFalse(libraryTopShown());
        AssertJUnit.assertEquals(List.of("0:Sightless Ghoul"), known());

        library(me, "Ghoulraiser");
        final Card raiser = me.getCardsIn(ZoneType.Library).getFirst();
        showTopOfLibrary();
        me.shuffle(null);
        game.getAction().moveToHand(raiser, null);
        AssertJUnit.assertEquals("a card seen before a shuffle is known", List.of("0:Sightless Ghoul"), known());
    }

    @Test(timeOut = 60000)
    public void yourOwnCardsThatTheOtherPlayerKnowsAreMarked() {
        newGame();
        hand("Woolly Thoctar", me);
        final Card revealed = hand("Ghoulraiser", me);
        grave("Sightless Ghoul", me);
        watchBothHands();
        AssertJUnit.assertEquals(List.of(), ownKnown());

        // Revealed to the other player, who keeps the card in mind
        seat.getGui().reveal("Revealed", List.of(revealed.getView()));
        AssertJUnit.assertEquals(List.of("Ghoulraiser"), ownKnown());

        // Returned from the graveyard, which everyone sees; a drawn card isn't known
        enter("Ghoulraiser", me);
        me.drawCard();
        AssertJUnit.assertEquals(List.of("Ghoulraiser", "Sightless Ghoul"), ownKnown());

        // Discarded, the revealed card has left the hand
        discard(me, revealed);
        AssertJUnit.assertEquals(List.of("Sightless Ghoul"), ownKnown());
        AssertJUnit.assertEquals("the other player's seat agrees", List.of("1:Sightless Ghoul"), known());
    }

    /** Brett, 2026-12-14: a card he saw on top of his own library (scan) and then drew had the "opponent knows" eye. */
    @Test(timeOut = 60000)
    public void aCardSeenOnlyInYourOwnLibraryIsNotMarkedKnownWhenDrawn() {
        newGame();
        library(me, "Sightless Ghoul");
        watchBothHands();
        final Card top = me.getCardsIn(ZoneType.Library).getFirst();
        ownerSeat.getGui().reveal("Top of library", List.of(top.getView()));
        me.drawCard();
        AssertJUnit.assertEquals(List.of(), ownKnown());
        AssertJUnit.assertEquals("the other player doesn't know it either", List.of(), known());
    }

    /** Reveals the top card of {@code me}'s library to {@code opp}'s seat; it shows face up on the library, with no popup. */
    private void showTopOfLibrary() {
        final Card top = me.getCardsIn(ZoneType.Library).getFirst();
        top.addMayLookTemp(opp);
        sent.clear();
        seat.getGui().reveal("Top of library", List.of(top.getView()));
        AssertJUnit.assertFalse("a look at the top card opened a popup", popupSent());
        top.removeMayLookTemp(opp);
    }

    /** Brett, 2026-12-12: a reveal of cards in a hand goes in the log as well, when everyone is shown them. */
    @Test(timeOut = 60000)
    public void aPublicRevealFromTheHandIsInTheLog() {
        newGame();
        final Card revealed = hand("Sightless Ghoul", me);
        watchAsOpponent();
        forwarders.forEach(GameEventForwarder::flush);
        sent.clear();
        forge.game.tbld.TbldLucid.PUBLIC_REVEAL.set(true);
        try {
            seat.getGui().reveal("Revealing", List.of(revealed.getView()));
        } finally {
            forge.game.tbld.TbldLucid.PUBLIC_REVEAL.set(false);
        }
        AssertJUnit.assertFalse("a reveal from the hand opened a popup", popupSent());
        AssertJUnit.assertTrue("the log names the card", game.getGameLog().getLogEntries(null).stream()
                .anyMatch(e -> e.message().contains("Sightless Ghoul")));
    }

    /** Brett, 2026-12-12: Outpost Treefort's exiled Forest was shown in an OK popup although it sits face up in exile. */
    @Test(timeOut = 60000)
    public void revealOfCardsInPublicZonesIsNotAPopup() {
        newGame();
        final Card exiled = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        sent.clear();
        watchAsOpponent();
        forwarders.forEach(GameEventForwarder::flush);
        seat.getGui().reveal("Looking at cards in exile", List.of(exiled.getView()));
        AssertJUnit.assertFalse("a face-up exiled card needs no popup", popupSent());
    }

    /** Brett, 2026-12-13: a card revealed and put on top of a library shows there face up, so no popup. */
    @Test(timeOut = 60000)
    public void revealOfTheTopLibraryCardIsNotAPopup() {
        newGame();
        final Card topCard = addCardToZone("Woolly Thoctar", me, ZoneType.Library);
        topCard.getGame().getAction().moveToLibrary(topCard, 0, null);
        sent.clear();
        watchAsOpponent();
        forwarders.forEach(GameEventForwarder::flush);
        forge.game.tbld.TbldLucid.PUBLIC_REVEAL.set(true);
        try {
            seat.getGui().reveal("Looking at cards in library", List.of(topCard.getView()));
        } finally {
            forge.game.tbld.TbldLucid.PUBLIC_REVEAL.set(false);
        }
        AssertJUnit.assertFalse("a card now on top of a library needs no popup", popupSent());
    }

    /** Brett, 2026-12-13: "Forge AI picked card(s) from Forge AI's library" (Spirit Journey) was an OK popup; it is a log line. */
    @Test(timeOut = 60000)
    public void revealOfACardPickedFromALibraryIsNotAPopup() {
        newGame();
        final Card picked = addCardToZone("Woolly Thoctar", me, ZoneType.Library);
        addCardToZone("Sightless Ghoul", me, ZoneType.Library);
        sent.clear();
        watchAsOpponent();
        forwarders.forEach(GameEventForwarder::flush);
        forge.game.tbld.TbldLucid.PUBLIC_REVEAL.set(true);
        try {
            seat.getGui().reveal("Forge AI picked card(s) from Forge AI's library", List.of(picked.getView()));
        } finally {
            forge.game.tbld.TbldLucid.PUBLIC_REVEAL.set(false);
        }
        AssertJUnit.assertFalse("a reveal shown to every player opened a popup", popupSent());
        AssertJUnit.assertTrue("the log names the card", game.getGameLog().getLogEntries(null).stream()
                .anyMatch(e -> e.message().contains("Woolly Thoctar")));
    }
}
