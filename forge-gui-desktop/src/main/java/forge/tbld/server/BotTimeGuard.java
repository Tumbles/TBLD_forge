package forge.tbld.server;

import java.util.ArrayDeque;

/**
 * The safety rule for TumbleBot comboing off or stuck in a loop (Brett, 2026-12-19): when, within the last 6 minutes, a player
 * spent 5 of them controlled by TumbleBot with their timer running, that player concedes the game. One guard per seat; the match
 * feeds it each tick the seat's timer ran while TumbleBot controlled it.
 */
final class BotTimeGuard {
    static final long WINDOW_MILLIS = 6 * 60_000L;
    static final long LIMIT_MILLIS = 5 * 60_000L;

    /** {time the stretch ended, its length}, oldest first. */
    private final ArrayDeque<long[]> stretches = new ArrayDeque<>();

    /** Records {@code millis} of timer-running, TumbleBot-controlled time ending at {@code now}; true once the limit is reached. */
    boolean add(final long now, final long millis) {
        if (millis > 0) {
            stretches.addLast(new long[] {now, millis});
        }
        // Only what falls inside the window counts; a stretch that straddles its start counts in part
        long inside = 0;
        while (!stretches.isEmpty() && stretches.peekFirst()[0] <= now - WINDOW_MILLIS - stretches.peekFirst()[1]) {
            stretches.removeFirst();
        }
        for (final long[] s : stretches) {
            final long start = s[0] - s[1];
            inside += Math.min(s[1], s[0] - Math.max(start, now - WINDOW_MILLIS));
        }
        return inside >= LIMIT_MILLIS;
    }

    /** A new game starts from nothing. */
    void reset() {
        stretches.clear();
    }
}
