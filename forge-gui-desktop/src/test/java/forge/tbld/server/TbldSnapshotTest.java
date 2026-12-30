package forge.tbld.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.Selection;
import forge.gamemodes.match.input.InputAttack;
import forge.gamemodes.match.input.InputBlock;
import forge.gamemodes.match.input.InputPassPriority;
import forge.gamemodes.match.input.InputSynchronized;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.player.PlayerControllerHuman;
import forge.tbld.TbldCardTest;
import forge.trackable.TrackableCollection;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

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

    /** The permanent the snapshot, taken on a thread of this name, shows this card in exile behind, or -1. */
    private static int shownBehind(final BrowserSeat seat, final Card exiled, final String thread) throws Exception {
        final JsonObject[] state = new JsonObject[1];
        final Thread t = new Thread(() -> state[0] = seat.state(), thread);
        t.start();
        t.join();
        for (final JsonElement p : state[0].getAsJsonArray("players")) {
            for (final JsonElement c : p.getAsJsonObject().getAsJsonArray("exile")) {
                if (c.getAsJsonObject().get("id").getAsInt() == exiled.getId()) {
                    return c.getAsJsonObject().has("exiledWith") ? c.getAsJsonObject().get("exiledWith").getAsInt() : -1;
                }
            }
        }
        throw new AssertionError("the card isn't in exile in the snapshot");
    }

    /**
     * Emrakul's cards stay behind Emrakul in a snapshot another thread takes while the engine is reapplying static abilities
     * (Brett, 2026-12-29: they flew to the exile pile and back between steps).
     */
    @Test
    public void emrakulsCardsStayWithItWhileStaticAbilitiesAreReapplied() throws Exception {
        newGame();
        final Card emrakul = addCardToZone("Emrakul Unfathomable Will", opp, ZoneType.Battlefield);
        final Card exiled = addCardToZone("Woolly Thoctar", me, ZoneType.Exile);
        game.getAction().checkStateEffects(true);
        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        gui.setOriginalGameController(me.getView(), new PlayerControllerHuman(game, me, me.getLobbyPlayer()));
        gui.openView(new TrackableCollection<>(me.getView()));
        AssertJUnit.assertEquals(emrakul.getId(), shownBehind(seat, exiled, "Game-test"));

        // The first half of a check of static abilities: every effect is dropped
        game.getStaticEffects().clearStaticEffects(new HashSet<>(), new HashMap<>());
        AssertJUnit.assertTrue("the effect wasn't dropped, so this test says nothing", exiled.getMayPlay().isEmpty());
        AssertJUnit.assertEquals("the card left Emrakul", emrakul.getId(), shownBehind(seat, exiled, "AWT-EventQueue-test"));

        // Emrakul really gone: the next look by the game thread lets go of the card
        game.getAction().checkStaticAbilities();
        kill(emrakul);
        AssertJUnit.assertEquals(-1, shownBehind(seat, exiled, "Game-test"));
        AssertJUnit.assertEquals(-1, shownBehind(seat, exiled, "AWT-EventQueue-test"));
    }

    /** The last selection sent once this input is the open one. */
    private JsonObject selectionDuring(final PlayerControllerHuman person, final ProtocolGuiGame gui, final EmbeddedChannel ch,
            final InputSynchronized input, final Card marker) {
        person.getInputQueue().setInput(input);
        ch.outboundMessages().clear();
        gui.setSelection(Selection.ofChosen(List.of(marker.getView()))); // so what the prompt sends differs and goes out
        ch.outboundMessages().clear();
        input.showMessageInitial();
        JsonObject last = null;
        for (final Object o : ch.outboundMessages()) {
            final JsonObject m = JsonParser.parseString(((TextWebSocketFrame) o).text()).getAsJsonObject();
            if (m.has("m") && "setSelection".equals(m.get("m").getAsString())) {
                last = m.getAsJsonArray("a").get(0).getAsJsonObject();
            }
        }
        AssertJUnit.assertNotNull("no selection sent", last);
        return last;
    }

    /**
     * The client turns creatures orange only while the server says this player is declaring attackers or blockers: the priority
     * prompt of those steps isn't that (Brett, 2026-12-29).
     */
    @Test
    public void onlyDeclaringAttackersOrBlockersIsSentAsDeclaring() {
        newGame();
        final Card a = creature("Arbor Elf", me);
        final Card b = creature("Arbor Elf", me);
        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        final PlayerControllerHuman person = new PlayerControllerHuman(game, me, me.getLobbyPlayer());
        gui.setGameView(game.getView());
        gui.setOriginalGameController(me.getView(), person);
        person.setGui(gui);
        person.getInputQueue().deleteObservers(); // the inputs are only looked at, never shown
        gui.openView(new TrackableCollection<>(me.getView()));
        AssertJUnit.assertFalse(selectionDuring(person, gui, ch, new InputPassPriority(person), a).get("declaring").getAsBoolean());
        AssertJUnit.assertTrue(selectionDuring(person, gui, ch, new InputAttack(person, me, new Combat(me)), b).get("declaring").getAsBoolean());
        AssertJUnit.assertTrue(selectionDuring(person, gui, ch, new InputBlock(person, me, new Combat(opp)), a).get("declaring").getAsBoolean());
    }
}
