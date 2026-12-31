package forge.tbld.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import forge.ImageKeys;
import forge.card.GamePieceType;
import forge.card.MagicColor;
import forge.card.mana.ManaAtom;
import forge.deck.CardPool;
import forge.game.GameEntityView;
import forge.game.GameStage;
import forge.game.GameView;
import forge.game.keyword.KeywordView;
import forge.game.card.Card;
import forge.game.card.CardView;
import forge.game.card.CardView.CardStateView;
import forge.game.card.CounterType;
import forge.card.CardStateName;
import forge.game.combat.CombatView;
import forge.game.event.GameEventCardChangeZone;
import forge.game.event.GameEventFlipCoin;
import forge.game.event.GameEventRollDie;
import forge.game.event.GameEventShuffle;
import forge.game.phase.PhaseType;
import forge.game.player.DelayedReveal;
import forge.game.player.PlayerView;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityView;
import forge.game.spellability.StackItemView;
import forge.game.tbld.TbldAsk;
import forge.game.tbld.TbldEmblems;
import forge.game.zone.ZoneType;
import forge.gamemodes.match.Selection;
import forge.gamemodes.match.YieldUpdate;
import forge.gamemodes.net.DeltaPacket;
import forge.gamemodes.net.IRemote;
import forge.gamemodes.net.event.IdentifiableNetEvent;
import forge.gamemodes.net.event.NetEvent;
import forge.gamemodes.net.ProtocolGuiGame;
import forge.gamemodes.net.ProtocolMethod;
import forge.gamemodes.net.event.GuiGameEvent;
import forge.gui.interfaces.IGuiGame;
import forge.interfaces.IGameController;
import forge.item.PaperCard;
import forge.localinstance.properties.ForgePreferences.FPref;
import forge.player.PlayerControllerHuman;
import forge.trackable.TrackableCollection;
import forge.util.ITriggerEvent;
import forge.util.Localizer;
import forge.util.collect.FCollection;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * One player's seat in one match. The engine's calls on this player's GUI arrive here as
 * {@link GuiGameEvent}s; we send each to the browser as JSON, together with a snapshot of the game
 * state as this player is allowed to see it. Calls that need an answer block until the browser
 * replies. Actions from the browser are passed to this player's {@link IGameController}.
 */
public final class BrowserSeat implements IRemote {

    /** Calls that are answered on the server, without asking the browser. */
    private static final java.util.Set<ProtocolMethod> AUTO_ANSWERED = java.util.EnumSet.of(
            ProtocolMethod.sideboard, ProtocolMethod.manipulateCardList);

    /** Calls that only update state and have no meaning to the browser on their own. */
    private static final java.util.Set<ProtocolMethod> STATE_ONLY = java.util.EnumSet.of(
            ProtocolMethod.setGameView, ProtocolMethod.applyDelta, ProtocolMethod.applyYieldUpdate,
            ProtocolMethod.applyMacroState);

    /** Questions about a choice: the browser is told which card and ability ask them ({@code source}) and how to word declining. */
    private static final java.util.Set<ProtocolMethod> CHOICE_DIALOGS = java.util.EnumSet.of(
            ProtocolMethod.getChoices, ProtocolMethod.chooseEntitiesForEffect, ProtocolMethod.chooseSingleEntityForEffect,
            ProtocolMethod.showOptionDialog, ProtocolMethod.showInputDialog, ProtocolMethod.getInteger, ProtocolMethod.assignGenericAmount);

    /** Logs prompts, buttons and selections to standard output. Set with -Dtbld.debug=true. */
    private static final boolean DEBUG = Boolean.getBoolean("tbld.debug");

    private final int seatIndex;
    private final Supplier<Channel> channel;
    private final ProtocolGuiGame gui;
    private volatile PlayerView player;
    /** Set when the match is abandoned; the seat then ignores the engine and answers nothing. */
    private volatile boolean retired;
    /** Pass priority automatically when the player has nothing to play or activate. Set by the browser. */
    private volatile boolean autoPass;
    /** With {@link #autoPass}: a mana ability the player could activate also counts as something to do. */
    private volatile boolean autoPassCountsMana;
    /** Keep priority after casting a spell or activating an ability. Off, priority passes. Set by the browser. */
    private volatile boolean holdPriority = true;
    /** Whether the browser has sent Hold priority. Only then does it switch itself off (see {@link #resetHoldPriority}): a seat
     *  that never sends it (a test bot) holds priority throughout. */
    private volatile boolean holdSent;
    /** "Auto stack abilities": simultaneous triggers go on the stack in the order they triggered, without asking. */
    private volatile boolean autoStack = true;
    /** The Autopay switch: every payment prompt is answered by Auto (floating mana, then sources) (default off). */
    private volatile boolean autoPay;
    /**
     * The phases in which this player stops to get priority while the stack is empty: on their own
     * turn, and on an opponent's turn. In the other phases they pass. Null until the browser sends
     * them; until then the player stops in every phase.
     */
    private volatile Set<PhaseType> stopsOwnTurn;
    private volatile Set<PhaseType> stopsOpponentTurn;
    /** The phase stops could not be applied yet, because the game view had no players. */
    private volatile boolean stopsPending;

    /** The phases that a player can choose to stop in. */
    static final List<PhaseType> STOP_PHASES = List.of(PhaseType.UPKEEP, PhaseType.DRAW, PhaseType.MAIN1,
            PhaseType.COMBAT_BEGIN, PhaseType.COMBAT_DECLARE_ATTACKERS, PhaseType.COMBAT_DECLARE_BLOCKERS,
            PhaseType.COMBAT_FIRST_STRIKE_DAMAGE, PhaseType.COMBAT_DAMAGE, PhaseType.COMBAT_END,
            PhaseType.MAIN2, PhaseType.END_OF_TURN);
    private final ExecutorService actions;

    /** Questions waiting for the browser's answer, by request id. */
    private final Map<Integer, CompletableFuture<JsonElement>> pending = new ConcurrentHashMap<>();
    /** The messages that carried those questions, resent when the browser reconnects. */
    private final Map<Integer, String> pendingMessages = new ConcurrentHashMap<>();
    /**
     * Scry and surveil are answered in one step: the browser's reply to "which cards go to the bottom" also carries the order
     * of the cards that stay on top ({@code top}), by request id. It is held here until the engine asks for that order.
     */
    private final Map<Integer, JsonArray> arrangedTop = new ConcurrentHashMap<>();
    /** The cards that stay on top, in the order the player chose, until the engine asks for that order (null otherwise). */
    private List<Object> orderedTop;
    private volatile String lastPrompt;
    private volatile String lastButtons;
    private volatile String lastState;
    private volatile String lastSelection;
    /**
     * The open input whose prompt last reached the browser, by identity. When the game waits on an input whose prompt never
     * went out (an exception while it was shown: Brett's turn-12 game, 2026-12-13, looked stuck on the AI), the game thread
     * shows it again ({@link #runEngineTasksUntil}).
     */
    private volatile Object promptShownFor;
    /** How many prompts have been shown (sent, or made while a game is rebuilt). */
    private volatile long promptsShown;
    /** Set when a browser connects: the game thread shows the open input's prompt again, so the new page gets it fresh. */
    private volatile boolean reshowWanted;
    /** How long the game waits on an input whose prompt never went out before showing it again, in milliseconds. */
    public static volatile long promptRetryMillis = 3000;
    /** Tests only: this many prompts fail as they are shown, as the turn-12 one did. */
    public static final java.util.concurrent.atomic.AtomicInteger FAIL_PROMPTS_FOR_TEST = new java.util.concurrent.atomic.AtomicInteger();

    /** Objects in the last snapshot, by id, for resolving the browser's clicks. */
    private volatile Map<Integer, CardView> visibleCards = Map.of();
    private volatile Map<Integer, PlayerView> visiblePlayers = Map.of();
    private volatile Map<Integer, StackItemView> visibleStack = Map.of();

    /**
     * The cards in other players' hands that this seat's player knows, which the client shows face up: cards that came to
     * the hand from a zone everyone sees (Ghoulraiser's Zombie, a creature returned to its owner's hand), cards revealed or
     * shown to this player while in the hand, and cards this player saw in that player's library that then went to the hand
     * before the library was shuffled. Kept by identity: Forge makes a new card, with a new view, each time a card changes
     * zones, so a card that leaves the hand and comes back is no longer known. Guarded by itself, as are the two below.
     */
    private final Set<CardView> knownInHand = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Ids of the cards that went to a hand in a way this player saw, since the last snapshot. */
    private final Set<Integer> enteredHandSeen = new HashSet<>();
    /** Ids of the cards this player was shown in another player's library, with that player's id, until it is shuffled. */
    private final Map<Integer, Integer> seenInLibrary = new HashMap<>();
    /** The cards in this player's own hand that came there from a zone everyone sees, so every other player knows them. */
    private final Set<CardView> ownSeenByAll = Collections.newSetFromMap(new IdentityHashMap<>());
    /** The seats of this match, this one included, so this seat can tell which of its own cards the others know. */
    private volatile List<BrowserSeat> peers = List.of();

    /** The triggered abilities this player chose "Always yield" for, by Forge's yield key: the source's name and the ability's text. */
    private final Map<String, String[]> alwaysYields = new ConcurrentHashMap<>();

    /**
     * The game's one rule for threads: only the game thread changes the game. A browser action for this player's open input
     * (a click, OK, a mana symbol, undo) is put here and run by the game thread itself while it waits for that input
     * ({@link #runEngineTasksUntil}, Forge's {@code awaitInput}). Until 2026-12-13 the seat's own thread ran them while the
     * game thread, the Swing thread and the other seat built views at the same time: the view tracker's freeze count and
     * queue were changed from several threads at once, which left it frozen for good (whole turns auto-passed), threw
     * ConcurrentModificationException and sent stale cards (a drawn card without its face).
     */
    private final java.util.concurrent.LinkedBlockingQueue<EngineTask> engineTasks = new java.util.concurrent.LinkedBlockingQueue<>();

    /**
     * A browser action waiting for the game thread, as the message that asks for it ({@link #runOp}); {@code forInput}: it
     * answers the input that is open now, and means nothing once it has ended.
     */
    private record EngineTask(String op, boolean forInput) { }

    /**
     * The current game's record, which lets the server rebuild it after a restart (null in the playtest). With one, a
     * setting or yield that comes while this player has no input open waits here and is applied by the game thread at the
     * next priority step ({@link #onPriorityStep}), so a replay applies it at the same point.
     */
    private volatile forge.game.tbld.TbldReplay replay;
    private final java.util.concurrent.ConcurrentLinkedQueue<String> pendingSettings = new java.util.concurrent.ConcurrentLinkedQueue<>();

    /**
     * The TumbleBot button (Brett, 2026-12-16): while on, TumbleBot's AI plays for this player. The AI's controller is added
     * to the player as a controller with this timestamp (-1: off), as Mindslaver adds one, so a later Mindslaver still wins.
     * Changed on the game thread only; a new game starts with it off.
     */
    private long botTs = -1;
    private volatile boolean botOn;
    /** A competitive game's limit on the button ({@link BotTurnLimit}); null: no limit. Set per game, used by the game thread. */
    private BotTurnLimit botLimit;
    private volatile boolean botLocked;

    /** Before each game's {@link #setReplay}: whether the button is limited to one turn cycle (competitive games). */
    void setBotLimited(final boolean limited) {
        botLimit = limited ? new BotTurnLimit() : null;
        botLocked = false;
    }

    /** TumbleBot is playing for this player now. */
    boolean isBotOn() {
        return botOn;
    }

    /*
     * The in-game toggles (Brett, 2026-12-17: "visibly on but actually off" must never happen). The server holds their one true
     * state and the browser only shows what the server reports ({@link #togglesJson}), sent at once when a request comes and
     * again whenever a toggle changes. Every change goes one way: a request from the browser (a click, the Confirm key) sets
     * the wanted value here, the game thread carries it out (in the open input, or at the next step or priority point:
     * {@link #onPriorityStep}), and the game's own changes (Hold priority's reset, Yield all ending with the turn, a new game)
     * happen only here. Settings (auto-pass, Hold priority, Autopay, Auto stack, phase stops) are wanted in the fields above
     * and in force in {@link #applied}; Yield all and TumbleBot are wanted in these two fields (null: nothing waiting) and in
     * force in the controller and {@link #botOn}. While the two differ the browser shows the toggle as switching.
     */
    private volatile Boolean yieldWant;
    /** Whether this game has reached its first step: before it (the mulligans) the settings aren't used yet, so none is shown switching. */
    private volatile boolean stepsBegan;
    private volatile Boolean botWant;
    /** The request each wanted value came from: only that request, once carried out, clears it (a newer one may be waiting). */
    private volatile long yieldWantQ;
    private volatile long botWantQ;
    private final java.util.concurrent.atomic.AtomicLong requests = new java.util.concurrent.atomic.AtomicLong();
    /** Orders the toggle reports: the browser ignores one older than the last it showed. */
    private final java.util.concurrent.atomic.AtomicLong togglesSeq = new java.util.concurrent.atomic.AtomicLong();

    /** The actions that answer this player's open input. The rest (yields, settings) also make sense while the game runs on. */
    private static final Set<String> INPUT_ACTIONS = Set.of("ok", "cancel", "card", "player", "stack", "mana", "manaPick", "castPick", "abilityPick", "undo", "reset", "resetAttack");

    /** What the snapshot asked the engine about each card (mana symbols, cast costs), as last computed on the game thread. */
    private final Map<Integer, JsonObject> engineFacts = new ConcurrentHashMap<>();

    /**
     * A spectator's view of a match (Brett, 2026-12-30), null for a player's seat: the seat whose game view and engine it reads.
     * A spectator sees only what every player sees: no hand, no library, no face-down card, nothing shown to one player
     * ({@link #shows}). It never answers the engine and changes nothing in the game.
     */
    private final Supplier<BrowserSeat> watched;
    /** For a spectator: the id of the player shown at the bottom (seat 1), or null while unknown. */
    private final Supplier<Integer> bottomPlayer;
    /** For a spectator: the game's view, read when no person's seat can be watched (TumbleBot against itself). */
    private final Supplier<GameView> spectatedView;

    /** {@code channel} supplies this seat's current browser connection, or null while disconnected. */
    public BrowserSeat(final int seatIndex, final Supplier<Channel> channel) {
        this(seatIndex, channel, null, null, null);
    }

    /**
     * A spectator's view of a match: builds the game state that spectators are sent ({@link #spectatorState}). {@code watched}
     * supplies a person's seat of the match (its game view is read), {@code bottomPlayer} the id of seat 1's player.
     */
    public static BrowserSeat spectator(final Supplier<BrowserSeat> watched, final Supplier<Integer> bottomPlayer) {
        return spectator(watched, bottomPlayer, null);
    }

    /** As above; with no person's seat to watch (a game between two AIs), the spectator reads {@code gameView}. */
    public static BrowserSeat spectator(final Supplier<BrowserSeat> watched, final Supplier<Integer> bottomPlayer,
            final Supplier<GameView> gameView) {
        return new BrowserSeat(0, () -> null, watched, bottomPlayer, gameView);
    }

    private BrowserSeat(final int seatIndex, final Supplier<Channel> channel, final Supplier<BrowserSeat> watched,
            final Supplier<Integer> bottomPlayer, final Supplier<GameView> spectatedView) {
        this.seatIndex = seatIndex;
        this.channel = channel;
        this.watched = watched;
        this.bottomPlayer = bottomPlayer;
        this.spectatedView = spectatedView;
        this.gui = new ProtocolGuiGame(this) {
            @Override
            public void awaitInput(final java.util.concurrent.CountDownLatch done) throws InterruptedException {
                runEngineTasksUntil(done);
            }

            /**
             * Only the game thread walks the view tracker. Forge shows each prompt on the Swing thread, and its walk
             * raced the game thread's tracker changes: the ConcurrentModificationException dropped the prompt, so the
             * player never got priority and the game looked stuck on the AI (Brett, 2026-12-13). The game thread
             * sends the changes with its next call; the browser builds its own snapshot and needs no delta.
             */
            @Override
            public void updateGameView() {
                if (forge.util.ThreadUtil.isGameThread()) {
                    super.updateGameView();
                }
            }
        };
        this.actions = Executors.newSingleThreadExecutor(r -> {
            final Thread t = new Thread(r, "tbld-seat-" + seatIndex + "-actions");
            t.setDaemon(true);
            return t;
        });
    }

    public int getSeatIndex() {
        return seatIndex;
    }

    public IGuiGame getGui() {
        return gui;
    }

    public PlayerView getPlayer() {
        return player;
    }

    /** The seats of this seat's match, this one included. */
    public void setPeers(final List<BrowserSeat> seats) {
        peers = List.copyOf(seats);
    }

    /** Whether this seat's player knows this card in another player's hand (see {@link #knownInHand}). */
    boolean knows(final CardView cv) {
        synchronized (knownInHand) {
            return knownInHand.contains(cv);
        }
    }

    /** Sends a newly connected browser everything it needs to show the current situation. */
    public void resend() {
        for (final String m : new String[] { lastState, lastSelection, lastPrompt, lastButtons }) {
            if (m != null) {
                write(m);
            }
        }
        for (final String m : pendingMessages.values()) {
            write(m);
        }
        if (openInput() != null) {
            reshowWanted = true;
        }
    }

    /** Detaches this seat from its match: unanswered questions get no answer, and later engine calls are ignored. */
    public void retire() {
        retired = true;
        actions.shutdown();
        for (final CompletableFuture<JsonElement> f : pending.values()) {
            f.complete(JsonNull.INSTANCE);
        }
    }

    /** Answers every open question with nothing, as a browser that declines would (for a player who has lost the game). */
    public void releasePending() {
        for (final CompletableFuture<JsonElement> f : pending.values()) {
            f.complete(JsonNull.INSTANCE);
        }
    }

    /**
     * Whether the engine is waiting for this player: a question sent to the browser, or an input such as
     * priority, a mulligan or choosing targets. The chess clock runs while it is.
     */
    public boolean isDeciding() {
        if (retired) {
            return false;
        }
        if (!pending.isEmpty()) {
            return true;
        }
        try {
            if (!(getController() instanceof PlayerControllerHuman pch) || pch.getInputQueue().getInput() == null) {
                return false;
            }
            // A priority prompt still open while Yield all is on is only waiting to be passed: nothing is left to decide
            // (Brett, 2026-12-20: the timer ran while he auto-yielded). A stop in this step (floating mana, Hold priority) keeps
            // the prompt up despite Yield all: then the player is deciding (2026-12-23)
            return !(pch.getInputQueue().getInput() instanceof forge.gamemodes.match.input.InputPassPriority
                    && pch.getYieldController().autoPassUntilEndOfTurn() && !pch.stopsInThisStep());
        } catch (final RuntimeException e) {
            return false;
        }
    }

    /** On the game thread, as it begins to wait for this player: the pauses after this decision run their timer. */
    private void noteDeciding() {
        if (isDeciding() && getController() instanceof PlayerControllerHuman pch) {
            pch.getGame().getTbldDecisionClock().personDecides(pch.getPlayer());
        }
    }

    /** This seat's controller in the engine, or null before the match has started. A spectator reads the game through a player's. */
    public IGameController getController() {
        if (watched != null) {
            final BrowserSeat w = watched.get();
            return w == null ? null : w.getController();
        }
        final PlayerView me = player;
        return me == null ? null : gui.getGameController(me);
    }

    private void write(final String json) {
        final forge.game.tbld.TbldReplay r = replay;
        if (retired || r != null && r.isReplaying()) {
            // While a game is rebuilt the browser is sent nothing; it gets the board once the replay is over
            return;
        }
        final Channel c = channel.get();
        if (c != null && c.isActive()) {
            c.writeAndFlush(new TextWebSocketFrame(json));
        }
    }

    // ------------------------------------------------------------------ engine -> browser

    @Override
    public void send(final NetEvent event) {
        if (!retired && event instanceof GuiGameEvent g) {
            handleCall(g, null);
        }
    }

    @Override
    public Object sendAndWait(final IdentifiableNetEvent event) {
        if (retired || !(event instanceof GuiGameEvent original)) {
            return null;
        }
        GuiGameEvent g = original;
        if (g.getMethod() == ProtocolMethod.getAbilityToPlay) {
            // A single ability is used without asking. The protocol never carries the click (ProtocolGuiGame sends null), so
            // for a click PlayerControllerHuman.getAbilityToPlay has already left out the abilities that can't be played; an
            // ability the engine puts on the stack itself (a trigger) never counts as playable and is used as it is.
            final Object[] a = g.getObjects();
            final List<SpellAbilityView> playable = new ArrayList<>();
            for (final Object o : asList(a[1])) {
                if (o instanceof SpellAbilityView sav) {
                    playable.add(sav);
                }
            }
            final boolean ask = askAbility; // the faded "Ability" button asks even when there is only one to choose
            askAbility = false;
            if (playable.size() == 1 && !ask) {
                return playable.get(0);
            }
            // Options listed only to be seen (striped, dashed, faded) don't make a question of their own: with one other, that one is used
            final List<SpellAbilityView> open = new ArrayList<>(playable);
            if (getController() instanceof PlayerControllerHuman pch) {
                open.removeIf(pch::isMarkedOnlyOption);
            }
            if (playable.isEmpty()) {
                return null;
            }
            // Identical abilities are offered once (Brett, 2026-12-12: Gold Myr has "{T}: Add {W}" itself and from its own
            // "Myr you control have"): choosing between them changes nothing
            final List<SpellAbilityView> distinct = withoutDuplicates(playable);
            final List<SpellAbilityView> distinctOpen = withoutDuplicates(open);
            if (!ask && distinctOpen.size() == 1
                    && (distinctOpen.size() < open.size() || !distinctOpen.get(0).promptIfOnlyPossibleAbility())) {
                return distinctOpen.get(0);
            }
            g = new GuiGameEvent(ProtocolMethod.getAbilityToPlay, a[0], distinct, a[2]);
        }
        if (isReveal(g)) {
            // A reveal is information, not a question: it goes in the game log and the cards show where they are, never a
            // popup with OK (Brett, 2026-12-13, after asking several times: "Forge AI picked card(s) from Forge AI's library").
            // The one popup left is a private look at cards that nothing else on screen shows (deep in a library).
            final boolean shownToAll = forge.game.tbld.TbldLucid.PUBLIC_REVEAL.get() || isPublicReveal(g);
            final boolean shownInPlace = isHandReveal(g) || isLibraryTopReveal(g);
            if (shownToAll || shownInPlace) {
                for (final Object o : asList(g.getObjects()[3])) {
                    if (o instanceof CardView cv) {
                        noteShown(cv);
                    }
                }
                if (shownToAll) {
                    // A look that only this player gets stays out of the shared log (Brett, 2026-12-12)
                    logPublicReveal(g);
                }
                sendState();
                if (isHandReveal(g)) {
                    // The owner of the revealed cards sees at once that they are known
                    for (final BrowserSeat peer : peers) {
                        if (peer != this && !peer.retired) {
                            peer.sendState();
                        }
                    }
                }
                return new ArrayList<>();
            }
        }
        if (g.getMethod() == ProtocolMethod.getChoices && g.getObjects().length > 3 && Integer.valueOf(1).equals(g.getObjects()[2])) {
            // A choice of one among options that read the same (two identical mana abilities): offered once, and not asked
            // at all when only one is left (Brett, 2026-12-12)
            final Object[] a = g.getObjects().clone();
            final List<Object> options = asList(a[3]);
            final List<Object> distinct = withoutDuplicates(options);
            if (distinct.size() < options.size()) {
                if (distinct.size() == 1 && Integer.valueOf(1).equals(a[1])) {
                    return new ArrayList<>(distinct);
                }
                a[3] = distinct;
                g = new GuiGameEvent(ProtocolMethod.getChoices, a);
            }
        }
        final Object auto = autoAnswer(g);
        if (auto != null || AUTO_ANSWERED.contains(g.getMethod())) {
            return auto;
        }
        final int rid = g.getId();
        final CompletableFuture<JsonElement> future = new CompletableFuture<>();
        pending.put(rid, future);
        if (retired) {
            future.complete(JsonNull.INSTANCE);
        }
        final forge.game.tbld.TbldReplay r = replay;
        if (r != null && r.isReplaying() && !retired) {
            // A rebuilt game: the answer the player gave
            sendState();
            final String data = r.replayNext("reply", seatIndex, null);
            if (data != null) {
                pending.remove(rid);
                final JsonObject d = com.google.gson.JsonParser.parseString(data).getAsJsonObject();
                if (d.has("top") && d.get("top").isJsonArray()) {
                    arrangedTop.put(rid, d.getAsJsonArray("top"));
                }
                return decodeReply(g, d.has("v") ? d.get("v") : JsonNull.INSTANCE);
            }
            // Live from here: ask the browser
        }
        try {
            handleCall(g, rid);
        } catch (final RuntimeException e) {
            // A question that failed to go out would leave the game waiting for an answer nobody was asked: try once more
            e.printStackTrace();
            try {
                handleCall(g, rid);
            } catch (final RuntimeException again) {
                pending.remove(rid);
                pendingMessages.remove(rid);
                throw again;
            }
        }
        noteDeciding();
        try {
            final JsonElement answer = future.get();
            if (r != null && !retired) {
                final JsonObject d = new JsonObject();
                d.add("v", answer == null ? JsonNull.INSTANCE : answer);
                final JsonArray top = arrangedTop.get(rid);
                if (top != null) {
                    d.add("top", top);
                }
                r.record("reply", seatIndex, d.toString(), null);
            }
            return decodeReply(g, answer);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (final ExecutionException e) {
            return null;
        } finally {
            pending.remove(rid);
            pendingMessages.remove(rid);
        }
    }

    /**
     * The options without those that read exactly like an earlier one. Cards and players are never duplicates of each other
     * (two Mountains are two choices).
     */
    public static <T> List<T> withoutDuplicates(final List<T> options) {
        final List<T> out = new ArrayList<>();
        final Set<String> seen = new HashSet<>();
        for (final T o : options) {
            if (o instanceof CardView || o instanceof PlayerView || o == null || seen.add(withoutIds(o.toString()))) {
                out.add(o);
            }
        }
        return out;
    }

    private void handleCall(final GuiGameEvent g, final Integer rid) {
        final ProtocolMethod method = g.getMethod();
        final Object[] args = g.getObjects();
        if (method == ProtocolMethod.showPromptMessage && FAIL_PROMPTS_FOR_TEST.get() > 0 && FAIL_PROMPTS_FOR_TEST.getAndDecrement() > 0) {
            throw new IllegalStateException("test: the prompt failed as it was shown");
        }

        if (method == ProtocolMethod.openView && args.length > 0 && args[0] instanceof TrackableCollection<?> players) {
            for (final Object o : players) {
                if (o instanceof PlayerView pv) {
                    player = pv;
                    applyPrefsLater();
                    break;
                }
            }
        }

        if (stopsPending) {
            applyPrefsLater();
        }

        if (method == ProtocolMethod.applyDelta && args.length > 0 && args[0] instanceof DeltaPacket delta && delta.getEvents() != null) {
            noteZoneChanges(delta.getEvents());
            sendChance(delta.getEvents());
        }

        sendState();

        if (STATE_ONLY.contains(method)) {
            return;
        }

        final JsonObject call = new JsonObject();
        call.addProperty("t", "call");
        call.addProperty("m", method.name());
        final JsonArray encoded = new JsonArray();
        for (final Object a : args) {
            encoded.add(encode(a));
        }
        if (method == ProtocolMethod.showPromptMessage && encoded.size() > 2 && encoded.get(2).isJsonNull()) {
            final List<Card> entering = enteringCards();
            if (!entering.isEmpty()) {
                encoded.set(2, cardRef(entering.get(0).getView()));
            }
        }
        call.add("a", encoded);
        if (rid != null) {
            call.addProperty("rid", rid);
        }
        if (isScryOrSurveil(g)) {
            // The browser shows both piles at once, each in order, instead of two questions
            call.addProperty("arrange", true);
        }
        if (method == ProtocolMethod.getAbilityToPlay && args[0] instanceof CardView card && card.getZone() != ZoneType.Battlefield) {
            call.addProperty("brief", true); // names and costs only, without the card's picture
        }
        if (rid != null && CHOICE_DIALOGS.contains(method)) {
            addPromptSource(call, method, args);
        }
        if (method == ProtocolMethod.showPromptMessage && getController() instanceof PlayerControllerHuman pch) {
            final String about = pch.takePromptAbout();
            if (about != null) {
                call.addProperty("about", about);
            }
        }
        if (method == ProtocolMethod.updateButtons && getController() instanceof PlayerControllerHuman pch
                && pch.getInputQueue().getInput() instanceof forge.gamemodes.match.input.InputBase input && input.resetButton() != null) {
            call.addProperty("reset", input.resetButton());
        }
        final String callJson = withoutIds(call).toString();
        if (DEBUG && (method == ProtocolMethod.setSelection || method == ProtocolMethod.updateButtons
                || method == ProtocolMethod.showPromptMessage)) {
            System.out.println("[tbld] seat " + seatIndex + " " + (callJson.length() > 300 ? callJson.substring(0, 300) : callJson));
        }
        if (rid != null) {
            pendingMessages.put(rid, callJson);
        } else if (method == ProtocolMethod.showPromptMessage) {
            lastPrompt = callJson;
            promptShownFor = openInput();
            promptsShown++;
        } else if (method == ProtocolMethod.updateButtons || method == ProtocolMethod.awaitNextInput) {
            lastButtons = callJson;
        } else if (method == ProtocolMethod.setSelection) {
            lastSelection = callJson;
        }
        write(callJson);
    }

    /**
     * Says which card and ability a question about a choice comes from (the one resolving: it is on the stack, so nothing is
     * given away), so the browser can show them, and the label of the button that chooses nothing in an optional choice
     * ("Don't copy"). Brett, 2026-11-28: "Choose a card" listed three creatures and he couldn't tell what he was choosing.
     */
    private void addPromptSource(final JsonObject call, final ProtocolMethod method, final Object[] args) {
        if (!(getController() instanceof PlayerControllerHuman pch) || pch.getGame() == null) {
            return;
        }
        JsonObject source = promptSource(pch.getGame().getStack().getResolvingAbility());
        if (source == null) {
            source = enteringSource();
        }
        addHasMarks(call, method, args, pch.getGame().getStack().getResolvingAbility());
        if (pch.choiceCancels()) {
            call.addProperty("cancel", true);
        }
        if (source != null && (pch.choiceNamesSource() || TbldAsk.isOwnDoing(pch.getGame().getStack().getResolvingAbility(), pch.getPlayer()))) {
            // The browser marks the card, and writes nothing about it (Brett, 2026-12-29: no text that isn't part of the decision)
            source.remove("name");
            source.remove("kind");
            source.remove("text");
        }
        if (source != null) {
            call.add("source", source);
        }
        final boolean optional = switch (method) {
            case chooseSingleEntityForEffect -> args.length > 3 && Boolean.TRUE.equals(args[3]);
            case chooseEntitiesForEffect -> args.length > 2 && args[2] instanceof Integer min && min <= 0;
            default -> false;
        };
        if (pch.choicePaysCost()) {
            call.addProperty("exact", true);
        }
        final String decline = pch.choicePaysCost() ? "Decline" : optional ? PlayerControllerHuman.declineLabel(pch.getAsking()) : null;
        if (decline != null) {
            call.addProperty("decline", decline);
        }
    }

    /** The name of what a permanent is a copy of, through a copy effect (a Clone, Lazav's) or as a token copy, or null when it isn't one. */
    static String copiedName(final Card card) {
        if (card == null || !card.isCopy()) {
            return null;
        }
        final Card from = card.isCloned() ? card.getClonedFrom() : card.getCopiedPermanent();
        return from != null ? from.getName() : card.getName();
    }

    /**
     * In a choice among counters or keywords for a creature (Adaptive Blessing), the indices of the options it already has (a
     * counter of that kind, or that keyword), as `has`, so the browser can mark them (Brett, 2026-12-12).
     */
    private static void addHasMarks(final JsonObject call, final ProtocolMethod method, final Object[] args, final SpellAbility sa) {
        if (method != ProtocolMethod.getChoices || args.length < 4 || sa == null || sa.getHostCard() == null) {
            return;
        }
        Card target = sa.getTargetCard();
        if (target == null && sa.hasParam("Defined")) {
            try {
                for (final Card c : forge.game.ability.AbilityUtils.getDefinedCards(sa.getHostCard(), sa.getParam("Defined"), sa)) {
                    target = c;
                    break;
                }
            } catch (final RuntimeException e) {
                return;
            }
        }
        if (target == null) {
            return;
        }
        final JsonArray has = new JsonArray();
        int i = 0;
        for (final Object o : asList(args[3])) {
            boolean marked = false;
            if (o instanceof forge.game.card.CounterType ct) {
                marked = target.getCounters(ct) > 0 || target.hasKeyword(ct.getName());
            } else if (o instanceof String s) {
                marked = target.hasKeyword(s);
            }
            if (marked) {
                has.add(i);
            }
            i++;
        }
        if (!has.isEmpty()) {
            call.add("has", has);
        }
    }

    /** The card that is entering with a choice pending, as a prompt source: {card, name, kind}; null for none. */
    private JsonObject enteringSource() {
        final List<Card> entering = enteringCards();
        if (entering.isEmpty()) {
            return null;
        }
        final Card c = entering.get(0);
        final JsonObject j = new JsonObject();
        j.addProperty("card", c.getId());
        j.addProperty("name", c.getName());
        j.addProperty("kind", "Enters the battlefield");
        return j;
    }

    /** The card and the text of a spell or ability that is resolving: {name, kind, text}; null for none. */
    public static JsonObject promptSource(final SpellAbility sa) {
        if (sa == null || sa.getHostCard() == null || sa.getHostCard().getName().isEmpty()) {
            return null;
        }
        final JsonObject j = new JsonObject();
        j.addProperty("card", sa.getHostCard().getId());
        j.addProperty("name", sa.getHostCard().getName());
        j.addProperty("kind", sa.isSpell() ? "Spell" : sa.isTrigger() || sa instanceof forge.game.trigger.WrappedAbility ? "Triggered ability" : "Ability");
        final String description = sa.getStackDescription();
        // Without what triggered it ("[Sacrificed: Clue Token]")
        final String text = description == null ? "" : description.replaceAll("\\s*\\[[^\\]]*\\]\\s*$", "").trim();
        if (!text.isEmpty()) {
            j.addProperty("text", text);
        }
        return j;
    }

    /** Sends the game as it stands now, e.g. the final state with the life totals that ended the game. */
    public void sendFinalState() {
        sendState();
    }

    private void sendState() {
        try {
            withOwnRandom(this::sendStateNow);
        } catch (final RuntimeException e) {
            // A snapshot that fails must not stop the call that follows it (a prompt, a question) from reaching the browser
            e.printStackTrace();
        }
    }

    private void sendStateNow() {
        final JsonObject state = new JsonObject();
        state.addProperty("t", "state");
        state.add("state", snapshot());
        final String stateJson = withoutIds(state).toString();
        lastState = stateJson;
        write(stateJson);
        final Runnable after = afterState;
        final forge.game.tbld.TbldReplay r = replay;
        // Not while a game is rebuilt (spectators get the board once it is live) nor from a seat that has been replaced
        if (after != null && !retired && !(r != null && r.isReplaying())) {
            try {
                after.run();
            } catch (final RuntimeException e) {
                // Spectators must never disturb the players
                e.printStackTrace();
            }
        }
    }

    /** Called after each game state this seat sends (the match updates its spectators); null for none. */
    private volatile Runnable afterState;

    void setAfterState(final Runnable r) {
        afterState = r;
    }

    /**
     * For a spectator: the {@code {t:"state"}} message spectators are sent now, without ids, or null when there is no game to
     * show. Built on the thread of the player's seat that has just sent its own state, as that seat builds its own.
     */
    public synchronized String spectatorState() {
        if (watched == null) {
            return null;
        }
        if (watched.get() == null) {
            // Nobody's seat to read through (TumbleBot against itself): the spectator's own view of the game
            final GameView gv = spectatedView == null ? null : spectatedView.get();
            if (gv == null) {
                return null;
            }
            if (gui.getGameView() != gv) {
                gui.setGameView(gv);
            }
        }
        final JsonObject state = new JsonObject();
        state.addProperty("t", "state");
        // Never draws from the game's random numbers (a saved game is rebuilt from them)
        withOwnRandom(() -> state.add("state", snapshot()));
        return withoutIds(state).toString();
    }

    /** For a spectator: the {@code {t:"log"}} message with every log line from {@code from} on. */
    public String spectatorLog(final int from) {
        final List<String> lines = logLines(viewGui().getGameView());
        final int start = Math.max(0, Math.min(from, lines.size()));
        final JsonObject o = new JsonObject();
        o.addProperty("t", "log");
        o.addProperty("from", start);
        o.add("log", logFrom(lines, start));
        return o.toString();
    }

    /**
     * Whether this seat's player may see {@code cv}'s face. A spectator sees a card only where everyone sees it (battlefield,
     * graveyard, stack, command zone, face-up exile): never a hand, a library or a face-down card, nor anything shown to one player.
     */
    private boolean shows(final CardView cv) {
        if (watched != null) {
            return isPublic(cv.getZone(), cv);
        }
        final PlayerView me = player;
        return me == null || cv.canBeShownTo(me);
    }

    /** The game view this seat reads: its own, or for a spectator the watched seat's. */
    private ProtocolGuiGame viewGui() {
        if (watched != null) {
            final BrowserSeat w = watched.get();
            return w == null ? gui : w.gui;
        }
        return gui;
    }

    /** The game state as this seat's player is allowed to see it now, as the next update would send it. */
    public JsonObject state() {
        return withoutIds(snapshot()).getAsJsonObject();
    }

    /**
     * Notes the cards that went to a hand in a way this player saw: from a zone everyone sees, or from a library in which
     * this player had been shown them. A shuffle makes the cards seen in that library unknown again.
     */
    private void noteZoneChanges(final List<Object> events) {
        synchronized (knownInHand) {
            for (final Object e : events) {
                if (e instanceof GameEventShuffle shuffle && shuffle.player() != null) {
                    final int owner = shuffle.player().getId();
                    seenInLibrary.values().removeIf(id -> id == owner);
                } else if (e instanceof GameEventCardChangeZone move && move.card() != null) {
                    final int id = move.card().getId();
                    final ZoneType from = move.from() == null ? null : move.from().zoneType();
                    final ZoneType to = move.to() == null ? null : move.to().zoneType();
                    // A card this player saw in their own library (a scan, a scry) is known only to them: drawing it doesn't
                    // make it known to anyone else (Brett, 2026-12-14, Myr Galvanizer marked with the eye after a scan)
                    final Integer libraryOwner = seenInLibrary.get(id);
                    final boolean seenInOthersLibrary = libraryOwner != null && (player == null || libraryOwner != player.getId());
                    final boolean seen = isPublic(from, move.card()) || from == ZoneType.Library && seenInOthersLibrary;
                    if (to == ZoneType.Hand && seen) {
                        enteredHandSeen.add(id);
                    } else {
                        enteredHandSeen.remove(id);
                    }
                    // A card put back into the library (Scan puts the one it keeps back on top) is still known
                    if (from == ZoneType.Library && to != ZoneType.Library) {
                        seenInLibrary.remove(id);
                    }
                }
            }
        }
    }

    /**
     * The coins flipped and dice rolled in these events, which the browser plays in the decision panel before it shows anything
     * sent after them. The toss for the starting player is not among them, nor are dice for which there is no animation.
     */
    private void sendChance(final List<Object> events) {
        final JsonArray rolls = new JsonArray();
        for (final Object e : events) {
            final JsonObject roll = new JsonObject();
            if (e instanceof GameEventFlipCoin flip && !flip.startingToss()) {
                roll.addProperty("kind", "coin");
                roll.addProperty("result", flip.heads() ? "heads" : "tails");
            } else if (e instanceof GameEventRollDie die && die.planar() == null && (die.sides() == 6 || die.sides() == 20)) {
                roll.addProperty("kind", "d" + die.sides());
                roll.addProperty("result", die.result());
            } else {
                continue;
            }
            rolls.add(roll);
        }
        if (!rolls.isEmpty()) {
            final JsonObject out = new JsonObject();
            out.addProperty("t", "chance");
            out.add("rolls", rolls);
            write(out.toString());
        }
    }

    /** Whether everyone sees a card in this zone (a card leaving the battlefield or the stack face down is revealed). */
    private static boolean isPublic(final ZoneType zone, final CardView card) {
        if (zone == null) {
            return false;
        }
        return switch (zone) {
            case Battlefield, Graveyard, Stack, Command, Ante, Flashback, Junkyard -> true;
            case Exile -> !card.isFaceDown();
            default -> false;
        };
    }

    /**
     * Notes that this player was shown {@code cv}'s face: a card in another player's hand is then known, and a card in
     * another player's library is remembered in case it goes to the hand.
     */
    private void noteShown(final CardView cv) {
        final PlayerView me = player;
        final PlayerView owner = cv.getController() != null ? cv.getController() : cv.getOwner();
        if (me == null || owner == null || cv.getZone() == null) {
            return;
        }
        synchronized (knownInHand) {
            if (owner.getId() == me.getId()) {
                // A card of this player's own library that they were shown (scry, a look): it shows on top while it is there
                if (cv.getZone() == ZoneType.Library) {
                    seenInLibrary.put(cv.getId(), owner.getId());
                }
            } else if (cv.getZone() == ZoneType.Hand) {
                knownInHand.add(cv);
            } else if (cv.getZone() == ZoneType.Library) {
                seenInLibrary.put(cv.getId(), owner.getId());
            }
        }
    }

    /** A reveal: Forge's {@code getChoices} with no choice to make (no minimum or maximum) and cards to show. */
    private static boolean isReveal(final GuiGameEvent g) {
        final Object[] a = g.getObjects();
        return g.getMethod() == ProtocolMethod.getChoices && a.length >= 4 && a[1] instanceof Integer min && a[2] instanceof Integer max
                && min == -1 && max == -1 && !asList(a[3]).isEmpty();
    }

    /**
     * A reveal (Forge's {@code getChoices} with no choice to make) of cards that are all in hands, such as the Zombie that
     * Ghoulraiser returns. The client shows revealed cards face up in the hand instead of in a popup.
     */
    private static boolean isHandReveal(final GuiGameEvent g) {
        final Object[] a = g.getObjects();
        if (g.getMethod() != ProtocolMethod.getChoices || a.length < 4 || !(a[1] instanceof Integer min) || !(a[2] instanceof Integer max)
                || min != -1 || max != -1) {
            return false;
        }
        final List<Object> cards = asList(a[3]);
        if (cards.isEmpty()) {
            return false;
        }
        for (final Object o : cards) {
            if (!(o instanceof CardView cv) || cv.getZone() != ZoneType.Hand) {
                return false;
            }
        }
        return true;
    }

    /** A reveal (Forge's {@code getChoices} with no choice to make) of cards that are each the top card of a library. */
    private static boolean isLibraryTopReveal(final GuiGameEvent g) {
        final Object[] a = g.getObjects();
        if (g.getMethod() != ProtocolMethod.getChoices || a.length < 4 || !(a[1] instanceof Integer min) || !(a[2] instanceof Integer max)
                || min != -1 || max != -1) {
            return false;
        }
        final List<Object> cards = asList(a[3]);
        if (cards.isEmpty()) {
            return false;
        }
        for (final Object o : cards) {
            if (!(o instanceof CardView cv) || cv.getZone() != ZoneType.Library) {
                return false;
            }
            final PlayerView owner = cv.getOwner();
            if (owner == null) {
                return false;
            }
            final Collection<CardView> library = owner.getCards(ZoneType.Library);
            final Iterator<CardView> top = library == null ? null : library.iterator();
            if (top == null || !top.hasNext() || top.next().getId() != cv.getId()) {
                return false;
            }
        }
        return true;
    }

    /** A reveal (Forge's {@code getChoices} with no choice to make) of cards that are all in zones everyone sees. */
    private static boolean isPublicReveal(final GuiGameEvent g) {
        final Object[] a = g.getObjects();
        if (g.getMethod() != ProtocolMethod.getChoices || a.length < 4 || !(a[1] instanceof Integer min) || !(a[2] instanceof Integer max)
                || min != -1 || max != -1) {
            return false;
        }
        final List<Object> cards = asList(a[3]);
        if (cards.isEmpty()) {
            return false;
        }
        for (final Object o : cards) {
            if (!(o instanceof CardView cv) || !isPublic(cv.getZone(), cv)) {
                return false;
            }
        }
        return true;
    }

    /** Puts a public reveal in the game log (once, even though both players are told). */
    private void logPublicReveal(final GuiGameEvent g) {
        final GameView view = gui.getGameView();
        final forge.game.Game game = view == null ? null : view.getGame();
        if (game == null) {
            return;
        }
        final Object[] a = g.getObjects();
        final StringBuilder names = new StringBuilder();
        for (final Object o : asList(a[3])) {
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(o instanceof CardView cv ? cv.getName() : String.valueOf(o));
        }
        final String title = a[0] instanceof String t ? t.trim() : "";
        final String message = (title.isEmpty() ? "Revealed" : title) + ": " + names;
        final List<forge.game.GameLogEntry> logged = game.getGameLog().getLogEntries(null);
        if (logged.isEmpty() || !message.equals(logged.get(0).message())) {
            game.fireEvent(new forge.game.event.GameEventAddLog(forge.game.GameLogEntryType.STACK_RESOLVE, message));
        }
    }

    /**
     * The engine's question for the cards of a scry or surveil that go to the bottom or the graveyard ({@code many}), which
     * it follows with a second question, the order of the cards that stay on top.
     */
    private static boolean isScryOrSurveil(final GuiGameEvent g) {
        final Object[] a = g.getObjects();
        if (g.getMethod() != ProtocolMethod.order || a.length < 6 || !(a[0] instanceof String title)) {
            return false;
        }
        final Localizer l = Localizer.getInstance();
        return title.equals(l.getMessage("lblSelectCardsToBeOutOnTheBottomOfYourLibrary"))
                || title.equals(l.getMessage("lblSelectCardsToBePutIntoTheGraveyard"));
    }

    private static Set<Integer> cardIds(final List<Object> cards) {
        final Set<Integer> ids = new HashSet<>();
        for (final Object o : cards) {
            ids.add(o instanceof CardView cv ? cv.getId() : o.hashCode());
        }
        return ids;
    }

    /** Answers that are computed on the server. Returns null if the browser must be asked. */
    private Object autoAnswer(final GuiGameEvent g) {
        final Object[] a = g.getObjects();
        switch (g.getMethod()) {
            case order: {
                // The second question of a scry or surveil, the order of the cards that stay on top, was already
                // answered together with the first: when the engine asks for exactly those cards, use that order
                final List<Object> top = orderedTop;
                orderedTop = null;
                if (top == null || !(a[2] instanceof Integer min) || !(a[3] instanceof Integer max) || min != 0 || max != 0
                        || !asList(a[5]).isEmpty() || !cardIds(asList(a[4])).equals(cardIds(top))) {
                    return null;
                }
                return new IGuiGame.OrderResult<>(top, false);
            }
            case assignGenericAmount: {
                @SuppressWarnings("unchecked")
                final Map<Object, Integer> targets = (Map<Object, Integer>) a[1];
                final int amount = (Integer) a[2];
                final boolean atLeastOne = (Boolean) a[3];
                return !AmountSplit.onlyOneWay(targets, amount, atLeastOne)
                        ? null : AmountSplit.inOrder(targets, amount, atLeastOne);
            }
            case sideboard: {
                final CardPool main = (CardPool) a[1];
                final List<PaperCard> result = new ArrayList<>();
                if (main != null) {
                    result.addAll(main.toFlatList());
                }
                return result;
            }
            case manipulateCardList: {
                final List<CardView> result = new ArrayList<>();
                if (a[1] instanceof Iterable<?> it) {
                    for (final Object o : it) {
                        result.add((CardView) o);
                    }
                }
                return result;
            }
            default:
                return null;
        }
    }

    private Object decodeReply(final GuiGameEvent g, final JsonElement v) {
        final Object[] a = g.getObjects();
        final boolean none = v == null || v.isJsonNull();
        switch (g.getMethod()) {
            case showConfirmDialog:
            case confirm:
                return !none && v.getAsBoolean();
            case showOptionDialog:
                return none ? -1 : v.getAsInt();
            case showInputDialog:
                return none ? null : v.getAsString();
            case getInteger: {
                if (none) {
                    return null;
                }
                // Only a number that is legal for the effect is accepted
                final int n = v.getAsInt();
                return n >= (Integer) a[1] && n <= (Integer) a[2] ? Integer.valueOf(n) : null;
            }
            case getChoices:
                return pick(asList(a[3]), v);
            case chooseEntitiesForEffect:
                return pick(asList(a[1]), v);
            case chooseSingleEntityForEffect: {
                final List<Object> picked = pick(asList(a[1]), v);
                return picked.isEmpty() ? null : picked.get(0);
            }
            case getAbilityToPlay: {
                final List<Object> picked = pick(asList(a[1]), v);
                return picked.isEmpty() ? null : picked.get(0);
            }
            case assignGenericAmount: {
                @SuppressWarnings("unchecked")
                final Map<Object, Integer> max = (Map<Object, Integer>) a[1];
                return AmountSplit.decode(max, (Integer) a[2], (Boolean) a[3], v);
            }
            case assignCombatDamage: {
                @SuppressWarnings("unchecked")
                final List<CardView> blockers = (List<CardView>) a[1];
                return CombatDamageDivision.divide(blockers, (Integer) a[2], a[3] != null, v);
            }
            case order: {
                // The browser answers with indices into the source list followed by the destination list
                final List<Object> source = asList(a[4]);
                final List<Object> all = new ArrayList<>(source);
                all.addAll(asList(a[5]));
                for (final Object o : all) {
                    if (o instanceof CardView cv && cv.getZone() == ZoneType.Library) {
                        noteShown(cv);
                    }
                }
                final List<Object> ordered = none ? source : pick(all, v);
                final JsonArray top = arrangedTop.remove(g.getId());
                if (top != null) {
                    final List<Object> keptOnTop = pick(all, top);
                    orderedTop = keptOnTop.size() > 1 ? keptOnTop : null;
                }
                return new IGuiGame.OrderResult<>(ordered, false);
            }
            default:
                return null;
        }
    }

    private static List<Object> asList(final Object o) {
        final List<Object> result = new ArrayList<>();
        if (o instanceof Iterable<?> it) {
            for (final Object x : it) {
                result.add(x);
            }
        }
        return result;
    }

    /** Elements of {@code options} at the indices in {@code v}, which is an index or an array of indices. */
    private static List<Object> pick(final List<Object> options, final JsonElement v) {
        final List<Object> result = new ArrayList<>();
        if (v == null || v.isJsonNull()) {
            return result;
        }
        if (v.isJsonArray()) {
            for (final JsonElement e : v.getAsJsonArray()) {
                final int i = e.getAsInt();
                if (i >= 0 && i < options.size()) {
                    result.add(options.get(i));
                }
            }
        } else {
            final int i = v.getAsInt();
            if (i >= 0 && i < options.size()) {
                result.add(options.get(i));
            }
        }
        return result;
    }

    /** How many of the newest log lines every state carries. */
    private static final int LOG_TAIL = 100;

    private static List<String> logLines(final GameView gv) {
        return gv == null || gv.getGameLog() == null ? List.of()
                : forge.game.GameLogClean.humanLines(gv.getGameLog().getAllEntries(), 0);
    }

    private static JsonArray logFrom(final List<String> lines, final int from) {
        final JsonArray log = new JsonArray();
        for (int i = from; i < lines.size(); i++) {
            log.add(lines.get(i));
        }
        return log;
    }

    /** Every log line from {@code from} on, for a browser that lacks them (it was reloaded, or reconnected). */
    private void sendLog(final int from) {
        final List<String> lines = logLines(gui.getGameView());
        final int start = Math.max(0, Math.min(from, lines.size()));
        final JsonObject o = new JsonObject();
        o.addProperty("t", "log");
        o.addProperty("from", start);
        o.add("log", logFrom(lines, start));
        write(o.toString());
    }

    // ------------------------------------------------------------------ browser -> engine

    /**
     * Handles one message from the browser. Actions run on this seat's own thread, because an action
     * can make the engine ask this player a question, and the answer arrives on the same connection.
     */
    public void receive(final JsonObject msg) {
        final String t = msg.has("t") ? msg.get("t").getAsString() : "";
        if ("log".equals(t)) {
            sendLog(msg.has("from") ? msg.get("from").getAsInt() : 0);
        } else if ("pref".equals(t)) {
            if (msg.has("autoPass")) {
                // "off", "manaOnly" (pass when only mana abilities could be used) or "noActions"
                // (pass only when not even a mana ability could be used); true and false mean manaOnly and off
                final JsonElement mode = msg.get("autoPass");
                final String m = mode.isJsonPrimitive() && mode.getAsJsonPrimitive().isBoolean()
                        ? (mode.getAsBoolean() ? "manaOnly" : "off") : mode.getAsString();
                autoPass = !"off".equals(m);
                autoPassCountsMana = "noActions".equals(m);
            }
            if (msg.has("holdPriority")) {
                holdPriority = msg.get("holdPriority").getAsBoolean();
                holdSent = true;
            } else if (msg.has("init") && !holdSent) {
                // A browser's first settings: Hold priority starts off for a person (test bots that never send it hold priority)
                holdPriority = false;
                holdSent = true;
            }
            if (msg.has("autoStack")) {
                autoStack = msg.get("autoStack").getAsBoolean();
            }
            if (msg.has("autoPay")) {
                autoPay = msg.get("autoPay").getAsBoolean();
            }
            if (msg.has("stops") && msg.get("stops").isJsonObject()) {
                final JsonObject stops = msg.getAsJsonObject("stops");
                stopsOwnTurn = phases(stops.get("own"));
                stopsOpponentTurn = phases(stops.get("opponent"));
            }
            if (msg.has("stop") && msg.get("stop").isJsonObject()) {
                // One stop switched: {turn: "own" | "opponent", phases, on}, applied to the stops as they are now
                final JsonObject stop = msg.getAsJsonObject("stop");
                final boolean own = "own".equals(stop.has("turn") ? stop.get("turn").getAsString() : "");
                final Set<PhaseType> now = own ? stopsOwnTurn : stopsOpponentTurn;
                final Set<PhaseType> next = now == null ? EnumSet.noneOf(PhaseType.class) : EnumSet.copyOf(now);
                if (stop.has("on") && stop.get("on").getAsBoolean()) {
                    next.addAll(phases(stop.get("phases")));
                } else {
                    next.removeAll(phases(stop.get("phases")));
                }
                if (own) {
                    stopsOwnTurn = next;
                } else {
                    stopsOpponentTurn = next;
                }
            }
            sendToggles();
            applyPrefsLater();
            return;
        }
        if ("reply".equals(t)) {
            final int rid = msg.get("rid").getAsInt();
            final CompletableFuture<JsonElement> f = pending.get(rid);
            if (f != null) {
                if (msg.has("top") && msg.get("top").isJsonArray()) {
                    arrangedTop.put(rid, msg.getAsJsonArray("top"));
                }
                f.complete(msg.get("v"));
            }
            return;
        }
        if ("act".equals(t) && !retired) {
            final String m = msg.has("m") ? msg.get("m").getAsString() : "";
            if ("tap".equals(m) && msg.has("id")) {
                final int id = msg.get("id").getAsInt();
                actions.execute(() -> queueTap(id));
                return;
            }
            if ("bot".equals(m) && botLocked) {
                sendToggles();
                return;
            }
            if (("yieldAll".equals(m) || "bot".equals(m)) && msg.has("id")) {
                // A toggle request: wanted now, carried out by the game thread (see yieldWant)
                final long q = requests.incrementAndGet();
                msg.addProperty("q", q);
                final boolean on = msg.get("id").getAsInt() == 1;
                if ("bot".equals(m)) {
                    botWantQ = q;
                    botWant = on;
                } else {
                    yieldWantQ = q;
                    yieldWant = on;
                }
                sendToggles();
            }
            final String op = msg.toString();
            if (QUEUED_CLICKS.contains(m)) {
                actions.execute(() -> queueClick(op));
                return;
            }
            actions.execute(() -> submit(op, INPUT_ACTIONS.contains(m)));
        }
    }

    /**
     * Mana taps the browser asked for ({@code act tap}), by permanent id, waiting for the game thread. A click on a mana source
     * while the engine is between two prompts used to be dropped (it answers an input, and none was open), and the highlights
     * were gone until the next prompt had been worked out: with many permanents a pause after every tap (Brett, 2026-12-16).
     * Now a tap waits here and the game thread plays it the moment the next priority or payment prompt is up, so the player can
     * click all the sources they want and the game catches up. Taps that no longer fit (the next prompt is a choice of
     * targets, say) are dropped and reported.
     * <p>
     * Other clicks on cards wait here too, in the order they were made (Brett, 2026-12-27: with a big hand, clicks made while
     * the last one was still being worked out didn't count): see {@link #queueClick}.
     */
    private final java.util.concurrent.ConcurrentLinkedQueue<Waiting> tapQueue = new java.util.concurrent.ConcurrentLinkedQueue<>();

    /**
     * A click waiting for its prompt: a mana tap ({@code op} null), or another click on a card with the kind of prompt the
     * player was looking at ({@code kind}) and the turn and step it was made in.
     */
    private record Waiting(int id, long at, String op, Class<?> kind, int turn, PhaseType phase) { }

    /** Clicks on cards that wait for the next prompt when the engine is busy (see {@link #queueClick}); taps are queued as well. */
    private static final Set<String> QUEUED_CLICKS = Set.of("card", "castPick", "manaPick", "abilityPick");

    /** How long a tap may wait for its prompt, in milliseconds: one that waited longer was meant for a game that has moved on. */
    public static volatile long tapExpiryMillis = 4000;

    /** Wakes the game thread's wait for input so it looks at {@link #tapQueue} at once; it is not an action. */
    private static final String NUDGE = "{\"t\":\"nudge\"}";

    /** Called on the seat's thread. */
    private void queueTap(final int id) {
        if (retired) {
            return;
        }
        final forge.game.tbld.TbldReplay r = replay;
        if (r != null && r.isReplaying()) {
            reportTaps(List.of(id), true);
            return;
        }
        tapQueue.add(new Waiting(id, System.currentTimeMillis(), null, null, 0, null));
        if (hasOpenInput()) {
            engineTasks.add(new EngineTask(NUDGE, true));
        }
    }

    /**
     * Tells the browser what became of taps: played (the game thread has clicked the source; it is tapped a moment later) or
     * dropped (they no longer fit), so it stops showing dropped ones as waiting.
     */
    private void reportTaps(final List<Integer> ids, final boolean dropped) {
        if (ids.isEmpty()) {
            return;
        }
        final JsonObject o = new JsonObject();
        o.addProperty("t", "tapped");
        o.addProperty("dropped", dropped);
        final JsonArray a = new JsonArray();
        ids.forEach(a::add);
        o.add("ids", a);
        write(o.toString());
    }

    /**
     * A click on a card (casting it, using an ability, choosing it). With the player's input open and nothing waiting it is
     * answered at once, as before. Otherwise the engine is busy (working out the next prompt after the last click) or earlier
     * clicks are still waiting: it waits behind them and counts for the next prompt of the kind the player was looking at,
     * in the same turn and step, as long as that comes within {@link #tapExpiryMillis}; else it is dropped. Until 2026-12-27
     * such a click was dropped at once, so with a big hand most clicks made while the server worked didn't count (Brett).
     * Called on the seat's thread.
     */
    private void queueClick(final String op) {
        if (retired) {
            return;
        }
        final forge.game.tbld.TbldReplay r = replay;
        if (r != null && r.isReplaying()) {
            return; // the game is being rebuilt: a click means nothing yet
        }
        if (hasOpenInput() && tapQueue.isEmpty()) {
            submit(op, true);
            return;
        }
        final Object shown = promptShownFor;
        final forge.game.Game g = game();
        if (shown == null || g == null) {
            return;
        }
        final JsonObject msg = com.google.gson.JsonParser.parseString(op).getAsJsonObject();
        final int id = msg.has("id") ? msg.get("id").getAsInt() : -1;
        tapQueue.add(new Waiting(id, System.currentTimeMillis(), op, shown.getClass(), g.getPhaseHandler().getTurn(), g.getPhaseHandler().getPhase()));
        if (hasOpenInput()) {
            engineTasks.add(new EngineTask(NUDGE, true));
        }
    }

    private void dropTaps() {
        final List<Integer> dropped = new ArrayList<>();
        for (Waiting w; (w = tapQueue.poll()) != null; ) {
            if (w.op() == null) {
                dropped.add(w.id());
            }
        }
        reportTaps(dropped, true);
    }

    /**
     * Plays the next waiting click once its prompt is up: a tap if the open input is one a click on a mana source means the
     * same in (this player has priority, or is paying a cost), another click if the input is of the kind the player was
     * looking at, in the same turn and step. A click that doesn't fit is dropped. Game thread. True if a click was played or
     * dropped.
     */
    private boolean runQueuedTap(final forge.game.tbld.TbldReplay r, final long input) {
        final Waiting next = tapQueue.peek();
        if (next == null) {
            return false;
        }
        final Object top = openInput();
        if (top == null) {
            return false;
        }
        if (next.op() != null) {
            final forge.game.Game g = game();
            if (g == null || top.getClass() != next.kind() || g.getPhaseHandler().getTurn() != next.turn()
                    || g.getPhaseHandler().getPhase() != next.phase()) {
                tapQueue.remove(next); // meant for a prompt that has gone
                return true;
            }
            if (top != promptShownFor) {
                return false; // the prompt has to be showing
            }
            tapQueue.remove(next);
            if (System.currentTimeMillis() - next.at() <= tapExpiryMillis) {
                if (r != null) {
                    r.recordAct(seatIndex, next.op(), forge.game.tbld.TbldReplay.check(g), input);
                }
                runLogged(() -> runOp(next.op()));
            }
            return true;
        }
        if (!(top instanceof forge.gamemodes.match.input.InputPassPriority || top instanceof forge.gamemodes.match.input.InputPayMana)) {
            tapQueue.remove(next);
            reportTaps(List.of(next.id()), true);
            return true;
        }
        if (top != promptShownFor) {
            return false; // as for a click: the prompt has to be showing
        }
        if (!tapQueue.remove(next)) {
            return false;
        }
        final Waiting tap = next;
        final int id = tap.id();
        boolean played = false;
        try {
            if (System.currentTimeMillis() - tap.at() <= tapExpiryMillis && isManaSource(id)) {
                final JsonObject click = new JsonObject();
                click.addProperty("t", "act");
                click.addProperty("m", "card");
                click.addProperty("id", id);
                final String op = click.toString();
                if (r != null) {
                    final forge.game.Game g = game();
                    r.recordAct(seatIndex, op, g == null ? null : forge.game.tbld.TbldReplay.check(g), input);
                }
                played = true;
                runLogged(() -> runOp(op));
                // The click may have ended in a question the player cancelled (which ability of a permanent with several): the
                // source is still untapped, so nothing is waiting on it and the browser must not keep it dimmed (Brett, 2026-12-20)
                final forge.game.Game g = game();
                final Card clicked = g == null ? null : g.findById(id);
                if (clicked != null && clicked.isInZone(ZoneType.Battlefield) && !clicked.isTapped()) {
                    played = false;
                }
            }
        } finally {
            reportTaps(List.of(id), !played);
        }
        return true;
    }

    /** Whether the permanent is one of this player's, untapped, with a mana ability that can be used now. Game thread. */
    private boolean isManaSource(final int id) {
        if (!(getController() instanceof PlayerControllerHuman pch) || pch.getGame() == null || !visibleCards.containsKey(id)) {
            return false;
        }
        final Card card = pch.getGame().findById(id);
        if (card == null || !card.isInZone(ZoneType.Battlefield) || card.getController() != pch.getPlayer()) {
            return false;
        }
        for (final SpellAbility sa : card.getManaAbilities()) {
            if (sa.getManaPart() != null && sa.canPlay()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Runs a browser action where it is safe (see {@link #engineTasks}). While this player has an input open, the game thread
     * is waiting for it and runs the action. Otherwise the game is running on, or asking somebody else: an action for an input
     * is dropped (Forge ignores a click with no input as well), any other runs here, as Forge's own client runs it.
     * Called on the seat's thread.
     */
    private void submit(final String op, final boolean forInput) {
        if (retired) {
            return;
        }
        final forge.game.tbld.TbldReplay r = replay;
        if (r != null && r.isReplaying()) {
            // The game is being rebuilt: a click means nothing yet, a setting waits
            if (!forInput) {
                pendingSettings.add(op);
            }
            return;
        }
        if (hasOpenInput()) {
            engineTasks.add(new EngineTask(op, forInput));
        } else if (!forInput) {
            if (r != null) {
                pendingSettings.add(op);
            } else {
                runLogged(() -> runOp(op));
            }
        }
    }

    /**
     * Waits, at most a second, until the open input's prompt has been shown, and shown again since {@code shownBefore} (the
     * count before the last click on it; -1 for the first click).
     */
    private void awaitPrompt(final long shownBefore) throws InterruptedException {
        final long until = System.currentTimeMillis() + 1000;
        while (System.currentTimeMillis() < until) {
            final Object top = openInput();
            if (top == null || top == promptShownFor && promptsShown > shownBefore) {
                return;
            }
            Thread.sleep(2);
        }
    }

    /** How many inputs this player has had in this game (game thread). */
    private long inputNumber;

    /** Takes the player's settings from the seat this one replaces (a game rebuilt after a crash). */
    public void copySettingsFrom(final BrowserSeat o) {
        autoPass = o.autoPass;
        autoPassCountsMana = o.autoPassCountsMana;
        holdPriority = o.holdPriority;
        holdSent = o.holdSent;
        autoStack = o.autoStack;
        autoPay = o.autoPay;
        stopsOwnTurn = o.stopsOwnTurn;
        stopsOpponentTurn = o.stopsOpponentTurn;
    }

    /** Sets the current game's record (null for none). Called before the game starts. */
    public void setReplay(final forge.game.tbld.TbldReplay r) {
        replay = r;
        inputNumber = 0;
        botTs = -1;
        botOn = false;
        botWant = null;
        yieldWant = null;
        stepsBegan = false;
        if (r != null && !r.isReplaying()) {
            // A new game (not one rebuilt from its record, whose recorded settings bring these back): Autopay and Hold priority
            // start off, as do TumbleBot and Yield all
            autoPay = false;
            if (holdSent) {
                holdPriority = false;
            }
            final Prefs p = applied;
            applied = new Prefs(p.autoPass(), p.countsMana(), holdSent ? false : p.hold(), p.holdSent(), p.autoStack(), false, p.own(), p.opponent());
        }
        if (r != null) {
            r.addPriorityHook(this::onPriorityStep);
        }
        sendToggles();
    }

    /**
     * The game thread is about to give someone priority: the settings that came while this player had no input open are
     * applied now and written down (or, while a game is rebuilt, the ones written down for this step).
     */
    private void onPriorityStep() {
        final forge.game.tbld.TbldReplay r = replay;
        if (r == null || retired) {
            return;
        }
        if (!stepsBegan) {
            stepsBegan = true;
            sendToggles();
        }
        applyBotLimit(); // first, so a request waiting for this step can't switch TumbleBot on again
        if (r.isReplaying()) {
            for (final String op : r.replaySettings(seatIndex)) {
                runLogged(() -> runOp(op));
            }
            resetHoldPriority();
            return;
        }
        // A settings message waiting here was written when it was sent, and newer settings may have been applied since (the
        // view opened before the browser sent its settings, which then came while the mulligan was asked): applying the old
        // copy turned auto-pass off and hold priority on (Brett, 2026-12-14). Every waiting settings message becomes the
        // player's settings as they are now, applied once.
        boolean prefsApplied = false;
        for (String op; (op = pendingSettings.poll()) != null; ) {
            if (isPrefsOp(op)) {
                if (prefsApplied) {
                    continue;
                }
                prefsApplied = true;
                op = prefsOp();
            }
            final String o = op;
            r.record("set", seatIndex, o, null);
            runLogged(() -> runOp(o));
        }
        resetHoldPriority();
    }

    /** As a turn begins: switches TumbleBot off and locks it once its turn cycle is over ({@link BotTurnLimit}). Game thread. */
    private void applyBotLimit() {
        final forge.game.Game g = game();
        if (botLimit == null || botLocked || g == null || !(getController() instanceof PlayerControllerHuman pch)) {
            return;
        }
        if (botLimit.turnOf(g.getPhaseHandler().getPlayerTurn(), pch.getPlayer())) {
            botLocked = true;
            botWant = null;
            setBot(pch, false);
            sendToggles();
        }
    }

    /** The turn and step of the last priority step, and whether it was this player's turn (game thread). */
    private int holdTurn = -1;
    private PhaseType holdPhase;
    private boolean holdStepMine;

    /**
     * Hold priority switches itself off when any player's turn begins and when one of this player's own steps or phases ends
     * (Brett, 2026-12-15). Done here, on the game thread before anyone gets priority, from the game's own turn and step, so it
     * holds the moment the step begins (the browser's own reset arrives later) and a rebuilt game does it at the same points.
     */
    private void resetHoldPriority() {
        final forge.game.Game g = game();
        if (g == null) {
            return;
        }
        final forge.game.phase.PhaseHandler ph = g.getPhaseHandler();
        final int turn = ph.getTurn();
        final PhaseType phase = ph.getPhase();
        final boolean changed = holdTurn >= 0 && (turn != holdTurn || phase != holdPhase);
        final boolean reset = changed && (turn != holdTurn || holdStepMine);
        holdTurn = turn;
        holdPhase = phase;
        holdStepMine = getController() instanceof PlayerControllerHuman pch && ph.isPlayerTurn(pch.getPlayer());
        if (reset && applied.hold() && applied.holdSent()) {
            holdPriority = false;
            final Prefs p = applied;
            applied = new Prefs(p.autoPass(), p.countsMana(), false, true, p.autoStack(), p.autoPay(), p.own(), p.opponent());
            final IGameController controller = getController();
            if (controller != null) {
                setPref(controller, FPref.YIELD_HOLD_PRIORITY, "false");
            }
            sendToggles();
        }
    }

    /** The rebuilt game is live: the browser gets the board and, if this player is being asked, the question. Game thread. */
    public void wentLive() {
        engineTasks.clear();
        dropTaps();
        sendState();
        if (openInput() != null) {
            reshowWanted = true;
        }
    }

    /** A browser action, as its message: a click or yield ({@code act}) or the player's settings ({@code prefs}). */
    private void runOp(final String op) {
        final JsonObject msg = com.google.gson.JsonParser.parseString(op).getAsJsonObject();
        if ("prefs".equals(msg.has("t") ? msg.get("t").getAsString() : "")) {
            applied = new Prefs(msg.get("autoPass").getAsBoolean(), msg.get("autoPassCountsMana").getAsBoolean(),
                    msg.get("holdPriority").getAsBoolean(), msg.has("holdSent") && msg.get("holdSent").getAsBoolean(),
                    msg.get("autoStack").getAsBoolean(), msg.has("autoPay") && msg.get("autoPay").getAsBoolean(),
                    msg.has("own") ? phases(msg.get("own")) : null, msg.has("own") ? phases(msg.get("opponent")) : null);
            final forge.game.tbld.TbldReplay r = replay;
            if (r != null && r.isReplaying()) {
                // A rebuilt game: what was in force is also what the player wants (a new seat starts from the defaults)
                final Prefs p = applied;
                autoPass = p.autoPass();
                autoPassCountsMana = p.countsMana();
                holdPriority = p.hold();
                holdSent = p.holdSent();
                autoStack = p.autoStack();
                autoPay = p.autoPay();
                stopsOwnTurn = p.own();
                stopsOpponentTurn = p.opponent();
            }
            applyPrefsNow();
        } else {
            act(msg);
        }
    }

    /**
     * The settings last applied to the controller, on the game thread (the fields above are the browser's latest, which
     * reach the controller later, as a message: see {@link #prefsOp}).
     */
    private record Prefs(boolean autoPass, boolean countsMana, boolean hold, boolean holdSent, boolean autoStack, boolean autoPay, Set<PhaseType> own, Set<PhaseType> opponent) { }
    private volatile Prefs applied = new Prefs(false, false, true, false, true, false, null, null);

    private static boolean isPrefsOp(final String op) {
        try {
            final JsonObject msg = com.google.gson.JsonParser.parseString(op).getAsJsonObject();
            return msg.has("t") && "prefs".equals(msg.get("t").getAsString());
        } catch (final RuntimeException e) {
            return false;
        }
    }

    /** The player's settings as they are now, as a message for {@link #runOp}. */
    private String prefsOp() {
        final JsonObject o = new JsonObject();
        o.addProperty("t", "prefs");
        o.addProperty("autoPass", autoPass);
        o.addProperty("autoPassCountsMana", autoPassCountsMana);
        o.addProperty("holdPriority", holdPriority);
        o.addProperty("holdSent", holdSent);
        o.addProperty("autoStack", autoStack);
        o.addProperty("autoPay", autoPay);
        final Set<PhaseType> own = stopsOwnTurn;
        final Set<PhaseType> opponent = stopsOpponentTurn;
        if (own != null && opponent != null) {
            final JsonArray a = new JsonArray();
            own.forEach(p -> a.add(p.name()));
            final JsonArray b = new JsonArray();
            opponent.forEach(p -> b.add(p.name()));
            o.add("own", a);
            o.add("opponent", b);
        }
        return o.toString();
    }

    /** The auto-pass mode of the two auto-pass flags: "off", "manaOnly" or "noActions". */
    private static String autoPassMode(final boolean on, final boolean countsMana) {
        return !on ? "off" : countsMana ? "noActions" : "manaOnly";
    }

    private static JsonArray phaseNames(final Set<PhaseType> phases) {
        final JsonArray a = new JsonArray();
        if (phases != null) {
            for (final PhaseType p : STOP_PHASES) {
                if (phases.contains(p)) {
                    a.add(p.name());
                }
            }
        }
        return a;
    }

    /**
     * The toggles as the server holds them (see {@link #yieldWant}): each one's value (wanted, which is in force unless
     * {@code pending} names it), the toggles still being switched, and {@code seq}, newer reports having higher numbers.
     */
    JsonObject togglesJson() {
        final JsonObject o = new JsonObject();
        o.addProperty("seq", togglesSeq.incrementAndGet());
        final Prefs in = applied;
        final JsonArray pending = new JsonArray();
        // The settings: before the first step nothing uses them, and the game takes them at that step
        final forge.game.Game g = retired ? null : game();
        final boolean beforePlay = !stepsBegan || g != null && g.getAge() != GameStage.Play; // the coin toss and mulligans
        final JsonArray settingsPending = beforePlay ? new JsonArray() : pending;
        final String mode = autoPassMode(autoPass, autoPassCountsMana);
        o.addProperty("autoPass", mode);
        if (!mode.equals(autoPassMode(in.autoPass(), in.countsMana()))) {
            settingsPending.add("autoPass");
        }
        o.addProperty("holdPriority", holdPriority);
        if (holdPriority != in.hold()) {
            settingsPending.add("holdPriority");
        }
        o.addProperty("autoStack", autoStack);
        if (autoStack != in.autoStack()) {
            settingsPending.add("autoStack");
        }
        o.addProperty("autoPay", autoPay);
        if (autoPay != in.autoPay()) {
            settingsPending.add("autoPay");
        }
        final Set<PhaseType> own = stopsOwnTurn;
        final Set<PhaseType> opponent = stopsOpponentTurn;
        if (own != null && opponent != null) {
            final JsonObject stops = new JsonObject();
            stops.add("own", phaseNames(own));
            stops.add("opponent", phaseNames(opponent));
            o.add("stops", stops);
            if (!own.equals(in.own()) || !opponent.equals(in.opponent())) {
                settingsPending.add("stops");
            }
        }
        final IGameController controller = retired ? null : getController();
        final boolean yielding = controller != null && controller.getYieldController().autoPassUntilEndOfTurn();
        final Boolean yw = yieldWant;
        o.addProperty("yieldAll", yw != null ? yw : yielding);
        if (yw != null && yw != yielding) {
            pending.add("yieldAll");
        }
        final Boolean bw = botWant;
        final boolean bot = botOn;
        o.addProperty("bot", bw != null ? bw : bot);
        if (bw != null && bw != bot) {
            pending.add("bot");
        }
        o.addProperty("botLocked", botLocked);
        o.add("pending", pending);
        return o;
    }

    /** Reports the toggles to the browser now (any thread). */
    private void sendToggles() {
        if (retired) {
            return;
        }
        try {
            final JsonObject m = new JsonObject();
            m.addProperty("t", "toggles");
            m.add("toggles", togglesJson());
            write(m.toString());
        } catch (final RuntimeException e) {
            e.printStackTrace();
        }
    }

    /** The game this seat plays in, or null. */
    private forge.game.Game game() {
        return getController() instanceof PlayerControllerHuman pch ? pch.getGame() : null;
    }

    /**
     * Runs code that may use Forge's randomness without touching the game's: a rebuilt game must draw the same random
     * numbers in the same order, and a snapshot or a prompt shown again is made a different number of times.
     */
    private static void withOwnRandom(final Runnable code) {
        final java.util.Random saved = forge.util.MyRandom.getRandom();
        forge.util.MyRandom.setRandom(new java.util.Random(0));
        try {
            code.run();
        } finally {
            forge.util.MyRandom.setRandom(saved);
        }
    }

    /** This player's open input, or null. */
    private forge.gamemodes.match.input.Input openInput() {
        try {
            return getController() instanceof PlayerControllerHuman pch ? pch.getInputQueue().getInput() : null;
        } catch (final RuntimeException e) {
            return null;
        }
    }

    /** Shows the open input's prompt again, on the game thread (which is waiting for it, so nothing else changes the game). */
    private void reshowInput() {
        final forge.gamemodes.match.input.Input input = openInput();
        if (input == null) {
            return;
        }
        sendState();
        withOwnRandom(() -> runLogged(input::showMessageInitial));
    }

    private boolean hasOpenInput() {
        try {
            return getController() instanceof PlayerControllerHuman pch && pch.getInputQueue().getInput() != null;
        } catch (final RuntimeException e) {
            return false;
        }
    }

    private static void runLogged(final Runnable task) {
        try {
            task.run();
        } catch (final RuntimeException e) {
            e.printStackTrace();
        }
    }

    /**
     * Forge's {@code awaitInput}, on the game thread: until the input is done, runs this player's actions as they arrive. Its
     * first snapshot is taken here, so what the player sees when asked (castable cards, cost chips) comes from the game thread.
     * Actions still queued when the input ends were meant for it and are dropped; settings and yields still apply.
     */
    private void runEngineTasksUntil(final java.util.concurrent.CountDownLatch done) throws InterruptedException {
        noteDeciding();
        // Which of this player's inputs this is: a rebuilt game gives each input the clicks made for it
        final long input = ++inputNumber;
        if (!retired) {
            sendState();
        }
        reshowWanted = false; // Forge is showing this new input now
        // The input on top can change while this one waits (paying for a spell opens another), so the wait is timed from
        // the last change; Forge shows a new top input on the Swing thread, which takes a moment
        final forge.game.tbld.TbldReplay r = replay;
        if (r != null && r.isReplaying()) {
            // A rebuilt game: the player's clicks for this input, as they made them
            long shownBefore = -1;
            while (done.getCount() > 0 && !retired && r.isReplaying()) {
                // The player clicked once they saw the prompt: Forge shows it on the Swing thread, and showing it can prepare
                // the input (the payment input's Auto plan), so each click waits for its prompt, as the player did
                awaitPrompt(shownBefore);
                shownBefore = promptsShown;
                final forge.game.Game g = game();
                final String op = r.replayAct(seatIndex, g == null ? null : forge.game.tbld.TbldReplay.check(g), input);
                if (op == null) {
                    break;
                }
                runLogged(() -> runOp(op));
            }
        }
        Object watched = openInput();
        long began = System.currentTimeMillis();
        int reshows = 0;
        try {
            while (done.getCount() > 0 && !retired) {
                // A waiting mana tap is looked at again very soon: the prompt it waits for is on its way
                final EngineTask task = engineTasks.poll(tapQueue.isEmpty() ? 50 : 5, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (task != null && NUDGE.equals(task.op())) {
                    // only a wake-up
                } else if (task != null) {
                    if (r != null) {
                        final forge.game.Game g = game();
                        r.recordAct(seatIndex, task.op(), g == null ? null : forge.game.tbld.TbldReplay.check(g), input);
                    }
                    runLogged(() -> runOp(task.op()));
                }
                runWaitingSettings(r, input);
                if (done.getCount() > 0 && runQueuedTap(r, input)) {
                    continue;
                }
                // The prompt for this input never reached the browser (or a browser has just connected): show it again
                final Object top = openInput();
                if (top != watched) {
                    watched = top;
                    began = System.currentTimeMillis();
                    reshows = 0;
                }
                if (r != null && r.isReplaying()) {
                    // A rebuilt game whose input doesn't end with the clicks recorded for it: the player takes over here
                    if (System.currentTimeMillis() - began > 2000) {
                        r.goLive("seat " + seatIndex + "'s input " + input + " is still open after its recorded clicks");
                    }
                    continue;
                }
                final boolean missing = top != null && top != promptShownFor && reshows < 3
                        && System.currentTimeMillis() - began > promptRetryMillis * (reshows + 1);
                if ((missing || reshowWanted) && done.getCount() > 0 && !retired) {
                    if (missing) {
                        reshows++;
                        System.out.println("[tbld] seat " + seatIndex + ": prompt for " + top.getClass().getSimpleName()
                                + " never reached the browser; showing it again");
                    }
                    reshowWanted = false;
                    reshowInput();
                }
            }
        } finally {
            for (EngineTask task; (task = engineTasks.poll()) != null; ) {
                if (!task.forInput()) {
                    if (r != null) {
                        pendingSettings.add(task.op());
                    } else {
                        final EngineTask t = task;
                        runLogged(() -> runOp(t.op()));
                    }
                }
            }
        }
        // A retired seat answers nothing: the game ends and releases the input
        done.await();
    }

    /**
     * Carries out the settings and toggle requests that came while this player had no input open (see {@link #submit}) and
     * are still waiting, now that one is open: a request that arrived between two prompts, or just as this one opened, was
     * left for the next priority step and showed as switching while the player already had priority (Brett, 2026-12-31).
     * Run on every turn of the input's loop, so whatever is waiting while the player is being asked is carried out. Game thread.
     */
    private void runWaitingSettings(final forge.game.tbld.TbldReplay r, final long input) {
        if (r != null && r.isReplaying()) {
            return;
        }
        boolean prefsApplied = false;
        for (String op; (op = pendingSettings.poll()) != null; ) {
            if (isPrefsOp(op)) {
                if (prefsApplied) {
                    continue; // the newest settings are applied once, as at a priority step
                }
                prefsApplied = true;
                op = prefsOp();
            }
            final String o = op;
            if (r != null) {
                final forge.game.Game g = game();
                r.recordAct(seatIndex, o, g == null ? null : forge.game.tbld.TbldReplay.check(g), input);
            }
            runLogged(() -> runOp(o));
        }
    }

    /**
     * Applies this seat's preferences to its controller, on the seat's own thread: turning auto-pass
     * on can pass the priority the player holds right now. Before the match starts there is no
     * controller yet; the preferences are applied when the engine opens the player's view.
     */
    private void applyPrefsLater() {
        if (retired) {
            return;
        }
        actions.execute(() -> submit(prefsOp(), false));
    }

    /** Applies this seat's preferences to its controller (see {@link #applyPrefsLater}). */
    private void applyPrefsNow() {
        {
            final IGameController controller = retired ? null : getController();
            if (controller != null) {
                final Prefs p = applied;
                setPref(controller, FPref.YIELD_HOLD_PRIORITY, String.valueOf(p.hold()));
                setPref(controller, FPref.YIELD_AUTO_STACK_ABILITIES, String.valueOf(p.autoStack()));
                setPref(controller, FPref.YIELD_AUTOPAY_FROM_POOL, String.valueOf(p.autoPay()));
                // The X of a spell is paid for as the mana goes in, not chosen first (Brett, 2026-11-28)
                setPref(controller, FPref.YIELD_X_WHILE_PAYING, "true");
                // A prompt is just its instruction; what the spell or ability says is shown apart from it (Brett, 2026-11-28)
                setPref(controller, FPref.YIELD_SEPARATE_ABILITY_TEXT, "true");
                // Convoke and improvise are paid in the payment prompt, beside the lands and Auto (Brett, 2026-12-13)
                setPref(controller, FPref.YIELD_TAP_TO_PAY_WHILE_PAYING, "true");
                // "Yield all" passes everything until the end of the turn: an opponent's spell or attack does not
                // end it (Forge's defaults do); the player switches it off to respond
                setPref(controller, FPref.YIELD_INTERRUPT_ON_OPPONENT_SPELL, "false");
                setPref(controller, FPref.YIELD_INTERRUPT_ON_ATTACKERS, "false");
                // Forge's "auto-pass if no actions": pass priority when nothing can be played or activated.
                // Forge ignores mana abilities there; the TBLD pref counts them, and is set first so the
                // sitting prompt is judged with both.
                setPref(controller, FPref.YIELD_AUTO_PASS_COUNTS_MANA_ABILITIES, String.valueOf(p.countsMana()));
                setPref(controller, FPref.YIELD_AUTO_PASS_NO_ACTIONS, String.valueOf(p.autoPass()));
                applyStops(controller);
            }
        }
        sendToggles();
    }

    /**
     * Sets one of the controller's preferences, only if it changes: a change can make Forge rescan
     * the player's possible actions from this thread while the game runs, so unchanged values are
     * not sent again each time the browser sends its settings.
     */
    private static void setPref(final IGameController controller, final FPref pref, final String value) {
        if (!value.equals(controller.getYieldController().getStringPref(pref))) {
            controller.applyYieldUpdate(new YieldUpdate.SetYieldPref(pref, value));
        }
    }

    /**
     * Tells the controller which phases to pass in, on every player's turn. Forge passes priority in
     * a skipped phase only while the stack is empty, so the player can still respond to spells.
     */
    private void applyStops(final IGameController controller) {
        final Set<PhaseType> own = applied.own();
        final Set<PhaseType> opponent = applied.opponent();
        if (own == null || opponent == null) {
            return;
        }
        final GameView gv = gui.getGameView();
        final PlayerView me = player;
        if (gv == null || me == null || gv.getPlayers() == null || gv.getPlayers().isEmpty()) {
            stopsPending = true;
            return;
        }
        stopsPending = false;
        for (final PlayerView turnPlayer : gv.getPlayers()) {
            final Set<PhaseType> stops = turnPlayer.getId() == me.getId() ? own : opponent;
            for (final PhaseType phase : STOP_PHASES) {
                controller.applyYieldUpdate(new YieldUpdate.SkipPhase(turnPlayer, phase, !stops.contains(phase)));
            }
        }
    }

    /** Always yield covers every card of the source's name with the same ability, controlled by the same player. */
    private static String nameKey(final StackItemView si) {
        return PlayerControllerHuman.yieldNameKey(si.getSourceCard() == null ? "" : si.getSourceCard().getName(), si.getActivatingPlayer(), si.getKey());
    }

    /** The phases named in a JSON array. Unknown names are ignored. */
    private static Set<PhaseType> phases(final JsonElement names) {
        final Set<PhaseType> result = EnumSet.noneOf(PhaseType.class);
        if (names != null && names.isJsonArray()) {
            for (final JsonElement e : names.getAsJsonArray()) {
                try {
                    result.add(PhaseType.valueOf(e.getAsString()));
                } catch (final IllegalArgumentException | UnsupportedOperationException | IllegalStateException ex) {
                    // not a phase
                }
            }
        }
        return result;
    }

    private void act(final JsonObject msg) {
        final String m = msg.get("m").getAsString();
        try {
            actNow(msg, m);
        } finally {
            // A toggle request has been carried out (or could not be: the toggle then shows what is in force)
            final long q = msg.has("q") ? msg.get("q").getAsLong() : -1;
            if (q > 0 && "bot".equals(m) && q == botWantQ) {
                botWant = null;
                sendToggles();
            } else if (q > 0 && "yieldAll".equals(m) && q == yieldWantQ) {
                yieldWant = null;
                sendToggles();
            }
        }
    }

    private void actNow(final JsonObject msg, final String m) {
        final IGameController controller = retired ? null : getController();
        if (controller == null) {
            return;
        }
        final int id = msg.has("id") ? msg.get("id").getAsInt() : -1;
        if (controller instanceof PlayerControllerHuman pch) {
            pch.presetManaChoice(-1, (byte) 0);
        }
        switch (m) {
            case "ok" -> controller.selectButtonOk();
            case "cancel" -> controller.selectButtonCancel();
            case "reset", "resetAttack" -> {
                if (controller instanceof PlayerControllerHuman pch
                        && pch.getInputQueue().getInput() instanceof forge.gamemodes.match.input.InputBase input) {
                    input.reset();
                }
            }
            case "card" -> {
                final CardView cv = visibleCards.get(id);
                if (cv != null) {
                    controller.selectCard(cv, null, LEFT_CLICK);
                }
            }
            case "player" -> {
                final PlayerView pv = visiblePlayers.get(id);
                if (pv != null) {
                    controller.selectPlayer(pv, LEFT_CLICK);
                }
            }
            case "stack" -> {
                final StackItemView si = visibleStack.get(id);
                if (si != null) {
                    controller.selectStackItem(si);
                }
            }
            case "mana" -> controller.useMana((byte) id);
            case "manaPick" -> {
                // A colour symbol on a permanent: that mana ability, its colour chosen by the click
                if (controller instanceof PlayerControllerHuman pch && visibleCards.containsKey(id) && msg.has("c")) {
                    pch.presetManaChoice(id, MagicColor.fromName(msg.get("c").getAsString()));
                    useOption(pch, id, msg);
                }
            }
            case "castPick" -> {
                // A button on a card: a way to cast it, its land face, an ability (cycling, the "Ability" button)
                if (controller instanceof PlayerControllerHuman pch && visibleCards.containsKey(id)) {
                    useOption(pch, id, msg);
                }
            }
            case "abilityPick" -> {
                // The faded "Ability" button: which of the permanent's abilities
                if (controller instanceof PlayerControllerHuman pch && visibleCards.containsKey(id)) {
                    pickAbility(pch, id);
                }
            }
            case "yieldAll" -> {
                // "Yield all": pass priority for the rest of the turn (End Turn turns it on too); id 0 stops yielding.
                // Turning it on while the player holds priority passes it now.
                if (id == 1) {
                    controller.applyYieldUpdate(new YieldUpdate.SetAutoPassUntilEndOfTurn(player, true));
                } else if (controller.getYieldController().autoPassUntilEndOfTurn() && controller instanceof PlayerControllerHuman pch) {
                    pch.autoPassCancel();
                }
            }
            case "alwaysYield" -> {
                // "Always yield" (as on MTGO): pass priority whenever this source's triggered ability is on top of
                // the stack, until switched off. Forge's per-card auto-yield; switching it on while the player holds
                // priority over that ability passes now.
                final String key = msg.has("key") ? msg.get("key").getAsString() : "";
                final boolean on = !msg.has("on") || msg.get("on").getAsBoolean();
                if (on) {
                    // Only for an ability (triggered or activated) the player can see on the stack
                    for (final StackItemView si : visibleStack.values()) {
                        if (si.isAbility() && key.equals(nameKey(si))) {
                            alwaysYields.put(key, new String[] {
                                    si.getSourceCard() == null ? "" : si.getSourceCard().getName(), si.getText() });
                            controller.applyYieldUpdate(new YieldUpdate.CardAutoYield(key, true));
                            break;
                        }
                    }
                } else if (alwaysYields.remove(key) != null) {
                    controller.applyYieldUpdate(new YieldUpdate.CardAutoYield(key, false));
                }
            }
            case "undo" -> controller.undoLastAction();
            case "concede" -> controller.concede();
            case "bot" -> setBot(controller, id == 1);
            default -> { }
        }
    }

    /**
     * Switches TumbleBot on or off for this player (see {@link #botTs}). Game thread: the setting comes as an action within an
     * open input, or waits for the next priority step. A priority prompt open now ends without a pass, so the game asks again
     * and TumbleBot answers; a declaration of attackers or blockers open now is taken back and TumbleBot declares instead; any
     * other prompt open now is still the player's to answer.
     */
    private void setBot(final IGameController controller, final boolean on) {
        if (!(controller instanceof PlayerControllerHuman pch) || pch.getGame() == null || on == (botTs >= 0)) {
            return;
        }
        final forge.game.Game g = pch.getGame();
        final forge.game.player.Player p = pch.getPlayer();
        if (on) {
            if (g.isGameOver() || botLocked) {
                return;
            }
            if (botLimit != null) {
                botLimit.switchedOn();
            }
            final forge.game.player.PlayerController[] ai = new forge.game.player.PlayerController[1];
            // The AI's profile is TumbleBot's (the one an AI opponent gets); making it draws no random number of the game's
            withOwnRandom(() -> ai[0] = ((forge.ai.LobbyPlayerAi) forge.player.GamePlayerUtil.createAiPlayer(p.getName(), 0, 0))
                    .createMindSlaveController(p, p));
            botTs = g.getNextTimestamp();
            p.addController(botTs, p, ai[0], false);
            forge.ai.MyrComboAi.startFresh(p); // (Brett, 2026-12-30) a blank slate each time TumbleBot is switched on
            botOn = true;
            final Object open = openInput();
            if (open instanceof forge.gamemodes.match.input.InputPassPriority ipp) {
                ipp.restartPrompt();
            } else if (open instanceof forge.gamemodes.match.input.InputAttack ia) {
                // Brett, 2026-12-28: declaring attackers or blockers, TumbleBot takes back what is declared and declares itself
                ia.handOver();
            } else if (open instanceof forge.gamemodes.match.input.InputBlock ib) {
                ib.handOver();
            }
        } else {
            p.removeController(botTs, false);
            botTs = -1;
            botOn = false;
        }
        sendState();
    }

    private static final ITriggerEvent LEFT_CLICK = new ITriggerEvent() {
        @Override public int getButton() { return 1; }
        @Override public int getX() { return 0; }
        @Override public int getY() { return 0; }
    };

    // ------------------------------------------------------------------ encoding

    /** Forge names an object in its texts with its id: "Mountain (45)", "Lightning Bolt [45]", "Face-down card (H7)". */
    private static final Pattern OBJECT_ID = Pattern.compile("(?<=\\S) [(\\[]H?\\d+[)\\]]");

    /** Fields that name an object by its exact text, or that are the game log, where the ids stay. */
    private static final Set<String> KEEPS_IDS = Set.of("log", "key", "yieldKey");

    /** The text without object ids: players don't see them (Brett, 2026-11-28); only the game log keeps them. */
    public static String withoutIds(final String text) {
        return text == null ? null : OBJECT_ID.matcher(text).replaceAll("");
    }

    /** The message, changed in place, with the ids left out of every text in it except the game log's. */
    public static JsonElement withoutIds(final JsonElement e) {
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            final String text = e.getAsString();
            final String shown = withoutIds(text);
            return shown.equals(text) ? e : new JsonPrimitive(shown);
        }
        if (e.isJsonArray()) {
            final JsonArray arr = e.getAsJsonArray();
            for (int i = 0; i < arr.size(); i++) {
                arr.set(i, withoutIds(arr.get(i)));
            }
        } else if (e.isJsonObject()) {
            final JsonObject obj = e.getAsJsonObject();
            for (final String key : new ArrayList<>(obj.keySet())) {
                if (!KEEPS_IDS.contains(key)) {
                    obj.add(key, withoutIds(obj.get(key)));
                }
            }
        }
        return e;
    }

    private JsonElement encode(final Object o) {
        if (o == null) {
            return JsonNull.INSTANCE;
        }
        if (o instanceof String s) {
            return new JsonPrimitive(s);
        }
        if (o instanceof Number n) {
            return new JsonPrimitive(n);
        }
        if (o instanceof Boolean b) {
            return new JsonPrimitive(b);
        }
        if (o instanceof Enum<?> e) {
            return new JsonPrimitive(e.name());
        }
        if (o instanceof CardView cv) {
            return cardRef(cv);
        }
        if (o instanceof PlayerView pv) {
            final JsonObject j = new JsonObject();
            j.addProperty("player", pv.getId());
            j.addProperty("name", pv.getName());
            return j;
        }
        if (o instanceof SpellAbilityView sa) {
            final JsonObject j = new JsonObject();
            j.addProperty("sa", sa.getId());
            j.addProperty("text", sa.getDescription());
            if (getController() instanceof PlayerControllerHuman pch && pch.isBlockedOption(sa)) {
                j.addProperty("blocked", true); // a rule or effect forbids it: drawn striped
            }
            if (getController() instanceof PlayerControllerHuman pch && pch.isShortOption(sa)) {
                j.addProperty("short", true); // a non-mana cost can't be paid: dashed border
            }
            if (getController() instanceof PlayerControllerHuman pch && pch.isUntimelyOption(sa)) {
                j.addProperty("faded", true); // not at this time, or already used: faded
            }
            // What it is, as the buttons on cards name it (the ability list highlights the one the "Ability" button uses)
            if (getController() instanceof PlayerControllerHuman pch) {
                final SpellAbility ability = pch.getSpellForView(sa);
                if (ability != null) {
                    j.addProperty("key", CardOptions.key(ability));
                }
            }
            return j;
        }
        if (o instanceof StackItemView si) {
            final JsonObject j = new JsonObject();
            j.addProperty("stack", si.getId());
            j.addProperty("text", si.getText());
            return j;
        }
        if (o instanceof GameEntityView ge) {
            final JsonObject j = new JsonObject();
            j.addProperty("entity", ge.getId());
            j.addProperty("name", ge.getName());
            return j;
        }
        if (o instanceof Selection sel) {
            final JsonObject j = new JsonObject();
            j.add("cards", ids(sel.cards()));
            j.addProperty("min", sel.min());
            j.addProperty("max", sel.max());
            j.add("targets", encode(sel.targets()));
            j.add("chosen", encode(sel.chosen()));
            j.add("actionable", ids(sel.actionable()));
            j.add("manaSources", ids(sel.manaSources()));
            // Mana abilities may be activated exactly while this player has priority or is paying a cost
            final Object input = getController() instanceof PlayerControllerHuman pch ? pch.getInputQueue().getInput() : null;
            j.addProperty("manaOk", input instanceof forge.gamemodes.match.input.InputPassPriority
                    || input instanceof forge.gamemodes.match.input.InputPayMana);
            // Carried by the selection itself: a prompt that is ending is still the open input while it sends its last one
            j.addProperty("paying", sel.spotlight() == Selection.Spotlight.MANA);
            // Choosing cards to tap, sacrifice, discard... as part of a cost: paying too, though not with mana
            j.addProperty("payingCards", sel.spotlight() == Selection.Spotlight.CARDS);
            // The creatures are the ones to declare as attackers or blockers, not ones with an ability to activate with priority
            j.addProperty("declaring", sel.spotlight() == Selection.Spotlight.COMBAT);
            return j;
        }
        if (o instanceof PaperCard pc) {
            return new JsonPrimitive(pc.getName());
        }
        if (o instanceof DelayedReveal dr) {
            final JsonObject j = new JsonObject();
            j.add("reveal", encode(dr.getCards()));
            j.addProperty("message", dr.getMessagePrefix());
            return j;
        }
        if (o instanceof Map<?, ?> map) {
            final JsonArray arr = new JsonArray();
            for (final Map.Entry<?, ?> e : map.entrySet()) {
                final JsonArray pair = new JsonArray();
                pair.add(encode(e.getKey()));
                pair.add(encode(e.getValue()));
                arr.add(pair);
            }
            return arr;
        }
        if (o instanceof Iterable<?> it) {
            final JsonArray arr = new JsonArray();
            for (final Object x : it) {
                arr.add(encode(x));
            }
            return arr;
        }
        if (o instanceof byte[]) {
            return JsonNull.INSTANCE;
        }
        return new JsonPrimitive(o.toString());
    }

    private static JsonArray ids(final List<? extends CardView> cards) {
        final JsonArray arr = new JsonArray();
        if (cards != null) {
            for (final CardView cv : cards) {
                arr.add(cv.getId());
            }
        }
        return arr;
    }

    /**
     * Whether the viewer sees the source of a stack item. An ability's source was public when the ability went on the stack
     * (a permanent, or a card revealed by activating or triggering from a hand), even if it has since gone to a hidden zone
     * (Rosy Oldwood's end-step trigger, with Rosy back in her owner's hand). Only a face-down card stays hidden.
     */
    static boolean stackSourceVisible(final CardView source, final PlayerView viewer) {
        return viewer == null || !source.isFaceDown() || source.canBeShownTo(viewer);
    }

    /** The source of a stack item: its face for every player who may see it, which learns nothing about a hidden zone. */
    private JsonObject stackSourceRef(final CardView cv) {
        if (!stackSourceVisible(cv, player) || shows(cv) || watched != null && cv.isFaceDown()) {
            return cardRef(cv);
        }
        final JsonObject j = new JsonObject();
        j.addProperty("card", cv.getId());
        addFace(j, cv);
        addCopyPicture(j, cv);
        return j;
    }

    /** The cards part-way onto the battlefield (an "as this enters" choice is pending), which both players see in play meanwhile. */
    private List<Card> enteringCards() {
        if (getController() instanceof PlayerControllerHuman pch && pch.getGame() != null) {
            return pch.getGame().getReplacementHandler().getCardsEntering();
        }
        return List.of();
    }

    private boolean isEntering(final int id) {
        for (final Card c : enteringCards()) {
            if (c.getId() == id) {
                return true;
            }
        }
        return false;
    }

    /**
     * The game whose cards are drawn: this seat's controller's, or, for a spectator with no person's seat to read through
     * (TumbleBot against itself), the game of the view it reads. Only for reading what everyone sees.
     */
    private forge.game.Game shownGame() {
        if (getController() instanceof PlayerControllerHuman pch) {
            return pch.getGame();
        }
        final GameView view = watched != null && watched.get() == null ? gui.getGameView() : null;
        return view == null ? null : view.getGame();
    }

    /**
     * A token shows the art assigned to the card that made it (Food: each card has its own Food picture); a clone or a token
     * copy shows the picture of the card it copies (Brett, 2026-12-12). Used for every card sent, in popups as on the board.
     */
    private void addCopyPicture(final JsonObject j, final CardView cv) {
        final forge.game.Game game = !cv.isToken() && !cv.isCloned() || cv.isFaceDown() ? null : shownGame();
        if (game == null) {
            return;
        }
        final Card card = game.findById(cv.getId());
        if (card == null) {
            return;
        }
        String img = copiedName(card) == null ? null : copiedImageUrl(card);
        if (img == null && cv.isToken()) {
            img = makerTokenUrl(card);
        }
        if (img != null) {
            j.addProperty("img", img);
        }
    }

    /** Brett's picture of this token for the card that made it, or null. */
    private static String makerTokenUrl(final Card token) {
        final SpellAbility spawned = token.getTokenSpawningAbility();
        final Card maker = spawned == null ? null : spawned.getHostCard();
        final CardStateView ts = token.getView().getCurrentState();
        return maker == null || ts == null ? null
                : TbldPictures.tokenUrlFor(ts.getName(), ts.isCreature() ? ts.getPower() + "/" + ts.getToughness() : null, colors(ts),
                        maker.getName());
    }

    /** A card named in a call or a stack item: its id, and its face if this player may see it. */
    private JsonObject cardRef(final CardView cv) {
        final JsonObject j = new JsonObject();
        j.addProperty("card", cv.getId());
        if (shows(cv) || isEntering(cv.getId())) {
            noteShown(cv);
            final CardStateView s = cv.getCurrentState();
            j.addProperty("name", s == null ? "?" : shownName(s.getName()));
            addFace(j, cv);
            addCopyPicture(j, cv);
        } else {
            j.addProperty("name", "(hidden card)");
            j.addProperty("hidden", true);
        }
        return j;
    }

    /**
     * A card's name as players see it. Forge names an effect after the card that made it, card id
     * included ("Searing Touch (76)'s Effect"); the id is left out.
     */
    static String shownName(final String name) {
        return name == null ? null : name.replaceAll(" \\(\\d+\\)(?='s )", "");
    }

    /** What is printed on the card: name, cost, type, text, power and toughness, colors and a picture. */
    private static void addFace(final JsonObject j, final CardView cv) {
        addFace(j, cv, cv.getCurrentState(), false);
        addBothFaces(j, cv);
    }

    /**
     * A double-faced card that its viewer may see shows both faces when hovered, front first, as the site's search does.
     * Only called for cards shown to the viewer, and never for a face-down card, so no hidden face is given away.
     */
    private static void addBothFaces(final JsonObject j, final CardView cv) {
        final CardStateView cur = cv.getCurrentState();
        final CardStateView alt = cv.getAlternateState();
        if (cur == null || alt == null || cv.isFaceDown() || cv.isToken() || !cv.isDoubleFacedCard()) {
            return;
        }
        final boolean transformed = cur.getState() == CardStateName.Backside;
        final String front = imageUrl(cv, transformed ? alt : cur);
        final String back = imageUrl(cv, transformed ? cur : alt);
        if (front != null && back != null) {
            final JsonArray faces = new JsonArray();
            faces.add(front);
            faces.add(back);
            j.add("faces", faces);
        }
    }

    /** {@code real}: the face of a face-down card that its player may look at, which does have a picture. */
    private static void addFace(final JsonObject j, final CardView cv, final CardStateView s, final boolean real) {
        if (s == null) {
            return;
        }
        j.addProperty("name", shownName(s.getName()));
        j.addProperty("cost", s.getManaCost() == null ? "" : s.getManaCost().toString());
        String type = s.getType() == null ? "" : s.getType().toString();
        if (cv.isEmblem() && type.isBlank()) {
            type = TbldEmblems.typeLine(s.getName());
        }
        j.addProperty("type", type);
        // Effects and emblems made during the game have no printed text; their abilities describe them
        final String oracle = s.getOracleText();
        j.addProperty("text", oracle == null || oracle.isBlank() ? s.getAbilityText() : oracle);
        if (s.isCreature()) {
            j.addProperty("power", s.getPower());
            j.addProperty("toughness", s.getToughness());
        }
        j.addProperty("colors", colors(s));
        j.addProperty("set", s.getSetCode() == null ? "" : s.getSetCode());
        j.addProperty("token", cv.isToken());
        // An effect (such as "can't gain life this turn") is shown with the art of the card that made it
        final boolean effect = cv.getGamePieceType() == GamePieceType.EFFECT && !cv.isEmblem();
        if (effect) {
            j.addProperty("effect", true);
        }
        String img = effect ? sourceImageUrl(s.getImageKey()) : imageUrl(cv, s, real);
        if (effect && img == null) {
            // The game's own effects (The Monarch, City's Blessing) have TBLD pictures named after them
            img = TbldPictures.urlFor(s.getName().replace("'", ""), 0);
        }
        // Brett cropped marker picture for the effect (TBLD The Monarch Marker_Alex Stone.png): fills the marker, with its artist credit
        final String[] marker = effect ? ExileMarks.markerFile(s.getName().replace("'", "")) : null;
        if (marker != null) {
            img = TbldPictures.URL_PREFIX + java.net.URLEncoder.encode(marker[0], java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
            j.addProperty("plain", true);
            if (!marker[1].isEmpty()) {
                j.addProperty("artist", marker[1]);
            }
        }
        if (img != null) {
            j.addProperty("img", img);
        }
    }

    /**
     * The keywords the card has now that its text doesn't print: given by an effect (Lord of the Accursed gives Zombies
     * menace). The client lists them with the card's other statuses and shows them as chips.
     */
    public static JsonArray grantedKeywords(final CardView cv) {
        final JsonArray granted = new JsonArray();
        final CardStateView s = cv.getCurrentState();
        if (s == null || s.getKeywords() == null) {
            return granted;
        }
        final String printed = plainText(s.getOracleText());
        final Set<String> seen = new HashSet<>();
        for (final KeywordView k : s.getKeywords()) {
            final String title = k.title();
            if (title == null || title.isBlank()) {
                continue;
            }
            // Printed with its cost written differently ("Foretell U" in the text, "Foretell {U}" as the keyword) still counts
            // as printed, and so does a keyword whose name is in the text with another cost
            final String name = k.keyword() == null ? "" : plainText(k.keyword().toString());
            final boolean isPrinted = printed.contains(plainText(title)) || !name.isEmpty() && printed.contains(name);
            if (!isPrinted && seen.add(title)) {
                granted.add(title);
            }
        }
        return granted;
    }

    /** Lower case, without braces, with single spaces: so "Foretell {U}" and "foretell U" compare equal. */
    private static String plainText(final String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replace("{", "").replace("}", "").replaceAll("\\s+", " ").trim();
    }

    /**
     * A short fingerprint of what the card currently does, abilities and keywords it was given included.
     * It is the same for identical copies and differs once one has gained something (such as flying until
     * end of turn), so the client keeps those apart when it stacks identical permanents.
     */
    /** What was chosen for a permanent as it entered or since (a number, colors, creature types, a player, a named card), as [label, value] pairs. */
    static JsonArray chosenValues(final CardView cv) {
        final JsonArray out = new JsonArray();
        final java.util.function.BiConsumer<String, String> add = (label, value) -> {
            if (value != null && !value.isEmpty()) {
                final JsonArray pair = new JsonArray();
                pair.add(label);
                pair.add(value);
                out.add(pair);
            }
        };
        add.accept("Number", cv.getChosenNumber());
        if (cv.getChosenColors() != null && !cv.getChosenColors().isEmpty()) {
            add.accept("Color", String.join(", ", cv.getChosenColors()));
        }
        add.accept("Type", cv.getChosenType());
        add.accept("Type", cv.getChosenType2());
        if (cv.getChosenPlayer() != null) {
            add.accept("Player", cv.getChosenPlayer().getName());
        }
        if (cv.getNamedCard() != null && !cv.getNamedCard().isEmpty()) {
            add.accept("Name", String.join(", ", cv.getNamedCard()));
        }
        add.accept("Mode", cv.getChosenMode());
        return out;
    }

    public static String effectsKey(final CardView cv) {
        final CardStateView s = cv.getCurrentState();
        final String text = s == null || s.getAbilityText() == null ? "" : s.getAbilityText();
        return Integer.toHexString(text.hashCode());
    }

    /**
     * The picture of the card an effect was made by. Forge gives an effect its source's image key,
     * such as "c:Searing Touch|TBLD|1"; keys of other kinds (tokens and the like) have no picture here.
     */
    static String sourceImageUrl(final String imageKey) {
        if (imageKey == null || !imageKey.startsWith(ImageKeys.CARD_PREFIX)) {
            return null;
        }
        final String[] parts = imageKey.substring(ImageKeys.CARD_PREFIX.length()).split("\\|");
        if (parts[0].isBlank()) {
            return null;
        }
        if (parts.length > 1 && "TBLD".equalsIgnoreCase(parts[1])) {
            return TbldPictures.urlFor(parts[0], artIndex(imageKey));
        }
        return "https://api.scryfall.com/cards/named?format=image&version=normal&exact="
                + URLEncoder.encode(parts[0], StandardCharsets.UTF_8);
    }

    private static String colors(final CardStateView s) {
        final StringBuilder b = new StringBuilder();
        if (s.getColors() != null) {
            if (s.getColors().hasWhite()) {
                b.append('W');
            }
            if (s.getColors().hasBlue()) {
                b.append('U');
            }
            if (s.getColors().hasBlack()) {
                b.append('B');
            }
            if (s.getColors().hasRed()) {
                b.append('R');
            }
            if (s.getColors().hasGreen()) {
                b.append('G');
            }
        }
        return b.toString();
    }

    /**
     * Where the browser loads the card's picture from, or null to have the browser draw the card.
     * TBLD cards come from this server ({@link TbldPictures}), for the card's version; official
     * cards from Scryfall by name. Tokens get the picture of Brett's token of the same name and
     * colors ({@link TbldPictures#tokenUrlFor}). Face-down cards have no picture.
     */
    public static String imageUrl(final CardView cv, final CardStateView s) {
        return imageUrl(cv, s, false);
    }

    static String imageUrl(final CardView cv, final CardStateView s, final boolean real) {
        if (cv.isFaceDown() && !real) {
            return null;
        }
        if (cv.isToken()) {
            // A token that is a copy of a card carries that card's image key: it has that card's picture (Brett, 2026-12-29)
            final String copied = sourceImageUrl(s.getImageKey());
            if (copied != null) {
                return copied;
            }
            return TbldPictures.tokenUrlFor(s.getName(), s.isCreature() ? s.getPower() + "/" + s.getToughness() : null, colors(s));
        }
        final String set = s.getSetCode();
        if (set == null || set.isEmpty()) {
            return null;
        }
        if ("TBLD".equalsIgnoreCase(set)) {
            return TbldPictures.urlFor(s.getName(), artIndex(s.getImageKey()));
        }
        return "https://api.scryfall.com/cards/named?format=image&version=normal&exact="
                + URLEncoder.encode(s.getName(), StandardCharsets.UTF_8);
    }

    /**
     * The picture of what a copy copies, following a copy of a copy back to the first card that isn't one: that card's own
     * picture (its version), or null when it has none.
     */
    public static String copiedImageUrl(final Card copy) {
        Card from = copy;
        for (int depth = 0; depth < 8 && from != null && from.isCopy(); depth++) {
            final Card next = from.isCloned() ? from.getClonedFrom() : from.getCopiedPermanent();
            if (next == null || next == from) {
                break;
            }
            from = next;
        }
        if (from == null || from == copy) {
            return null;
        }
        final String made = from.isToken() ? makerTokenUrl(from) : null;
        if (made != null) {
            return made;
        }
        final CardView fv = from.getView();
        final String own = imageUrl(fv, fv.getCurrentState(), true);
        return own != null ? own : TbldPictures.urlFor(from.getName(), 0);
    }

    /** The art index in a card image key such as "c:Mountain|TBLD|69", or 0. */
    static int artIndex(final String imageKey) {
        if (imageKey == null) {
            return 0;
        }
        final String[] parts = imageKey.split("\\|");
        if (parts.length < 3) {
            return 0;
        }
        try {
            return Integer.parseInt(parts[2].replaceAll("[^0-9].*$", ""));
        } catch (final NumberFormatException e) {
            return 0;
        }
    }

    private JsonObject cardJson(final CardView cv, final CombatView combat, final Map<Integer, CardView> seen) {
        return cardJson(cv, combat, seen, false);
    }

    /**
     * What a permanent can make: one entry per (mana ability, colour), so the client can show each colour on the card and a
     * click on it activates that ability with that colour. Even for a source with a single colour; a source with none
     * keeps the plain click.
     */
    /**
     * What a card can do for this player now: the mana symbols of their permanents and the cast costs of their cards. Asking
     * runs engine code that changes the game for a moment (checking a cost applies static abilities and freezes the view
     * tracker), so only the game thread asks; a snapshot built on another thread (the Swing thread's prompt, a yield setting)
     * repeats what the game thread last found.
     */
    /** The next "which ability?" question is asked even if it has one option (see {@link #pickAbility}). Game thread. */
    private boolean askAbility;
    /** Lands by id: a fingerprint of their activated abilities, worked out on the game thread (see {@link #addActivatedKey}). */
    private final Map<Integer, String> activatedKeys = new ConcurrentHashMap<>();

    /**
     * A land on the battlefield says what its activated abilities are (their costs and effects, its own name left out), so the
     * client stacks lands that do the same things even when their names differ (Brett, 2026-12-16).
     */
    private void addActivatedKey(final JsonObject j, final CardView cv) {
        final CardStateView st = cv.getCurrentState();
        if (cv.getZone() != ZoneType.Battlefield || st == null || !st.isLand() || st.isCreature() || cv.isFaceDown()) {
            return;
        }
        String key = null;
        if (forge.util.ThreadUtil.isGameThread()) {
            if (getController() instanceof PlayerControllerHuman pch && pch.getGame() != null) {
                final Card card = pch.getGame().findById(cv.getId());
                if (card != null) {
                    final String name = card.getName();
                    final List<String> parts = new ArrayList<>();
                    // Mana abilities are compared by cost and the mana they can make, merged per cost: Elder Pines's one ability
                    // ("Add G or U") equals Verdant Falls's two (Forest and Island), whatever their wording (Brett, 2026-12-16)
                    final Map<String, StringBuilder> manaByCost = new java.util.TreeMap<>();
                    for (final SpellAbility sa : card.getSpellAbilities()) {
                        // Abilities used from another zone (discard: scry 2) are not part of what the land does in play
                        if (sa.getRestrictions() != null && sa.getRestrictions().getZone() != null
                                && sa.getRestrictions().getZone() != ZoneType.Battlefield) {
                            continue;
                        }
                        // A player of your choice gets the mana (Spire Garden): never the same as a land that adds it for its controller
                        final String chooser = sa.hasParam("PlayerOfYourChoice") ? "chosen-player " : "";
                        final String[] produced = sa.isManaAbility() && sa.getManaPart() != null && sa.getManaPart().getOrigProduced() != null
                                ? sa.getManaPart().getOrigProduced().trim().split("\\s+") : new String[0];
                        if (sa.isManaAbility() && sa.getSubAbility() == null && produced.length > 1 && !"Combo".equals(produced[0])) {
                            // Adds several mana at once ("Add RG"): not the same as a choice of R or G, never merged with one
                            final String[] sorted = produced.clone();
                            java.util.Arrays.sort(sorted);
                            parts.add("all " + chooser + (sa.getPayCosts() == null ? "" : sa.getPayCosts().toSimpleString()) + " " + String.join(" ", sorted)
                                    + " x" + Math.max(1, sa.getManaPart().amountIfChosen(sa, (byte) 0)));
                        } else if (sa.isManaAbility() && sa.getSubAbility() == null) {
                            final String cost = chooser + (sa.getPayCosts() == null ? "" : sa.getPayCosts().toSimpleString())
                                    + " x" + Math.max(1, sa.getManaPart().amountIfChosen(sa, (byte) 0));
                            final StringBuilder sb = manaByCost.computeIfAbsent(cost, k -> new StringBuilder());
                            for (final String col : new String[] {"W", "U", "B", "R", "G", "C"}) {
                                if (sa.canProduce(col) && sb.indexOf(col) < 0) {
                                    sb.append(col);
                                }
                            }
                        } else if (sa.isActivatedAbility() || sa.isManaAbility()) {
                            String d = String.valueOf(sa.getDescription());
                            if (name != null && !name.isEmpty()) {
                                d = d.replace(name, "~");
                            }
                            parts.add(d.replace("CARDNAME", "~").replaceAll("\\s+", " ").trim());
                        }
                    }
                    manaByCost.forEach((cost, cols) -> {
                        final char[] cs = cols.toString().toCharArray();
                        java.util.Arrays.sort(cs);
                        parts.add("mana " + cost + " " + new String(cs));
                    });
                    Collections.sort(parts);
                    key = Integer.toHexString(String.join("\n", parts).hashCode());
                    activatedKeys.put(cv.getId(), key);
                }
            }
        } else {
            key = activatedKeys.get(cv.getId());
        }
        if (key != null) {
            j.addProperty("abKey", key);
        }
    }

    private void addEngineFacts(final JsonObject j, final CardView cv, final PlayerView me) {
        if (me == null) {
            return;
        }
        final boolean mine = cv.getController() != null && cv.getController().getId() == me.getId();
        final boolean mana = cv.getZone() == ZoneType.Battlefield && mine;
        final boolean cast = cv.getZone() == ZoneType.Hand || cv.getZone() == ZoneType.Graveyard || cv.getZone() == ZoneType.Exile
                || cv.getZone() == ZoneType.Command;
        if (!mana && !cast) {
            return;
        }
        final JsonObject facts;
        if (forge.util.ThreadUtil.isGameThread()) {
            if (!(getController() instanceof PlayerControllerHuman pch) || pch.getGame() == null) {
                return;
            }
            final Card card = pch.getGame().findById(cv.getId());
            if (card == null) {
                // A card the game no longer has (the game just ended): every snapshot failed on it, so the browsers never
                // got the final state and the game looked frozen (TbldFullGameTest, 2026-12-16)
                return;
            }
            facts = new JsonObject();
            if (mana) {
                addManaOptions(facts, card);
                // The ability last activated from this permanent (not a mana ability): the "Ability" button and the highlight
                // in the list of abilities (Brett, 2026-12-15)
                final SpellAbility last = pch.getLastActivatedAbility(card);
                if (last != null && last.canPlay()) {
                    final JsonObject o = new JsonObject();
                    o.addProperty("key", CardOptions.key(last));
                    o.addProperty("text", last.getDescription());
                    facts.add("lastAb", o);
                }
                // None activated yet: the button is shown faded and asks which
                if (last == null && card.getSpellAbilities().stream().anyMatch(BrowserSeat::isBoardAbility)) {
                    facts.addProperty("abPick", true);
                }
            }
            // Costs are only shown while this player is asked for priority: during a choice for an effect (discard, sacrifice,
            // targets, paying) nothing in hand can be cast, even a card with flash (Brett, 2026-12-15)
            if (cast && openInput() instanceof forge.gamemodes.match.input.InputPassPriority) {
                addCastCosts(facts, card, me.getId());
            }
            engineFacts.put(cv.getId(), facts);
        } else {
            facts = engineFacts.get(cv.getId());
            if (facts == null) {
                return;
            }
        }
        for (final Map.Entry<String, JsonElement> e : facts.entrySet()) {
            j.add(e.getKey(), e.getValue().deepCopy());
        }
    }

    private static void addManaOptions(final JsonObject j, final Card card) {
        if (card == null) {
            return;
        }
        // One symbol for each colour, using the cheapest ability that makes it; costlier ways to make the same colour stay
        // available through the full menu when the card itself is clicked
        final String[] colors = {"W", "U", "B", "R", "G", "C"};
        final SpellAbility[] best = new SpellAbility[colors.length];
        final int[] bestScore = new int[colors.length];
        final int[] bestAmount = new int[colors.length];
        for (final SpellAbility sa : card.getManaAbilities()) {
            if (sa.getManaPart() == null || !sa.canPlay()) {
                continue;
            }
            int score = 0;
            if (sa.getPayCosts() != null) {
                score = sa.getPayCosts().getCostParts().size() * 10 + sa.getPayCosts().getTotalMana().getCMC();
            }
            // Of two abilities at the same cost, the one that adds more mana (Nessian Wilds: {T}: Add {G}{G} beside the land's own {T}: Add {G})
            int tokens = 0;
            for (final String p : sa.getManaPart().getOrigProduced().split(" ")) {
                tokens += p.isEmpty() ? 0 : 1;
            }
            final int amount = Math.max(1, tokens) * Math.max(1, sa.getManaPart().amountIfChosen(sa, (byte) 0));
            for (int k = 0; k < colors.length; k++) {
                if (sa.canProduce(colors[k]) && (best[k] == null || score < bestScore[k] || (score == bestScore[k] && amount > bestAmount[k]))) {
                    best[k] = sa;
                    bestScore[k] = score;
                    bestAmount[k] = amount;
                }
            }
        }
        final JsonArray opts = new JsonArray();
        for (int k = 0; k < colors.length; k++) {
            if (best[k] != null) {
                final JsonObject o = new JsonObject();
                o.addProperty("key", CardOptions.key(best[k]));
                o.addProperty("c", colors[k]);
                o.addProperty("cost", best[k].getPayCosts() == null ? "" : best[k].getPayCosts().toSimpleString());
                opts.add(o);
            }
        }
        if (!opts.isEmpty()) {
            j.add("mana", opts);
        }
    }

    /**
     * What it costs this player to cast a card now, from the engine's own cost calculation (reductions, taxes, X, Phyrexian and
     * the like already applied): the normal cost first, then each alternative (Flashback, Reflex, Evoke, ...). Only the
     * spells that can be cast right now.
     */
    public static void addCastCosts(final JsonObject j, final Card card, final int meId) {
        if (card == null || card.getOwner() == null || card.getOwner().getId() != meId) {
            return;
        }
        final JsonArray costs = new JsonArray();
        try {
            final java.util.List<SpellAbility> spells = new java.util.ArrayList<>();
            final JsonArray lands = new JsonArray();
            for (final SpellAbility sa : CardOptions.uses(card, card.getOwner())) {
                if (sa.isSpell() && sa.getPayCosts() != null && !sa.isCastFaceDown()) {
                    spells.add(sa);
                } else if ((sa.isActivatedAbility() || sa.isForetelling()) && !sa.isLandAbility() && !sa.isManaAbility() && sa.getPayCosts() != null) {
                    // Foretell is a special action (a static ability in Forge), listed with its own chip (Brett, 2026-12-16)
                    // Cycling, channel, bloodrush, ninjutsu, unearth ...: used from where the card is, listed beside its costs (Brett, 2026-12-13)
                    spells.add(sa);
                } else if (sa.isLandAbility()) {
                    // A land face that can be played now: a marker on the card plays it with one click
                    final JsonObject l = new JsonObject();
                    l.addProperty("key", CardOptions.key(sa));
                    l.addProperty("name", sa.getCardState() != null ? sa.getCardState().getName() : card.getName());
                    lands.add(l);
                }
            }
            if (!lands.isEmpty()) {
                j.add("lands", lands);
            }
            int plain = 0;
            for (final SpellAbility sa : spells) {
                if (sa.isSpell() && sa.getAlternativeCost() == null && !sa.getOptionalCosts().iterator().hasNext()) {
                    plain++;
                }
            }
            final java.util.Set<String> seen = new java.util.HashSet<>();
            for (final SpellAbility sa : spells) {
                final forge.game.cost.Cost adjusted = forge.game.cost.CostAdjustment.adjust(sa.getPayCosts(), sa, false);
                if (adjusted == null) {
                    continue;
                }
                final StringBuilder extra = new StringBuilder();
                for (final forge.game.cost.CostPart part : adjusted.getCostParts()) {
                    if (part instanceof forge.game.cost.CostPartMana) {
                        continue;
                    }
                    if (!sa.isSpell() && part instanceof forge.game.cost.CostDiscard && "CARDNAME".equals(part.getType())) {
                        continue; // "discard this card" is what using the ability from hand means
                    }
                    if (extra.length() > 0) {
                        extra.append(", ");
                    }
                    extra.append(part.toString());
                }
                String mana = "";
                if (adjusted.getCostMana() != null) {
                    // Cost.adjust only adds taxes; reductions (affinity, "costs {1} less", ...) work on the mana still to be paid
                    final forge.game.mana.ManaCostBeingPaid toPay = new forge.game.mana.ManaCostBeingPaid(adjusted.getTotalMana());
                    forge.game.cost.CostAdjustment.adjustForPreview(toPay, sa);
                    mana = toPay.toString();
                    if (mana.equals("0")) {
                        mana = "{0}";
                    }
                }
                final String label;
                final boolean ability = !sa.isSpell();
                if (ability) {
                    label = Objects.requireNonNullElse(TbldAsk.abilityName(sa), "Ability");
                } else if (sa.getAlternativeCost() != null || sa.getOptionalCosts().iterator().hasNext()) {
                    label = TbldAsk.useName(sa);
                } else if (plain > 1 && sa.getCardState() != null) {
                    label = sa.getCardState().getName();
                } else {
                    label = "";
                }
                if (!seen.add(label + "|" + mana + "|" + extra)) {
                    continue;
                }
                final JsonObject o = new JsonObject();
                o.addProperty("key", CardOptions.key(sa));
                o.addProperty("mana", mana);
                if (!label.isEmpty()) {
                    o.addProperty("alt", label);
                }
                if (ability) {
                    o.addProperty("ab", true);
                }
                if (extra.length() > 0) {
                    if (ability) {
                        o.addProperty("dot", true); // other costs than mana: a red dot, not their text
                    } else {
                        o.addProperty("extra", extra.toString());
                    }
                }
                costs.add(o);
            }
        } catch (final RuntimeException e) {
            return; // a cost the engine can't work out now: show none
        }
        if (!costs.isEmpty()) {
            j.add("costs", costs);
        }
    }

    /**
     * A button on a card was clicked: it plays exactly the option it names ({@link CardOptions#key}), or nothing when the card
     * doesn't offer it now; never another way to use the card (Brett, 2026-12-16: Bestial Uprising's
     * unaffordable 3GG button foretold it instead). Spells and abilities need the priority prompt; a mana ability can also be
     * used while paying.
     */
    private void useOption(final PlayerControllerHuman pch, final int cardId, final JsonObject msg) {
        final forge.game.Game game = pch.getGame();
        if (game == null || !msg.has("key")) {
            return;
        }
        final forge.game.player.Player me = pch.getPlayer();
        final SpellAbility sa = CardOptions.find(game.findById(cardId), me, msg.get("key").getAsString());
        if (sa == null) {
                return;
        }
        final forge.gamemodes.match.input.Input input = openInput();
        final boolean now = input instanceof forge.gamemodes.match.input.InputPassPriority
                ? true // always tried: the engine decides while the cost is paid, and backs out if it can't be (Brett, 2026-12-20)
                : input instanceof forge.gamemodes.match.input.InputPayMana && sa.isManaAbility();
        if (now) {
            pch.getInputProxy().selectAbility(sa);
        }
    }

    /** An activated ability of a permanent that is not a mana ability (not one used from hand or graveyard, such as cycling). */
    private static boolean isBoardAbility(final SpellAbility sa) {
        return sa.isActivatedAbility() && !sa.isManaAbility() && (sa.getRestrictions() == null
                || sa.getRestrictions().getZone() == null || sa.getRestrictions().getZone() == ZoneType.Battlefield);
    }

    /**
     * The faded "Ability" button of a permanent none of whose abilities has been activated yet (Brett, 2026-12-21): asks which
     * one, listing them all, and tries the chosen one if the rules allow it now.
     */
    private void pickAbility(final PlayerControllerHuman pch, final int cardId) {
        if (pch.getGame() == null || !(openInput() instanceof forge.gamemodes.match.input.InputPassPriority)) {
            return;
        }
        final Card card = pch.getGame().findById(cardId);
        if (card == null || !card.isInZone(ZoneType.Battlefield) || card.getController() != pch.getPlayer()) {
            return;
        }
        final List<SpellAbility> abilities = new ArrayList<>();
        for (final SpellAbility sa : card.getAllPossibleAbilities(pch.getPlayer(), false)) {
            if (isBoardAbility(sa)) {
                abilities.add(sa);
            }
        }
        if (abilities.isEmpty()) {
            return;
        }
        final SpellAbility chosen;
        askAbility = true;
        try {
            chosen = pch.getAbilityToPlay(card, abilities, null);
        } finally {
            askAbility = false;
        }
        if (chosen != null && chosen.canPlay() && openInput() instanceof forge.gamemodes.match.input.InputPassPriority) {
            pch.getInputProxy().selectAbility(chosen);
        }
    }

    /** What the game thread last found for a card in exile or a graveyard: see {@link #heldFacts}. */
    private record HeldFacts(ZoneType zone, JsonObject facts) {
    }

    private final Map<Integer, HeldFacts> heldFacts = new ConcurrentHashMap<>();

    /**
     * What holds a card in exile or a graveyard: its marks (`exileMarks`), the permanent it is linked to in exile (`exiledWith`:
     * the client shows it small behind that permanent) or the permanent that lets its controller play it from the graveyard
     * (`playableFrom`). The engine drops every static ability's effect and applies it again whenever it checks them, so another
     * thread's snapshot could fall between the two and find nothing holding the card: Emrakul's cards flew to the exile pile and
     * back between steps (Brett, 2026-12-29). Only the game thread asks; other threads repeat its last answer for that zone.
     */
    private JsonObject heldFacts(final CardView cv) {
        final ZoneType zone = cv.getZone();
        if (zone != ZoneType.Exile && zone != ZoneType.Graveyard) {
            return new JsonObject();
        }
        if (!forge.util.ThreadUtil.isGameThread()) {
            final HeldFacts last = heldFacts.get(cv.getId());
            if (last != null && last.zone() == zone) {
                return last.facts().deepCopy();
            }
        }
        final JsonObject facts = new JsonObject();
        if (!(getController() instanceof PlayerControllerHuman pch) || pch.getGame() == null) {
            return facts;
        }
        final Card card = pch.getGame().findById(cv.getId());
        if (zone == ZoneType.Exile) {
            final JsonArray marks = ExileMarks.of(card);
            if (!marks.isEmpty()) {
                facts.add("exileMarks", marks);
            }
        }
        final Card host = zone == ZoneType.Exile ? ExileMarks.host(card) : ExileMarks.graveyardPlayHost(card);
        if (host != null) {
            facts.addProperty(zone == ZoneType.Exile ? "exiledWith" : "playableFrom", host.getId());
        }
        if (forge.util.ThreadUtil.isGameThread()) {
            heldFacts.put(cv.getId(), new HeldFacts(zone, facts.deepCopy()));
        }
        return facts;
    }

    /** A face-down card in exile that this player may look at (their own foretold card). */
    public static boolean ownFaceDownInExile(final CardView cv, final PlayerView me) {
        return me != null && cv.isFaceDown() && cv.getZone() == ZoneType.Exile && cv.getAlternateState() != null && cv.canBeShownTo(me);
    }

    /** A card's state; {@code known}: a card in another player's hand that this player knows, shown although they may not look at it now. */
    private JsonObject cardJson(final CardView cv, final CombatView combat, final Map<Integer, CardView> seen, final boolean known) {
        seen.put(cv.getId(), cv);
        final JsonObject j = new JsonObject();
        j.addProperty("id", cv.getId());
        final PlayerView me = player;
        if (!known && !shows(cv) && !isEntering(cv.getId())) {
            j.addProperty("hidden", true);
            // Foretold is public information: the card stays face down, and says so
            final JsonArray publicMarks = ExileMarks.publicOf(cv);
            if (!publicMarks.isEmpty()) {
                j.add("exileMarks", publicMarks);
            }
            // Never the other marks: they could say what the card is
            final JsonElement exiledWith = heldFacts(cv).get("exiledWith");
            if (exiledWith != null) {
                j.add("exiledWith", exiledWith);
            }
            return j;
        }
        if (ownFaceDownInExile(cv, me)) {
            // A face-down card in exile its player may look at (their foretold card) shows its front; the opponent sees a card
            // back (Brett, 2026-12-16: it showed "no picture")
            addFace(j, cv, cv.getAlternateState(), true);
        } else {
            addFace(j, cv);
        }
        addCopyPicture(j, cv);
        // A permanent that is a copy of another card says what it copies (the client marks it a clone)
        final forge.game.Game game = (cv.isCloned() || cv.isToken()) && cv.getZone() == ZoneType.Battlefield ? shownGame() : null;
        if (game != null) {
            final Card copy = game.findById(cv.getId());
            final String copied = copiedName(copy);
            if (copied != null) {
                j.addProperty("clone", copied);
            }
        }
        // A face-down card this player may look at (their foretold card in exile, a morph they control) shows its real face when
        // hovered: the face-down picture stays on the board (Brett, 2026-11-28)
        if (cv.isFaceDown() && cv.getAlternateState() != null && me != null
                && (cv.getZone() == ZoneType.Exile ? cv.canBeShownTo(me) : cv.canFaceDownBeShownTo(me))) {
            final JsonObject peek = new JsonObject();
            addFace(peek, cv, cv.getAlternateState(), true);
            j.add("peek", peek);
        }
        // What marks a card in exile as one that comes back or can still be used, and the permanent a card in exile or a
        // graveyard is shown behind (Emrakul's, Resurgent Dryad's lands)
        for (final Map.Entry<String, JsonElement> e : heldFacts(cv).entrySet()) {
            j.add(e.getKey(), e.getValue());
        }
        j.addProperty("tapped", cv.isTapped());
        addEngineFacts(j, cv, me);
        addActivatedKey(j, cv);
        j.addProperty("sick", cv.isSick());
        // A permanent its owner doesn't control says whose it is (Brett, 2026-12-16)
        if (cv.getZone() == ZoneType.Battlefield && cv.getOwner() != null && cv.getController() != null
                && cv.getOwner().getId() != cv.getController().getId()) {
            j.addProperty("ownedBy", cv.getOwner().getName());
        }
        if (cv.isDetained()) {
            j.addProperty("detained", true);
        }
        j.addProperty("damage", cv.getDamage());
        j.addProperty("faceDown", cv.isFaceDown());
        j.addProperty("fx", effectsKey(cv));
        final JsonArray effectMarks = permanentEffectMarks.get(cv.getId());
        if (effectMarks != null && cv.getZone() == ZoneType.Battlefield) {
            j.add("effectMarks", effectMarks);
            // The picture is kept while the marks are the same: the key changes with them
            j.addProperty("fx", effectsKey(cv) + effectMarks.toString().hashCode());
        }
        final JsonArray granted = grantedKeywords(cv);
        if (!granted.isEmpty()) {
            j.add("granted", granted);
        }
        if (cv.getCounters() != null && !cv.getCounters().isEmpty()) {
            final JsonObject counters = new JsonObject();
            for (final CounterType ct : cv.getCounters().elementSet()) {
                counters.addProperty(ct.getName(), cv.getCounters().count(ct));
            }
            j.add("counters", counters);
        }
        if (cv.getZone() == ZoneType.Battlefield) {
            final JsonArray choices = chosenValues(cv);
            if (!choices.isEmpty()) {
                j.add("choices", choices);
            }
        }
        if (cv.getAttachedTo() != null) {
            j.addProperty("attachedTo", cv.getAttachedTo().getId());
        }
        if (cv.getEnchantedPlayer() != null) {
            j.addProperty("enchantedPlayer", cv.getEnchantedPlayer().getId());
        }
        if (combat != null) {
            if (combat.isAttacking(cv)) {
                final GameEntityView def = combat.getDefender(cv);
                j.addProperty("attacking", def == null ? "" : def.getName());
                final JsonArray blockedBy = new JsonArray();
                for (final CardView blocker : shownBlockers(combat, cv)) {
                    blockedBy.add(cardRef(blocker).get("name"));
                }
                if (!blockedBy.isEmpty()) {
                    j.add("blockedBy", blockedBy);
                }
            }
            // The attackers this creature blocks: the first one's name, and every one's id (for the block lines)
            final JsonArray blockingIds = new JsonArray();
            for (final CardView attacker : combat.getAttackers()) {
                if (shownBlockers(combat, attacker).contains(cv)) {
                    if (blockingIds.isEmpty()) {
                        j.addProperty("blocking", cardRef(attacker).get("name").getAsString());
                    }
                    blockingIds.add(attacker.getId());
                }
            }
            if (!blockingIds.isEmpty()) {
                j.add("blockingIds", blockingIds);
            }
        }
        return j;
    }

    /**
     * The blockers of {@code attacker} that this seat's player sees: declared blockers, and, while
     * blockers are being chosen, the ones this player has chosen so far. Until blockers are
     * declared, Forge's {@link CombatView} lists the chosen ones only as planned blockers.
     */
    private List<CardView> shownBlockers(final CombatView combat, final CardView attacker) {
        final List<CardView> result = new ArrayList<>();
        final FCollection<CardView> declared = combat.getBlockers(attacker);
        if (declared != null) {
            result.addAll(declared);
        }
        final FCollection<CardView> planned = combat.getPlannedBlockers(attacker);
        final PlayerView me = player;
        if (planned != null && me != null) {
            for (final CardView b : planned) {
                if (!result.contains(b) && b.getController() != null && b.getController().getId() == me.getId()) {
                    result.add(b);
                }
            }
        }
        return result;
    }

    /**
     * Marks {@code known} the cards of this player's own hand that another player knows: they came to the hand from a zone
     * everyone sees, or another seat's player was shown them (a reveal, a choice from this hand). {@code json} holds the
     * hand's cards in the same order.
     */
    private void markKnownToOthers(final Collection<CardView> hand, final JsonArray json) {
        if (hand == null) {
            return;
        }
        final Set<CardView> inHand = Collections.newSetFromMap(new IdentityHashMap<>());
        inHand.addAll(hand);
        synchronized (knownInHand) {
            ownSeenByAll.removeIf(c -> !inHand.contains(c));
        }
        int i = 0;
        for (final CardView cv : hand) {
            boolean known;
            synchronized (knownInHand) {
                if (enteredHandSeen.contains(cv.getId())) {
                    ownSeenByAll.add(cv);
                }
                known = ownSeenByAll.contains(cv);
            }
            // Asked outside this seat's lock, so two seats asking each other can't wait on each other
            for (final BrowserSeat peer : peers) {
                known |= peer != this && peer.knows(cv);
            }
            if (known && i < json.size()) {
                json.get(i).getAsJsonObject().addProperty("known", true);
            }
            i++;
        }
    }

    /**
     * The cards in another player's hand that this player knows (see {@link #knownInHand}), with {@code pos}, their
     * place in the hand. Also adds every card of the hand to {@code inHand}.
     */
    private JsonArray knownHand(final Collection<CardView> hand, final CombatView combat, final Set<CardView> inHand) {
        final JsonArray arr = new JsonArray();
        final PlayerView me = player;
        if (hand == null || me == null) {
            return arr;
        }
        int pos = 0;
        for (final CardView cv : hand) {
            inHand.add(cv);
            final boolean known;
            synchronized (knownInHand) {
                if (cv.canBeShownTo(me) || enteredHandSeen.contains(cv.getId())) {
                    knownInHand.add(cv);
                }
                known = knownInHand.contains(cv);
            }
            if (known) {
                // Not added to the cards this player can click
                final JsonObject c = cardJson(cv, combat, new HashMap<>(), true);
                c.addProperty("pos", pos);
                arr.add(c);
            }
            pos++;
        }
        return arr;
    }

    /** Effects that are about particular permanents, by permanent id, as the marks those permanents show; set each snapshot. */
    private volatile Map<Integer, JsonArray> permanentEffectMarks = Collections.emptyMap();
    /** The effect cards those marks replace: they are not listed with the other effects. */
    private volatile Set<Integer> markedEffectIds = Collections.emptySet();

    /**
     * An effect that remembers permanents on the battlefield and does something to them (Melting Timberlands doesn't untap
     * during your next untap step) is shown as a mark on each of them, with what it does on hover, in place of a card of its
     * own in the Effects area (Brett, 2026-12-13). Effects about the game or a player stay in the Effects area.
     */
    private void findPermanentEffects() {
        final Map<Integer, JsonArray> marks = new HashMap<>();
        final Set<Integer> hidden = new HashSet<>();
        if (getController() instanceof PlayerControllerHuman pch && pch.getGame() != null) {
            for (final forge.game.player.Player owner : pch.getGame().getPlayers()) {
                for (final Card effect : owner.getZone(ZoneType.Command).getCards()) {
                    final CardView ev = effect.getView();
                    if (!ev.isImmutable() || ev.isEmblem()) {
                        continue;
                    }
                    // An effect that grants additional land plays (Explore, Summer Bloom) has no card of its own: the player's
                    // "Additional lands" marker counts it with every other source (Brett, 2026-12-16)
                    if (grantsLandPlays(effect)) {
                        hidden.add(ev.getId());
                        continue;
                    }
                    final List<Card> targets = new ArrayList<>();
                    boolean onlyPermanents = true;
                    for (final Object o : effect.getRemembered()) {
                        if (o instanceof Card c && c.isInPlay()) {
                            targets.add(c);
                        } else {
                            onlyPermanents = false;
                        }
                    }
                    if (!onlyPermanents || targets.isEmpty()) {
                        continue;
                    }
                    boolean noUntap = false;
                    for (final forge.game.replacement.ReplacementEffect re : effect.getReplacementEffects()) {
                        noUntap |= re.getMode() == forge.game.replacement.ReplacementType.Untap;
                    }
                    final CardStateView es = ev.getCurrentState();
                    String text = es == null ? null : es.getOracleText();
                    if (text == null || text.isBlank()) {
                        text = es == null ? null : es.getAbilityText();
                    }
                    if (text == null || text.isBlank()) {
                        text = shownName(es == null ? ev.getName() : es.getName());
                    }
                    for (final Card c : targets) {
                        final JsonObject m = new JsonObject();
                        m.addProperty("kind", noUntap ? "nountap" : "effect");
                        m.addProperty("label", text);
                        marks.computeIfAbsent(c.getId(), k -> new JsonArray()).add(m);
                    }
                    hidden.add(ev.getId());
                }
            }
        }
        permanentEffectMarks = marks;
        markedEffectIds = hidden;
    }

    /** Whether an effect card in the command zone grants land plays (an `AdjustLandPlays` static). */
    static boolean grantsLandPlays(final Card effect) {
        for (final forge.game.staticability.StaticAbility st : effect.getStaticAbilities()) {
            if (st.hasParam("AdjustLandPlays")) {
                return true;
            }
        }
        return false;
    }

    private JsonArray zone(final Collection<CardView> cards, final CombatView combat, final Map<Integer, CardView> seen) {
        final JsonArray arr = new JsonArray();
        if (cards != null) {
            for (final CardView cv : cards) {
                if (markedEffectIds.contains(cv.getId())) {
                    continue;
                }
                arr.add(cardJson(cv, combat, seen));
            }
        }
        return arr;
    }

    /**
     * This player's own library, for the viewer a click on it opens. It says nothing about the order of the library: the
     * cards are sorted here, the way the site's card search sorts (tumbledmtg packages/search/src/order.ts: nonlands before
     * lands, mana value, one colour before several before none, WUBRG, name; the colours are the card pool's, as on the
     * site, so a Mountain is red), ties broken by what is sent, and no ids or
     * positions go out. Copies that look the same are one entry with their number {@code n}.
     */
    static JsonArray libraryList(final Collection<CardView> cards) {
        final List<LibraryEntry> entries = new ArrayList<>();
        if (cards != null) {
            for (final CardView cv : cards) {
                final CardStateView s = cv.getCurrentState();
                if (s == null) {
                    continue;
                }
                final JsonObject j = new JsonObject();
                addFace(j, cv);
                final String colors = TbldPictures.siteColors(s.getName(), colors(s));
                final StringBuilder colorKey = new StringBuilder();
                colorKey.append(colors.isEmpty() ? 3 : Math.min(colors.length(), 2)).append(colors.length());
                for (final char c : colors.toCharArray()) {
                    colorKey.append("WUBRG".indexOf(c));
                }
                entries.add(new LibraryEntry(s.isLand(), s.getManaCost() == null ? 0 : s.getManaCost().getCMC(), colorKey.toString(),
                        String.valueOf(shownName(s.getName())).toLowerCase(Locale.ROOT), j.toString(), j));
            }
        }
        final java.text.Collator names = java.text.Collator.getInstance(Locale.ENGLISH);
        entries.sort(java.util.Comparator.comparing(LibraryEntry::land).thenComparingInt(LibraryEntry::manaValue)
                .thenComparing(LibraryEntry::colorKey).thenComparing(LibraryEntry::name, names::compare)
                .thenComparing(LibraryEntry::sent));
        final JsonArray out = new JsonArray();
        String last = null;
        JsonObject lastJson = null;
        for (final LibraryEntry e : entries) {
            if (e.sent().equals(last)) {
                lastJson.addProperty("n", lastJson.get("n").getAsInt() + 1);
            } else {
                last = e.sent();
                lastJson = e.json();
                lastJson.addProperty("n", 1);
                out.add(lastJson);
            }
        }
        return out;
    }

    private record LibraryEntry(boolean land, int manaValue, String colorKey, String name, String sent, JsonObject json) { }

    private static int size(final Collection<?> c) {
        return c == null ? 0 : c.size();
    }

    /** The game state as this seat's player is allowed to see it. */
    private JsonObject snapshot() {
        // Cards that arrived while the engine's view tracker was frozen (a draw made by the other player's effect, resolved
        // inside a state-effects pass) still have their old zone and no face until it is flushed: they showed as face-down
        // or "no picture" cards in your own hand (Brett, 2026-12-12)
        final JsonObject j = new JsonObject();
        final ProtocolGuiGame vg = viewGui();
        final GameView gv = vg.getGameView();
        if (gv != null && gv.getTracker() != null) {
            gv.getTracker().applyDelayedNow();
        }
        final PlayerView me = player;
        j.addProperty("me", me == null ? -1 : me.getId());
        if (watched != null) {
            // A spectator: which player is shown at the bottom (seat 1's)
            j.addProperty("spectator", true);
            final Integer bottom = bottomPlayer == null ? null : bottomPlayer.get();
            if (bottom != null) {
                j.addProperty("bottom", bottom);
            }
        }
        if (gv == null) {
            return j;
        }
        findPermanentEffects();
        final Map<Integer, CardView> cards = new LinkedHashMap<>();
        final Map<Integer, PlayerView> players = new LinkedHashMap<>();
        final Map<Integer, StackItemView> stack = new LinkedHashMap<>();
        final CombatView combat = gv.getCombat();
        final Set<CardView> inOtherHands = Collections.newSetFromMap(new IdentityHashMap<>());

        j.addProperty("turn", gv.getTurn());
        if (vg.getDayTime() != null && !vg.getDayTime().isBlank()) {
            j.addProperty("daytime", vg.getDayTime());
        }
        j.addProperty("phase", gv.getPhase() == null ? "" : gv.getPhase().nameForUi);
        j.addProperty("phaseId", gv.getPhase() == null ? "" : gv.getPhase().name());
        j.addProperty("activePlayer", gv.getPlayerTurn() == null ? -1 : gv.getPlayerTurn().getId());
        j.addProperty("gameOver", gv.isGameOver());
        // The mulligans, from the first hand to the last card put on the bottom: the client lights the hand up for all of it
        j.addProperty("mulligan", gv.getGame() != null && gv.getGame().getAge() == GameStage.Mulligan);
        // This player is passing priority until the end of the turn ("Yield all", or End Turn)
        // A spectator has no settings: it reads the game through a player's controller, whose settings are that player's own
        final IGameController controller = watched != null ? null : getController();
        j.addProperty("yieldAll", controller != null && controller.getYieldController().autoPassUntilEndOfTurn());
        // TumbleBot is playing for this player
        j.addProperty("bot", watched == null && botOn);
        // Every toggle as the server holds it: what the browser shows (see togglesJson)
        if (watched == null) {
            j.add("toggles", togglesJson());
        }

        final JsonArray ps = new JsonArray();
        if (gv.getPlayers() != null) {
            for (final PlayerView pv : gv.getPlayers()) {
                players.put(pv.getId(), pv);
                final JsonObject p = new JsonObject();
                p.addProperty("id", pv.getId());
                p.addProperty("name", pv.getName());
                p.addProperty("life", pv.getLife());
                // Player counters (energy, poison, ...), by name ("Energy")
                if (pv.getCounters() != null && !pv.getCounters().isEmpty()) {
                    final JsonObject counters = new JsonObject();
                    for (final CounterType ct : pv.getCounters().elementSet()) {
                        counters.addProperty(ct.getName(), pv.getCounters().count(ct));
                    }
                    p.add("counters", counters);
                }
                p.addProperty("library", size(pv.getCards(ZoneType.Library)));
                // Land drops left this turn, normal one included; the client shows them when an effect has granted more (Brett, 2026-12-16)
                if (!pv.hasUnlimitedLandPlay()) {
                    p.addProperty("maxLandPlays", pv.getMaxLandPlay());
                    p.addProperty("landsPlayed", pv.getNumLandThisTurn());
                }
                if (pv.getCombatPhasesLeft() > 0) {
                    p.addProperty("combatPhasesLeft", pv.getCombatPhasesLeft());
                    p.addProperty("combatPhasesExtra", pv.getCombatPhasesExtra());
                }
                if (pv.getExtraTurnsBanked() > 0) {
                    p.addProperty("extraTurns", pv.getExtraTurnsBanked());
                }
                // The top card of the library, when this player may see it (played with the top card revealed, a look at it)
                final Collection<CardView> libraryCards = pv.getCards(ZoneType.Library);
                if (me != null && libraryCards != null && !libraryCards.isEmpty()) {
                    final CardView libraryTop = libraryCards.iterator().next();
                    final boolean shownBefore;
                    synchronized (knownInHand) {
                        shownBefore = seenInLibrary.containsKey(libraryTop.getId());
                    }
                    if (libraryTop.canBeShownTo(me) || shownBefore) {
                        p.add("libraryTop", cardJson(libraryTop, combat, cards, true));
                    }
                }
                final boolean mine = me != null && pv.getId() == me.getId();
                if (mine) {
                    final JsonArray hand = zone(pv.getCards(ZoneType.Hand), combat, cards);
                    for (int i = hand.size() - 1; i >= 0; i--) {
                        if (isEntering(hand.get(i).getAsJsonObject().get("id").getAsInt())) {
                            hand.remove(i);
                        }
                    }
                    markKnownToOthers(pv.getCards(ZoneType.Hand), hand);
                    p.add("hand", hand);
                    p.add("libraryCards", libraryList(pv.getCards(ZoneType.Library)));
                } else {
                    p.addProperty("hand", size(pv.getCards(ZoneType.Hand)));
                    // The cards this player knows in that hand, face up, each with its place in the hand
                    final JsonArray known = knownHand(pv.getCards(ZoneType.Hand), combat, inOtherHands);
                    if (!known.isEmpty()) {
                        p.add("handKnown", known);
                    }
                }
                final JsonArray battlefield = zone(pv.getCards(ZoneType.Battlefield), combat, cards);
                for (final Card entering : enteringCards()) {
                    if (entering.getController() != null && entering.getController().getId() == pv.getId()) {
                        final JsonObject ej = cardJson(entering.getView(), combat, cards, true);
                        ej.addProperty("entering", true);
                        battlefield.add(ej);
                    }
                }
                p.add("battlefield", battlefield);
                p.add("graveyard", zone(pv.getCards(ZoneType.Graveyard), combat, cards));
                p.add("exile", zone(pv.getCards(ZoneType.Exile), combat, cards));
                // Emblems (TBLD starting emblems) and lasting effects
                p.add("command", zone(pv.getCards(ZoneType.Command), combat, cards));
                final JsonObject mana = new JsonObject();
                final String[] names = { "W", "U", "B", "R", "G" };
                for (int i = 0; i < 5; i++) {
                    final int amount = pv.getMana(MagicColor.WUBRG[i]);
                    if (amount > 0) {
                        mana.addProperty(names[i], amount);
                    }
                }
                // The pool keys colorless mana by ManaAtom.COLORLESS, not MagicColor.COLORLESS (which is 0)
                final int colorless = pv.getMana((byte) ManaAtom.COLORLESS);
                if (colorless > 0) {
                    mana.addProperty("C", colorless);
                }
                p.add("mana", mana);
                ps.add(p);
            }
        }
        j.add("players", ps);
        synchronized (knownInHand) {
            // A known card that left the hand is forgotten, even if it came back
            knownInHand.removeIf(cv -> !inOtherHands.contains(cv));
            enteredHandSeen.clear();
        }

        final JsonArray st = new JsonArray();
        if (gv.getStack() != null) {
            for (final StackItemView si : gv.getStack()) {
                stack.put(si.getId(), si);
                final JsonObject s = new JsonObject();
                s.addProperty("id", si.getId());
                s.addProperty("text", si.getText());
                s.addProperty("ability", si.isAbility());
                s.addProperty("trigger", si.isTrigger());
                // An ability, triggered or activated, can be set to "Always yield"; the key names it (its source and its ability)
                if (si.isAbility() && si.getKey() != null) {
                    final String nameKey = nameKey(si);
                    s.addProperty("yieldKey", nameKey);
                    s.addProperty("alwaysYield", controller != null && controller.shouldAutoYield(nameKey));
                }
                if (si.getActivatingPlayer() != null) {
                    s.addProperty("controller", si.getActivatingPlayer().getId());
                }
                if (si.getSourceCard() != null) {
                    s.add("source", stackSourceRef(si.getSourceCard()));
                }
                // Target names for the text, and ids so the client can draw a line to each target. A spell's
                // later targets ("and another target creature", as on Stand Together) are on its sub-abilities.
                final JsonArray targets = new JsonArray();
                final JsonArray targetCards = new JsonArray();
                final JsonArray targetPlayers = new JsonArray();
                final Set<Integer> cardIds = new HashSet<>();
                final Set<Integer> playerIds = new HashSet<>();
                for (StackItemView part = si; part != null; part = part.getSubInstance()) {
                    if (part.getTargetCards() != null) {
                        for (final CardView t : part.getTargetCards()) {
                            if (cardIds.add(t.getId())) {
                                targets.add(cardRef(t).get("name"));
                                targetCards.add(t.getId());
                            }
                        }
                    }
                    if (part.getTargetPlayers() != null) {
                        for (final PlayerView t : part.getTargetPlayers()) {
                            if (playerIds.add(t.getId())) {
                                targets.add(t.getName());
                                targetPlayers.add(t.getId());
                            }
                        }
                    }
                }
                if (!targets.isEmpty()) {
                    s.add("targets", targets);
                    s.add("targetCards", targetCards);
                    s.add("targetPlayers", targetPlayers);
                }
                st.add(s);
            }
        }
        j.add("stack", st);

        // The triggered abilities this player always yields to, so the settings can list them and switch them off.
        // Forge forgets them when a game ends.
        final JsonArray yields = new JsonArray();
        for (final Map.Entry<String, String[]> e : alwaysYields.entrySet()) {
            if (controller != null && controller.shouldAutoYield(e.getKey())) {
                final JsonObject y = new JsonObject();
                y.addProperty("key", e.getKey());
                y.addProperty("name", e.getValue()[0]);
                y.addProperty("text", e.getValue()[1]);
                yields.add(y);
            }
        }
        j.add("alwaysYields", yields);

        // The last lines only: the browser keeps the whole log and asks for any it is missing (a "log" message)
        final List<String> lines = logLines(gv);
        final int logStart = Math.max(0, lines.size() - LOG_TAIL);
        j.addProperty("logStart", logStart);
        j.add("log", logFrom(lines, logStart));

        visibleCards = cards;
        visiblePlayers = players;
        visibleStack = stack;
        return j;
    }
}
