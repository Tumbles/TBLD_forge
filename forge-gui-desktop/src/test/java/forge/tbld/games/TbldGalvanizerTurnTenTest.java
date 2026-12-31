package forge.tbld.games;

import forge.ai.AITest;
import forge.game.Game;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.tbld.TbldReplay;
import forge.tbld.server.TbldOnlineMatch;
import forge.tbld.server.TbldWebServer;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Brett, 2026-12-30: a game of his where TumbleBot, playing his side, ran out of mana on turn 10. Each Galvanizer had done
 * its last untap before combat before both Combine Concourses drew six, so the cards drawn could not be paid for. The save
 * is cut where he switched TumbleBot on in turn 9; from there TumbleBot plays on its own. With the Concourse draws before
 * those untaps, the loop goes on and banks five or more extra turns before turn 10's combat (it had banked two).
 */
public class TbldGalvanizerTurnTenTest extends AITest {
    @Test(timeOut = 600000)
    public void concourseDrawsComeBeforeTheLastGalvanizerUntaps() throws Exception {
        final String id = "IuX877S49y_x";
        final Path dir = Files.createTempDirectory("tbld-turn10");
        try (InputStream in = getClass().getResourceAsStream("/tbld/galvanizer-turn10-save.json")) {
            Files.copy(in, dir.resolve(id + ".json"));
        }
        System.setProperty("tbld.saveDir", dir.toString());
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), "s", false);
        try {
            server.start(0);
            final TbldOnlineMatch m = server.getOnlineMatch(id);
            final long until = System.currentTimeMillis() + 400000;
            Game g = null;
            while (System.currentTimeMillis() < until) {
                g = m.getHostedMatch() == null ? null : m.getHostedMatch().getGame();
                final TbldReplay rec = g == null ? null : g.getTbldReplay();
                if (rec != null && !rec.isReplaying()) {
                    final PhaseHandler ph = g.getPhaseHandler();
                    if (ph.getTurn() >= 10 && ph.getRealPhase() != null && ph.getRealPhase().isAfter(PhaseType.MAIN1)) {
                        break;
                    }
                }
                Thread.sleep(5);
            }
            AssertJUnit.assertNotNull(g);
            AssertJUnit.assertTrue("turn 10 wasn't reached", g.getPhaseHandler().getTurn() >= 10);
            final int banked = g.getPhaseHandler().getExtraTurnsBanked(g.getPlayers().get(0));
            AssertJUnit.assertTrue("only " + banked + " extra turns banked before combat", banked >= 5);
        } finally {
            System.clearProperty("tbld.saveDir");
            server.stop();
        }
    }
}
