package forge.game.tbld;

import forge.game.player.Player;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Whose decision the game is waiting for, when an AI is making it, and for how long: a timer runs for the player making a
 * decision, whoever has priority (Brett, 2026-12-21). People are seen by their open inputs and questions; the AI decides
 * inside calls of its controller on the game thread, each of which is bracketed by {@link #enter} and {@link #exit}.
 */
public final class TbldDecisionClock {
    private final ArrayDeque<Player> deciding = new ArrayDeque<>();
    private final Map<Player, Long> spent = new HashMap<>();
    private long since;

    public synchronized void enter(final Player p) {
        charge();
        deciding.push(p);
    }

    public synchronized void exit() {
        charge();
        deciding.pop();
    }

    /** The player whose AI is deciding now, or null. */
    public synchronized Player deciding() {
        return deciding.peek();
    }

    /** Nanoseconds each player's AI has spent deciding since the last call, a decision still being made included. */
    public synchronized Map<Player, Long> drain() {
        charge();
        final Map<Player, Long> result = new HashMap<>(spent);
        spent.clear();
        return result;
    }

    private void charge() {
        final long now = System.nanoTime();
        final Player p = deciding.peek();
        if (p != null) {
            spent.merge(p, now - since, Long::sum);
        }
        since = now;
    }
}
