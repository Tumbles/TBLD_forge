package forge.ai;

import java.util.List;

import forge.game.Game;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.tbld.TbldReplay;

/**
 * TumbleBot's slowdown, so that people can follow its plays (Brett, 2026-12-30). Before each play TumbleBot asks
 * {@link #millisBefore} how long to wait, and waits that long before making the play, with its timer running. Time it spent
 * deciding counts toward the wait. New rules about the slowdown go in {@link #millisBefore}.
 */
public final class TumbleBotPace {
    /** Whether TumbleBot waits at all. Only the tests switch it off. */
    public static volatile boolean waits = true;

    /** At most eight plays per second (Brett, 2026-12-16). */
    static final int PLAY_MILLIS = 125;
    /** A decision after a pass with the stack empty: a pause in the new phase (Brett, 2026-12-16). */
    static final int AFTER_PASS_MILLIS = 250;
    /** Observed games: a pass with nothing on the stack waits like a person who is passed for automatically (the client's 0.2 seconds). */
    static final int OBSERVED_EMPTY_STACK_PASS_MILLIS = 200;

    private final Player ai;
    /** The last pass was with the stack empty, and nothing has been slowed since. */
    private boolean afterPass;

    TumbleBotPace(final Player ai) {
        this.ai = ai;
    }

    /**
     * The rules: how long this decision takes at least, in milliseconds.
     *
     * @param play what TumbleBot is about to do; empty for a pass
     * @param afterPass whether it follows a pass with the stack empty
     */
    public static int millisBefore(final Player ai, final List<SpellAbility> play, final boolean afterPass) {
        // (Brett, 2026-12-30) tapping for mana
        if (tapsForMana(play)) {
            return 0;
        }
        if (afterPass) {
            return AFTER_PASS_MILLIS;
        }
        return play.isEmpty() ? 0 : PLAY_MILLIS; // (Brett, 2026-12-16) a pass is not slowed itself
    }

    /**
     * Observed games (Brett, 2026-12-31) take away TumbleBot's exemption from the pauses a person gets: a pass over a spell or
     * ability on the stack waits 0.4 seconds the first time this turn for that spell or ability and 0.3 after that, and a pass
     * with the stack empty waits 0.2. A play is not a pass: it only marks the top of the stack as seen, as in other games.
     */
    private int observedPassMillis(final List<SpellAbility> play) {
        final Game game = ai.getGame();
        if (!play.isEmpty()) {
            game.getTbldStackPauses().noPause(game, ai);
            return 0;
        }
        return game.getStack().isEmpty() ? OBSERVED_EMPTY_STACK_PASS_MILLIS : game.getTbldStackPauses().pause(game);
    }

    private static boolean tapsForMana(final List<SpellAbility> play) {
        return !play.isEmpty() && play.stream().allMatch(sa -> sa.isManaAbility() && sa.getPayCosts() != null && sa.getPayCosts().hasTapCost());
    }

    /** Waits before {@code chosen} is made; {@code start} is when TumbleBot began deciding, in {@link System#nanoTime}. */
    void waitBefore(final List<SpellAbility> chosen, final long start) {
        final List<SpellAbility> play = chosen == null ? List.of() : chosen;
        int millis = millisBefore(ai, play, afterPass);
        if (ai.getGame().isTbldObserved()) {
            millis = Math.max(millis, observedPassMillis(play));
        }
        if (!tapsForMana(play)) { // the pause in a new phase comes before the first play that isn't tapping for mana
            afterPass = play.isEmpty() && ai.getGame().getStack().isEmpty();
        }
        final long left = millis * 1_000_000L - (System.nanoTime() - start);
        if (left <= 0 || !waits || !isLive(ai.getGame())) {
            return;
        }
        try {
            Thread.sleep(left / 1_000_000L, (int) (left % 1_000_000L));
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Not a game the AI only thinks through, nor one being rebuilt after a restart. */
    private static boolean isLive(final Game game) {
        final TbldReplay replay = game.getTbldReplay();
        return !game.isSimulationCopy() && (replay == null || !replay.isReplaying());
    }
}
