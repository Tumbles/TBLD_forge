package forge.tbld.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import forge.card.CardDb;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.game.Game;
import forge.game.GameLogEntry;
import forge.game.GameOutcome;
import forge.game.GameStage;
import forge.game.player.GameLossReason;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.gamemodes.match.HostedMatch;
import forge.interfaces.IGameController;
import forge.item.PaperCard;
import forge.model.FModel;
import forge.player.LobbyPlayerHuman;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * One match for the TBLD site, as its {@code docs/game-server-api.md} describes: the players and decks
 * from {@code POST /internal/matches}, one browser connection per seat (seat tokens), games until a player
 * has won more than half of "best of", the chess clock, the disconnect rule, and the events posted to the
 * site, in order and retried.
 */
public final class TbldOnlineMatch {

    /** A player from the site: seat (from 1), user id, name and deck. */
    public record Seat(int seat, String userId, String name, Deck deck) {
    }

    /** A match description the server can't use: the message, and the cards it doesn't have. */
    public static final class BadMatch extends Exception {
        private static final long serialVersionUID = 1L;
        private final List<String> unknownCards;

        BadMatch(final String message, final List<String> unknownCards) {
            super(message);
            this.unknownCards = unknownCards;
        }

        public List<String> getUnknownCards() {
            return unknownCards;
        }
    }

    /** How long a finished match is kept, so a browser that reconnects still sees how it ended. */
    static final long KEEP_FINISHED_MILLIS = 30 * 60_000L;
    /** The pause between the games of a match, for the players to see the result. */
    static final long BETWEEN_GAMES_MILLIS = Long.getLong("tbld.betweenGamesMillis", 5000);
    /** How long a game may take to end once a player was made to lose it, before its result is recorded anyway. */
    private static final long FORCED_END_GRACE_MILLIS = 15_000;
    /** How long an event the site didn't take is retried. */
    private static final long EVENT_RETRY_MILLIS = 15 * 60_000L;

    private final TbldWebServer server;
    private final String id;
    private final int bestOf;
    /** Each player's time for each game; 0 for no clock. */
    private final long clockMillis;
    private final long disconnectMillis;
    private final List<Seat> players;
    private final String eventsUrl;
    private final String returnUrl;
    private final long createdAt = System.currentTimeMillis();

    /** Each seat's browser connection, indexed by seat number minus one. */
    private final AtomicReferenceArray<Channel> channels;
    private final List<BrowserSeat> seats = new ArrayList<>();
    private final List<RegisteredPlayer> registered = new ArrayList<>();
    /** Posts this match's events to the site, one at a time, in order. */
    private final ExecutorService events;
    /** The site answered 404: it doesn't know this match, so nothing more is sent. */
    private volatile boolean siteForgot;

    // Guarded by this
    /** When each seat's connection was lost; 0 while connected. A seat that never connected counts from the match's creation. */
    private final long[] disconnectedSince;
    private final boolean[] everConnected;
    private final long[] clockLeft;
    private final int[] wins;
    /** Concessions (and forfeits) waiting until the game is under way, by seat index: conceding while the engine sets up a game breaks it. */
    private final boolean[] concessionPending;
    private HostedMatch hosted;
    private boolean started;
    private boolean gameRunning;
    private boolean over;
    private boolean deleted;
    /** The game being played or last played, from 1. */
    private int game;
    /** The seat index made to lose the current game (timeout, disconnect), or -1. */
    private int forcedLoser = -1;
    private String forcedReason;
    private long forcedAt;
    /** The seat index that lost the match by staying disconnected, or -1. */
    private int disconnectLoser = -1;
    private long overAt;
    private long lastTick;
    private long lastClockSent;
    private int lastRunning = -2;
    /** The last game's result as sent to the browsers, sent again to one that reconnects before the next game. */
    private JsonObject lastResult;

    private TbldOnlineMatch(final TbldWebServer server, final String id, final int bestOf, final long clockMillis,
            final long disconnectMillis, final List<Seat> players, final String eventsUrl, final String returnUrl) {
        this.server = server;
        this.id = id;
        this.bestOf = bestOf;
        this.clockMillis = clockMillis;
        this.disconnectMillis = disconnectMillis;
        this.players = List.copyOf(players);
        this.eventsUrl = eventsUrl;
        this.returnUrl = returnUrl;
        final int n = players.size();
        this.channels = new AtomicReferenceArray<>(n);
        this.disconnectedSince = new long[n];
        Arrays.fill(disconnectedSince, createdAt);
        this.everConnected = new boolean[n];
        this.clockLeft = new long[n];
        this.wins = new int[n];
        this.concessionPending = new boolean[n];
        for (int i = 0; i < n; i++) {
            final int index = i;
            seats.add(new BrowserSeat(i + 1, () -> channels.get(index)));
            registered.add(new RegisteredPlayer(players.get(i).deck()).setPlayer(new LobbyPlayerHuman(players.get(i).name())));
        }
        this.events = Executors.newSingleThreadExecutor(r -> {
            final Thread t = new Thread(r, "tbld-events-" + id);
            t.setDaemon(true);
            return t;
        });
    }

    // ------------------------------------------------------------------ the match description

    /** Reads a {@code POST /internal/matches} body. Every card must be in the card database. */
    static TbldOnlineMatch parse(final TbldWebServer server, final JsonObject o) throws BadMatch {
        try {
            final String id = str(o, "matchId");
            if (id == null || !id.matches("[A-Za-z0-9_-]{1,64}")) {
                throw new BadMatch("matchId is missing or has characters other than letters, digits, - and _.", List.of());
            }
            final int bestOf = o.has("bestOf") ? o.get("bestOf").getAsInt() : 1;
            if (bestOf < 1 || bestOf > 9) {
                throw new BadMatch("bestOf must be 1 to 9.", List.of());
            }
            long clock = 0;
            final JsonElement c = o.get("clock");
            if (c != null && c.isJsonObject()) {
                clock = c.getAsJsonObject().get("seconds").getAsLong() * 1000;
                if (clock <= 0) {
                    throw new BadMatch("clock.seconds must be positive.", List.of());
                }
            }
            final long disconnect = (o.has("disconnectSeconds") ? o.get("disconnectSeconds").getAsLong() : 180) * 1000;
            final JsonArray ps = o.getAsJsonArray("players");
            if (ps == null || ps.size() != 2) {
                throw new BadMatch("A match has two players.", List.of());
            }
            final Set<String> unknown = new LinkedHashSet<>();
            final List<Seat> players = new ArrayList<>();
            for (int i = 0; i < ps.size(); i++) {
                final JsonObject p = ps.get(i).getAsJsonObject();
                final int seat = p.get("seat").getAsInt();
                if (seat != i + 1) {
                    throw new BadMatch("Players must be listed by seat, 1 and 2.", List.of());
                }
                String name = str(p, "name");
                if (name == null || name.isBlank()) {
                    name = "Player " + seat;
                }
                // Forge tells players apart by name
                for (final Seat other : players) {
                    if (other.name().equals(name)) {
                        name = name + " (" + seat + ")";
                    }
                }
                final JsonObject d = p.getAsJsonObject("deck");
                final Deck deck = new Deck(name + "'s deck");
                add(deck.getMain(), d.getAsJsonArray("main"), unknown);
                if (d.has("sideboard")) {
                    add(deck.getOrCreate(DeckSection.Sideboard), d.getAsJsonArray("sideboard"), unknown);
                }
                if (deck.getMain().isEmpty() && unknown.isEmpty()) {
                    throw new BadMatch("Seat " + seat + "'s deck is empty.", List.of());
                }
                players.add(new Seat(seat, str(p, "userId"), name, deck));
            }
            if (!unknown.isEmpty()) {
                throw new BadMatch("The game server doesn't have every card in these decks.", List.copyOf(unknown));
            }
            for (final Seat s : players) {
                if (s.userId() == null) {
                    throw new BadMatch("Every player needs a userId.", List.of());
                }
            }
            return new TbldOnlineMatch(server, id, bestOf, clock, disconnect, players, str(o, "eventsUrl"), str(o, "returnUrl"));
        } catch (final RuntimeException e) {
            throw new BadMatch("The match description is malformed: " + e.getMessage(), List.of());
        }
    }

    private static void add(final CardPool pool, final JsonArray cards, final Set<String> unknown) {
        if (cards == null) {
            return;
        }
        for (final JsonElement e : cards) {
            final JsonObject c = e.getAsJsonObject();
            final String name = c.get("name").getAsString();
            final int count = c.get("count").getAsInt();
            final Integer art = c.has("art") && !c.get("art").isJsonNull() ? c.get("art").getAsInt() : null;
            final PaperCard card = card(name, art);
            if (card == null) {
                unknown.add(name);
            } else if (count > 0) {
                pool.add(card, count);
            }
        }
    }

    /** The card of this name, in the version given for a basic land ({@code Mountain|TBLD|69}), else the default one. */
    static PaperCard card(final String name, final Integer art) {
        final CardDb db = FModel.getMagicDb().getCommonCards();
        PaperCard card = null;
        if (art != null) {
            card = db.getCard(name, "TBLD", art);
        }
        if (card == null) {
            card = db.getCard(name, "TBLD");
        }
        return card != null ? card : db.getCard(name);
    }

    private static String str(final JsonObject o, final String key) {
        final JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }

    public String getId() {
        return id;
    }

    String getReturnUrl() {
        return returnUrl;
    }

    /** Whether seat {@code seat} is this user's. */
    boolean hasPlayer(final int seat, final String userId) {
        return seat >= 1 && seat <= players.size() && players.get(seat - 1).userId().equals(userId);
    }

    synchronized boolean isOver() {
        return over;
    }

    /** The match in the engine, or null before it starts. */
    public synchronized HostedMatch getHostedMatch() {
        return hosted;
    }

    // ------------------------------------------------------------------ connections

    /** A browser has connected to a seat with a valid token. A second connection replaces the first. */
    synchronized void connect(final int seat, final Channel ch) {
        final int i = seat - 1;
        if (deleted) {
            ch.close();
            return;
        }
        final Channel old = channels.getAndSet(i, ch);
        if (old != null && old != ch && old.isActive()) {
            old.writeAndFlush(new TextWebSocketFrame(message("replaced").toString())).addListener(ChannelFutureListener.CLOSE);
        }
        everConnected[i] = true;
        disconnectedSince[i] = 0;
        write(ch, hello(seat));
        seats.get(i).resend();
        if (lastResult != null && !gameRunning) {
            write(ch, lastResult);
        }
        if (clockMillis > 0) {
            write(ch, clocks(i, lastRunning));
        }
        maybeStart();
    }

    /** A seat's connection closed. */
    synchronized void disconnected(final int seat, final Channel ch) {
        if (channels.compareAndSet(seat - 1, ch, null)) {
            disconnectedSince[seat - 1] = System.currentTimeMillis();
        }
    }

    /** A message from a seat's browser. The playtest's restart and deck choice don't apply. */
    void receive(final int seat, final JsonObject msg) {
        final String type = msg.has("t") ? msg.get("t").getAsString() : "";
        if ("act".equals(type) && msg.has("m") && "concede".equals(msg.get("m").getAsString())) {
            concede(seat - 1);
        } else if (!"restart".equals(type) && !"deck".equals(type)) {
            seats.get(seat - 1).receive(msg);
        }
    }

    /** A player concedes the current game. */
    private synchronized void concede(final int i) {
        if (gameRunning && forcedLoser < 0) {
            concessionPending[i] = true;
        }
    }

    private JsonObject hello(final int seat) {
        final JsonObject o = message("hello");
        o.addProperty("seat", seat);
        o.addProperty("online", true);
        o.addProperty("match", id);
        o.addProperty("bestOf", bestOf);
        o.addProperty("game", game);
        o.addProperty("clock", clockMillis > 0);
        o.addProperty("returnUrl", returnUrl);
        return o;
    }

    private static JsonObject message(final String type) {
        final JsonObject o = new JsonObject();
        o.addProperty("t", type);
        return o;
    }

    private static void write(final Channel ch, final JsonObject msg) {
        if (ch != null && ch.isActive()) {
            ch.writeAndFlush(new TextWebSocketFrame(msg.toString()));
        }
    }

    private void broadcast(final JsonObject msg) {
        for (int i = 0; i < channels.length(); i++) {
            write(channels.get(i), msg);
        }
    }

    private boolean connected(final int i) {
        final Channel c = channels.get(i);
        return c != null && c.isActive();
    }

    // ------------------------------------------------------------------ games

    private void maybeStart() {
        if (started || over || deleted) {
            return;
        }
        for (int i = 0; i < players.size(); i++) {
            if (!connected(i)) {
                return;
            }
        }
        started = true;
        post(event("match_started"));
        startGame(1);
    }

    /** Starts game {@code number} of the match. Holds the lock. */
    private void startGame(final int number) {
        log("game " + number + " starting");
        game = number;
        gameRunning = true;
        forcedLoser = -1;
        forcedReason = null;
        forcedAt = 0;
        lastResult = null;
        Arrays.fill(clockLeft, clockMillis);
        Arrays.fill(concessionPending, false);
        lastRunning = -2;
        final boolean first = number == 1;
        if (first) {
            hosted = new HostedMatch();
            hosted.setEndGameHook(this::gameEnded);
        }
        final HostedMatch m = hosted;
        final JsonObject reset = message("reset");
        final Thread t = new Thread(() -> {
            try {
                if (first) {
                    TbldWebServer.startHostedMatch(m, seats, registered, bestOf);
                } else {
                    broadcast(reset);
                    m.continueMatch();
                }
            } catch (final RuntimeException e) {
                e.printStackTrace();
            }
        }, "tbld-match-" + id + "-game-" + number);
        t.setDaemon(true);
        t.start();
    }

    /** Runs on the game thread when a game has ended. */
    private void gameEnded() {
        log("game " + game + " is over in the engine");
        final HostedMatch m = hosted;
        final Game g = m == null ? null : m.getGame();
        synchronized (this) {
            if (!gameRunning || deleted) {
                return;
            }
            Integer winner = null;
            String reason = "draw";
            final GameOutcome outcome = g == null ? null : g.getOutcome();
            if (forcedLoser >= 0) {
                winner = other(forcedLoser) + 1;
                reason = forcedReason;
            } else if (outcome != null && !outcome.isDraw()) {
                reason = "game_loss";
                for (final Player p : g.getRegisteredPlayers()) {
                    final int seat = registered.indexOf(p.getRegisteredPlayer()) + 1;
                    if (outcome.isWinner(p.getRegisteredPlayer())) {
                        winner = seat;
                    } else if (p.getOutcome() != null && p.getOutcome().lossState == GameLossReason.Conceded) {
                        reason = "concede";
                    }
                }
            }
            final JsonArray log = new JsonArray();
            if (g != null && g.getGameLog() != null) {
                for (final GameLogEntry e : g.getGameLog().getAllEntries()) {
                    log.add(e.message());
                }
            }
            finishGame(winner == null || winner < 1 ? null : winner, reason, log);
        }
    }

    /** Records the end of the current game and starts the next one or ends the match. Holds the lock. */
    private void finishGame(final Integer winner, final String reason, final JsonArray log) {
        log("game " + game + ": " + (winner == null ? "no winner" : "seat " + winner + " wins") + " (" + reason + ")");
        gameRunning = false;
        if (winner != null) {
            wins[winner - 1]++;
        }
        final JsonObject e = event("game_ended");
        e.addProperty("game", game);
        e.addProperty("winnerSeat", winner);
        e.addProperty("reason", reason);
        e.add("log", log);
        post(e);
        final boolean done = disconnectLoser >= 0 || (winner != null && wins[winner - 1] * 2 > bestOf) || game >= bestOf;
        if (!done) {
            lastResult = result(winner, reason, false, null);
            broadcast(lastResult);
            final int next = game + 1;
            server.scheduler().schedule(() -> {
                synchronized (this) {
                    if (!over && !deleted && game == next - 1) {
                        startGame(next);
                    }
                }
            }, BETWEEN_GAMES_MILLIS, TimeUnit.MILLISECONDS);
            return;
        }
        if (disconnectLoser >= 0) {
            endMatch(winner, reason, other(disconnectLoser) + 1, "disconnect");
        } else {
            endMatch(winner, reason, wins[0] > wins[1] ? Integer.valueOf(1) : wins[1] > wins[0] ? Integer.valueOf(2) : null, reason);
        }
    }

    /** Ends the match. Holds the lock. */
    private void endMatch(final Integer gameWinner, final String gameReason, final Integer winner, final String reason) {
        log("match over: " + (winner == null ? "no winner" : "seat " + winner + " wins") + " (" + reason + ")");
        over = true;
        overAt = System.currentTimeMillis();
        gameRunning = false;
        final JsonObject e = event("match_ended");
        e.addProperty("winnerSeat", winner);
        e.addProperty("reason", reason);
        post(e);
        lastResult = result(gameWinner, gameReason, true, winner);
        lastResult.addProperty("matchReason", reason);
        broadcast(lastResult);
    }

    private JsonObject result(final Integer winner, final String reason, final boolean matchOver, final Integer matchWinner) {
        final JsonObject o = message("result");
        o.addProperty("game", game);
        o.addProperty("winnerSeat", winner);
        o.addProperty("reason", reason);
        final JsonArray w = new JsonArray();
        for (final int x : wins) {
            w.add(x);
        }
        o.add("wins", w);
        o.addProperty("bestOf", bestOf);
        o.addProperty("matchOver", matchOver);
        o.addProperty("matchWinnerSeat", matchWinner);
        o.addProperty("returnUrl", returnUrl);
        return o;
    }

    private int other(final int index) {
        return index == 0 ? 1 : 0;
    }

    // ------------------------------------------------------------------ the clock and the disconnect rule

    /** Called a few times a second: charges the clock of whoever the engine waits for, and applies the disconnect rule. */
    synchronized void tick(final long now) {
        if (deleted) {
            return;
        }
        if (over) {
            if (now - overAt >= KEEP_FINISHED_MILLIS) {
                forget();
            }
            return;
        }
        final long dt = lastTick == 0 ? 0 : now - lastTick;
        lastTick = now;
        boolean anyConnected = false;
        for (final boolean b : everConnected) {
            anyConnected |= b;
        }
        if (!anyConnected) {
            if (now - createdAt >= disconnectMillis) {
                endMatch(null, "abandoned", null, "abandoned");
            }
            return;
        }
        if (disconnectLoser < 0) {
            for (int i = 0; i < players.size(); i++) {
                if (disconnectedSince[i] > 0 && now - disconnectedSince[i] >= disconnectMillis) {
                    loseByDisconnect(i);
                    return;
                }
            }
        }
        if (gameRunning && hosted != null && hosted.getGameView() != null && hosted.getGameView().isGameOver()) {
            // Nobody has anything to decide once the game is over: a question still open would keep the engine waiting
            for (final BrowserSeat s : seats) {
                s.releasePending();
            }
        }
        if (gameRunning && underWay()) {
            for (int i = 0; i < seats.size(); i++) {
                if (concessionPending[i]) {
                    concessionPending[i] = false;
                    concedeNow(i);
                }
            }
        }
        if (gameRunning && forcedLoser >= 0 && now - forcedAt > FORCED_END_GRACE_MILLIS) {
            // The engine didn't end the game after the forfeit; record it anyway
            finishGame(other(forcedLoser) + 1, forcedReason, new JsonArray());
            return;
        }
        if (clockMillis > 0 && gameRunning && forcedLoser < 0) {
            int running = -1;
            for (int i = 0; i < seats.size(); i++) {
                if (seats.get(i).isDeciding()) {
                    running = i;
                    clockLeft[i] = Math.max(0, clockLeft[i] - dt);
                    if (clockLeft[i] == 0) {
                        forfeit(i, "timeout");
                    }
                }
            }
            if (running != lastRunning || now - lastClockSent >= 1000) {
                lastRunning = running;
                lastClockSent = now;
                for (int i = 0; i < seats.size(); i++) {
                    write(channels.get(i), clocks(i, running));
                }
            }
        }
    }

    private JsonObject clocks(final int seatIndex, final int running) {
        final JsonObject o = message("clock");
        o.addProperty("mine", clockLeft[seatIndex]);
        o.addProperty("opp", clockLeft[other(seatIndex)]);
        o.addProperty("running", running < 0 ? null : running == seatIndex ? "mine" : "opp");
        return o;
    }

    /** Seat index {@code i} has been disconnected too long and loses the match. Holds the lock. */
    private void loseByDisconnect(final int i) {
        disconnectLoser = i;
        if (gameRunning) {
            // finishGame ends the match once the game has ended
            forfeit(i, "disconnect");
        } else {
            // Before the first game or between games
            endMatch(null, "disconnect", other(i) + 1, "disconnect");
        }
    }

    /** Makes seat index {@code i} lose the current game. Holds the lock. */
    private void forfeit(final int i, final String reason) {
        forcedLoser = i;
        forcedReason = reason;
        forcedAt = System.currentTimeMillis();
        concessionPending[i] = true;
    }

    /**
     * Whether the engine has set up the current game: someone is being asked something (the coin toss winner's
     * play or draw comes first), or the mulligans or the turns have begun. Holds the lock.
     */
    private boolean underWay() {
        final Game g = hosted == null ? null : hosted.getGame();
        if (g == null || g.isGameOver()) {
            return false;
        }
        if (g.getAge() != GameStage.BeforeMulligan) {
            return true;
        }
        for (final BrowserSeat s : seats) {
            if (s.isDeciding()) {
                return true;
            }
        }
        return false;
    }

    /** Concedes the current game for seat index {@code i}, on a thread of its own. Holds the lock. */
    private void concedeNow(final int i) {
        final BrowserSeat s = seats.get(i);
        final Thread t = new Thread(() -> {
            try {
                final IGameController c = s.getController();
                if (c != null) {
                    c.concede();
                }
                s.releasePending();
            } catch (final RuntimeException e) {
                e.printStackTrace();
            }
        }, "tbld-concede-" + id);
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ ending

    /** The site cancelled the match: close its connections and forget it, posting nothing. */
    void delete() {
        synchronized (this) {
            if (deleted) {
                return;
            }
            deleted = true;
        }
        events.shutdownNow();
        for (int i = 0; i < channels.length(); i++) {
            final Channel c = channels.getAndSet(i, null);
            if (c != null && c.isActive()) {
                c.writeAndFlush(new TextWebSocketFrame(message("cancelled").toString())).addListener(ChannelFutureListener.CLOSE);
            }
        }
        release(true);
    }

    /** A finished match is dropped once nobody needs it. Holds the lock. */
    private void forget() {
        deleted = true;
        events.shutdown();
        for (int i = 0; i < channels.length(); i++) {
            final Channel c = channels.getAndSet(i, null);
            if (c != null) {
                c.close();
            }
        }
        release(false);
        server.forget(id);
    }

    /** Ends the game in the engine and detaches the seats. */
    private void release(final boolean concede) {
        final HostedMatch m = hosted;
        final Thread t = new Thread(() -> {
            for (final BrowserSeat s : seats) {
                try {
                    final IGameController c = s.getController();
                    if (concede && c != null && m != null && m.getGameView() != null && !m.getGameView().isGameOver()) {
                        c.concede();
                    }
                } catch (final RuntimeException e) {
                    e.printStackTrace();
                }
            }
            for (final BrowserSeat s : seats) {
                s.retire();
            }
            if (m != null) {
                try {
                    m.endCurrentGame();
                } catch (final RuntimeException e) {
                    e.printStackTrace();
                }
            }
        }, "tbld-release-" + id);
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ events to the site

    private void log(final String message) {
        System.out.println("TBLD match " + id + ": " + message);
    }

    private JsonObject event(final String type) {
        final JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("matchId", id);
        return o;
    }

    private void post(final JsonObject event) {
        if (eventsUrl == null || eventsUrl.isEmpty() || deleted) {
            return;
        }
        final String body = event.toString();
        try {
            events.execute(() -> deliver(body));
        } catch (final RejectedExecutionException e) {
            // The match was dropped
        }
    }

    /** Posts one event, retrying network errors and other failures with backoff for {@link #EVENT_RETRY_MILLIS}. */
    private void deliver(final String body) {
        final long giveUpAt = System.currentTimeMillis() + EVENT_RETRY_MILLIS;
        long wait = 1000;
        while (!siteForgot) {
            int status = -1;
            String failure = null;
            try {
                final HttpRequest req = HttpRequest.newBuilder(URI.create(eventsUrl))
                        .timeout(Duration.ofSeconds(10))
                        .header("Authorization", "Bearer " + server.secret())
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
                status = server.http().send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
            } catch (final IOException | IllegalArgumentException e) {
                failure = e.toString();
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (status >= 200 && status < 300) {
                return;
            }
            if (status == 404) {
                log("the site doesn't know this match; no more events are sent");
                siteForgot = true;
                return;
            }
            if (status == 400 || status == 401) {
                log("the site refused an event (" + status + "): " + body);
                return;
            }
            log("posting an event failed (" + (failure != null ? failure : "HTTP " + status) + "); trying again in " + wait / 1000 + " s");
            if (System.currentTimeMillis() + wait > giveUpAt) {
                log("gave up posting an event: " + body);
                return;
            }
            try {
                Thread.sleep(wait);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            wait = Math.min(wait * 2, 30_000);
        }
    }
}
