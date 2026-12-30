package forge.ai;

import java.util.List;

import forge.game.Game;
import forge.game.phase.PhaseHandler;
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
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        // (Brett, 2026-12-29) in its own main phase while it qualifies for the Myr Galvanizer combo
        if (ph.isPlayerTurn(ai) && MyrComboAi.galvanizerComboTurn(ai.getGame())) {
            return 0;
        }
        // (Brett, 2026-12-30) tapping for mana
        if (tapsForMana(play)) {
            return 0;
        }
        if (afterPass) {
            return AFTER_PASS_MILLIS;
        }
        return play.isEmpty() ? 0 : PLAY_MILLIS; // (Brett, 2026-12-16) a pass is not slowed itself
    }

    private static boolean tapsForMana(final List<SpellAbility> play) {
        return !play.isEmpty() && play.stream().allMatch(sa -> sa.isManaAbility() && sa.getPayCosts() != null && sa.getPayCosts().hasTapCost());
    }

    /** Waits before {@code chosen} is made; {@code start} is when TumbleBot began deciding, in {@link System#nanoTime}. */
    void waitBefore(final List<SpellAbility> chosen, final long start) {
        final List<SpellAbility> play = chosen == null ? List.of() : chosen;
        final int millis = millisBefore(ai, play, afterPass);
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
