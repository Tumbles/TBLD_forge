package forge.game.tbld;

import java.util.HashSet;
import java.util.Set;

import forge.game.Game;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityStackInstance;

/**
 * How long the game pauses when a player is passed for automatically with a spell or ability on the stack (Brett, 2026-12-30):
 * the full pause once per turn for the same spell or ability, by its controller, card name and ability text; a
 * shorter one after that. A player who gets priority without a pause has had the first time too, except its own controller: a player who
 * casts a spell and passes doesn't use up the pause the other player gets.
 */
public final class TbldStackPauses {
    public static final int FIRST_MILLIS = 400;
    public static final int LATER_MILLIS = 300;

    private final Set<String> had = new HashSet<>();
    private int turn = -1;

    /** The pause for passing now over the top of the stack, which then has had its first time this turn. */
    public int pause(final Game game) {
        final SpellAbilityStackInstance top = game.getStack().peek();
        if (top == null) {
            return 0;
        }
        return markHad(game, top) ? FIRST_MILLIS : LATER_MILLIS;
    }

    /** {@code player} has priority without a pause: asked what to do, or an AI. */
    public void noPause(final Game game, final Player player) {
        final SpellAbilityStackInstance top = game.getStack().peek();
        if (top != null && !player.equals(top.getActivatingPlayer())) {
            markHad(game, top);
        }
    }

    /** Whether this was its first time this turn. */
    private boolean markHad(final Game game, final SpellAbilityStackInstance top) {
        final int now = game.getPhaseHandler().getTurn();
        if (now != turn) {
            turn = now;
            had.clear();
        }
        return had.add(top.getActivatingPlayer().getId() + " " + key(top.getSpellAbility()));
    }

    private static String key(final SpellAbility sa) {
        final String name = sa.getHostCard() == null ? "" : sa.getHostCard().getName();
        return sa.isSpell() ? "spell " + name : name + ": " + sa.toUnsuppressedString();
    }
}
