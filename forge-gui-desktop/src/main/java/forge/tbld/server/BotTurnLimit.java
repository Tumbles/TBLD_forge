package forge.tbld.server;

/**
 * The TumbleBot button's limit in competitive games (Brett, 2026-12-29): once a player has switched it on in a game, it is
 * switched off and locked for the rest of that game as soon as both an opponent's turn and their own turn have ended. The turn
 * in progress when it was first switched on counts, and a run of extra turns counts as one turn: a turn ends here only when the
 * next one belongs to the other player. One per seat per game, game thread only.
 */
final class BotTurnLimit {
    private Object turnOwner;
    private boolean used, ownEnded, opponentEnded;

    /** The player switched TumbleBot on. */
    void switchedOn() {
        used = true;
    }

    /** Whose turn it is now ({@code own}: this seat's player's). Returns {@link #isLocked}. */
    boolean turnOf(final Object owner, final Object own) {
        if (owner != null && owner != turnOwner) {
            if (used && turnOwner != null) {
                if (turnOwner == own) {
                    ownEnded = true;
                } else {
                    opponentEnded = true;
                }
            }
            turnOwner = owner;
        }
        return isLocked();
    }

    boolean isLocked() {
        return ownEnded && opponentEnded;
    }
}
