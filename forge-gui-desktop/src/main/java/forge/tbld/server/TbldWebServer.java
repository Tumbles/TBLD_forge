package forge.tbld.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import forge.deck.Deck;
import forge.game.GameView;
import forge.game.GameRules;
import forge.game.GameType;
import forge.game.player.RegisteredPlayer;
import forge.gamemodes.match.HostedMatch;
import forge.gui.interfaces.IGuiGame;
import forge.interfaces.IGameController;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.model.FModel;
import forge.player.LobbyPlayerHuman;
import forge.sound.SoundSystem;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolConfig;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.util.AttributeKey;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/**
 * A web server for playing Forge in a browser.
 * <p>
 * Online play for the TBLD site (its {@code docs/game-server-api.md}): many matches at once
 * ({@link TbldOnlineMatch}), created by the site with {@code POST /internal/matches} and its shared secret
 * ({@code GAME_SERVER_SECRET}). Players open {@code /match/<id>} and connect to
 * {@code /ws?match=<id>&token=<seat token>}.
 * <p>
 * The playtest table, on when {@code -Dtbld.playtest=true} or when no secret is set: the client at
 * {@code /} and one WebSocket per seat at {@code /ws?seat=N}. When every seat has connected, it starts a
 * match. A browser can ask for the match to be abandoned and a new one started, and can choose its
 * seat's test deck ({@link TbldTestDecks}): {@code &deck=ID} in the WebSocket URI before the match
 * starts, or {@code {t:"deck", id}}, which starts a new match.
 */
public final class TbldWebServer {

    public static final int DEFAULT_PORT = 8080;

    private static final AttributeKey<Integer> SEAT = AttributeKey.valueOf("tbldSeat");
    private static final AttributeKey<OnlineSeat> ONLINE = AttributeKey.valueOf("tbldOnlineSeat");
    /** A spectator's connection: the match it watches. */
    private static final AttributeKey<TbldOnlineMatch> WATCHING = AttributeKey.valueOf("tbldWatching");

    /** A connection's seat in an online match. */
    private record OnlineSeat(TbldOnlineMatch match, int seat) {
    }

    private final int seatCount;
    /** Each seat's browser connection, indexed by seat number minus one. */
    private final AtomicReferenceArray<Channel> channels;
    /** The seats of the current match. */
    private volatile List<BrowserSeat> seats;
    private final EventLoopGroup boss = new NioEventLoopGroup(1);
    private final EventLoopGroup workers = new NioEventLoopGroup();
    private Channel serverChannel;
    private volatile boolean matchStarted;
    private volatile HostedMatch hostedMatch;
    /** The deck each seat plays, by seat number (from 1), unless the seat chose one. */
    private final IntFunction<Deck> deck;
    /** The id of the test deck each seat chose ({@link TbldTestDecks}), or null, indexed by seat number minus one. */
    private final AtomicReferenceArray<String> chosenDecks;

    /** The shared secret of the site and this server, or null: then there is no online play. */
    private final String secret;
    /** Whether the playtest table ({@code /}, {@code ?seat=N}) is served. */
    private final boolean playtest;
    /** The most matches in progress at once; more are refused with 503. */
    private final int maxMatches = Integer.getInteger("tbld.maxMatches", 50);
    private final Map<String, TbldOnlineMatch> matches = new ConcurrentHashMap<>();
    /** HTTP/1.1: Java's HTTP/2 upgrade request (Upgrade: h2c) is never answered by the Next.js dev server. */
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10)).build();
    /** Runs the matches' clocks and the disconnect rule, and the pauses between games. */
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        final Thread t = new Thread(r, "tbld-clock");
        t.setDaemon(true);
        return t;
    });

    /** Seat 1 plays the red test deck, seat 2 the green one, and so on alternately. */
    public TbldWebServer(final int seatCount) {
        this(seatCount, (IntFunction<Deck>) seat -> seat % 2 == 1 ? testDeck() : greenTestDeck());
    }

    /** Every seat plays this deck. */
    public TbldWebServer(final int seatCount, final Supplier<Deck> deck) {
        this(seatCount, (IntFunction<Deck>) seat -> deck.get());
    }

    /** The secret comes from {@code -Dtbld.secret} or the environment variable {@code GAME_SERVER_SECRET}. */
    public TbldWebServer(final int seatCount, final IntFunction<Deck> deck) {
        this(seatCount, deck, configuredSecret(), playtestFlag(configuredSecret()));
    }

    public TbldWebServer(final int seatCount, final IntFunction<Deck> deck, final String secret, final boolean playtest) {
        this.seatCount = seatCount;
        this.deck = deck;
        this.channels = new AtomicReferenceArray<>(seatCount);
        this.chosenDecks = new AtomicReferenceArray<>(seatCount);
        this.seats = newSeats();
        this.secret = secret == null || secret.isEmpty() ? null : secret;
        this.playtest = playtest;
    }

    private static String configuredSecret() {
        final String s = System.getProperty("tbld.secret", System.getenv("GAME_SERVER_SECRET"));
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** {@code -Dtbld.playtest}; without it, the playtest table is on only when there is no secret (no online play). */
    private static boolean playtestFlag(final String secret) {
        final String p = System.getProperty("tbld.playtest");
        return p != null ? Boolean.parseBoolean(p) : secret == null;
    }

    String secret() {
        return secret;
    }

    HttpClient http() {
        return http;
    }

    ScheduledExecutorService scheduler() {
        return scheduler;
    }

    void forget(final String matchId) {
        matches.remove(matchId);
    }

    /** The online match with this id, or null. */
    public TbldOnlineMatch getOnlineMatch(final String matchId) {
        return matches.get(matchId);
    }

    /** Online matches not yet over. */
    public int matchesInProgress() {
        int n = 0;
        for (final TbldOnlineMatch m : matches.values()) {
            if (!m.isOver()) {
                n++;
            }
        }
        return n;
    }

    private List<BrowserSeat> newSeats() {
        final List<BrowserSeat> result = new ArrayList<>();
        for (int i = 1; i <= seatCount; i++) {
            final int index = i - 1;
            result.add(new BrowserSeat(i, () -> channels.get(index)));
        }
        return result;
    }

    private boolean isConnected(final int index) {
        final Channel c = channels.get(index);
        return c != null && c.isActive();
    }

    private void broadcast(final String json) {
        for (int i = 0; i < seatCount; i++) {
            final Channel c = channels.get(i);
            if (c != null && c.isActive()) {
                c.writeAndFlush(new TextWebSocketFrame(json));
            }
        }
    }

    /** Loads the card database. Must run once, after {@code GuiBase.setInterface}. */
    public static synchronized void initModel() {
        if (modelInitialized) {
            return;
        }
        FModel.initialize(null, preferences -> {
            preferences.setPref(FPref.UI_LANGUAGE, "en-US");
            preferences.setPref(FPref.UI_ENABLE_SOUNDS, false);
            preferences.setPref(FPref.UI_ENABLE_MUSIC, false);
            return null;
        });
        silence();
        modelInitialized = true;
    }

    /**
     * The server never plays sounds or music on the machine it runs on. Forge's sound system would
     * otherwise play game sounds there, and its alternative sound system ignores the sound setting.
     */
    static void silence() {
        FModel.getPreferences().setPref(FPref.UI_ENABLE_SOUNDS, false);
        FModel.getPreferences().setPref(FPref.UI_ENABLE_MUSIC, false);
        FModel.getPreferences().setPref(FPref.UI_ALT_SOUND_SYSTEM, false);
        SoundSystem.instance.setIgnorePlayRequests(true);
        SoundSystem.instance.pause();
    }

    private static boolean modelInitialized;

    /** Starts listening. Returns the bound port, which differs from {@code port} when it is 0. */
    public int start(final int port) throws InterruptedException {
        final ServerBootstrap b = new ServerBootstrap()
                .group(boss, workers)
                .channel(NioServerSocketChannel.class)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(final SocketChannel ch) {
                        ch.pipeline()
                                .addLast(new HttpServerCodec())
                                .addLast(new HttpObjectAggregator(1 << 20))
                                .addLast(new WebSocketServerProtocolHandler(WebSocketServerProtocolConfig.newBuilder()
                                        .websocketPath("/ws")
                                        .checkStartsWith(true)
                                        .maxFramePayloadLength(1 << 20)
                                        .build()))
                                .addLast(new Handler());
                    }
                });
        serverChannel = b.bind(port).sync().channel();
        resumeSavedMatches();
        scheduler.scheduleAtFixedRate(() -> {
            final long now = System.currentTimeMillis();
            for (final TbldOnlineMatch m : matches.values()) {
                try {
                    m.tick(now);
                } catch (final RuntimeException e) {
                    e.printStackTrace();
                }
            }
        }, 250, 250, TimeUnit.MILLISECONDS);
        return ((InetSocketAddress) serverChannel.localAddress()).getPort();
    }

    /**
     * Online play with saving on: the matches saved before a restart (or a crash) carry on (see {@link TbldMatchSave}).
     */
    private void resumeSavedMatches() {
        final java.nio.file.Path dir = TbldMatchSave.configuredDir();
        if (secret == null || dir == null) {
            return;
        }
        for (final String id : TbldMatchSave.savedIds(dir)) {
            if (matches.containsKey(id)) {
                continue;
            }
            final TbldOnlineMatch m = TbldOnlineMatch.resume(this, dir, id);
            if (m == null) {
                System.out.println("TBLD match " + id + ": no save of it can be used");
                continue;
            }
            matches.put(id, m);
            try {
                m.resumeAfterRestart();
            } catch (final RuntimeException e) {
                System.out.println("TBLD match " + id + ": resuming failed: " + e);
                e.printStackTrace();
            }
        }
    }

    public void stop() {
        if (serverChannel != null) {
            serverChannel.close();
        }
        scheduler.shutdownNow();
        for (final TbldOnlineMatch m : matches.values()) {
            // Their saves stay: a server started again carries them on
            m.shutdown();
        }
        boss.shutdownGracefully();
        workers.shutdownGracefully();
    }

    public void awaitClose() throws InterruptedException {
        serverChannel.closeFuture().sync();
    }

    public HostedMatch getHostedMatch() {
        return hostedMatch;
    }

    private synchronized void maybeStartMatch() {
        if (matchStarted) {
            return;
        }
        for (int i = 0; i < seatCount; i++) {
            if (!isConnected(i)) {
                return;
            }
        }
        matchStarted = true;
        final List<BrowserSeat> matchSeats = seats;
        final Thread t = new Thread(() -> startMatch(matchSeats), "tbld-match-start");
        t.setDaemon(true);
        t.start();
    }

    /** Abandons the current match, if any, and starts a new one with the connected seats. */
    public synchronized void restart() {
        final List<BrowserSeat> old = seats;
        final HostedMatch oldMatch = hostedMatch;
        // Conceding releases the engine's wait for input, so the old game thread can finish
        for (final BrowserSeat s : old) {
            try {
                final IGameController controller = s.getController();
                final GameView gv = oldMatch == null ? null : oldMatch.getGameView();
                if (controller != null && gv != null && !gv.isGameOver()) {
                    controller.concede();
                }
            } catch (final RuntimeException e) {
                e.printStackTrace();
            }
        }
        for (final BrowserSeat s : old) {
            s.retire();
        }
        if (oldMatch != null) {
            try {
                oldMatch.endCurrentGame();
            } catch (final RuntimeException e) {
                e.printStackTrace();
            }
        }
        hostedMatch = null;
        seats = newSeats();
        matchStarted = false;
        final JsonObject reset = new JsonObject();
        reset.addProperty("t", "reset");
        broadcast(reset.toString());
        maybeStartMatch();
    }

    private void startMatch(final List<BrowserSeat> seats) {
        final List<RegisteredPlayer> players = new ArrayList<>();
        for (final BrowserSeat s : seats) {
            players.add(new RegisteredPlayer(deckFor(s.getSeatIndex()))
                    .setPlayer(new LobbyPlayerHuman("Player " + s.getSeatIndex())));
        }
        final HostedMatch match = new HostedMatch();
        hostedMatch = match;
        startHostedMatch(match, seats, players, 3);
    }

    /**
     * Starts a match in the engine with TBLD's rules: each seat ({@code seats}) plays as the player at the
     * same place in {@code players}.
     */
    static void startHostedMatch(final HostedMatch match, final List<BrowserSeat> seats, final List<RegisteredPlayer> players,
            final int gamesPerMatch) {
        startHostedMatch(match, seats, players, gamesPerMatch, -1, false);
    }

    /**
     * As above; {@code previousLoser}, the index of the player who lost the game before (a later game of a match rebuilt
     * after a restart), chooses who goes first, or -1; {@code sideboardDue} says the game follows sideboarding.
     */
    static void startHostedMatch(final HostedMatch match, final List<BrowserSeat> seats, final List<RegisteredPlayer> players,
            final int gamesPerMatch, final int previousLoser, final boolean sideboardDue) {
        // The web client outlines playable cards using the selection's actionable list
        FModel.getPreferences().setPref(FPref.UI_SHOW_ACTIONABLE_HIGHLIGHTS, true);
        // Cards are picked on the board only from the battlefield and the player's own hand. Cards in
        // other zones (a library, an opponent's hand) are offered in a dialog, which the web client
        // shows as a popup of cards.
        FModel.getPreferences().setPref(FPref.UI_SELECT_FROM_CARD_DISPLAYS, false);
        // Also here because the tests load the model without initModel
        silence();
        final Map<RegisteredPlayer, IGuiGame> guis = new LinkedHashMap<>();
        // A seat Forge's AI plays (Play vs AI) has no GUI
        final List<RegisteredPlayer> all = new ArrayList<>();
        for (int i = 0; i < seats.size(); i++) {
            seats.get(i).setPeers(seats);
            all.add(players.get(i));
            if (players.get(i).getPlayer() instanceof LobbyPlayerHuman) {
                guis.put(players.get(i), seats.get(i).getGui());
            }
        }
        // With one person in a match, Forge asks for the player's name unless it is set; a server can't ask
        if (FModel.getPreferences().getPref(FPref.PLAYER_NAME).isBlank()) {
            FModel.getPreferences().setPref(FPref.PLAYER_NAME, "Player");
        }
        final GameRules rules = new GameRules(GameType.Constructed);
        rules.setGamesPerMatch(gamesPerMatch);
        // TBLD: each player starts with the emblem for their place in turn order
        rules.setTbldStartingEmblems(true);
        // TBLD: the first land each player plays in their first turn enters tapped
        rules.setTbldFirstLandEntersTapped(true);
        // TBLD: copies (clones, token copies) don't interact with the legend rule
        rules.setTbldCopiesIgnoreLegendRule(true);
        rules.setTbldPreviousLoser(previousLoser);
        // TumbleBot sideboards between games (Brett, 2026-12-31); it alone may read the opponent's decklist, and only for that
        rules.setAISideboardingEnabled(true);
        rules.setTbldSideboardDue(sideboardDue);
        rules.setTbldQuietSideboarding(true);
        // A match between two AIs has nobody to watch it: Forge would open a desktop window for it
        match.setLocalSpectator(false);
        match.startMatch(rules, null, all, guis, null);
    }

    /** The red TBLD test deck (40 cards, as the earlier test deck). Its Mountains are TBLD Mountain version 69. */
    public static Deck testDeck() {
        return TbldTestDecks.red();
    }

    /** The green TBLD test deck (40 cards). Its Forests are TBLD Forest version 11. */
    public static Deck greenTestDeck() {
        return TbldTestDecks.green();
    }

    /** The deck a seat (numbered from 1) plays: the test deck it chose, or its default. */
    private Deck deckFor(final int seat) {
        final TbldTestDecks.Entry chosen = TbldTestDecks.byId(chosenDecks.get(seat - 1));
        return chosen != null ? chosen.deck().get() : deck.apply(seat);
    }

    /** The id of the test deck a seat (numbered from 1) plays, or "" if it plays some other deck. */
    private String deckIdFor(final int seat) {
        final String chosen = chosenDecks.get(seat - 1);
        if (TbldTestDecks.byId(chosen) != null) {
            return chosen;
        }
        final TbldTestDecks.Entry e = TbldTestDecks.byDeckName(deck.apply(seat).getName());
        return e == null ? "" : e.id();
    }

    /** The test deck a WebSocket URI asks for ({@code deck=ID}), or null. */
    private static String deckParam(final String uri) {
        final String id = param(new QueryStringDecoder(uri), "deck");
        return id == null || TbldTestDecks.byId(id) == null ? null : id;
    }

    private static String param(final QueryStringDecoder q, final String name) {
        final List<String> values = q.parameters().get(name);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    /** Sets the test deck a seat (numbered from 1) plays and starts a new match with it. Unknown ids are ignored. */
    public void chooseDeck(final int seat, final String id) {
        if (TbldTestDecks.byId(id) == null || seat < 1 || seat > seatCount) {
            return;
        }
        chosenDecks.set(seat - 1, id);
        restart();
    }

    /** The seat index (from 0) that a WebSocket URI asks for, or -1. */
    private int seatFor(final String uri) {
        final String param = param(new QueryStringDecoder(uri), "seat");
        if (param == null) {
            return -1;
        }
        try {
            final int seat = Integer.parseInt(param);
            return seat >= 1 && seat <= seatCount ? seat - 1 : -1;
        } catch (final NumberFormatException e) {
            return -1;
        }
    }

    private final class Handler extends SimpleChannelInboundHandler<Object> {

        @Override
        public void userEventTriggered(final ChannelHandlerContext ctx, final Object evt) throws Exception {
            if (evt instanceof WebSocketServerProtocolHandler.HandshakeComplete hc) {
                if (param(new QueryStringDecoder(hc.requestUri()), "match") != null) {
                    connectOnline(ctx, hc.requestUri());
                    return;
                }
                final int index = playtest ? seatFor(hc.requestUri()) : -1;
                if (index < 0) {
                    ctx.close();
                    return;
                }
                ctx.channel().attr(SEAT).set(index);
                channels.set(index, ctx.channel());
                // A browser names the deck it last chose; it applies from the next match that starts
                final String asked = deckParam(hc.requestUri());
                if (asked != null && !matchStarted) {
                    chosenDecks.set(index, asked);
                }
                final JsonObject hello = new JsonObject();
                hello.addProperty("t", "hello");
                hello.addProperty("seat", index + 1);
                hello.addProperty("deck", deckIdFor(index + 1));
                final JsonArray decks = new JsonArray();
                for (final TbldTestDecks.Entry e : TbldTestDecks.ALL) {
                    final JsonObject o = new JsonObject();
                    o.addProperty("id", e.id());
                    o.addProperty("label", e.label());
                    decks.add(o);
                }
                hello.add("decks", decks);
                ctx.channel().writeAndFlush(new TextWebSocketFrame(hello.toString()));
                seats.get(index).resend();
                maybeStartMatch();
                return;
            }
            super.userEventTriggered(ctx, evt);
        }

        /**
         * A browser joining an online match: the seat token must be valid and name this match and the
         * user who has that seat. A refused browser is told why ({@code {t:"refused", reason, returnUrl}}):
         * "token" when it should get a fresh token from the site, "unknown" when there is no such match.
         */
        private void connectOnline(final ChannelHandlerContext ctx, final String uri) {
            final QueryStringDecoder q = new QueryStringDecoder(uri);
            final TbldOnlineMatch m = matches.get(param(q, "match"));
            final TbldSeatToken.Claims c = TbldSeatToken.verify(param(q, "token"), secret, System.currentTimeMillis());
            if (m == null) {
                refuse(ctx, "unknown", null);
            } else if (c != null && c.watch() && c.matchId().equals(m.getId())) {
                // A spectator (Brett, 2026-12-30): only in a match the site allows watching (not ranked or league)
                if (!m.allowsSpectators()) {
                    refuse(ctx, "nowatch", m.getReturnUrl());
                } else {
                    ctx.channel().attr(WATCHING).set(m);
                    m.watch(ctx.channel());
                }
            } else if (c == null || !c.matchId().equals(m.getId()) || !m.hasPlayer(c.seat(), c.userId())) {
                refuse(ctx, "token", m.getReturnUrl());
            } else {
                ctx.channel().attr(ONLINE).set(new OnlineSeat(m, c.seat()));
                m.connect(c.seat(), ctx.channel());
            }
        }

        private void refuse(final ChannelHandlerContext ctx, final String reason, final String returnUrl) {
            final JsonObject o = new JsonObject();
            o.addProperty("t", "refused");
            o.addProperty("reason", reason);
            o.addProperty("returnUrl", returnUrl);
            ctx.writeAndFlush(new TextWebSocketFrame(o.toString()));
            ctx.writeAndFlush(new CloseWebSocketFrame(4001, reason)).addListener(ChannelFutureListener.CLOSE);
        }

        @Override
        protected void channelRead0(final ChannelHandlerContext ctx, final Object msg) {
            if (msg instanceof TextWebSocketFrame frame) {
                final OnlineSeat online = ctx.channel().attr(ONLINE).get();
                final Integer index = ctx.channel().attr(SEAT).get();
                final TbldOnlineMatch watching = ctx.channel().attr(WATCHING).get();
                if (watching != null) {
                    // A spectator can only ask for the game log; nothing it sends reaches the game
                    try {
                        watching.fromSpectator(ctx.channel(), JsonParser.parseString(frame.text()).getAsJsonObject());
                    } catch (final RuntimeException e) {
                        // ignored
                    }
                    return;
                }
                if (online == null && index == null) {
                    return;
                }
                try {
                    final JsonObject json = JsonParser.parseString(frame.text()).getAsJsonObject();
                    if (online != null) {
                        online.match().receive(online.seat(), json);
                        return;
                    }
                    final String type = json.has("t") ? json.get("t").getAsString() : "";
                    if ("restart".equals(type)) {
                        final Thread t = new Thread(TbldWebServer.this::restart, "tbld-restart");
                        t.setDaemon(true);
                        t.start();
                    } else if ("deck".equals(type) && json.has("id")) {
                        final String id = json.get("id").getAsString();
                        final Thread t = new Thread(() -> chooseDeck(index + 1, id), "tbld-restart");
                        t.setDaemon(true);
                        t.start();
                    } else {
                        seats.get(index).receive(json);
                    }
                } catch (final RuntimeException e) {
                    e.printStackTrace();
                }
            } else if (msg instanceof FullHttpRequest req) {
                final String path = new QueryStringDecoder(req.uri()).path();
                if (path.startsWith("/internal/")) {
                    internal(ctx, req, path);
                } else {
                    serveStatic(ctx, path);
                }
            }
        }

        @Override
        public void channelInactive(final ChannelHandlerContext ctx) throws Exception {
            final Integer index = ctx.channel().attr(SEAT).get();
            if (index != null) {
                channels.compareAndSet(index, ctx.channel(), null);
            }
            final OnlineSeat online = ctx.channel().attr(ONLINE).get();
            if (online != null) {
                online.match().disconnected(online.seat(), ctx.channel());
            }
            final TbldOnlineMatch watching = ctx.channel().attr(WATCHING).get();
            if (watching != null) {
                watching.unwatch(ctx.channel());
            }
            super.channelInactive(ctx);
        }

        /** The site's calls (docs/game-server-api.md, "Site → game server"), each with the shared secret. */
        private void internal(final ChannelHandlerContext ctx, final FullHttpRequest req, final String path) {
            if (secret == null || !TbldSeatToken.isBearer(req.headers().get(HttpHeaderNames.AUTHORIZATION), secret)) {
                json(ctx, HttpResponseStatus.UNAUTHORIZED, error("Bad secret."));
                return;
            }
            final HttpMethod method = req.method();
            if (HttpMethod.POST.equals(method) && "/internal/matches".equals(path)) {
                createMatch(ctx, req.content().toString(StandardCharsets.UTF_8));
            } else if (HttpMethod.DELETE.equals(method) && path.startsWith("/internal/matches/")) {
                final TbldOnlineMatch m = matches.remove(path.substring("/internal/matches/".length()));
                final JsonObject running = m == null ? null : m.delete();
                json(ctx, m == null ? HttpResponseStatus.NOT_FOUND
                        : running == null ? HttpResponseStatus.NO_CONTENT : HttpResponseStatus.OK, running);
            } else if (HttpMethod.GET.equals(method) && "/internal/health".equals(path)) {
                final JsonObject o = new JsonObject();
                o.addProperty("matches", matchesInProgress());
                json(ctx, HttpResponseStatus.OK, o);
            } else {
                json(ctx, HttpResponseStatus.NOT_FOUND, error("Not found."));
            }
        }

        private void createMatch(final ChannelHandlerContext ctx, final String body) {
            final JsonObject spec;
            try {
                spec = JsonParser.parseString(body).getAsJsonObject();
            } catch (final RuntimeException e) {
                json(ctx, HttpResponseStatus.BAD_REQUEST, error("The body is not a JSON object."));
                return;
            }
            final String id = spec.has("matchId") && spec.get("matchId").isJsonPrimitive() ? spec.get("matchId").getAsString() : null;
            if (id != null && matches.containsKey(id)) {
                json(ctx, HttpResponseStatus.OK, new JsonObject());
                return;
            }
            if (matchesInProgress() >= maxMatches) {
                json(ctx, HttpResponseStatus.SERVICE_UNAVAILABLE, error("The game server takes no more matches."));
                return;
            }
            final TbldOnlineMatch m;
            try {
                m = TbldOnlineMatch.parse(TbldWebServer.this, spec);
            } catch (final TbldOnlineMatch.BadMatch e) {
                final JsonObject o = error(e.getMessage());
                if (!e.getUnknownCards().isEmpty()) {
                    final JsonArray a = new JsonArray();
                    e.getUnknownCards().forEach(a::add);
                    o.add("unknownCards", a);
                }
                json(ctx, HttpResponseStatus.BAD_REQUEST, o);
                return;
            }
            final boolean created = matches.putIfAbsent(m.getId(), m) == null;
            json(ctx, created ? HttpResponseStatus.CREATED : HttpResponseStatus.OK, new JsonObject());
        }

        private JsonObject error(final String message) {
            final JsonObject o = new JsonObject();
            o.addProperty("error", message);
            return o;
        }

        private void json(final ChannelHandlerContext ctx, final HttpResponseStatus status, final JsonObject body) {
            respond(ctx, status, body == null ? null : body.toString().getBytes(StandardCharsets.UTF_8), "application/json", false);
        }

        private void serveStatic(final ChannelHandlerContext ctx, final String path) {
            // The client: the playtest table at /, an online match at /match/<id>
            final boolean page = ("/".equals(path) && playtest) || (path.startsWith("/match/") && secret != null);
            byte[] body = null;
            String contentType = "text/html; charset=utf-8";
            if (page) {
                try (InputStream in = TbldWebServer.class.getResourceAsStream("/tbld/web/index.html")) {
                    if (in != null) {
                        body = in.readAllBytes();
                    }
                } catch (final IOException e) {
                    body = null;
                }
            } else if (path.startsWith(TbldPictures.URL_PREFIX)) {
                // A TBLD card picture
                final String fileName = path.substring(TbldPictures.URL_PREFIX.length());
                final Path file = TbldPictures.file(fileName);
                if (file != null) {
                    try {
                        body = Files.readAllBytes(file);
                        contentType = TbldPictures.contentType(fileName);
                    } catch (final IOException e) {
                        body = null;
                    }
                }
            }
            if (body == null) {
                respond(ctx, HttpResponseStatus.NOT_FOUND, null, null, false);
            } else {
                respond(ctx, HttpResponseStatus.OK, body, contentType, !page);
            }
        }

        private void respond(final ChannelHandlerContext ctx, final HttpResponseStatus status, final byte[] body,
                final String contentType, final boolean cache) {
            final FullHttpResponse resp = body == null
                    ? new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status)
                    : new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status, Unpooled.wrappedBuffer(body));
            if (body != null) {
                resp.headers().set(HttpHeaderNames.CONTENT_TYPE, contentType);
            }
            // Pictures may be cached; the client and everything else is always fetched again
            resp.headers().set(HttpHeaderNames.CACHE_CONTROL, cache ? "max-age=3600" : "no-cache, no-store, must-revalidate");
            resp.headers().setInt(HttpHeaderNames.CONTENT_LENGTH, resp.content().readableBytes());
            ctx.writeAndFlush(resp).addListener(ChannelFutureListener.CLOSE);
        }
    }

    /**
     * Entry point for {@code forge tbld [port]}. Online play needs the shared secret in the environment
     * variable {@code GAME_SERVER_SECRET} (or {@code -Dtbld.secret}); the playtest table is on without it,
     * or with {@code -Dtbld.playtest=true}.
     */
    public static void run(final String[] args) throws InterruptedException {
        int port = DEFAULT_PORT;
        if (args.length > 1) {
            port = Integer.parseInt(args[1]);
        }
        initModel();
        // A server has nobody to show Forge's bug report window to: an exception there would stop that game's thread for good
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            System.err.println("Uncaught exception in " + t.getName());
            e.printStackTrace();
        });
        final TbldWebServer server = new TbldWebServer(2);
        final int bound = server.start(port);
        System.out.println("TBLD server running on port " + bound + "."
                + (server.secret != null ? " Online play is on (matches at /match/<id>)." : " Online play is off (no GAME_SERVER_SECRET).")
                + (server.playtest ? " Playtest table: open http://localhost:" + bound + "/ in two browser tabs." : ""));
        server.awaitClose();
    }
}
