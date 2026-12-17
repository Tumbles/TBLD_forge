package forge.game.tbld;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.zone.ZoneType;
import forge.util.MyRandom;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The record of one online game that lets the server rebuild it after a crash or restart (Brett, 2026-12-13): the game
 * starts from a known random seed, and everything that isn't decided by the engine and that seed is written down in the
 * order the game thread met it. A person's clicks and answers, their settings, and the AI's time-limited searches (whose
 * results depend on how much time they had). Replaying the record into a new game with the same decks and seed gives
 * the same game.
 *
 * <p>Each person's entry carries a check of the board ({@link #check}). If a replayed board ever differs from the
 * recorded one, or the log asks for something the game doesn't, the replay stops there and the game goes on live from
 * that point: the last point that matched. Only the game thread uses a record.
 */
public final class TbldReplay {

    /**
     * One thing that happened. {@code step}: the priority steps so far, for settings applied between steps. {@code draws}: for
     * a decision, the random draws it made; for a person's click ({@code act}), which of their inputs it was for (counted
     * per seat), since a click ends its input only a moment later.
     */
    public record Entry(String kind, int seat, String data, long draws, String check, long step) { }

    /** Called on the game thread. */
    public interface Listener {
        /** An entry was recorded (also a replayed one): the save can be written. */
        void appended(TbldReplay replay);

        /** The replay has ended, at the end of the log or because the game no longer matched it ({@code why}). */
        void wentLive(TbldReplay replay, String why);
    }

    private final long seed;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Entry> toReplay;
    private int next;
    private volatile boolean replaying;
    private long step;
    private volatile Listener listener;
    /** Run at the start of each step and before each priority decision, in order: each seat applies the settings waiting for it. */
    private final List<Runnable> priorityHooks = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** A new game's record. */
    public TbldReplay(final long seed) {
        this(seed, List.of());
    }

    /** A record that first replays {@code log}. */
    public TbldReplay(final long seed, final List<Entry> log) {
        this.seed = seed;
        this.toReplay = List.copyOf(log);
        this.replaying = !log.isEmpty();
    }

    public long getSeed() {
        return seed;
    }

    private volatile String wentLiveWhy;

    /** Why the replay ended ("end of the log" when every entry was used), or null while replaying or for a new game. */
    public String getWentLiveWhy() {
        return wentLiveWhy;
    }

    public boolean isReplaying() {
        return replaying;
    }

    public void setListener(final Listener l) {
        listener = l;
    }

    public void addPriorityHook(final Runnable hook) {
        priorityHooks.add(hook);
    }

    /** The entries so far (replayed ones included), a copy. */
    public synchronized List<Entry> entries() {
        return new ArrayList<>(entries);
    }

    /** What a save keeps: the entries so far and, while replaying, the ones still to replay. */
    public synchronized List<Entry> fullLog() {
        final List<Entry> out = new ArrayList<>(entries);
        if (replaying) {
            out.addAll(toReplay.subList(next, toReplay.size()));
        }
        return out;
    }

    public long getStep() {
        return step;
    }

    /** How many entries are still to be replayed. */
    public synchronized int remaining() {
        return replaying ? toReplay.size() - next : 0;
    }

    /** The game thread is about to ask a player for priority. */
    public void beforePriority() {
        step++;
        for (final Runnable hook : priorityHooks) {
            hook.run();
        }
    }

    /**
     * Decides something the game can't decide the same way twice (a search limited by time): replayed, it is the recorded
     * result, and the random draws the search made are skipped; live, it is computed and recorded.
     */
    public <T> T decide(final String kind, final Supplier<T> compute, final Function<T, String> encode, final Function<String, T> decode) {
        if (replaying) {
            final Entry e = peek();
            if (e != null && e.kind().equals(kind)) {
                T value = null;
                boolean ok;
                try {
                    value = decode.apply(e.data());
                    ok = true;
                } catch (final RuntimeException ex) {
                    ok = false;
                }
                if (ok) {
                    consume();
                    MyRandom.skip(e.draws());
                    return value;
                }
                goLive("a recorded " + kind + " no longer fits the game, entry " + next);
            } else {
                goLive(e == null ? "end of the log" : "the log has " + e.kind() + " where the game decides " + kind + ", entry " + next);
            }
        }
        final long before = MyRandom.callCount();
        final T value = compute.get();
        String data;
        try {
            data = encode.apply(value);
        } catch (final RuntimeException ex) {
            data = null;
        }
        if (data == null) {
            // Can't be written down: a later replay stops here
            data = "?";
        }
        add(new Entry(kind, -1, data, MyRandom.callCount() - before, null, step));
        return value;
    }

    /**
     * A person's entry to replay: the next entry, if it is of {@code kind} for {@code seat} and the board matches its check;
     * else null, and the game goes live. Only while replaying.
     */
    public String replayNext(final String kind, final int seat, final String check) {
        if (!replaying) {
            return null;
        }
        final Entry e = peek();
        if (e == null) {
            goLive("end of the log");
            return null;
        }
        if (!e.kind().equals(kind) || e.seat() != seat) {
            goLive("the log has " + e.kind() + " of seat " + e.seat() + " where seat " + seat + " does " + kind + ", entry " + next);
            return null;
        }
        if (e.check() != null && check != null && !e.check().equals(check)) {
            goLive("the board differs at " + kind + " of seat " + seat + ", entry " + next + ": " + check + " instead of " + e.check());
            return null;
        }
        consume();
        return e.data();
    }

    /**
     * The settings of {@code seat} recorded for this priority step, while replaying; empty once none are left. An entry for
     * an earlier step that wasn't used ends the replay.
     */
    public List<String> replaySettings(final int seat) {
        final List<String> out = new ArrayList<>();
        while (replaying) {
            final Entry e = peek();
            if (e == null || !"set".equals(e.kind()) || e.step() > step) {
                break;
            }
            if (e.step() < step) {
                goLive("settings of seat " + e.seat() + " were not used at step " + e.step());
                break;
            }
            if (e.seat() != seat) {
                break;
            }
            consume();
            out.add(e.data());
        }
        return out;
    }

    /**
     * A person's click for their input number {@code input}, while replaying: the next entry if it is that seat's click for
     * that input and the board matches; null when the next entry is for a later input (the replay goes on); else null, and
     * the game goes live.
     */
    public String replayAct(final int seat, final String check, final long input) {
        if (!replaying) {
            return null;
        }
        final Entry e = peek();
        if (e != null && "act".equals(e.kind()) && e.seat() == seat && e.draws() > input) {
            return null;
        }
        if (e != null && "act".equals(e.kind()) && e.seat() == seat && e.draws() < input) {
            goLive("seat " + seat + "'s click for input " + e.draws() + " wasn't used before input " + input + ", entry " + next);
            return null;
        }
        if (e != null && !"act".equals(e.kind()) || e != null && e.seat() != seat) {
            // Somebody else's turn to act, or an answer: this input waits
            return null;
        }
        return replayNext("act", seat, check);
    }

    /** Records a person's click for their input number {@code input}, live. */
    public void recordAct(final int seat, final String data, final String check, final long input) {
        if (!replaying) {
            add(new Entry("act", seat, data, input, check, step));
        }
    }

    /** Records a person's entry, live. */
    public void record(final String kind, final int seat, final String data, final String check) {
        if (!replaying) {
            add(new Entry(kind, seat, data, 0, check, step));
        }
    }

    /** Stops replaying here: what was replayed is kept, the rest of the log is dropped, and the game goes on live. */
    public void goLive(final String why) {
        final Listener l;
        synchronized (this) {
            if (!replaying) {
                return;
            }
            replaying = false;
            wentLiveWhy = why;
            l = listener;
        }
        if (l != null) {
            l.wentLive(this, why);
            l.appended(this);
        }
    }

    private synchronized Entry peek() {
        return next < toReplay.size() ? toReplay.get(next) : null;
    }

    private void consume() {
        final Entry e;
        synchronized (this) {
            e = toReplay.get(next++);
            entries.add(e);
        }
        if (next >= toReplay.size()) {
            // Caught up: the last entry has been used
            goLive("end of the log");
        }
    }

    private void add(final Entry e) {
        synchronized (this) {
            entries.add(e);
        }
        final Listener l = listener;
        if (l != null) {
            l.appended(this);
        }
    }

    /**
     * A short check of the board: turn, phase, the stack, and each player's life, counters and cards by zone (ids, and
     * which are tapped). Two runs of the same game match it at the same moment.
     */
    public static String check(final Game game) {
        // In parts, so a log shows where two boards differ: turn, phase and stack; then per player life, counters, and
        // each zone's size and cards; then how far the game's random numbers have got
        final StringBuilder sb = new StringBuilder();
        sb.append(game.getPhaseHandler().getTurn()).append('.')
                .append(game.getPhaseHandler().getPhase() == null ? -1 : game.getPhaseHandler().getPhase().ordinal())
                .append('.').append(game.getStack().size());
        for (final Player p : game.getPlayers()) {
            long counters = 0;
            for (final var e : p.getCounters().entrySet()) {
                // A sum, so the map's order doesn't matter
                counters += String.valueOf(e.getElement()).hashCode() * 31L + e.getCount();
            }
            sb.append('|').append(p.getId()).append(':').append(p.getLife()).append(':').append(Long.toHexString(counters & 0xffff));
            for (final ZoneType z : new ZoneType[] { ZoneType.Hand, ZoneType.Library, ZoneType.Graveyard, ZoneType.Exile,
                    ZoneType.Battlefield, ZoneType.Command }) {
                long h = 1125899906842597L;
                for (final Card c : p.getCardsIn(z)) {
                    h = mix(h, c.getId() * 2L + (c.isTapped() ? 1 : 0));
                }
                sb.append(',').append(p.getZone(z).size()).append('/').append(Long.toHexString(h & 0xffffff));
            }
        }
        return sb.append('-').append(MyRandom.callCount()).toString();
    }

    private static long mix(final long h, final long v) {
        return (h ^ v) * 0x100000001b3L + (h >>> 29);
    }
}
