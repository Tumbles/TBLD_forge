package forge.tbld.games;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.ai.AITest;
import forge.game.Game;
import forge.game.tbld.TbldReplay;
import forge.tbld.server.TbldMatchSave;
import forge.tbld.server.TbldOnlineMatch;
import forge.tbld.server.TbldSeatToken;
import forge.tbld.server.TbldWebServer;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A match survives a restart of the game server (Brett, 2026-12-13): a person plays the AI for a few turns, the server
 * stops, and a new server with the same save folder rebuilds the game from the save to the point where it stopped.
 */
public class TbldMatchSaveTest extends AITest {

    private static final String SECRET = "test-secret";
    private static final String RED = "[{\"name\":\"Mountain\",\"count\":17,\"art\":69},{\"name\":\"Goblin Wardriver\",\"count\":12},"
            + "{\"name\":\"Searing Touch\",\"count\":11}]";
    private static final String GREEN = "[{\"name\":\"Forest\",\"count\":17,\"art\":11},{\"name\":\"Young Wolf\",\"count\":12},"
            + "{\"name\":\"Sacred Wolf\",\"count\":11}]";

    private static String logOf(final Game g) {
        final StringBuilder sb = new StringBuilder();
        final java.util.List<forge.game.GameLogEntry> l = new java.util.ArrayList<>(g.getGameLog().getLogEntries(null));
        java.util.Collections.reverse(l);
        for (final forge.game.GameLogEntry e : l) {
            sb.append(e).append("\n");
        }
        return sb.toString();
    }

    @Test(timeOut = 300000)
    public void aGameIsRebuiltAfterARestart() throws Exception {
        final Path dir = Files.createTempDirectory("tbld-saves");
        System.setProperty("tbld.saveDir", dir.toString());
        TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        TbldWebServer second = null;
        TbldBot bot = null;
        try {
            int port = server.start(0);
            final HttpClient http = HttpClient.newHttpClient();
            final String spec = "{\"matchId\":\"SAVE\",\"bestOf\":1,\"disconnectSeconds\":180,\"players\":["
                    + "{\"seat\":1,\"userId\":\"u1\",\"name\":\"Ann\",\"deck\":{\"main\":" + RED + "}},"
                    + "{\"seat\":2,\"ai\":true,\"name\":\"Forge AI\",\"deck\":{\"main\":" + GREEN + "}}]}";
            final HttpResponse<String> created = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/internal/matches"))
                    .header("Authorization", "Bearer " + SECRET).POST(HttpRequest.BodyPublishers.ofString(spec)).build(),
                    HttpResponse.BodyHandlers.ofString());
            AssertJUnit.assertEquals(created.body(), 201, created.statusCode());
            final long exp = System.currentTimeMillis() / 1000 + 3600;
            final String token = TbldSeatToken.sign(new TbldSeatToken.Claims("u1", "SAVE", 1, "u1"), exp - 3600, exp, SECRET);
            bot = new TbldBot(http, port, "SAVE", token, 1);
            final long deadline = System.currentTimeMillis() + 120000;
            while (System.currentTimeMillis() < deadline && bot.maxTurn < 6 && !bot.gameOver) {
                Thread.sleep(200);
            }
            AssertJUnit.assertTrue("the game didn't get going\n" + bot.summary(), bot.maxTurn >= 6 && !bot.gameOver);

            final Game original = server.getOnlineMatch("SAVE").getHostedMatch().getGame();
            // The server stops in the middle of the game; the save stays
            bot.close();
            bot = null;
            server.stop();
            Thread.sleep(500);
            TbldMatchSave.flush();
            final Path file = dir.resolve("SAVE.json");
            AssertJUnit.assertTrue("no save was written", Files.exists(file));
            AssertJUnit.assertTrue("no earlier save was kept", Files.exists(dir.resolve("SAVE.json.prev")));
            final JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            AssertJUnit.assertTrue(saved.get("gameRunning").getAsBoolean());
            final int logged = saved.getAsJsonArray("log").size();
            AssertJUnit.assertTrue("the save has no record of the game", logged > 10);

            // A new server carries the match on and rebuilds the game to where it was
            second = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
            second.start(0);
            final TbldOnlineMatch m = second.getOnlineMatch("SAVE");
            AssertJUnit.assertNotNull("the saved match wasn't loaded", m);
            final long until = System.currentTimeMillis() + 120000;
            TbldReplay rec = null;
            while (System.currentTimeMillis() < until) {
                final Game g = m.getHostedMatch() == null ? null : m.getHostedMatch().getGame();
                rec = g == null ? null : g.getTbldReplay();
                if (rec != null && !rec.isReplaying()) {
                    break;
                }
                Thread.sleep(100);
            }
            AssertJUnit.assertNotNull("the game wasn't rebuilt", rec);
            final Game rebuilt = m.getHostedMatch().getGame();
            AssertJUnit.assertEquals("the rebuilt game left the record early\nORIGINAL\n" + logOf(original) + "\nREBUILT\n" + logOf(rebuilt) + "\nSAVED\n" + saved.getAsJsonArray("log").toString().replace("},{", "},\n{"),
                    "end of the log", rec.getWentLiveWhy());
            AssertJUnit.assertTrue("not every saved entry was replayed", rec.entries().size() >= logged);
        } finally {
            System.clearProperty("tbld.saveDir");
            if (bot != null) {
                bot.close();
            }
            server.stop();
            if (second != null) {
                second.stop();
            }
        }
    }

    private static long thornadoes(final forge.game.Game g) {
        return g.getRegisteredPlayers().get(1).getRegisteredPlayer().getDeck().getMain().toFlatList().stream()
                .filter(c -> "Thornado".equals(c.getName())).count();
    }

    /**
     * TumbleBot sideboards between games (Brett, 2026-12-31), says nothing of its swaps in the game log, and a game
     * rebuilt after a restart has the swapped deck.
     */
    @Test(timeOut = 300000)
    public void theAisSideboardingSurvivesARestart() throws Exception {
        final Path dir = Files.createTempDirectory("tbld-saves");
        System.setProperty("tbld.saveDir", dir.toString());
        TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        TbldWebServer second = null;
        TbldBot bot = null;
        try {
            final int port = server.start(0);
            final HttpClient http = HttpClient.newHttpClient();
            final String artifacts = "[{\"name\":\"Mountain\",\"count\":17,\"art\":69},{\"name\":\"Alpha Myr\",\"count\":12},"
                    + "{\"name\":\"Arcbound Worker\",\"count\":11}]";
            final String green = "[{\"name\":\"Forest\",\"count\":17,\"art\":11},{\"name\":\"Young Wolf\",\"count\":15},"
                    + "{\"name\":\"Stand Together\",\"count\":8}]";
            final String spec = "{\"matchId\":\"SIDE\",\"bestOf\":3,\"disconnectSeconds\":180,\"players\":["
                    + "{\"seat\":1,\"userId\":\"u1\",\"name\":\"Ann\",\"deck\":{\"main\":" + artifacts + "}},"
                    + "{\"seat\":2,\"ai\":true,\"name\":\"Forge AI\",\"deck\":{\"main\":" + green
                    + ",\"sideboard\":[{\"name\":\"Thornado\",\"count\":4}]}}]}";
            final HttpResponse<String> created = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/internal/matches"))
                    .header("Authorization", "Bearer " + SECRET).POST(HttpRequest.BodyPublishers.ofString(spec)).build(),
                    HttpResponse.BodyHandlers.ofString());
            AssertJUnit.assertEquals(created.body(), 201, created.statusCode());
            final long exp = System.currentTimeMillis() / 1000 + 3600;
            final String token = TbldSeatToken.sign(new TbldSeatToken.Claims("u1", "SIDE", 1, "u1"), exp - 3600, exp, SECRET);
            bot = new TbldBot(http, port, "SIDE", token, 1);
            long deadline = System.currentTimeMillis() + 120000;
            while (System.currentTimeMillis() < deadline && (bot.state == null || bot.maxTurn < 1)) {
                Thread.sleep(100);
            }
            final Game first = server.getOnlineMatch("SIDE").getHostedMatch().getGame();
            AssertJUnit.assertEquals("game 1 is the deck as registered", 0, thornadoes(first));
            bot.concede();
            Game game = first;
            while (System.currentTimeMillis() < deadline
                    && (game == null || game == first || game.getPhaseHandler().getTurn() < 3)) {
                Thread.sleep(100);
                game = server.getOnlineMatch("SIDE").getHostedMatch().getGame();
            }
            AssertJUnit.assertTrue("game 2 didn't get going\n" + bot.summary(), game != first && game.getPhaseHandler().getTurn() >= 3);
            final long swapped = thornadoes(game);
            AssertJUnit.assertTrue("TumbleBot didn't sideboard\n" + logOf(game), swapped > 0);
            AssertJUnit.assertFalse("its swaps are its own", logOf(game).contains("studied the deck"));

            bot.close();
            bot = null;
            server.stop();
            Thread.sleep(500);
            TbldMatchSave.flush();
            second = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
            second.start(0);
            final TbldOnlineMatch m = second.getOnlineMatch("SIDE");
            AssertJUnit.assertNotNull("the saved match wasn't loaded", m);
            deadline = System.currentTimeMillis() + 120000;
            TbldReplay rec = null;
            while (System.currentTimeMillis() < deadline) {
                final Game g = m.getHostedMatch() == null ? null : m.getHostedMatch().getGame();
                rec = g == null ? null : g.getTbldReplay();
                if (rec != null && !rec.isReplaying()) {
                    break;
                }
                Thread.sleep(100);
            }
            AssertJUnit.assertNotNull("the game wasn't rebuilt", rec);
            final Game rebuilt = m.getHostedMatch().getGame();
            AssertJUnit.assertEquals(logOf(rebuilt), "end of the log", rec.getWentLiveWhy());
            AssertJUnit.assertEquals(swapped, thornadoes(rebuilt));
        } finally {
            System.clearProperty("tbld.saveDir");
            if (bot != null) {
                bot.close();
            }
            server.stop();
            if (second != null) {
                second.stop();
            }
        }
    }
}
