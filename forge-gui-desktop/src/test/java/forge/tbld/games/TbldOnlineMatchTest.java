package forge.tbld.games;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import forge.ai.AITest;
import forge.tbld.server.TbldOnlineMatch;
import forge.tbld.server.TbldSeatToken;
import forge.tbld.server.TbldWebServer;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * Online play as the site's {@code docs/game-server-api.md} specifies it: the internal API with the shared
 * secret, seat tokens, matches with decks from the site played at the same time, best of three, the events
 * posted to the site (retried when it fails), the chess clock and the disconnect rule.
 */
public class TbldOnlineMatchTest extends AITest {

    private static final String SECRET = "test-secret";

    private static final String RED = "[{\"name\":\"Mountain\",\"count\":17,\"art\":69},{\"name\":\"Goblin Wardriver\",\"count\":12},"
            + "{\"name\":\"Searing Touch\",\"count\":11}]";
    private static final String GREEN = "[{\"name\":\"Forest\",\"count\":17,\"art\":11},{\"name\":\"Young Wolf\",\"count\":12},"
            + "{\"name\":\"Sacred Wolf\",\"count\":11}]";

    @Test(timeOut = 120000)
    public void internalApiAndSeatTokens() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        try {
            final String spec = spec("m1", 1, null, 180, RED, GREEN, sink.url());
            AssertJUnit.assertEquals(401, call(http, port, "POST", "/internal/matches", spec, null).statusCode());
            AssertJUnit.assertEquals(401, call(http, port, "POST", "/internal/matches", spec, "wrong").statusCode());
            final HttpResponse<String> unknown = call(http, port, "POST", "/internal/matches",
                    spec("m0", 1, null, 180, RED.replace("Searing Touch", "No Such Card"), GREEN, sink.url()), SECRET);
            AssertJUnit.assertEquals(unknown.body(), 400, unknown.statusCode());
            AssertJUnit.assertEquals("[\"No Such Card\"]", JsonParser.parseString(unknown.body()).getAsJsonObject().get("unknownCards").toString());
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", spec, SECRET).statusCode());
            AssertJUnit.assertEquals("a repeated call is accepted", 200, call(http, port, "POST", "/internal/matches", spec, SECRET).statusCode());
            AssertJUnit.assertEquals("{\"matches\":1}", call(http, port, "GET", "/internal/health", null, SECRET).body());

            final HttpResponse<String> page = call(http, port, "GET", "/match/m1", null, null);
            AssertJUnit.assertEquals(200, page.statusCode());
            AssertJUnit.assertTrue(page.body().contains("onlineMatch"));
            AssertJUnit.assertEquals("no playtest table without the flag", 404, call(http, port, "GET", "/", null, null).statusCode());
            AssertJUnit.assertTrue("?seat=N is refused without the playtest flag", listen(http, port, "seat=1").closedWithin(5));

            final long now = System.currentTimeMillis() / 1000;
            final Listener wrongUser = listen(http, port, "match=m1&token=" + token("someone-else", "m1", 1, now + 3600, SECRET));
            final Listener wrongKey = listen(http, port, "match=m1&token=" + token("u1", "m1", 1, now + 3600, "other-secret"));
            final Listener expired = listen(http, port, "match=m1&token=" + token("u1", "m1", 1, now - 1, SECRET));
            final Listener noMatch = listen(http, port, "match=nope&token=" + token("u1", "nope", 1, now + 3600, SECRET));
            for (final Listener l : List.of(wrongUser, wrongKey, expired)) {
                AssertJUnit.assertTrue(l.closedWithin(5));
                AssertJUnit.assertEquals("token", l.first("refused").get("reason").getAsString());
                AssertJUnit.assertEquals("https://site.test/matches/m1", l.first("refused").get("returnUrl").getAsString());
            }
            AssertJUnit.assertTrue(noMatch.closedWithin(5));
            AssertJUnit.assertEquals("unknown", noMatch.first("refused").get("reason").getAsString());
            // A spectator is refused where the site didn't allow watching (ranked and league matches)
            final Listener watcher = listen(http, port, "match=m1&token=" + forge.tbld.server.TbldSeatToken.sign(
                    new forge.tbld.server.TbldSeatToken.Claims("viewer", "m1", 0, "", true), now, now + 3600, SECRET));
            AssertJUnit.assertTrue(watcher.closedWithin(5));
            AssertJUnit.assertEquals("nowatch", watcher.first("refused").get("reason").getAsString());

            // A second connection for a seat replaces the first
            final Listener first = listen(http, port, "match=m1&token=" + token("u1", "m1", 1, now + 3600, SECRET));
            AssertJUnit.assertTrue(waitFor(() -> first.first("hello") != null, 5));
            AssertJUnit.assertTrue(first.first("hello").get("online").getAsBoolean());
            // A tournament match tells the client where to send the players after the match (the end-of-match popup's button)
            AssertJUnit.assertEquals("https://site.test/tournaments/t1", first.first("hello").get("tournamentUrl").getAsString());
            // Avatars by player name: Ann has one, Bo none (the client shows initials)
            final JsonObject avatars = first.first("hello").getAsJsonObject("avatars");
            AssertJUnit.assertEquals("https://site.test/api/avatars/ann", avatars.get("Ann").getAsString());
            AssertJUnit.assertFalse(avatars.has("Bo"));
            final Listener second = listen(http, port, "match=m1&token=" + token("u1", "m1", 1, now + 3600, SECRET));
            AssertJUnit.assertTrue(first.closedWithin(5));
            AssertJUnit.assertNotNull(first.first("replaced"));
            AssertJUnit.assertTrue(waitFor(() -> second.first("hello") != null, 5));
            AssertJUnit.assertFalse(second.closed.isDone());

            AssertJUnit.assertEquals(204, call(http, port, "DELETE", "/internal/matches/m1", null, SECRET).statusCode());
            AssertJUnit.assertTrue(second.closedWithin(5));
            AssertJUnit.assertNotNull(second.first("cancelled"));
            AssertJUnit.assertEquals(404, call(http, port, "DELETE", "/internal/matches/m1", null, SECRET).statusCode());
            AssertJUnit.assertEquals("{\"matches\":0}", call(http, port, "GET", "/internal/health", null, SECRET).body());
            Thread.sleep(500);
            AssertJUnit.assertTrue("a cancelled match posts no events: " + sink.events, sink.events.isEmpty());
        } finally {
            server.stop();
            sink.stop();
        }
    }

    @Test(timeOut = 300000)
    public void twoMatchesAtOnceWithResultsPostedToTheSite() throws Exception {
        // The site fails the first event; it is posted again
        final Sink sink = new Sink(1);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot a1 = null;
        TbldBot a2 = null;
        TbldBot b1 = null;
        TbldBot b2 = null;
        try {
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", spec("A", 3, null, 180, RED, GREEN, sink.url()), SECRET).statusCode());
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", spec("B", 1, null, 180, GREEN, RED, sink.url()), SECRET).statusCode());
            final long exp = System.currentTimeMillis() / 1000 + 3600;
            a1 = new TbldBot(http, port, "A", token("u1", "A", 1, exp, SECRET), 1);
            a2 = new TbldBot(http, port, "A", token("u2", "A", 2, exp, SECRET), 2);
            b1 = new TbldBot(http, port, "B", token("u1", "B", 1, exp, SECRET), 1);
            b2 = new TbldBot(http, port, "B", token("u2", "B", 2, exp, SECRET), 2);
            AssertJUnit.assertEquals("{\"matches\":2}", call(http, port, "GET", "/internal/health", null, SECRET).body());

            // In A (best of three) seat 2 concedes every game; in B (best of one) seat 1 does
            final long deadline = System.currentTimeMillis() + 240000;
            while (System.currentTimeMillis() < deadline && (sink.of("A", "match_ended") == null || sink.of("B", "match_ended") == null)) {
                concedeWhilePlaying(a2, sink.all("A", "game_ended").size(), sink.of("A", "match_ended") == null);
                concedeWhilePlaying(b1, sink.all("B", "game_ended").size(), sink.of("B", "match_ended") == null);
                Thread.sleep(500);
            }
            final boolean ended = sink.of("A", "match_ended") != null && sink.of("B", "match_ended") != null;
            final String report = ended ? "" : "\nevents: " + sink.events + "\n" + a1.summary() + "\n" + a2.summary()
                    + "\nresults: " + a1.results + threads();
            AssertJUnit.assertNotNull("match A did not end" + report, sink.of("A", "match_ended"));
            AssertJUnit.assertNotNull("match B did not end" + report, sink.of("B", "match_ended"));

            AssertJUnit.assertEquals(List.of("match_started", "game_ended", "game_ended", "match_ended"), types(sink.all("A", null)));
            final List<JsonObject> gamesA = sink.all("A", "game_ended");
            for (int g = 0; g < 2; g++) {
                AssertJUnit.assertEquals(g + 1, gamesA.get(g).get("game").getAsInt());
                AssertJUnit.assertEquals(1, gamesA.get(g).get("winnerSeat").getAsInt());
                AssertJUnit.assertEquals("concede", gamesA.get(g).get("reason").getAsString());
                AssertJUnit.assertTrue("a game's log is posted", gamesA.get(g).getAsJsonArray("log").size() > 0);
                AssertJUnit.assertTrue("who was Player One is posted", gamesA.get(g).has("firstSeat"));
                AssertJUnit.assertEquals(16, gamesA.get(g).get("emblems").getAsString().length());
                AssertJUnit.assertTrue("both decks are posted", gamesA.get(g).getAsJsonArray("decks").get(1).getAsJsonObject().getAsJsonArray("main").size() > 0);
            }
            AssertJUnit.assertEquals(1, sink.of("A", "match_ended").get("winnerSeat").getAsInt());
            AssertJUnit.assertEquals("concede", sink.of("A", "match_ended").get("reason").getAsString());

            AssertJUnit.assertEquals(List.of("match_started", "game_ended", "match_ended"), types(sink.all("B", null)));
            AssertJUnit.assertEquals(2, sink.of("B", "game_ended").get("winnerSeat").getAsInt());
            AssertJUnit.assertEquals(2, sink.of("B", "match_ended").get("winnerSeat").getAsInt());
            AssertJUnit.assertTrue("every event carries the secret", sink.auth.stream().allMatch(("Bearer " + SECRET)::equals));

            // The players are told each result; the last says the match is over
            final TbldBot seat1 = a1;
            AssertJUnit.assertTrue(waitFor(() -> seat1.results.size() == 2, 5));
            AssertJUnit.assertFalse(a1.results.get(0).get("matchOver").getAsBoolean());
            AssertJUnit.assertTrue(a1.results.get(1).get("matchOver").getAsBoolean());
            AssertJUnit.assertEquals("[2,0]", a1.results.get(1).getAsJsonArray("wins").toString());
            AssertJUnit.assertEquals("{\"matches\":0}", call(http, port, "GET", "/internal/health", null, SECRET).body());
            AssertJUnit.assertTrue("errors: " + a1.errors + a2.errors + b1.errors + b2.errors,
                    a1.errors.isEmpty() && a2.errors.isEmpty() && b1.errors.isEmpty() && b2.errors.isEmpty());
        } finally {
            for (final TbldBot b : new TbldBot[] { a1, a2, b1, b2 }) {
                if (b != null) {
                    b.close();
                }
            }
            server.stop();
            sink.stop();
        }
    }

    /** Play vs AI: seat 2 is Forge's AI (no user, no browser); it plays its deck and the result reaches the site. */
    @Test(timeOut = 300000)
    public void aiOpponentPlaysItsDeck() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot p1 = null;
        try {
            final String spec = spec("AI", 1, null, 180, RED, GREEN, sink.url())
                    .replace("{\"seat\":2,\"userId\":\"u2\",\"name\":\"Bo\"", "{\"seat\":2,\"ai\":true,\"name\":\"Forge AI\"");
            final HttpResponse<String> created = call(http, port, "POST", "/internal/matches", spec, SECRET);
            AssertJUnit.assertEquals(created.body(), 201, created.statusCode());
            final long exp = System.currentTimeMillis() / 1000 + 3600;
            // Nobody can take the AI's seat
            final Listener intruder = listen(http, port, "match=AI&token=" + token("u2", "AI", 2, exp, SECRET));
            AssertJUnit.assertTrue(intruder.closedWithin(5));
            AssertJUnit.assertEquals("token", intruder.first("refused").get("reason").getAsString());

            // The game starts as soon as the one person connects
            p1 = new TbldBot(http, port, "AI", token("u1", "AI", 1, exp, SECRET), 1);
            AssertJUnit.assertTrue("events: " + sink.events, waitFor(() -> sink.of("AI", "match_started") != null, 30));
            final TbldBot bot = p1;
            // The AI casts its wolves (they cost G); the person concedes once it has, unless the game is already over
            final boolean aiCast = waitFor(() -> sink.of("AI", "game_ended") != null || aiCastAWolf(bot), 180);
            AssertJUnit.assertTrue("the AI never cast a creature\n" + bot.summary() + threads(), aiCast);
            if (sink.of("AI", "game_ended") == null) {
                bot.concede();
            }
            AssertJUnit.assertTrue("events: " + sink.events, waitFor(() -> sink.of("AI", "match_ended") != null, 30));
            final JsonObject game = sink.of("AI", "game_ended");
            AssertJUnit.assertTrue("the game log names the AI's spells: " + game,
                    game.getAsJsonArray("log").toString().contains("Wolf"));
            AssertJUnit.assertNotNull(sink.of("AI", "match_ended").get("winnerSeat"));
            AssertJUnit.assertTrue("errors: " + p1.errors, p1.errors.isEmpty());
            // No clock: both players get a count-up timer, and the AI's runs while it thinks (Brett, 2026-12-16)
            final JsonObject up = p1.matchMessages.stream().filter(m -> "elapsed".equals(m.get("t").getAsString()))
                    .reduce((x, y) -> y).orElse(null);
            AssertJUnit.assertNotNull("no elapsed message", up);
            AssertJUnit.assertTrue("the AI's time never counted: " + up, up.get("opp").getAsLong() > 0);
        } finally {
            if (p1 != null) {
                p1.close();
            }
            server.stop();
            sink.stop();
        }
    }

    /** A person's timer runs only while the game waits for them to decide, not while they auto-yield (Brett, 2026-12-20). */
    @Test(timeOut = 300000)
    public void timerStopsWhileYielding() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot p1 = null;
        try {
            final String spec = spec("YT", 1, null, 180, RED, GREEN, sink.url())
                    .replace("{\"seat\":2,\"userId\":\"u2\",\"name\":\"Bo\"", "{\"seat\":2,\"ai\":true,\"name\":\"Forge AI\"");
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", spec, SECRET).statusCode());
            final long exp = System.currentTimeMillis() / 1000 + 3600;
            p1 = new TbldBot(http, port, "YT", token("u1", "YT", 1, exp, SECRET), 1);
            p1.yieldScript = true;
            p1.setPref("holdPriority", new com.google.gson.JsonPrimitive(false)); // held priority stops over Yield all
            final TbldBot bot = p1;
            final boolean yielded = waitFor(() -> bot.yieldTurn >= 0 && bot.maxTurn > bot.yieldTurn, 60);
            AssertJUnit.assertTrue("seat 1 never yielded for a turn (" + bot.yieldTurn + ", " + bot.maxTurn + ")\n" + bot.summary()
                    + bot.errors + bot.matchMessages + sink.events + threads(), yielded);
            AssertJUnit.assertTrue("Yield all never showed as on", bot.sawYieldOn);
            AssertJUnit.assertTrue("the timer ran " + bot.elapsedRanWhileYielding + " times while yielding " + bot.elapsedDebug, bot.elapsedRanWhileYielding <= 1);
            bot.concede();
        } finally {
            if (p1 != null) {
                p1.close();
            }
            server.stop();
            sink.stop();
        }
    }

    /** A match between two AIs (two TumbleBots in a tournament) starts by itself and plays: it once crashed as its first game began. */
    @Test(timeOut = 120000)
    public void matchBetweenTwoAisPlaysItself() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        try {
            final String spec = spec("AIAI", 1, null, 180, RED, GREEN, sink.url())
                    .replace("{\"seat\":1,\"userId\":\"u1\",\"name\":\"Ann\"", "{\"seat\":1,\"ai\":true,\"name\":\"TumbleBot 1\"")
                    .replace("{\"seat\":2,\"userId\":\"u2\",\"name\":\"Bo\"", "{\"seat\":2,\"ai\":true,\"name\":\"TumbleBot 2\"");
            final HttpResponse<String> created = call(http, port, "POST", "/internal/matches", spec, SECRET);
            AssertJUnit.assertEquals(created.body(), 201, created.statusCode());
            AssertJUnit.assertTrue("events: " + sink.events, waitFor(() -> sink.of("AIAI", "match_started") != null, 30));
            // Each has had a turn: the game is being played
            final TbldOnlineMatch m = server.getOnlineMatch("AIAI");
            AssertJUnit.assertTrue("the AIs aren't playing" + threads(), waitFor(() -> m.getHostedMatch() != null
                    && m.getHostedMatch().getGame() != null && m.getHostedMatch().getGame().getPhaseHandler().getTurn() >= 3, 80));
            AssertJUnit.assertEquals(200, call(http, port, "DELETE", "/internal/matches/AIAI", null, SECRET).statusCode());
        } finally {
            server.stop();
            sink.stop();
        }
    }

    /** An endless match between two AIs (an admin watching TumbleBot) goes on to a second game in the same match; a human can't be in one. */
    @Test(timeOut = 240000)
    public void endlessMatchBetweenTwoAisKeepsPlaying() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        final boolean waited = forge.ai.TumbleBotPace.waits;
        forge.ai.TumbleBotPace.waits = false; // the pauses are tested in TbldPaceTest
        try {
            final String ais = spec("ENDLESS", 1, null, 180, RED, GREEN, sink.url())
                    .replace("{\"seat\":1,\"userId\":\"u1\",\"name\":\"Ann\"", "{\"seat\":1,\"ai\":true,\"name\":\"TumbleBot 1\"")
                    .replace("{\"seat\":2,\"userId\":\"u2\",\"name\":\"Bo\"", "{\"seat\":2,\"ai\":true,\"name\":\"TumbleBot 2\"");
            final String withPerson = spec("ENDLESS2", 1, null, 180, RED, GREEN, sink.url()).replace("\"bestOf\":1", "\"bestOf\":1,\"endless\":true");
            AssertJUnit.assertEquals(400, call(http, port, "POST", "/internal/matches", withPerson, SECRET).statusCode());
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", ais.replace("\"bestOf\":1", "\"bestOf\":1,\"endless\":true"), SECRET).statusCode());
            AssertJUnit.assertTrue("events: " + sink.events, waitFor(() -> sink.of("ENDLESS", "game_ended") != null, 120));
            AssertJUnit.assertTrue("no second game: " + sink.events, waitFor(() -> sink.events.stream()
                    .filter(e -> "game_ended".equals(str(e, "type")) && "ENDLESS".equals(str(e, "matchId"))).count() >= 2, 120));
            AssertJUnit.assertNull("the match ended", sink.of("ENDLESS", "match_ended"));
            final int deleted = call(http, port, "DELETE", "/internal/matches/ENDLESS", null, SECRET).statusCode();
            AssertJUnit.assertTrue("deleted: " + deleted, deleted == 200 || deleted == 204); // 200 with the game in progress
        } finally {
            forge.ai.TumbleBotPace.waits = waited;
            server.stop();
            sink.stop();
        }
    }

    /** An endless match of best-of-three matches plays on past three games without ending, and a deck taken to a new match is whole again. */
    @Test(timeOut = 360000)
    public void endlessBestOfThreeKeepsPlayingMatchAfterMatch() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        final boolean waited = forge.ai.TumbleBotPace.waits;
        forge.ai.TumbleBotPace.waits = false;
        try {
            final String ais = spec("ENDLESS3", 3, null, 180, RED, GREEN, sink.url())
                    .replace("{\"seat\":1,\"userId\":\"u1\",\"name\":\"Ann\"", "{\"seat\":1,\"ai\":true,\"name\":\"TumbleBot 1\"")
                    .replace("{\"seat\":2,\"userId\":\"u2\",\"name\":\"Bo\"", "{\"seat\":2,\"ai\":true,\"name\":\"TumbleBot 2\"");
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", ais.replace("\"bestOf\":3", "\"bestOf\":3,\"endless\":true"), SECRET).statusCode());
            AssertJUnit.assertTrue("fewer than 4 games: " + sink.events, waitFor(() -> sink.events.stream()
                    .filter(e -> "game_ended".equals(str(e, "type")) && "ENDLESS3".equals(str(e, "matchId"))).count() >= 4, 300));
            AssertJUnit.assertNull("the match ended", sink.of("ENDLESS3", "match_ended"));
            call(http, port, "DELETE", "/internal/matches/ENDLESS3", null, SECRET);
        } finally {
            forge.ai.TumbleBotPace.waits = waited;
            server.stop();
            sink.stop();
        }
    }

    private static final String PINES = "[{\"name\":\"Elder Pines\",\"count\":40}]";

    /** The first {"key", "c"} mana option the board offers on a permanent (the colour symbols on the card), or null. */
    private static JsonObject manaOption(final com.google.gson.JsonElement e, final String color) {
        if (e.isJsonObject()) {
            final JsonObject o = e.getAsJsonObject();
            if (o.has("mana") && o.get("mana").isJsonArray() && o.has("id") && o.has("name")) {
                for (final com.google.gson.JsonElement x : o.getAsJsonArray("mana")) {
                    if (color.equals(x.getAsJsonObject().get("c").getAsString())) {
                        final JsonObject r = x.getAsJsonObject().deepCopy();
                        r.addProperty("card", o.get("id").getAsInt());
                        return r;
                    }
                }
            }
            for (final String k : o.keySet()) {
                final JsonObject r = manaOption(o.get(k), color);
                if (r != null) {
                    return r;
                }
            }
        } else if (e.isJsonArray()) {
            for (final com.google.gson.JsonElement x : e.getAsJsonArray()) {
                final JsonObject r = manaOption(x, color);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    /** A colour symbol on a two-colour land: one click taps it for that colour, with no colour question. */
    @Test(timeOut = 120000)
    public void manaSymbolOnTheCardPicksTheColor() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot p1 = null;
        try {
            final String spec = spec("MP", 1, null, 180, PINES, PINES, sink.url())
                    .replace("{\"seat\":2,\"userId\":\"u2\",\"name\":\"Bo\"", "{\"seat\":2,\"ai\":true,\"name\":\"Forge AI\"");
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", spec, SECRET).statusCode());
            p1 = new TbldBot(http, port, "MP", token("u1", "MP", 1, System.currentTimeMillis() / 1000 + 3600, SECRET), 1);
            p1.thinkMillis = 250; // leaves time for the test's own click
            final TbldBot bot = p1;
            AssertJUnit.assertTrue("no Elder Pines with colour symbols\n" + bot.summary(), waitFor(
                    () -> bot.state != null && manaOption(bot.state, "U") != null, 90));
            final JsonObject opt = manaOption(bot.state, "U");
            AssertJUnit.assertNotNull(manaOption(bot.state, "G"));
            final JsonObject o = new JsonObject();
            o.addProperty("t", "act");
            o.addProperty("m", "manaPick");
            o.addProperty("id", opt.get("card").getAsInt());
            o.addProperty("key", opt.get("key").getAsString());
            o.addProperty("c", "U");
            // A click counts only while the bot has a prompt open (the bot passes within a moment, and on the AI's turn it has
            // none): send it until one lands
            AssertJUnit.assertTrue("no blue mana in the pool\n" + bot.summary() + "\n" + bot.prompt,
                    waitFor(() -> {
                        bot.sendMessage(o);
                        return bot.state.toString().contains("\"mana\":{\"U\":1}");
                    }, 30));
            bot.concede();
        } finally {
            if (p1 != null) {
                p1.close();
            }
            server.stop();
            sink.stop();
        }
    }

    /** Whether a wolf is on the AI's battlefield in the bot's latest board. */
    /** The TumbleBot button: while on, the AI plays for the person (their lands keep coming); switched off, it gives the seat back. */
    @Test(timeOut = 300000)
    public void tumbleBotButtonPlaysForThePerson() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot p1 = null;
        try {
            final String spec = spec("TB", 1, null, 180, RED, GREEN, sink.url())
                    .replace("{\"seat\":2,\"userId\":\"u2\",\"name\":\"Bo\"", "{\"seat\":2,\"ai\":true,\"name\":\"TumbleBot\"");
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", spec, SECRET).statusCode());
            p1 = new TbldBot(http, port, "TB", token("u1", "TB", 1, System.currentTimeMillis() / 1000 + 3600, SECRET), 1);
            final TbldBot bot = p1;
            AssertJUnit.assertTrue("events: " + sink.events, waitFor(() -> bot.state != null && bot.state.has("players"), 60));
            final JsonObject on = new JsonObject();
            on.addProperty("t", "act");
            on.addProperty("m", "bot");
            on.addProperty("id", 1);
            bot.sendMessage(on);
            AssertJUnit.assertTrue("TumbleBot never switched on\n" + bot.summary(), waitFor(() -> bot.state.has("bot") && bot.state.get("bot").getAsBoolean(), 60));
            // The person's bot only answers prompts, and gets none now: four lands are TumbleBot's doing
            final boolean played = waitFor(() -> sink.of("TB", "game_ended") != null || lands(bot.state, true) >= 4, 200);
            AssertJUnit.assertTrue("TumbleBot didn't play the person's lands\n" + bot.summary() + threads(), played);
            if (sink.of("TB", "game_ended") == null) {
                final JsonObject off = on.deepCopy();
                off.addProperty("id", 0);
                bot.sendMessage(off);
                AssertJUnit.assertTrue("TumbleBot never switched off\n" + bot.summary(), waitFor(() -> sink.of("TB", "game_ended") != null || !bot.state.get("bot").getAsBoolean(), 60));
                bot.concede();
            }
            AssertJUnit.assertTrue("events: " + sink.events, waitFor(() -> sink.of("TB", "match_ended") != null, 30));
            AssertJUnit.assertTrue("errors: " + p1.errors, p1.errors.isEmpty());
        } finally {
            if (p1 != null) {
                p1.close();
            }
            server.stop();
            sink.stop();
        }
    }

    /** How many lands this seat's player (or the opponent) has on the battlefield in a snapshot. */
    private static int lands(final JsonObject st, final boolean mine) {
        int n = 0;
        if (st != null && st.has("players")) {
            for (final com.google.gson.JsonElement pe : st.getAsJsonArray("players")) {
                final JsonObject p = pe.getAsJsonObject();
                if ((p.get("id").getAsInt() == st.get("me").getAsInt()) == mine) {
                    for (final com.google.gson.JsonElement ce : p.getAsJsonArray("battlefield")) {
                        final JsonObject c = ce.getAsJsonObject();
                        if (c.has("type") && c.get("type").getAsString().contains("Land")) {
                            n++;
                        }
                    }
                }
            }
        }
        return n;
    }

    private static boolean aiCastAWolf(final TbldBot bot) {
        final JsonObject st = bot.state;
        return st != null && st.toString().contains("Wolf");
    }

    @Test(timeOut = 60000)
    public void concedingTheMatchEndsItForTheOpponent() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot h1 = null;
        try {
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches",
                    spec("H", 3, null, 180, RED, GREEN, sink.url()).replace("\"disconnectSeconds\"", "\"readySeconds\":600,\"disconnectSeconds\""), SECRET).statusCode());
            h1 = new TbldBot(http, port, "H", token("u1", "H", 1, System.currentTimeMillis() / 1000 + 3600, SECRET), 1);
            final JsonObject o = new JsonObject();
            o.addProperty("t", "act");
            o.addProperty("m", "concedeMatch");
            h1.sendMessage(o);
            AssertJUnit.assertTrue("events: " + sink.events, waitFor(() -> sink.of("H", "match_ended") != null, 20));
            AssertJUnit.assertEquals(2, sink.of("H", "match_ended").get("winnerSeat").getAsInt());
            AssertJUnit.assertEquals("concede", sink.of("H", "match_ended").get("reason").getAsString());
            final TbldBot bot = h1;
            AssertJUnit.assertTrue(waitFor(() -> bot.results.size() == 1 && bot.results.get(0).get("matchOver").getAsBoolean(), 5));
        } finally {
            if (h1 != null) {
                h1.close();
            }
            server.stop();
            sink.stop();
        }
    }

    /** Rematch (Brett, 2027-01-02): offered in a match that isn't competitive; one player pressing shows on the other's popup, both sends them on. */
    @Test(timeOut = 60000)
    public void rematchNeedsBothPlayersAndIsNotOfferedInCompetitiveMatches() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot h1 = null;
        TbldBot h2 = null;
        try {
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches",
                    spec("R", 1, null, 180, RED, GREEN, sink.url()), SECRET).statusCode());
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches",
                    spec("C", 1, null, 180, RED, GREEN, sink.url()).replace("\"matchId\"", "\"competitive\":true,\"matchId\""), SECRET).statusCode());
            h1 = new TbldBot(http, port, "R", token("u1", "R", 1, System.currentTimeMillis() / 1000 + 3600, SECRET), 1);
            h2 = new TbldBot(http, port, "R", token("u2", "R", 2, System.currentTimeMillis() / 1000 + 3600, SECRET), 2);
            final TbldBot a = h1;
            final TbldBot b = h2;
            final JsonObject concede = new JsonObject();
            concede.addProperty("t", "act");
            concede.addProperty("m", "concedeMatch");
            a.sendMessage(concede);
            AssertJUnit.assertTrue(waitFor(() -> b.results.size() == 1 && b.results.get(0).get("matchOver").getAsBoolean(), 20));
            final JsonObject press = new JsonObject();
            press.addProperty("t", "rematch");
            a.sendMessage(press);
            AssertJUnit.assertTrue("the other player is told", waitFor(() -> b.matchMessages.stream().anyMatch(m -> "rematch".equals(m.get("t").getAsString())
                    && m.get("pressed").getAsJsonArray().get(0).getAsBoolean() && !m.get("pressed").getAsJsonArray().get(1).getAsBoolean() && !m.has("go")), 10));
            b.sendMessage(press);
            AssertJUnit.assertTrue("both pressed: go", waitFor(() -> a.matchMessages.stream().anyMatch(m -> "rematch".equals(m.get("t").getAsString()) && m.has("go")), 10));
            // A competitive match offers none and ignores the press
            final TbldBot c1 = new TbldBot(http, port, "C", token("u1", "C", 1, System.currentTimeMillis() / 1000 + 3600, SECRET), 1);
            try {
                c1.sendMessage(concede);
                AssertJUnit.assertTrue(waitFor(() -> c1.results.size() == 1, 20));
                c1.sendMessage(press);
                Thread.sleep(500);
                AssertJUnit.assertTrue(c1.matchMessages.stream().noneMatch(m -> "rematch".equals(m.get("t").getAsString())));
            } finally {
                c1.close();
            }
        } finally {
            if (h1 != null) {
                h1.close();
            }
            if (h2 != null) {
                h2.close();
            }
            server.stop();
            sink.stop();
        }
    }

    /** A Grand Final: best of 5 where seat 1 starts a game up, so two games seat 2 concedes end it 3-0. */
    @Test(timeOut = 120000)
    public void headStartCountsTowardTheMatch() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot h1 = null, h2 = null;
        try {
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches",
                    spec("G", 5, null, 180, RED, GREEN, sink.url()).replace("\"bestOf\":5", "\"bestOf\":5,\"wins\":[1,0]"),
                    SECRET).statusCode());
            h1 = new TbldBot(http, port, "G", token("u1", "G", 1, System.currentTimeMillis() / 1000 + 3600, SECRET), 1);
            h2 = new TbldBot(http, port, "G", token("u2", "G", 2, System.currentTimeMillis() / 1000 + 3600, SECRET), 2);
            final TbldBot loser = h2;
            AssertJUnit.assertTrue("events: " + sink.events, waitFor(() -> {
                concedeWhilePlaying(loser, loser.results.size(), sink.of("G", "match_ended") == null);
                return sink.of("G", "match_ended") != null;
            }, 90));
            AssertJUnit.assertEquals(1, sink.of("G", "match_ended").get("winnerSeat").getAsInt());
            AssertJUnit.assertTrue(waitFor(() -> loser.results.size() == 2, 10));
            AssertJUnit.assertEquals("[3,0]", loser.results.get(1).get("wins").toString());
        } finally {
            if (h1 != null) {
                h1.close();
            }
            if (h2 != null) {
                h2.close();
            }
            server.stop();
            sink.stop();
        }
    }

    @Test(timeOut = 180000)
    public void clockAndDisconnectRule() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot c1 = null;
        TbldBot d1 = null;
        try {
            // C: four seconds each; seat 2 connects and never answers
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", spec("C", 1, 4, 180, RED, GREEN, sink.url()), SECRET).statusCode());
            // D: seat 2 never connects; E: nobody does
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", spec("D", 1, null, 3, RED, GREEN, sink.url()), SECRET).statusCode());
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", spec("E", 1, null, 1, RED, GREEN, sink.url()), SECRET).statusCode());
            final long exp = System.currentTimeMillis() / 1000 + 3600;
            c1 = new TbldBot(http, port, "C", token("u1", "C", 1, exp, SECRET), 1);
            final Listener silent = listen(http, port, "match=C&token=" + token("u2", "C", 2, exp, SECRET));
            d1 = new TbldBot(http, port, "D", token("u1", "D", 1, exp, SECRET), 1);

            AssertJUnit.assertTrue("events: " + sink.events, waitFor(() -> sink.of("C", "match_ended") != null
                    && sink.of("D", "match_ended") != null && sink.of("E", "match_ended") != null, 120));

            AssertJUnit.assertEquals(1, sink.of("C", "game_ended").get("winnerSeat").getAsInt());
            AssertJUnit.assertEquals("timeout", sink.of("C", "game_ended").get("reason").getAsString());
            AssertJUnit.assertEquals("timeout", sink.of("C", "match_ended").get("reason").getAsString());
            AssertJUnit.assertTrue("the silent seat saw its clock run: " + silent.messages, silent.messages.stream()
                    .anyMatch(m -> "clock".equals(m.get("t").getAsString()) && "mine".equals(str(m, "running"))));
            AssertJUnit.assertTrue("the silent seat's clock ran out", silent.messages.stream()
                    .anyMatch(m -> "clock".equals(m.get("t").getAsString()) && m.get("mine").getAsLong() == 0));

            AssertJUnit.assertEquals("D never started: " + sink.all("D", null), List.of("match_ended"), types(sink.all("D", null)));
            AssertJUnit.assertEquals(1, sink.of("D", "match_ended").get("winnerSeat").getAsInt());
            AssertJUnit.assertEquals("disconnect", sink.of("D", "match_ended").get("reason").getAsString());

            AssertJUnit.assertEquals(List.of("match_ended"), types(sink.all("E", null)));
            AssertJUnit.assertTrue(sink.of("E", "match_ended").get("winnerSeat").isJsonNull());
            AssertJUnit.assertEquals("abandoned", sink.of("E", "match_ended").get("reason").getAsString());
        } finally {
            if (c1 != null) {
                c1.close();
            }
            if (d1 != null) {
                d1.close();
            }
            server.stop();
            sink.stop();
        }
    }

    @Test(timeOut = 240000)
    public void readyCountdownSideboardingAndMatchClock() throws Exception {
        final Sink sink = new Sink(0);
        final TbldWebServer server = new TbldWebServer(2, seat -> TbldWebServer.testDeck(), SECRET, false);
        final int port = server.start(0);
        final HttpClient http = HttpClient.newHttpClient();
        TbldBot f1 = null;
        TbldBot f2 = null;
        TbldBot g1 = null;
        try {
            // F: best of 3 with a long ready countdown, a 10-minute match clock and 3 seconds to sideboard
            final String sideboard = "[{\"name\":\"Sacred Wolf\",\"count\":3}]";
            final String f = spec("F", 3, 600, 180, RED, GREEN, sink.url())
                    .replace("\"disconnectSeconds\"", "\"readySeconds\":600,\"sideboardSeconds\":3,\"disconnectSeconds\"")
                    .replaceFirst("\"sideboard\":\\[\\]", "\"sideboard\":" + sideboard);
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", f, SECRET).statusCode());
            // G: a 2-second ready countdown; seat 2 never connects and loses 3 seconds after it ends
            final String g = spec("G", 1, null, 3, RED, GREEN, sink.url()).replace("\"disconnectSeconds\"", "\"readySeconds\":2,\"disconnectSeconds\"");
            final long gCreated = System.currentTimeMillis();
            AssertJUnit.assertEquals(201, call(http, port, "POST", "/internal/matches", g, SECRET).statusCode());
            final long exp = System.currentTimeMillis() / 1000 + 3600;
            f1 = new TbldBot(http, port, "F", token("u1", "F", 1, exp, SECRET), 1);
            f2 = new TbldBot(http, port, "F", token("u2", "F", 2, exp, SECRET), 2);
            g1 = new TbldBot(http, port, "G", token("u1", "G", 1, exp, SECRET), 1);

            // Both connected, nobody ready: no game
            final TbldBot a = f1;
            final TbldBot b = f2;
            AssertJUnit.assertTrue(waitFor(() -> of(a, "ready") != null && of(b, "ready") != null, 10));
            AssertJUnit.assertTrue(of(a, "ready").get("left").getAsLong() > 590_000);
            final JsonObject readyMsg = new JsonObject();
            readyMsg.addProperty("t", "ready");
            f1.sendMessage(readyMsg);
            AssertJUnit.assertTrue(waitFor(() -> "[true,false]".equals(of(b, "ready").getAsJsonArray("ready").toString()), 5));
            Thread.sleep(1500);
            AssertJUnit.assertTrue("no game before both are ready: " + sink.all("F", null), sink.all("F", null).isEmpty());
            f2.sendMessage(readyMsg);
            AssertJUnit.assertTrue(waitFor(() -> sink.of("F", "match_started") != null, 10));
            AssertJUnit.assertNotNull(of(a, "ready_over"));

            // Seat 2 concedes game 1; both are offered sideboarding; seat 1 takes out 3 Searing Touch for the 3 Sacred Wolf
            AssertJUnit.assertTrue(waitFor(() -> b.state != null && !b.gameOver, 60));
            f2.concede();
            AssertJUnit.assertTrue("sideboarding: " + a.matchMessages, waitFor(() -> of(a, "sideboard") != null && of(b, "sideboard") != null, 30));
            final JsonObject offer = of(a, "sideboard");
            AssertJUnit.assertEquals(2, offer.get("game").getAsInt());
            AssertJUnit.assertFalse(offer.get("done").getAsBoolean());
            final JsonObject main = new JsonObject();
            int wolf = -1;
            for (final var e : offer.getAsJsonArray("cards")) {
                final JsonObject c = e.getAsJsonObject();
                final String name = c.get("name").getAsString();
                int n = c.get("main").getAsInt();
                if (name.equals("Searing Touch")) {
                    n -= 3;
                } else if (name.equals("Sacred Wolf")) {
                    AssertJUnit.assertEquals(3, c.get("side").getAsInt());
                    wolf = c.get("key").getAsInt();
                    n = 3;
                }
                main.addProperty(c.get("key").getAsString(), n);
            }
            final JsonObject tooSmall = main.deepCopy();
            tooSmall.addProperty(String.valueOf(wolf), 0);
            f1.sendMessage(choice(tooSmall));
            AssertJUnit.assertTrue(waitFor(() -> of(a, "sideboard_refused") != null, 5));
            f1.sendMessage(choice(main));
            AssertJUnit.assertTrue(waitFor(() -> of(a, "sideboard").get("done").getAsBoolean(), 5));
            // Seat 2 never confirms: after 3 seconds game 2 starts with the decks as chosen
            AssertJUnit.assertTrue(waitFor(() -> of(a, "sideboard_over") != null, 10));
            AssertJUnit.assertTrue(waitFor(() -> b.state != null && !b.gameOver && b.results.size() == 1, 60));
            // The clock wasn't reset for game 2: the clocks after sideboarding are no higher than before
            final int over = indexOf(a, "sideboard_over");
            AssertJUnit.assertTrue(waitFor(() -> a.matchMessages.subList(over, a.matchMessages.size()).stream()
                    .anyMatch(m -> "clock".equals(m.get("t").getAsString())), 10));
            JsonObject before = null;
            JsonObject after = null;
            for (int k = 0; k < a.matchMessages.size(); k++) {
                final JsonObject m = a.matchMessages.get(k);
                if ("clock".equals(m.get("t").getAsString())) {
                    if (k < over) {
                        before = m;
                    } else if (after == null) {
                        after = m;
                    }
                }
            }
            AssertJUnit.assertNotNull(before);
            AssertJUnit.assertTrue("someone's clock ran in game 1: " + before,
                    Math.min(before.get("mine").getAsLong(), before.get("opp").getAsLong()) < 600_000);
            AssertJUnit.assertTrue("not reset: " + before + " then " + after, after.get("mine").getAsLong() <= before.get("mine").getAsLong()
                    && after.get("opp").getAsLong() <= before.get("opp").getAsLong());

            // Seat 1 concedes game 2; before game 3 seat 1's deck still has the wolves in it
            final int sent = a.matchMessages.size();
            f1.concede();
            AssertJUnit.assertTrue(waitFor(() -> a.matchMessages.subList(sent, a.matchMessages.size()).stream()
                    .anyMatch(m -> "sideboard".equals(m.get("t").getAsString())), 30));
            final JsonObject again = of(a, "sideboard");
            AssertJUnit.assertEquals(3, again.get("game").getAsInt());
            for (final var e : again.getAsJsonArray("cards")) {
                final JsonObject c = e.getAsJsonObject();
                if (c.get("name").getAsString().equals("Sacred Wolf")) {
                    AssertJUnit.assertEquals(3, c.get("main").getAsInt());
                    AssertJUnit.assertEquals(0, c.get("side").getAsInt());
                }
                if (c.get("name").getAsString().equals("Searing Touch")) {
                    AssertJUnit.assertEquals(3, c.get("side").getAsInt());
                }
            }
            AssertJUnit.assertEquals(List.of("match_started", "game_ended", "game_ended"), types(sink.all("F", null)));

            // G started without anyone pressing Ready; the absent seat lost by disconnect after the countdown and 3 seconds
            AssertJUnit.assertTrue(waitFor(() -> sink.of("G", "match_ended") != null, 30));
            AssertJUnit.assertEquals(List.of("match_started", "game_ended", "match_ended"), types(sink.all("G", null)));
            AssertJUnit.assertEquals("disconnect", sink.of("G", "match_ended").get("reason").getAsString());
            AssertJUnit.assertTrue(System.currentTimeMillis() - gCreated >= 5000);
        } finally {
            for (final TbldBot x : new TbldBot[] { f1, f2, g1 }) {
                if (x != null) {
                    x.close();
                }
            }
            server.stop();
            sink.stop();
        }
    }

    /**
     * The game client bundled with the server must handle every message of a match's life: a server whose jar held
     * an older client once sat on "The next game starts in a moment" through sideboarding, because the client
     * ignored the sideboard messages.
     */
    @Test
    public void bundledClientHandlesTheMatchMessages() throws Exception {
        final String html;
        try (var in = TbldWebServer.class.getResourceAsStream("/tbld/web/index.html")) {
            AssertJUnit.assertNotNull("the game client is bundled", in);
            html = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        for (final String type : List.of("ready", "ready_over", "sideboard", "sideboard_refused", "sideboard_over", "result", "reset", "clock",
                "replaced", "cancelled")) {
            AssertJUnit.assertTrue("the client handles " + type, html.contains("msg.t === \"" + type + "\""));
        }
        AssertJUnit.assertTrue(html.contains("t: \"sideboard\""));
        AssertJUnit.assertTrue(html.contains("t: \"ready\""));
    }

    /** A syntax error in the client script kills the whole client, so the bundled scripts must parse. Skipped without node. */
    @Test
    public void bundledClientScriptsParse() throws Exception {
        final String html;
        try (var in = TbldWebServer.class.getResourceAsStream("/tbld/web/index.html")) {
            AssertJUnit.assertNotNull("the game client is bundled", in);
            html = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        try {
            new ProcessBuilder("node", "-v").redirectErrorStream(true).start().waitFor();
        } catch (final java.io.IOException e) {
            throw new org.testng.SkipException("node is not on the PATH");
        }
        final java.util.regex.Matcher m = java.util.regex.Pattern.compile("<script(?![^>]*src=)[^>]*>(.*?)</script>", java.util.regex.Pattern.DOTALL).matcher(html);
        int n = 0;
        while (m.find()) {
            final java.nio.file.Path f = java.nio.file.Files.createTempFile("tbld-client-" + n++, ".js");
            try {
                java.nio.file.Files.writeString(f, m.group(1), java.nio.charset.StandardCharsets.UTF_8);
                final Process p = new ProcessBuilder("node", "--check", f.toString()).redirectErrorStream(true).start();
                final String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                AssertJUnit.assertEquals("client script " + n + " does not parse:\n" + out, 0, p.waitFor());
            } finally {
                java.nio.file.Files.deleteIfExists(f);
            }
        }
        AssertJUnit.assertTrue("the client has a script", n > 0);
    }

    private static JsonObject choice(final JsonObject main) {
        final JsonObject o = new JsonObject();
        o.addProperty("t", "sideboard");
        o.add("main", main);
        return o;
    }

    private static int indexOf(final TbldBot bot, final String type) {
        for (int k = 0; k < bot.matchMessages.size(); k++) {
            if (type.equals(bot.matchMessages.get(k).get("t").getAsString())) {
                return k;
            }
        }
        return -1;
    }

    /** The bot's latest match message of this type. */
    private static JsonObject of(final TbldBot bot, final String type) {
        JsonObject found = null;
        for (final JsonObject m : bot.matchMessages) {
            if (type.equals(m.get("t").getAsString())) {
                found = m;
            }
        }
        return found;
    }

    // ------------------------------------------------------------------ helpers

    /** The stacks of the server's and the games' threads, for a failure report. */
    private static String threads() {
        final StringBuilder b = new StringBuilder();
        Thread.getAllStackTraces().forEach((t, stack) -> {
            if (t.getName().startsWith("tbld") || t.getName().startsWith("Game")) {
                b.append("\n").append(t.getName()).append(' ').append(t.getState());
                for (final StackTraceElement e : stack) {
                    b.append("\n    at ").append(e);
                }
            }
        });
        return b.toString();
    }

    /** Concedes for a bot whose game is on (it has a board, and fewer games have ended than it has played). */
    private static void concedeWhilePlaying(final TbldBot bot, final int gamesEnded, final boolean matchOn) {
        if (matchOn && bot.state != null && !bot.gameOver && bot.results.size() == gamesEnded) {
            bot.concede();
        }
    }

    private static String spec(final String id, final int bestOf, final Integer clockSeconds, final int disconnectSeconds,
            final String deck1, final String deck2, final String eventsUrl) {
        return "{\"matchId\":\"" + id + "\",\"format\":\"standard\",\"bestOf\":" + bestOf
                + ",\"clock\":" + (clockSeconds == null ? "null" : "{\"seconds\":" + clockSeconds + "}")
                + ",\"disconnectSeconds\":" + disconnectSeconds
                + ",\"players\":[{\"seat\":1,\"userId\":\"u1\",\"name\":\"Ann\",\"avatar\":\"https://site.test/api/avatars/ann\",\"deck\":{\"main\":" + deck1 + ",\"sideboard\":[]}},"
                + "{\"seat\":2,\"userId\":\"u2\",\"name\":\"Bo\",\"deck\":{\"main\":" + deck2 + ",\"sideboard\":[]}}]"
                + ",\"eventsUrl\":\"" + eventsUrl + "\",\"returnUrl\":\"https://site.test/matches/" + id + "\",\"tournamentUrl\":\"https://site.test/tournaments/t1\"}";
    }

    private static String token(final String user, final String match, final int seat, final long exp, final String secret) {
        return TbldSeatToken.sign(new TbldSeatToken.Claims(user, match, seat, user), exp - 3600, exp, secret);
    }

    private static HttpResponse<String> call(final HttpClient http, final int port, final String method, final String path,
            final String body, final String secret) throws Exception {
        final HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (secret != null) {
            b.header("Authorization", "Bearer " + secret);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static boolean waitFor(final BooleanSupplier condition, final int seconds) throws InterruptedException {
        final long deadline = System.currentTimeMillis() + seconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            Thread.sleep(100);
        }
        return condition.getAsBoolean();
    }

    private static List<String> types(final List<JsonObject> events) {
        return events.stream().map(e -> e.get("type").getAsString()).toList();
    }

    private static String str(final JsonObject o, final String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
    }

    /** The site's events endpoint: records each event, after failing the first {@code failures} requests with 503. */
    private static final class Sink {
        final HttpServer http;
        final List<JsonObject> events = new CopyOnWriteArrayList<>();
        final List<String> auth = new CopyOnWriteArrayList<>();
        final AtomicInteger failures;

        Sink(final int failures) throws Exception {
            this.failures = new AtomicInteger(failures);
            http = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            http.createContext("/events", ex -> {
                final byte[] body = ex.getRequestBody().readAllBytes();
                int status = 503;
                if (this.failures.getAndDecrement() <= 0) {
                    events.add(JsonParser.parseString(new String(body, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject());
                    auth.add(ex.getRequestHeaders().getFirst("Authorization"));
                    status = 200;
                }
                ex.sendResponseHeaders(status, -1);
                ex.close();
            });
            http.start();
        }

        String url() {
            return "http://localhost:" + http.getAddress().getPort() + "/events";
        }

        List<JsonObject> all(final String match, final String type) {
            return events.stream().filter(e -> e.get("matchId").getAsString().equals(match)
                    && (type == null || e.get("type").getAsString().equals(type))).toList();
        }

        JsonObject of(final String match, final String type) {
            final List<JsonObject> found = all(match, type);
            return found.isEmpty() ? null : found.get(found.size() - 1);
        }

        void stop() {
            http.stop(0);
        }
    }

    private static Listener listen(final HttpClient http, final int port, final String query) throws Exception {
        final Listener l = new Listener();
        http.newWebSocketBuilder().buildAsync(URI.create("ws://localhost:" + port + "/ws?" + query), l).get(10, TimeUnit.SECONDS);
        return l;
    }

    /** A WebSocket client that records what the server sends and never answers. */
    private static final class Listener implements WebSocket.Listener {
        final List<JsonObject> messages = new CopyOnWriteArrayList<>();
        final CompletableFuture<Integer> closed = new CompletableFuture<>();
        private final StringBuilder partial = new StringBuilder();

        @Override
        public CompletionStage<?> onText(final WebSocket ws, final CharSequence data, final boolean last) {
            partial.append(data);
            if (last) {
                messages.add(JsonParser.parseString(partial.toString()).getAsJsonObject());
                partial.setLength(0);
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(final WebSocket ws, final int code, final String reason) {
            closed.complete(code);
            return null;
        }

        @Override
        public void onError(final WebSocket ws, final Throwable error) {
            closed.complete(-1);
        }

        boolean closedWithin(final int seconds) throws InterruptedException {
            try {
                closed.get(seconds, TimeUnit.SECONDS);
                return true;
            } catch (final java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                return false;
            }
        }

        JsonObject first(final String type) {
            return messages.stream().filter(m -> type.equals(m.get("t").getAsString())).findFirst().orElse(null);
        }
    }
}
