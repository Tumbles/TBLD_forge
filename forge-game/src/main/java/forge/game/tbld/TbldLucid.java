package forge.game.tbld;

import forge.game.player.Player;

/**
 * TBLD lucid: "You're lucid as long as an effect caused you to look at a card from your library or reveal a card from
 * anywhere this turn." Effects report looks and reveals here; {@code Count$Lucid.<if lucid>.<if not>} reads it.
 */
public final class TbldLucid {
    private TbldLucid() {
    }

    /** {@code looker} looked at cards from {@code libraryOwner}'s library (only their own library counts). */
    public static void lookedAtLibrary(final Player looker, final Player libraryOwner) {
        if (looker != null && looker.equals(libraryOwner)) {
            looker.setLucid(true);
        }
    }

    /** True on the game thread while a reveal goes to every player (not a look that only one player gets). */
    public static final ThreadLocal<Boolean> PUBLIC_REVEAL = ThreadLocal.withInitial(() -> false);

    /** {@code revealer} revealed cards from any zone. */
    public static void revealed(final Player revealer) {
        if (revealer != null) {
            revealer.setLucid(true);
        }
    }
}
