package forge.game.tbld;

import forge.game.player.Player;
import forge.game.zone.ZoneType;

/**
 * What the human and the AI controllers share of "Auto-pass: If only mana abilities" (Brett, 2026-12-31: TumbleBot always has it on).
 */
public final class TbldAutoPass {
    private TbldAutoPass() {
    }

    /**
     * With an empty stack, mana in the pool (or Hold priority on) counts as a stop in the current step, on either player's turn, over
     * every auto-pass, yield and skipped phase, so floating mana is never passed away unseen: the pool empties when the step ends.
     * With something on the stack passing only resolves it and the pool stays, so neither is a stop (Brett, 2026-12-29).
     */
    public static boolean stopsInThisStep(final Player p, final boolean holdPriority) {
        if (p == null || !p.getGame().getStack().isEmpty()) {
            return false;
        }
        return !p.getManaPool().isEmpty() || holdPriority;
    }

    /** The time the sweep for the player's available actions may take: 50 ms a card in hand, play and flashback, from 50 ms to 1.5 s. */
    public static long defaultAvailableActionsBudgetMs(final Player p) {
        final int cardCount = p.getCardsIn(ZoneType.Hand).size()
                + p.getCardsIn(ZoneType.Battlefield).size()
                + p.getCardsIn(ZoneType.Flashback).size();
        return Math.min(1500L, Math.max(50L, 50L * cardCount));
    }
}
