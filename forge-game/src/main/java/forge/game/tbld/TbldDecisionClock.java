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
    /** Whose timer ran last. */
    private Player last;

    public synchronized void enter(final Player p) {
        charge();
        deciding.push(p);
        last = p;
    }

    /** A person is deciding: their timer is the last that ran. */
    public synchronized void personDecides(final Player p) {
        if (p != null) {
            last = p;
        }
    }

    /** Pauses the game thread; the timer that ran last runs meanwhile (Brett, 2026-12-30: somebody's timer always runs). */
    public void pause(final long millis) throws InterruptedException {
        final boolean charged;
        synchronized (this) {
            charged = last != null;
            if (charged) {
                charge();
                deciding.push(last);
            }
        }
        try {
            Thread.sleep(millis);
        } finally {
            if (charged) {
                exit();
            }
        }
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
