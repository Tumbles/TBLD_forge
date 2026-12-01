package forge.game.tbld;

import forge.game.card.Card;
import forge.game.card.CounterEnumType;
import forge.game.player.Player;
import forge.game.player.PlayerCollection;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/**
 * TBLD luck counters: "Before you flip a coin or roll a die, you may pay a luck counter to choose the result."
 * A coin flip is treated as a two-sided roll whose result 1 is a win (heads for a flip without a call) and 2 a loss
 * (tails). Beggars Ace ("Once each turn, after you flip a coin or roll a die, you may ignore the flip or roll and have
 * an opponent choose the result. If you do, you get a luck counter.") is a card with {@code SVar:TbldIgnoreResult:True}.
 */
public final class TbldLuck {
    private static final String IGNORE_SVAR = "TbldIgnoreResult";
    private static final String USED_SVAR = "TbldIgnoreResultTurn";

    private TbldLuck() {
    }

    /** Before a die roll (or a flip, sides 2): the result chosen by paying a luck counter, or null. */
    public static Integer beforeRoll(final Player p, final SpellAbility sa, final int sides, final String what) {
        if (p.getCounters(CounterEnumType.LUCK) < 1) {
            return null;
        }
        final Integer r = p.getController().chooseLuckResult(sa, sides, what);
        if (r == null) {
            return null;
        }
        p.subtractCounter(CounterEnumType.LUCK, 1, p);
        final int result = Math.max(1, Math.min(sides, r));
        p.getGame().getGameLog().add(forge.game.GameLogEntryType.STACK_RESOLVE,
                p + " pays a luck counter and chooses the result of the " + what + ": " + describe(result, sides));
        return result;
    }

    /** Before a coin flip: true (win or heads) or false chosen with a luck counter, or null. */
    public static Boolean beforeFlip(final Player p, final SpellAbility sa, final boolean call) {
        final Integer r = beforeRoll(p, sa, 2, call ? "coin flip" : "coin flip (heads or tails)");
        return r == null ? null : r == 1;
    }

    /** After a die roll (or a flip, sides 2): the result, or the one an opponent chose when the roller ignored it (Beggars Ace). */
    public static int afterRoll(final Player p, final SpellAbility sa, final int sides, final int result, final String what) {
        final int turn = p.getGame().getPhaseHandler().getTurn();
        for (final Card c : p.getCardsIn(ZoneType.Battlefield)) {
            if (!c.hasSVar(IGNORE_SVAR) || String.valueOf(turn).equals(c.getSVar(USED_SVAR))) {
                continue;
            }
            final PlayerCollection opps = p.getOpponents();
            if (opps.isEmpty() || !p.getController().confirmIgnoreResult(sa, c, sides, result)) {
                continue;
            }
            c.setSVar(USED_SVAR, String.valueOf(turn));
            final Player chooser = opps.size() == 1 ? opps.get(0)
                    : p.getController().chooseSingleEntityForEffect(opps, sa, "Choose an opponent to choose the result", null);
            final int r = Math.max(1, Math.min(sides, chooser.getController().chooseResultForOther(sa, p, sides, what)));
            p.addCounterInternal(CounterEnumType.LUCK, 1, p, true, null, null);
            p.getGame().getGameLog().add(forge.game.GameLogEntryType.STACK_RESOLVE, p + " ignores the " + what + " (" + c.getName()
                    + "); " + chooser + " chooses " + describe(r, sides) + ", and " + p + " gets a luck counter");
            return r;
        }
        return result;
    }

    /** After a coin flip: the result (true = win or heads), or the one an opponent chose. */
    public static boolean afterFlip(final Player p, final SpellAbility sa, final boolean won) {
        return afterRoll(p, sa, 2, won ? 1 : 2, "coin flip") == 1;
    }

    public static String describe(final int result, final int sides) {
        return sides == 2 && result == 1 ? "win (heads)" : sides == 2 ? "lose (tails)" : String.valueOf(result);
    }
}
