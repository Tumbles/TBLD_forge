package forge.tbld.games;

import forge.ai.AITest;
import forge.deck.Deck;
import forge.tbld.server.TbldWebServer;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.net.http.HttpClient;

/**
 * Taps on mana sources are queued, not waited for (Brett, 2026-12-16: with many permanents there was a pause after every tap, in
 * which the highlights went and clicks were lost). A player clicks three lands at once, before the game has answered the first:
 * the server keeps the clicks and plays each when the next prompt is up, so all three lands end up tapped, their mana in the
 * pool, and the browser hears that each tap is over.
 */
public class TbldManaTapQueueTest extends AITest {

    private static Deck deck() {
        final Deck d = new Deck("Tap queue test deck");
        d.getMain().add("Mountain|TBLD|69", 40);
        return d;
    }

    @Test(timeOut = 240000)
    public void threeTapsClickedAtOnceAreAllPlayed() throws Exception {
        final TbldWebServer server = new TbldWebServer(2, TbldManaTapQueueTest::deck);
        final int port = server.start(0);
        TbldBot bot1 = null;
        TbldBot bot2 = null;
        try {
            final HttpClient http = HttpClient.newHttpClient();
            bot1 = new TbldBot(http, port, 1, false);
            bot1.tapBurst = 3;
            bot1.castFromLands = 99;
            bot2 = new TbldBot(http, port, 2, false);
            bot2.castFromLands = 99;

            final long deadline = System.currentTimeMillis() + 200000;
            while (System.currentTimeMillis() < deadline && bot1.burstMillis < 0 && !bot1.burstFailed && !bot1.gameOver) {
                Thread.sleep(200);
            }
            final String report = "\n" + bot1.summary() + "\ntapped messages: " + bot1.tappedMessages;
            AssertJUnit.assertTrue("errors: " + bot1.errors + report, bot1.errors.isEmpty());
            AssertJUnit.assertFalse("the three queued taps were not all played in time" + report, bot1.burstFailed);
            AssertJUnit.assertTrue("the taps were never made" + report, bot1.burstMillis >= 0);
            AssertJUnit.assertEquals("the three lands' mana is in the pool" + report, 3, bot1.burstPool);
            AssertJUnit.assertTrue("the browser was told the taps were over" + report, String.join(",", bot1.tappedMessages).split("\\{").length - 1 >= 3);
        } finally {
            if (bot1 != null) {
                bot1.close();
            }
            if (bot2 != null) {
                bot2.close();
            }
            server.stop();
        }
    }
}
