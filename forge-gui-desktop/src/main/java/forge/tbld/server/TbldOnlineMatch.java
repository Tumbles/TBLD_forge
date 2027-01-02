package forge.tbld.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import forge.card.CardDb;
import forge.deck.CardPool;
import forge.deck.Deck;
import forge.deck.DeckSection;
import forge.game.Game;
import forge.game.GameOutcome;
import forge.game.GameStage;
import forge.game.player.GameLossReason;
import forge.game.player.Player;
import forge.game.player.RegisteredPlayer;
import forge.game.tbld.TbldEmblems;
import forge.game.tbld.TbldReplay;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.HostedMatch;
import forge.interfaces.IGameController;
import forge.item.PaperCard;
import forge.model.FModel;
import forge.player.GamePlayerUtil;
import forge.player.LobbyPlayerHuman;
import forge.util.MyRandom;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * One match for the TBLD site, as its {@code docs/game-server-api.md} describes: the players and decks
 * from {@code POST /internal/matches}, one browser connection per seat (seat tokens), the ready countdown,
 * games until a player has won more than half of "best of" (or leads once "best of" games are played: no
 * drawn matches), sideboarding between games with its own timer, the match clock, the disconnect rule, and
 * the events posted to the site, in order and retried.
 */
public final class TbldOnlineMatch {

    /**
     * A player from the site: seat (from 1), user id (null for the AI), name and deck; {@code ai} for a seat Forge's AI plays;
     * {@code avatar} the URL of their avatar picture, or null (the client shows their initials).
     */
    public record Seat(int seat, String userId, String name, Deck deck, boolean ai, String avatar) {
        public Seat(final int seat, final String userId, final String name, final Deck deck) {
            this(seat, userId, name, deck, false, null);
        }
        public Seat(final int seat, final String userId, final String name, final Deck deck, final boolean ai) {
            this(seat, userId, name, deck, ai, null);
        }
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
    /** How long the state that ended a game stays on screen before the result is shown. */
    static final long FINAL_STATE_MILLIS = 1800;
    /** The pause between the games of a match, for the players to see the result. */
    static final long BETWEEN_GAMES_MILLIS = Long.getLong("tbld.betweenGamesMillis", 5000);
    /** How long a game may take to end once a player was made to lose it, before its result is recorded anyway. */
    private static final long FORCED_END_GRACE_MILLIS = 15_000;
    /** How long a conceded game may stay unfinished (a hung engine) before the concession is recorded as the game's result anyway. */
    private static final long CONCEDE_GRACE_MILLIS = 8_000;
    /** How long an event the site didn't take is retried. */
    private static final long EVENT_RETRY_MILLIS = 15 * 60_000L;

    private final TbldWebServer server;
    private final String id;
    private final int bestOf;
    /** Each player's time for the whole match, shared by its games; 0 for no clock. */
    private final long clockMillis;
    private final long disconnectMillis;
    /** The ready countdown before game 1 (tournament matches); 0 for none: game 1 starts once every seat has connected. */
    private final long readyMillis;
    /** Each player's time to sideboard before each game after the first; 0 for no sideboarding. */
    private final long sideboardMillis;
    private final List<Seat> players;
    private final String eventsUrl;
    private final String returnUrl;
    private long createdAt = System.currentTimeMillis();
    /** The {@code POST /internal/matches} body: the save begins with it. */
    private final JsonObject description;
    /** The save file, or null when saving is off. */
    private final TbldMatchSave save;
    /** The record of the game in progress, or null. */
    private TbldReplay replay;
    /** For the next game {@link #startGame} starts: a log to rebuild it from, and its seed; null for a new game. */
    private List<TbldReplay.Entry> resumeLog;
    private long resumeSeed;
    /** How often a crashed game was rebuilt from an action earlier: at most {@link #MAX_CRASH_REBUILDS} times a match. */
    private int crashRebuilds;
    private static final int MAX_CRASH_REBUILDS = 3;
    /** The seat index that lost the last game (it chooses who goes first in the next), or -1. */
    private int previousLoser = -1;
    /** Events not yet delivered to the site, in order: saved, and posted again after a restart. */
    private final List<String> undelivered = new ArrayList<>();
    private long lastSaved;

    /** Each seat's browser connection, indexed by seat number minus one. */
    private final AtomicReferenceArray<Channel> channels;
    /** Read by the spectators' view from any thread, so a list that is safe to read while a crashed game's seats are replaced. */
    private final List<BrowserSeat> seats = new java.util.concurrent.CopyOnWriteArrayList<>();
    /**
     * Spectators' connections (Brett, 2026-12-30): they see only what every player sees ({@link BrowserSeat#spectator}), and
     * nothing they send reaches the game. Players are never told who watches.
     */
    private final Set<Channel> watchers = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final BrowserSeat spectatorView = BrowserSeat.spectator(this::watchedSeat, this::bottomPlayerId, this::spectatedView);
    /** A spectator state is being built for a game nobody's seat reports (TumbleBot against itself). */
    private final java.util.concurrent.atomic.AtomicBoolean spectatorPushing = new java.util.concurrent.atomic.AtomicBoolean();
    private long lastSpectatorPush;
    /** The last game state sent to spectators, sent at once to one who joins. */
    private volatile String lastSpectatorState;
    private final List<RegisteredPlayer> registered = new ArrayList<>();
    /** An endless match of best-of-three matches: the decks as the match began, which each new match starts with. */
    private final List<Deck> originalDecks = new ArrayList<>();
    /** An endless match of best-of-three matches: the games played in the match in progress (0 when a match has just been decided). */
    private int seriesGames;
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
    /** When each seat asked to concede the current game, or 0. */
    private final long[] concededAt;
    private HostedMatch hosted;
    private boolean started;
    private boolean gameRunning;
    private boolean over;
    /** Which seats pressed Rematch on the match-over popup (Brett, 2027-01-02); both pressing sends them on to the site's deck selection. */
    private final boolean[] rematch = new boolean[2];
    private boolean deleted;
    /** The game being played or last played, from 1. */
    private int game;
    /** The seat index made to lose the current game (timeout, disconnect), or -1. */
    private int forcedLoser = -1;
    private String forcedReason;
    private long forcedAt;
    /** The seat index that lost the match by staying disconnected or running out of time, or -1; and why. */
    private int matchLoser = -1;
    private String matchLoseReason;
    /** Seats that have pressed Ready (ready countdown). */
    private final boolean[] ready;
    /** Between games: the players are sideboarding for game {@link #sideboardGame} until {@link #sideboardEndsAt}. */
    private boolean sideboarding;
    private int sideboardGame;
    private long sideboardEndsAt;
    private final boolean[] sideboardDone;
    /** Each seat's distinct cards (main deck, then sideboard), whose places are the keys of the sideboarding messages. */
    private final List<List<PaperCard>> sideboardCards = new ArrayList<>();
    /** Each seat's confirmed main deck for the next game, or null to keep the last one. */
    private final CardPool[] chosenMain;
    /** The main deck's least size and the sideboard's greatest, from the decks the match was created with. */
    private final int[] minMain;
    private final int[] maxSide;
    private long overAt;
    private long lastTick;
    private long lastClockSent;
    /**
     * Each seat's time spent deciding so far in a match with no clock, shown counting up with the same running rule as
     * the chess clock (Brett, 2026-12-16).
     */
    private final long[] playedMillis;
    /** Each AI seat's decision time not yet a whole millisecond. */
    private final long[] aiNanos;
    /** Per seat: time its timer ran while TumbleBot controlled it, in the current game (see {@link BotTimeGuard}). */
    private final BotTimeGuard[] botTime;
    /** Per seat: a person had TumbleBot playing for them while their timer ran, in the current game. */
    private final boolean[] botUsed;
    private int lastElapsedRunning = -2;
    private long lastElapsedSent;
    private int lastRunning = -2;
    /** The last game's result as sent to the browsers, sent again to one that reconnects before the next game. */
    private JsonObject lastResult;

    private TbldOnlineMatch(final TbldWebServer server, final String id, final int bestOf, final long clockMillis,
            final long disconnectMillis, final long readyMillis, final long sideboardMillis, final List<Seat> players,
            final String eventsUrl, final String returnUrl, final JsonObject description) {
        this.server = server;
        this.description = description;
        final Path saveDir = TbldMatchSave.configuredDir();
        this.save = saveDir == null ? null : new TbldMatchSave(saveDir, id, this::saveState);
        this.id = id;
        this.bestOf = bestOf;
        this.clockMillis = clockMillis;
        this.disconnectMillis = disconnectMillis;
        this.readyMillis = readyMillis;
        this.sideboardMillis = sideboardMillis;
        this.players = List.copyOf(players);
        this.eventsUrl = eventsUrl;
        this.returnUrl = returnUrl;
        final int n = players.size();
        this.channels = new AtomicReferenceArray<>(n);
        this.disconnectedSince = new long[n];
        // Time before the ready countdown ends doesn't count
        Arrays.fill(disconnectedSince, readyEndsAt());
        for (int i = 0; i < n; i++) {
            if (players.get(i).ai()) {
                // The AI is never disconnected
                disconnectedSince[i] = 0;
            }
        }
        this.everConnected = new boolean[n];
        this.clockLeft = new long[n];
        this.playedMillis = new long[n];
        this.aiNanos = new long[n];
        this.botTime = new BotTimeGuard[n];
        this.botUsed = new boolean[n];
        for (int i = 0; i < n; i++) {
            botTime[i] = new BotTimeGuard();
        }
        Arrays.fill(clockLeft, clockMillis);
        this.wins = new int[n];
        this.concessionPending = new boolean[n];
        this.concededAt = new long[n];
        this.ready = new boolean[n];
        this.sideboardDone = new boolean[n];
        this.chosenMain = new CardPool[n];
        this.minMain = new int[n];
        this.maxSide = new int[n];
        for (int i = 0; i < n; i++) {
            final Deck d = players.get(i).deck();
            final List<PaperCard> distinct = new ArrayList<>();
            for (final DeckSection sec : List.of(DeckSection.Main, DeckSection.Sideboard)) {
                if (d.has(sec)) {
                    for (final var e : d.get(sec)) {
                        if (!distinct.contains(e.getKey())) {
                            distinct.add(e.getKey());
                        }
                    }
                }
            }
            sideboardCards.add(distinct);
            minMain[i] = Math.min(60, d.getMain().countAll());
            maxSide[i] = Math.max(15, d.has(DeckSection.Sideboard) ? d.get(DeckSection.Sideboard).countAll() : 0);
        }
        for (int i = 0; i < n; i++) {
            final int index = i;
            final BrowserSeat seat = new BrowserSeat(i + 1, () -> channels.get(index));
            seat.setAfterState(this::seatSentState);
            seats.add(seat);
            final Seat p = players.get(i);
            originalDecks.add(new Deck(p.deck()));
            registered.add(new RegisteredPlayer(p.deck()).setPlayer(p.ai()
                    ? GamePlayerUtil.createAiPlayer(p.name(), 0) : new LobbyPlayerHuman(p.name())));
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
            final long readyMillis = seconds(o, "readySeconds") * 1000;
            final long sideboardMillis = seconds(o, "sideboardSeconds") * 1000;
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
                final boolean ai = p.has("ai") && !p.get("ai").isJsonNull() && p.get("ai").getAsBoolean();
                final String avatar = str(p, "avatar");
                players.add(new Seat(seat, ai ? null : str(p, "userId"), name, deck, ai,
                        avatar != null && avatar.matches("https?://\\S{1,500}") ? avatar : null));
            }
            if (!unknown.isEmpty()) {
                throw new BadMatch("The game server doesn't have every card in these decks.", List.copyOf(unknown));
            }
            for (final Seat s : players) {
                if (s.userId() == null && !s.ai()) {
                    throw new BadMatch("Every player needs a userId.", List.of());
                }
            }
            if (o.has("endless") && o.get("endless").getAsBoolean() && !players.stream().allMatch(Seat::ai)) {
                throw new BadMatch("An endless match is between two AI players.", List.of());
            }
            final TbldOnlineMatch match = new TbldOnlineMatch(server, id, bestOf, clock, disconnect, readyMillis,
                    sideboardMillis, players, str(o, "eventsUrl"), str(o, "returnUrl"), o.deepCopy());
            // Games each seat has before game 1 (a tournament Grand Final's head start)
            final JsonElement head = o.get("wins");
            if (head != null && head.isJsonArray()) {
                for (int i = 0; i < players.size(); i++) {
                    match.wins[i] = head.getAsJsonArray().get(i).getAsInt();
                    if (match.wins[i] < 0 || match.wins[i] * 2 > bestOf) {
                        throw new BadMatch("wins must leave the match undecided.", List.of());
                    }
                }
            }
            return match;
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

    /** A number of seconds, 0 when missing or null. */
    private static long seconds(final JsonObject o, final String key) {
        final JsonElement e = o.get(key);
        final long v = e == null || e.isJsonNull() ? 0 : e.getAsLong();
        if (v < 0) {
            throw new IllegalArgumentException(key + " must not be negative");
        }
        return v;
    }

    private long readyEndsAt() {
        return createdAt + readyMillis;
    }

    /** A tournament match tells the client where the tournament is, for the button back in the end-of-match popup. */
    private void addTournamentUrl(final JsonObject o) {
        final String url = str(description, "tournamentUrl");
        if (url != null) {
            o.addProperty("tournamentUrl", url);
        }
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
        return seat >= 1 && seat <= players.size() && !players.get(seat - 1).ai() && players.get(seat - 1).userId().equals(userId);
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
            if (over && rematchKind() != null) {
                write(ch, rematchMessage());
            }
        }
        if (clockMillis > 0) {
            write(ch, clocks(i, lastRunning));
        } else {
            write(ch, elapsedMessage(i, lastElapsedRunning));
        }
        if (readyMillis > 0 && !started) {
            broadcast(readyMessage());
        }
        if (sideboarding) {
            write(ch, sideboardMessage(i));
        }
        maybeStart();
    }

    /** A seat's connection closed. */
    synchronized void disconnected(final int seat, final Channel ch) {
        if (channels.compareAndSet(seat - 1, ch, null)) {
            disconnectedSince[seat - 1] = Math.max(System.currentTimeMillis(), readyEndsAt());
        }
    }

    /** A message from a seat's browser. The playtest's restart and deck choice don't apply. */
    void receive(final int seat, final JsonObject msg) {
        final String type = msg.has("t") ? msg.get("t").getAsString() : "";
        if ("act".equals(type) && msg.has("m") && "concede".equals(msg.get("m").getAsString())) {
            concede(seat - 1);
        } else if ("act".equals(type) && msg.has("m") && "concedeMatch".equals(msg.get("m").getAsString())) {
            concedeMatch(seat - 1);
        } else if ("rematch".equals(type)) {
            pressRematch(seat - 1);
        } else if ("ready".equals(type)) {
            setReady(seat - 1);
        } else if ("sideboard".equals(type)) {
            sideboard(seat - 1, msg);
        } else if (!"restart".equals(type) && !"deck".equals(type)) {
            seats.get(seat - 1).receive(msg);
        }
    }

    /**
     * What the match-over popup offers as a Rematch (Brett, 2027-01-02): "bot" against TumbleBot, "human" between two people, and
     * nothing in competitive matches (ranked, league, tournament), between two TumbleBots, or for a visitor with no account.
     */
    private String rematchKind() {
        if ((description.has("competitive") && description.get("competitive").getAsBoolean()) || endless() || description.has("guest") || players.size() != 2) {
            return null;
        }
        final long bots = players.stream().filter(Seat::ai).count();
        return bots == 0 ? "human" : bots == 1 ? "bot" : null;
    }

    private JsonObject rematchMessage() {
        final JsonObject o = message("rematch");
        final JsonArray a = new JsonArray();
        for (final boolean b : rematch) {
            a.add(b);
        }
        o.add("pressed", a);
        return o;
    }

    /** A player pressed Rematch: the other player's popup shows it; with both pressed, both go on to the site's deck selection. */
    private synchronized void pressRematch(final int i) {
        if (!over || deleted || !"human".equals(rematchKind()) || lastResult == null || "abandoned".equals(lastResult.get("reason").getAsString())) {
            return;
        }
        if (!rematch[i]) {
            rematch[i] = true;
            log("seat " + (i + 1) + " wants a rematch");
        }
        final JsonObject o = rematchMessage();
        if (rematch[0] && rematch[1]) {
            o.addProperty("go", true);
        }
        broadcast(o);
    }

    /** A player concedes the current game. */
    private synchronized void concede(final int i) {
        if (gameRunning && forcedLoser < 0) {
            concessionPending[i] = true;
            if (concededAt[i] == 0) {
                concededAt[i] = System.currentTimeMillis();
            }
        }
    }

    /**
     * The game thread died from an exception: the game can never end by itself, so the match is closed with no result (the site
     * then shows no game in progress) and the players are told. Runs on the game thread.
     */
    private void gameCrashed(final Throwable ex) {
        synchronized (this) {
            if (over || deleted || !gameRunning) {
                return;
            }
            log("game " + game + " crashed in the engine: " + ex);
            if (rebuildAfterCrash()) {
                return;
            }
            endMatch(null, "abandoned", null, "abandoned");
        }
        for (final BrowserSeat s : seats) {
            s.releasePending();
        }
    }

    /** A player concedes the whole match: the opponent wins it, like a disconnect forfeit but with reason concede. */
    private synchronized void concedeMatch(final int i) {
        if (over || deleted || matchLoser >= 0) {
            return;
        }
        log("seat " + (i + 1) + " concedes the match");
        matchLoser = i;
        matchLoseReason = "concede";
        if (gameRunning) {
            // finishGame ends the match once the game has ended
            forfeit(i, "concede");
        } else {
            endMatch(null, "concede", other(i) + 1, "concede");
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
        o.addProperty("ready", readyMillis > 0 && !started);
        o.addProperty("returnUrl", returnUrl);
        addTournamentUrl(o);
        final String rematchKind = rematchKind();
        if (rematchKind != null) {
            o.addProperty("rematch", rematchKind);
        }
        // A visitor with no account gets their own end-of-game window; the site says whose seat that is
        final JsonElement guest = description.get("guest");
        if (guest != null && guest.isJsonObject() && guest.getAsJsonObject().get("seat").getAsInt() == seat) {
            o.add("guest", guest.deepCopy());
        }
        // Avatar pictures by player name, as the game state names players
        final JsonObject avatars = new JsonObject();
        for (final Seat p : players) {
            if (p.avatar() != null) {
                avatars.addProperty(p.name(), p.avatar());
            }
        }
        o.add("avatars", avatars);
        return o;
    }

    // ------------------------------------------------------------------ the ready countdown

    /** A player pressed Ready. Game 1 starts when both have (or when the countdown ends). */
    private synchronized void setReady(final int i) {
        if (readyMillis == 0 || started || over || deleted || ready[i]) {
            return;
        }
        ready[i] = true;
        log("seat " + (i + 1) + " is ready");
        broadcast(readyMessage());
        maybeStart();
    }

    private JsonObject readyMessage() {
        final JsonObject o = message("ready");
        o.addProperty("left", Math.max(0, readyEndsAt() - System.currentTimeMillis()));
        final JsonArray r = new JsonArray();
        for (final boolean b : ready) {
            r.add(b);
        }
        o.add("ready", r);
        return o;
    }

    // ------------------------------------------------------------------ sideboarding

    /** Starts sideboarding for game {@code next}, or the game itself when nobody has a sideboard. Holds the lock. */
    private void beginSideboarding(final int next) {
        boolean any = false;
        for (int i = 0; i < players.size(); i++) {
            final Deck d = registered.get(i).getDeck();
            // The AI sideboards in the engine as the next game starts
            sideboardDone[i] = players.get(i).ai() || !d.has(DeckSection.Sideboard) || d.get(DeckSection.Sideboard).isEmpty();
            chosenMain[i] = null;
            any |= !sideboardDone[i];
        }
        if (sideboardMillis == 0 || !any) {
            startGame(next);
            return;
        }
        log("sideboarding for game " + next);
        sideboarding = true;
        sideboardGame = next;
        sideboardEndsAt = System.currentTimeMillis() + sideboardMillis;
        for (int i = 0; i < players.size(); i++) {
            write(channels.get(i), sideboardMessage(i));
        }
    }

    /**
     * What seat index {@code i} sideboards: each distinct card ({@code key}, name, picture) with its count in
     * the main deck and in the sideboard, the time left, and whether the player has confirmed.
     */
    private JsonObject sideboardMessage(final int i) {
        final JsonObject o = message("sideboard");
        o.addProperty("game", sideboardGame);
        o.addProperty("left", Math.max(0, sideboardEndsAt - System.currentTimeMillis()));
        o.addProperty("done", sideboardDone[i]);
        o.addProperty("minMain", minMain[i]);
        o.addProperty("maxSide", maxSide[i]);
        final Deck d = registered.get(i).getDeck();
        final CardPool main = chosenMain[i] != null ? chosenMain[i] : d.getMain();
        final JsonArray cards = new JsonArray();
        final List<PaperCard> distinct = sideboardCards.get(i);
        for (int k = 0; k < distinct.size(); k++) {
            final PaperCard c = distinct.get(k);
            final int total = count(d, c);
            final JsonObject x = new JsonObject();
            x.addProperty("key", k);
            x.addProperty("name", c.getName());
            x.addProperty("img", TbldPictures.urlFor(c.getName(), c.getArtIndex()));
            x.addProperty("type", c.getRules().getType().toString());
            x.addProperty("cmc", c.getRules().getManaCost().getCMC());
            x.addProperty("main", main.count(c));
            x.addProperty("side", total - main.count(c));
            cards.add(x);
        }
        o.add("cards", cards);
        return o;
    }

    private static int count(final Deck d, final PaperCard c) {
        return d.getMain().count(c) + (d.has(DeckSection.Sideboard) ? d.get(DeckSection.Sideboard).count(c) : 0);
    }

    /**
     * A player confirms their deck for the next game: {@code main} gives each key's count in the main deck.
     * A choice that isn't the player's cards, or makes the main deck too small or the sideboard too large, is refused.
     */
    private synchronized void sideboard(final int i, final JsonObject msg) {
        if (!sideboarding || sideboardDone[i] || !msg.has("main") || !msg.get("main").isJsonObject()) {
            return;
        }
        final Deck d = registered.get(i).getDeck();
        final List<PaperCard> distinct = sideboardCards.get(i);
        final CardPool main = new CardPool();
        int mainSize = 0;
        int total = 0;
        try {
            for (final var e : msg.getAsJsonObject("main").entrySet()) {
                final int k = Integer.parseInt(e.getKey());
                final int n = e.getValue().getAsInt();
                if (k < 0 || k >= distinct.size() || n < 0 || n > count(d, distinct.get(k))) {
                    throw new IllegalArgumentException("bad count");
                }
                if (n > 0) {
                    main.add(distinct.get(k), n);
                    mainSize += n;
                }
            }
        } catch (final RuntimeException e) {
            write(channels.get(i), refusal("That isn't your deck."));
            return;
        }
        for (final PaperCard c : distinct) {
            total += count(d, c);
        }
        if (mainSize < minMain[i]) {
            write(channels.get(i), refusal("Your deck needs at least " + minMain[i] + " cards."));
            return;
        }
        if (total - mainSize > maxSide[i]) {
            write(channels.get(i), refusal("Your sideboard can have at most " + maxSide[i] + " cards."));
            return;
        }
        chosenMain[i] = main;
        sideboardDone[i] = true;
        log("seat " + (i + 1) + " sideboarded");
        write(channels.get(i), sideboardMessage(i));
        boolean all = true;
        for (final boolean b : sideboardDone) {
            all &= b;
        }
        if (all) {
            finishSideboarding();
        }
    }

    private static JsonObject refusal(final String text) {
        final JsonObject o = message("sideboard_refused");
        o.addProperty("text", text);
        return o;
    }

    /** Every player has confirmed a deck or run out of time: the confirmed decks are used, and the next game starts. Holds the lock. */
    private void finishSideboarding() {
        sideboarding = false;
        for (int i = 0; i < players.size(); i++) {
            if (chosenMain[i] == null) {
                continue;
            }
            final Deck d = registered.get(i).getDeck();
            final CardPool all = new CardPool();
            all.addAll(d.getMain());
            all.addAll(d.getOrCreate(DeckSection.Sideboard));
            for (final var e : chosenMain[i]) {
                all.remove(e.getKey(), e.getValue());
            }
            d.getMain().clear();
            d.getMain().addAll(chosenMain[i]);
            d.get(DeckSection.Sideboard).clear();
            d.get(DeckSection.Sideboard).addAll(all);
            chosenMain[i] = null;
        }
        broadcast(message("sideboard_over"));
        startGame(sideboardGame);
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

    /** To every player and spectator: only what everyone may know (the ready countdown, a game's result, a new game). */
    private void broadcast(final JsonObject msg) {
        for (int i = 0; i < channels.length(); i++) {
            write(channels.get(i), msg);
        }
        toWatchers(msg);
    }

    private void toWatchers(final JsonObject msg) {
        if (watchers.isEmpty()) {
            return;
        }
        final String text = msg.toString();
        for (final Channel ch : watchers) {
            writeText(ch, text);
        }
    }

    private static void writeText(final Channel ch, final String text) {
        if (ch != null && ch.isActive()) {
            ch.writeAndFlush(new TextWebSocketFrame(text));
        }
    }

    // ------------------------------------------------------------------ spectators

    /**
     * Whether the site allows watching this match (Brett, 2026-12-30: tournament and non-competitive games can be watched,
     * ranked and league games can't). The site says so with {@code spectators}; without it, nobody may watch.
     */
    boolean allowsSpectators() {
        return description.has("spectators") && description.get("spectators").getAsBoolean();
    }

    /** A spectator has connected with a valid watch token. The players are not told. */
    void watch(final Channel ch) {
        final JsonObject hello = message("hello");
        hello.addProperty("online", true);
        hello.addProperty("spectator", true);
        hello.addProperty("match", id);
        hello.addProperty("bestOf", bestOf);
        hello.addProperty("returnUrl", returnUrl);
        addTournamentUrl(hello);
        final JsonArray names = new JsonArray();
        final JsonObject avatars = new JsonObject();
        for (final Seat p : players) {
            names.add(p.name());
            if (p.avatar() != null) {
                avatars.addProperty(p.name(), p.avatar());
            }
        }
        hello.add("names", names);
        hello.add("avatars", avatars);
        synchronized (this) {
            if (deleted) {
                ch.close();
                return;
            }
            hello.addProperty("game", game);
            hello.addProperty("clock", clockMillis > 0);
            hello.addProperty("ready", readyMillis > 0 && !started);
            watchers.add(ch);
            write(ch, hello);
            if (lastResult != null && !gameRunning) {
                write(ch, lastResult);
            }
            write(ch, clockMillis > 0 ? clocks(0, lastRunning) : elapsedMessage(0, lastElapsedRunning));
            if (readyMillis > 0 && !started) {
                write(ch, readyMessage());
            }
        }
        log("a spectator joined (" + watchers.size() + " watching)");
        // The board as it stands, built away from the game and the network threads
        server.scheduler().execute(() -> {
            try {
                final String state = spectatorView.spectatorState();
                if (state != null) {
                    lastSpectatorState = state;
                    writeText(ch, state);
                } else if (lastSpectatorState != null) {
                    writeText(ch, lastSpectatorState);
                }
            } catch (final RuntimeException e) {
                e.printStackTrace();
            }
        });
    }

    /** A spectator's connection closed. */
    void unwatch(final Channel ch) {
        if (watchers.remove(ch)) {
            log("a spectator left (" + watchers.size() + " watching)");
        }
    }

    /** A message from a spectator: it may only ask for the game log ({@code {t:"log", from}}). */
    void fromSpectator(final Channel ch, final JsonObject msg) {
        if (watchers.contains(ch) && msg.has("t") && "log".equals(msg.get("t").getAsString())) {
            writeText(ch, spectatorView.spectatorLog(msg.has("from") ? msg.get("from").getAsInt() : 0));
        }
    }

    /** After a player's seat has sent its game state: the spectators get theirs (built on the same thread). */
    private void seatSentState() {
        if (watchers.isEmpty()) {
            return;
        }
        synchronized (spectatorView) {
            final String state = spectatorView.spectatorState();
            if (state == null || state.equals(lastSpectatorState)) {
                return;
            }
            lastSpectatorState = state;
            for (final Channel ch : watchers) {
                writeText(ch, state);
            }
        }
    }

    /** The game's view, for spectators of a game with no person's seat to read it through. */
    private forge.game.GameView spectatedView() {
        final HostedMatch m = hosted;
        final Game g = m == null ? null : m.getGame();
        return g == null ? null : g.getView();
    }

    /**
     * From the clock's tick: in a game no person's seat reports (TumbleBot against itself), spectators get the board a few
     * times a second, built on the scheduler, never two at once.
     */
    private void pushSpectatorState(final long now) {
        if (watchers.isEmpty() || !gameRunning || now - lastSpectatorPush < 300 || watchedSeat() != null
                || !spectatorPushing.compareAndSet(false, true)) {
            return;
        }
        lastSpectatorPush = now;
        server.scheduler().execute(() -> {
            try {
                seatSentState();
            } catch (final RuntimeException e) {
                // The engine changed the board while it was read: the next tick tries again
            } finally {
                spectatorPushing.set(false);
            }
        });
    }

    /** A person's seat, whose game view the spectators' view reads; null before the game has begun. */
    private BrowserSeat watchedSeat() {
        for (final BrowserSeat s : seats) {
            if (s.getController() instanceof forge.player.PlayerControllerHuman) {
                return s;
            }
        }
        return null;
    }

    /** The id of seat 1's player in the current game, whom spectators see at the bottom; null while unknown. */
    private Integer bottomPlayerId() {
        final HostedMatch m = hosted;
        final Game g = m == null ? null : m.getGame();
        if (g != null) {
            for (final Player p : g.getRegisteredPlayers()) {
                if (registered.indexOf(p.getRegisteredPlayer()) == 0) {
                    return p.getId();
                }
            }
        }
        return null;
    }

    private void closeWatchers() {
        for (final Channel ch : watchers) {
            ch.close();
        }
        watchers.clear();
    }

    private boolean connected(final int i) {
        if (players.get(i).ai()) {
            return true;
        }
        final Channel c = channels.get(i);
        return c != null && c.isActive();
    }

    // ------------------------------------------------------------------ games

    private void maybeStart() {
        if (started || over || deleted) {
            return;
        }
        for (int i = 0; i < players.size(); i++) {
            if (!connected(i) || (readyMillis > 0 && !ready[i] && !players.get(i).ai())) {
                return;
            }
        }
        begin();
    }

    /** Starts game 1. Holds the lock. */
    private void begin() {
        started = true;
        if (readyMillis > 0) {
            broadcast(message("ready_over"));
        }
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
        Arrays.fill(concessionPending, false);
        Arrays.fill(concededAt, 0L);
        for (final BotTimeGuard b : botTime) {
            b.reset();
        }
        lastRunning = -2;
        if (resumeLog == null) {
            Arrays.fill(botUsed, false);
            if (endless()) {
                // (Brett, 2026-12-31) timers don't carry over from one game of an endless match to the next
                Arrays.fill(playedMillis, 0L);
                lastElapsedSent = 0;
            }
        }
        // A new Forge match for game 1, and for a game rebuilt after a restart or a crash
        final boolean fresh = hosted == null;
        if (fresh) {
            hosted = new HostedMatch();
            hosted.setEndGameHook(this::gameEnded);
            hosted.setCrashHook(this::gameCrashed);
        }
        final HostedMatch m = hosted;
        // The game's randomness comes from a seed, and what else decides it is written down, so it can be rebuilt
        final boolean rebuilding = resumeLog != null;
        final long seed = rebuilding ? resumeSeed : new SecureRandom().nextLong();
        final TbldReplay rec = new TbldReplay(seed, rebuilding ? resumeLog : List.of());
        resumeLog = null;
        replay = rec;
        if (rebuilding) {
            log("rebuilding game " + number + " from " + rec.remaining() + " saved entries");
        }
        rec.setListener(new TbldReplay.Listener() {
            @Override
            public void appended(final TbldReplay r) {
                saveSoon();
            }

            @Override
            public void wentLive(final TbldReplay r, final String why) {
                log("game " + number + " is live again (" + why + ")");
                for (final BrowserSeat s : seats) {
                    s.wentLive();
                }
            }
        });
        // Competitive games (ranked, league, tournament; the site says which) limit the TumbleBot button to one turn cycle
        final boolean competitive = description.has("competitive") && description.get("competitive").getAsBoolean();
        for (final BrowserSeat s : seats) {
            s.setBotLimited(competitive);
            s.setReplay(rec);
        }
        final java.util.concurrent.atomic.AtomicBoolean saved = new java.util.concurrent.atomic.AtomicBoolean();
        rec.addPriorityHook(() -> {
            // The decks are saved as they are once play starts: TumbleBot sideboards as the game starts
            if (!saved.getAndSet(true)) {
                saveSoon();
            }
            // With no person's seat to report the game, spectators hear of it from here, on the game thread like a seat does
            if (watchedSeat() == null) {
                seatSentState();
            }
        });
        final boolean observed = endless();
        m.setGameThreadSetup(g -> {
            MyRandom.setRandom(new Random(seed));
            g.setTbldReplay(rec);
            g.setTbldObserved(observed);
            g.setTbldBugSink((message, details) -> {
                final JsonObject bug = event("bug");
                bug.addProperty("message", message);
                bug.addProperty("details", details);
                post(bug);
            });
        });
        final int loser = previousLoser;
        saveSoon();
        final JsonObject reset = message("reset");
        final Thread t = new Thread(() -> {
            try {
                if (fresh) {
                    if (number > 1 || rebuilding) {
                        broadcast(reset);
                    }
                    MyRandom.setRandom(new Random(seed));
                    // A game rebuilt from its record has its sideboarding in the saved decks already
                    TbldWebServer.startHostedMatch(m, seats, registered, bestOf, number > 1 && !observed ? loser : -1,
                            number > 1 && !rebuilding && (!endless() || (bestOf > 1 && seriesGames > 0)));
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
                for (final String line : forge.game.GameLogClean.humanLines(g.getGameLog().getAllEntries(), 0)) {
                    log.add(line);
                }
            }
            final Integer w = winner == null || winner < 1 ? null : winner;
            if (forcedLoser >= 0) {
                finishGame(w, reason, log);
                return;
            }
            // The players see the state that ended the game (a life total of 0 or less) before the result replaces it
            for (final BrowserSeat s : seats) {
                s.sendFinalState();
            }
            final String why = reason;
            final int ending = game;
            server.scheduler().schedule(() -> {
                synchronized (this) {
                    if (gameRunning && !deleted && game == ending) {
                        finishGame(w, why, log);
                    }
                }
            }, FINAL_STATE_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    /** Records the end of the current game and starts the next one or ends the match. Holds the lock. */
    private void finishGame(final Integer winner, final String reason, final JsonArray log) {
        log("game " + game + ": " + (winner == null ? "no winner" : "seat " + winner + " wins") + " (" + reason + ")");
        gameRunning = false;
        replay = null;
        if (winner != null) {
            wins[winner - 1]++;
        }
        boolean seriesOver = false;
        if (endless() && bestOf > 1) {
            seriesGames++;
            seriesOver = (winner != null && wins[winner - 1] * 2 > bestOf) || (seriesGames >= bestOf && wins[0] != wins[1]);
        }
        // Forge: the loser chooses who goes first in the next game (after a draw, the first player)
        previousLoser = winner == null ? 0 : other(winner - 1);
        final JsonObject e = event("game_ended");
        e.addProperty("game", game);
        e.addProperty("winnerSeat", winner);
        e.addProperty("reason", reason);
        e.add("log", log);
        addGameFacts(e);
        post(e);
        if (seriesOver) {
            // A match of the repeating TumbleBot match is decided: the next starts with the decks as they were, and no sideboarding
            seriesGames = 0;
            Arrays.fill(wins, 0);
            for (int i = 0; i < players.size(); i++) {
                final Deck d = registered.get(i).getDeck();
                d.getMain().clear();
                d.getMain().addAll(originalDecks.get(i).getMain());
                final CardPool side = d.getOrCreate(DeckSection.Sideboard);
                side.clear();
                if (originalDecks.get(i).has(DeckSection.Sideboard)) {
                    side.addAll(originalDecks.get(i).get(DeckSection.Sideboard));
                }
            }
        }
        // No drawn matches: once "best of" games are played, games go on until a player leads
        // An endless match (an admin's TumbleBot against itself) goes on until the admin stops it
        final boolean done = matchLoser >= 0 || (!endless() && ((winner != null && wins[winner - 1] * 2 > bestOf)
                || (game >= bestOf && wins[0] != wins[1])));
        if (!done) {
            lastResult = result(winner, reason, false, null);
            broadcast(lastResult);
            saveSoon();
            final int next = game + 1;
            server.scheduler().schedule(() -> {
                synchronized (this) {
                    if (!over && !deleted && game == next - 1 && !gameRunning && !sideboarding) {
                        beginSideboarding(next);
                    }
                }
            }, BETWEEN_GAMES_MILLIS, TimeUnit.MILLISECONDS);
            return;
        }
        if (matchLoser >= 0) {
            endMatch(winner, reason, other(matchLoser) + 1, matchLoseReason);
        } else {
            endMatch(winner, reason, wins[0] > wins[1] ? Integer.valueOf(1) : Integer.valueOf(2), reason);
        }
    }

    /** For the site's statistics: who was Player One, what the emblems do, who had TumbleBot play for them, and the decks. Holds the lock. */
    private void addGameFacts(final JsonObject o) {
        final Game g = hosted == null ? null : hosted.getGame();
        Player first = g == null ? null : g.getStartingPlayer();
        if (first == null && g != null) {
            // Set only after the mulligans: until then, whoever holds the Player One emblem
            first = g.getRegisteredPlayers().stream().filter(p -> p.getCardsIn(ZoneType.Command).stream()
                    .anyMatch(c -> c.isEmblem() && TbldEmblems.NAMES.get(0).equals(c.getName()))).findFirst().orElse(null);
        }
        final int seat = first == null ? 0 : registered.indexOf(first.getRegisteredPlayer()) + 1;
        if (seat > 0) {
            o.addProperty("firstSeat", seat);
        }
        o.addProperty("emblems", TbldEmblems.oneTwoFingerprint());
        final JsonArray bot = new JsonArray();
        for (final boolean b : botUsed) {
            bot.add(b);
        }
        o.add("botUsed", bot);
        // The registered decks hold this game's lists: sideboarding changes them only between games
        final JsonArray decks = new JsonArray();
        for (final RegisteredPlayer rp : registered) {
            final JsonObject d = new JsonObject();
            d.add("main", playedCards(rp.getDeck().getMain()));
            d.add("sideboard", playedCards(rp.getDeck().has(DeckSection.Sideboard) ? rp.getDeck().get(DeckSection.Sideboard) : new CardPool()));
            decks.add(d);
        }
        o.add("decks", decks);
    }

    /** A pool as the site describes a deck: {@code {name, count, art}}, the art version for basic lands. */
    private static JsonArray playedCards(final CardPool pool) {
        final JsonArray a = new JsonArray();
        for (final var e : pool) {
            final JsonObject c = new JsonObject();
            c.addProperty("name", e.getKey().getName());
            c.addProperty("count", e.getValue());
            if (e.getKey().getRules().getType().isBasicLand()) {
                c.addProperty("art", e.getKey().getArtIndex());
            }
            a.add(c);
        }
        return a;
    }

    /** Ends the match. Holds the lock. */
    private void endMatch(final Integer gameWinner, final String gameReason, final Integer winner, final String reason) {
        log("match over: " + (winner == null ? "no winner" : "seat " + winner + " wins") + " (" + reason + ")");
        over = true;
        overAt = System.currentTimeMillis();
        gameRunning = false;
        sideboarding = false;
        final JsonObject e = event("match_ended");
        e.addProperty("winnerSeat", winner);
        e.addProperty("reason", reason);
        post(e);
        lastResult = result(gameWinner, gameReason, true, winner);
        lastResult.addProperty("matchReason", reason);
        broadcast(lastResult);
        replay = null;
        saveSoon();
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
        o.addProperty("endless", endless());
        o.addProperty("matchOver", matchOver);
        o.addProperty("matchWinnerSeat", matchWinner);
        o.addProperty("returnUrl", returnUrl);
        return o;
    }

    /**
     * An admin's TumbleBot against itself (Brett, 2026-12-31), watched to see how TumbleBot plays: the games go on one after
     * another in this one match, so a spectator stays connected, until the site deletes the match. Each game's first player is
     * chosen at random, as in a game 1, since the loser choosing would skew the player one / player two statistics. TumbleBot
     * pauses as a person would be (see {@link forge.game.Game#isTbldObserved}).
     */
    private boolean endless() {
        return description.has("endless") && description.get("endless").getAsBoolean();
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
        if (!started && players.stream().allMatch(Seat::ai)) {
            // Nobody will connect to a match between AIs (two TumbleBots in a tournament): it starts by itself
            Arrays.fill(everConnected, true);
            maybeStart();
        }
        boolean anyConnected = false;
        for (final boolean b : everConnected) {
            anyConnected |= b;
        }
        if (!anyConnected) {
            if (now - readyEndsAt() >= disconnectMillis) {
                endMatch(null, "abandoned", null, "abandoned");
            }
            return;
        }
        if (!started && readyMillis > 0 && now >= readyEndsAt()) {
            log("the ready countdown has ended");
            begin();
            return;
        }
        pushSpectatorState(now);
        if (sideboarding && now >= sideboardEndsAt) {
            log("sideboarding time is up");
            finishSideboarding();
            return;
        }
        if (matchLoser < 0) {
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
        if (gameRunning && forcedLoser < 0) {
            // A concession the engine has not carried out (it is hung): the game is lost anyway
            for (int i = 0; i < seats.size(); i++) {
                if (concededAt[i] > 0 && now - concededAt[i] > CONCEDE_GRACE_MILLIS) {
                    log("seat " + (i + 1) + " conceded and the engine did not end the game: recording it");
                    concededAt[i] = 0;
                    forfeit(i, "concede");
                    forcedAt = now - FORCED_END_GRACE_MILLIS - 1;
                    break;
                }
            }
        }
        if (gameRunning && forcedLoser >= 0 && now - forcedAt > FORCED_END_GRACE_MILLIS) {
            // The engine didn't end the game after the forfeit; record it anyway
            finishGame(other(forcedLoser) + 1, forcedReason, new JsonArray());
            return;
        }
        if (gameRunning && now - lastSaved >= 10_000) {
            // The clocks
            saveSoon();
        }
        final TbldReplay rec = replay;
        if (rec != null && rec.isReplaying()) {
            // Rebuilding the game takes nobody's time
            decidingTime(0);
            return;
        }
        if (gameRunning && forcedLoser < 0) {
            final long[] ran = decidingTime(dt);
            final int running = decidingSeat();
            boolean ranOut = false;
            for (int i = 0; i < seats.size(); i++) {
                if (ran[i] == 0) {
                    continue;
                }
                if (clockMillis == 0) {
                    playedMillis[i] += ran[i];
                } else {
                    clockLeft[i] = Math.max(0, clockLeft[i] - ran[i]);
                }
                botTimeRan(i, now, ran[i]);
                if (clockMillis > 0 && clockLeft[i] == 0) {
                    // The clock covers the whole match: out of time loses the match
                    matchLoser = i;
                    matchLoseReason = "timeout";
                    ranOut = true;
                    forfeit(i, "timeout");
                }
            }
            if (clockMillis == 0) {
                if (running != lastElapsedRunning || now - lastElapsedSent >= 1000) {
                    lastElapsedRunning = running;
                    lastElapsedSent = now;
                    for (int i = 0; i < seats.size(); i++) {
                        write(channels.get(i), elapsedMessage(i, running));
                    }
                    // Spectators see seat 1 at the bottom
                    toWatchers(elapsedMessage(0, running));
                }
            } else if (ranOut || running != lastRunning || now - lastClockSent >= 1000) {
                lastRunning = running;
                lastClockSent = now;
                for (int i = 0; i < seats.size(); i++) {
                    write(channels.get(i), clocks(i, running));
                }
                toWatchers(clocks(0, running));
            }
        }
    }

    /**
     * The time each seat's timer ran in the last {@code dt}: a timer runs for the player making a decision, whoever has
     * priority (Brett, 2026-12-21). A person the game is waiting for, else whoever's AI has been deciding (an AI seat, or a
     * person with TumbleBot on); nobody while the game waits for no decision. Holds the lock.
     */
    private long[] decidingTime(final long dt) {
        final long[] ran = new long[seats.size()];
        final Game g = hosted == null ? null : hosted.getGame();
        final Map<Player, Long> ai = g == null ? Map.of() : g.getTbldDecisionClock().drain();
        boolean person = false;
        for (int i = 0; i < seats.size(); i++) {
            if (!players.get(i).ai() && seats.get(i).isDeciding()) {
                ran[i] = dt;
                person = true;
            }
        }
        if (person) {
            // The game thread waits for them: an AI's call still open around the question doesn't count
            return ran;
        }
        for (final Map.Entry<Player, Long> e : ai.entrySet()) {
            final int i = registered.indexOf(e.getKey().getRegisteredPlayer());
            if (i >= 0) {
                aiNanos[i] += e.getValue();
                ran[i] = aiNanos[i] / 1_000_000;
                aiNanos[i] %= 1_000_000;
            }
        }
        return ran;
    }

    /** The seat index whose decision the game is waiting for now, or -1. Holds the lock. */
    private int decidingSeat() {
        for (int i = 0; i < seats.size(); i++) {
            if (!players.get(i).ai() && seats.get(i).isDeciding()) {
                return i;
            }
        }
        final Game g = hosted == null ? null : hosted.getGame();
        final Player p = g == null ? null : g.getTbldDecisionClock().deciding();
        return p == null ? -1 : registered.indexOf(p.getRegisteredPlayer());
    }

    /**
     * Seat {@code i}'s timer ran for {@code dt}. If TumbleBot was playing for it (it is the AI, or its player has the TumbleBot button on)
     * and that makes 5 minutes of the last 6, the seat concedes the game (not the match). Holds the lock.
     */
    private void botTimeRan(final int i, final long now, final long dt) {
        if (!players.get(i).ai() && !seats.get(i).isBotOn()) {
            return;
        }
        botUsed[i] |= !players.get(i).ai();
        if (botTime[i].add(now, dt)) {
            log("seat " + (i + 1) + " spent 5 of the last 6 minutes under TumbleBot: conceding the game");
            botTime[i].reset();
            concede(i);
        }
    }

    private JsonObject elapsedMessage(final int seatIndex, final int running) {
        final JsonObject o = message("elapsed");
        o.addProperty("mine", playedMillis[seatIndex]);
        o.addProperty("opp", playedMillis[other(seatIndex)]);
        o.addProperty("running", running < 0 ? null : running == seatIndex ? "mine" : "opp");
        return o;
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
        matchLoser = i;
        matchLoseReason = "disconnect";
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

    /**
     * The site cancelled the match: close its connections and forget it, posting nothing. Returns the facts of the game
     * that was being played, or null if none was.
     */
    JsonObject delete() {
        JsonObject running = null;
        synchronized (this) {
            if (deleted) {
                return null;
            }
            if (gameRunning) {
                running = new JsonObject();
                running.addProperty("game", game);
                addGameFacts(running);
            }
            deleted = true;
        }
        if (save != null) {
            save.remove();
        }
        events.shutdownNow();
        for (int i = 0; i < channels.length(); i++) {
            final Channel c = channels.getAndSet(i, null);
            if (c != null && c.isActive()) {
                c.writeAndFlush(new TextWebSocketFrame(message("cancelled").toString())).addListener(ChannelFutureListener.CLOSE);
            }
        }
        for (final Channel ch : watchers) {
            if (ch.isActive()) {
                ch.writeAndFlush(new TextWebSocketFrame(message("cancelled").toString())).addListener(ChannelFutureListener.CLOSE);
            }
        }
        watchers.clear();
        release(true);
        return running;
    }

    /**
     * The server is stopping: the match ends here without a result, its connections close (the browsers try again) and
     * its save stays, for a server started again.
     */
    void shutdown() {
        synchronized (this) {
            if (deleted) {
                return;
            }
            deleted = true;
        }
        events.shutdownNow();
        for (int i = 0; i < channels.length(); i++) {
            final Channel c = channels.getAndSet(i, null);
            if (c != null) {
                c.close();
            }
        }
        closeWatchers();
        release(false);
    }

    /** A finished match is dropped once nobody needs it. Holds the lock. */
    private void forget() {
        deleted = true;
        if (save != null) {
            save.remove();
        }
        events.shutdown();
        for (int i = 0; i < channels.length(); i++) {
            final Channel c = channels.getAndSet(i, null);
            if (c != null) {
                c.close();
            }
        }
        closeWatchers();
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

    // ------------------------------------------------------------------ saving and rebuilding

    /** Writes the save soon, when saving is on. */
    private void saveSoon() {
        if (save != null && !deleted) {
            save.saveSoon();
        }
    }

    /**
     * The match as it is now, for its save: the match description, the score, the clocks, the decks as they are now (after
     * sideboarding), the events the site hasn't had, and for a game in progress its seed and record.
     */
    private synchronized JsonObject saveState() {
        lastSaved = System.currentTimeMillis();
        final JsonObject o = new JsonObject();
        o.addProperty("v", 1);
        o.add("create", description);
        o.addProperty("started", started);
        o.addProperty("game", game);
        o.addProperty("gameRunning", gameRunning);
        o.addProperty("over", over);
        o.addProperty("previousLoser", previousLoser);
        o.addProperty("seriesGames", seriesGames);
        o.addProperty("matchLoser", matchLoser);
        o.addProperty("matchLoseReason", matchLoseReason);
        final JsonArray w = new JsonArray();
        final JsonArray cl = new JsonArray();
        final JsonArray pl = new JsonArray();
        final JsonArray ec = new JsonArray();
        for (int i = 0; i < players.size(); i++) {
            w.add(wins[i]);
            cl.add(clockLeft[i]);
            pl.add(playedMillis[i]);
            ec.add(everConnected[i]);
        }
        o.add("wins", w);
        o.add("clockLeft", cl);
        o.add("playedMillis", pl);
        final JsonArray bu = new JsonArray();
        for (final boolean b : botUsed) {
            bu.add(b);
        }
        o.add("botUsed", bu);
        o.add("everConnected", ec);
        final JsonArray decks = new JsonArray();
        for (final RegisteredPlayer rp : registered) {
            final JsonObject d = new JsonObject();
            d.add("main", cards(rp.getDeck().getMain()));
            d.add("side", cards(rp.getDeck().has(DeckSection.Sideboard) ? rp.getDeck().get(DeckSection.Sideboard) : new CardPool()));
            decks.add(d);
        }
        o.add("decks", decks);
        final JsonArray ev = new JsonArray();
        synchronized (undelivered) {
            undelivered.forEach(ev::add);
        }
        o.add("events", ev);
        final TbldReplay r = replay;
        if (gameRunning && r != null) {
            o.addProperty("seed", r.getSeed());
            final JsonArray log = new JsonArray();
            for (final TbldReplay.Entry e : r.fullLog()) {
                final JsonObject x = new JsonObject();
                x.addProperty("k", e.kind());
                x.addProperty("s", e.seat());
                x.addProperty("d", e.data());
                x.addProperty("n", e.draws());
                x.addProperty("c", e.check());
                x.addProperty("p", e.step());
                log.add(x);
            }
            o.add("log", log);
        }
        return o;
    }

    private static JsonArray cards(final CardPool pool) {
        final JsonArray a = new JsonArray();
        for (final var e : pool) {
            final JsonArray c = new JsonArray();
            c.add(e.getKey().getName());
            c.add(e.getKey().getEdition());
            c.add(e.getKey().getArtIndex());
            c.add(e.getValue());
            a.add(c);
        }
        return a;
    }

    private static void restore(final CardPool pool, final JsonArray cards) {
        pool.clear();
        final CardDb db = FModel.getMagicDb().getCommonCards();
        for (final JsonElement el : cards) {
            final JsonArray c = el.getAsJsonArray();
            PaperCard card = db.getCard(c.get(0).getAsString(), c.get(1).getAsString(), c.get(2).getAsInt());
            if (card == null) {
                card = card(c.get(0).getAsString(), c.get(2).getAsInt());
            }
            if (card == null) {
                throw new IllegalStateException("the card " + c.get(0).getAsString() + " is no longer known");
            }
            pool.add(card, c.get(3).getAsInt());
        }
    }

    /**
     * The match saved in {@code dir} under {@code id}, from its latest save, or if that can't be used from the one before it;
     * null if neither can. Start it with {@link #resumeAfterRestart}.
     */
    static TbldOnlineMatch resume(final TbldWebServer server, final Path dir, final String id) {
        for (final JsonObject o : TbldMatchSave.load(dir, id)) {
            try {
                return fromSave(server, o);
            } catch (final BadMatch | RuntimeException e) {
                System.out.println("TBLD match " + id + ": a save can't be used: " + e.getMessage());
            }
        }
        return null;
    }

    private static TbldOnlineMatch fromSave(final TbldWebServer server, final JsonObject o) throws BadMatch {
        final TbldOnlineMatch m = parse(server, o.getAsJsonObject("create"));
        synchronized (m) {
            m.started = o.get("started").getAsBoolean();
            m.game = o.get("game").getAsInt();
            m.gameRunning = o.get("gameRunning").getAsBoolean();
            m.over = o.get("over").getAsBoolean();
            m.previousLoser = o.get("previousLoser").getAsInt();
            m.seriesGames = o.has("seriesGames") ? o.get("seriesGames").getAsInt() : 0;
            m.matchLoser = o.get("matchLoser").getAsInt();
            m.matchLoseReason = str(o, "matchLoseReason");
            for (int i = 0; i < m.players.size(); i++) {
                m.wins[i] = o.getAsJsonArray("wins").get(i).getAsInt();
                m.clockLeft[i] = o.getAsJsonArray("clockLeft").get(i).getAsLong();
                if (o.has("playedMillis") && o.get("playedMillis").isJsonArray()) {
                    m.playedMillis[i] = o.getAsJsonArray("playedMillis").get(i).getAsLong();
                }
                m.everConnected[i] = o.getAsJsonArray("everConnected").get(i).getAsBoolean();
                m.botUsed[i] = o.has("botUsed") && o.getAsJsonArray("botUsed").get(i).getAsBoolean();
                final JsonObject d = o.getAsJsonArray("decks").get(i).getAsJsonObject();
                final Deck deck = m.registered.get(i).getDeck();
                restore(deck.getMain(), d.getAsJsonArray("main"));
                restore(deck.getOrCreate(DeckSection.Sideboard), d.getAsJsonArray("side"));
            }
            for (final JsonElement e : o.getAsJsonArray("events")) {
                m.undelivered.add(e.getAsString());
            }
            if (m.gameRunning && o.has("log")) {
                m.resumeSeed = o.get("seed").getAsLong();
                final List<TbldReplay.Entry> log = new ArrayList<>();
                for (final JsonElement el : o.getAsJsonArray("log")) {
                    final JsonObject x = el.getAsJsonObject();
                    log.add(new TbldReplay.Entry(x.get("k").getAsString(), x.get("s").getAsInt(), str(x, "d"),
                            x.get("n").getAsLong(), str(x, "c"), x.get("p").getAsLong()));
                }
                m.resumeLog = log;
            }
        }
        return m;
    }

    /**
     * Carries on a match loaded from its save after the server restarted: the game in progress is rebuilt (the players
     * reconnect into it), sideboarding for the next game starts again, a match not yet started waits for its players, and
     * the events the site hasn't had are posted. The players have the full disconnect time to come back.
     */
    synchronized void resumeAfterRestart() {
        final long now = System.currentTimeMillis();
        log("resumed after a restart");
        if (over) {
            overAt = now;
        } else if (!started) {
            createdAt = now;
            for (int i = 0; i < players.size(); i++) {
                if (!players.get(i).ai()) {
                    disconnectedSince[i] = readyEndsAt();
                }
            }
        } else {
            for (int i = 0; i < players.size(); i++) {
                if (!players.get(i).ai()) {
                    disconnectedSince[i] = now;
                }
            }
            if (gameRunning) {
                startGame(game);
                if (matchLoser >= 0) {
                    forfeit(matchLoser, matchLoseReason);
                }
            } else {
                beginSideboarding(game + 1);
            }
        }
        final List<String> again;
        synchronized (undelivered) {
            again = new ArrayList<>(undelivered);
        }
        again.forEach(this::send);
    }

    /**
     * The game crashed in the engine: it is rebuilt from its record up to before the last thing a person did (Brett,
     * 2026-12-13: "load the action before that instead"), with new seats, so whatever broke is not done again. A crash in
     * that game goes back one more action, up to {@link #MAX_CRASH_REBUILDS} times a match. Holds the lock.
     */
    private boolean rebuildAfterCrash() {
        final TbldReplay r = replay;
        if (r == null || crashRebuilds >= MAX_CRASH_REBUILDS) {
            return false;
        }
        final List<TbldReplay.Entry> played = r.entries();
        int cut = -1;
        for (int k = played.size() - 1; k >= 0; k--) {
            final TbldReplay.Entry e = played.get(k);
            if (e.seat() >= 0 && ("act".equals(e.kind()) || "reply".equals(e.kind()))) {
                cut = k;
                break;
            }
        }
        if (cut < 0) {
            return false;
        }
        crashRebuilds++;
        log("rebuilding game " + game + " from before its last action (" + cut + " of " + played.size() + " entries)");
        resumeLog = new ArrayList<>(played.subList(0, cut));
        resumeSeed = r.getSeed();
        hosted = null;
        for (int i = 0; i < seats.size(); i++) {
            final int index = i;
            final BrowserSeat old = seats.get(i);
            final BrowserSeat fresh = new BrowserSeat(i + 1, () -> channels.get(index));
            fresh.setAfterState(this::seatSentState);
            fresh.copySettingsFrom(old);
            seats.set(i, fresh);
            old.retire();
        }
        startGame(game);
        return true;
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
        synchronized (undelivered) {
            undelivered.add(body);
        }
        saveSoon();
        send(body);
    }

    private void send(final String body) {
        try {
            events.execute(() -> {
                deliver(body);
                synchronized (undelivered) {
                    undelivered.remove(body);
                }
                saveSoon();
            });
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
