package forge.tbld.server;

import forge.gamemodes.net.ProtocolGuiGame;
import forge.tbld.TbldCardTest;
import forge.trackable.TrackableCollection;
import io.netty.channel.embedded.EmbeddedChannel;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/**
 * Forge shows a person's prompt on the Swing thread. Its walk of the view tracker raced the game thread and threw
 * ConcurrentModificationException, which dropped the priority prompt: the game sat waiting on the person while the
 * browser showed the AI still acting (Brett, 2026-12-13, turn 12 after a Ramari Thug trigger). Only the game thread
 * walks the tracker now.
 */
public class TbldPromptThreadTest extends TbldCardTest {

    @Test
    public void onlyTheGameThreadWalksTheViewTracker() throws Exception {
        newGame();
        final EmbeddedChannel ch = new EmbeddedChannel();
        final BrowserSeat seat = new BrowserSeat(1, () -> ch);
        final ProtocolGuiGame gui = (ProtocolGuiGame) seat.getGui();
        gui.setGameView(game.getView());
        gui.openView(new TrackableCollection<>(me.getView()));
        opp.setLife(15, null);
        // Opening the view also sends the settings, from the seat's own thread: wait until that has gone out
        do {
            ch.outboundMessages().clear();
            Thread.sleep(100);
        } while (!ch.outboundMessages().isEmpty());

        final Thread swing = new Thread(gui::updateGameView, "AWT-EventQueue-test");
        swing.start();
        swing.join();
        AssertJUnit.assertTrue("the Swing thread walked the tracker and sent a change", ch.outboundMessages().isEmpty());

        final Thread gameThread = new Thread(gui::updateGameView, "Game-test");
        gameThread.start();
        gameThread.join();
        AssertJUnit.assertFalse("the game thread sent nothing", ch.outboundMessages().isEmpty());
    }
}
