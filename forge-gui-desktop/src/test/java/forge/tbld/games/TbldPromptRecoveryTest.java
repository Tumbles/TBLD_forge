package forge.tbld.games;

import forge.ai.AITest;
import forge.tbld.server.BrowserSeat;
import forge.tbld.server.TbldWebServer;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.net.http.HttpClient;

/**
 * A prompt that fails as it is shown never reaches the browser, and the game waits on a player who was never asked
 * (Brett, 2026-12-13: turn 12 looked stuck on the AI). The server shows the open prompt again.
 */
public class TbldPromptRecoveryTest extends AITest {

    @Test(timeOut = 180000)
    public void aPromptThatFailedIsShownAgain() throws Exception {
        final long retry = BrowserSeat.promptRetryMillis;
        BrowserSeat.promptRetryMillis = 300;
        BrowserSeat.FAIL_PROMPTS_FOR_TEST.set(3);
        final TbldWebServer server = new TbldWebServer(2);
        final int port = server.start(0);
        TbldBot bot1 = null;
        TbldBot bot2 = null;
        try {
            final HttpClient http = HttpClient.newHttpClient();
            bot1 = new TbldBot(http, port, 1, false, 0);
            bot2 = new TbldBot(http, port, 2, false, 0);
            final long deadline = System.currentTimeMillis() + 90000;
            while (System.currentTimeMillis() < deadline && bot1.maxTurn < 3 && !bot1.gameOver) {
                Thread.sleep(250);
            }
            final String report = "\n" + bot1.summary() + "\n" + bot2.summary();
            AssertJUnit.assertEquals("the failing prompts were not all used", 0, Math.max(0, BrowserSeat.FAIL_PROMPTS_FOR_TEST.get()));
            AssertJUnit.assertTrue("the game stalled after a prompt failed" + report, bot1.maxTurn >= 3 || bot1.gameOver);
        } finally {
            BrowserSeat.promptRetryMillis = retry;
            BrowserSeat.FAIL_PROMPTS_FOR_TEST.set(0);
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
