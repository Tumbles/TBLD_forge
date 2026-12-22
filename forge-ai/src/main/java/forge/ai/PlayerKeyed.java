package forge.ai;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import forge.game.Game;
import forge.game.player.Player;

/**
 * A value kept for each player of each game. A player's id is its place in its own game (0, 1), and players are equal when
 * their ids are, so a {@code Map<Player, V>} gave two games running at once (or a finished game not yet collected) the same
 * entry. Here the game is the first key (by identity, weakly held), then the player's id.
 */
final class PlayerKeyed<V> {
    private final Map<Game, Map<Integer, V>> byGame = new WeakHashMap<>();

    synchronized V get(final Player p) {
        final Map<Integer, V> m = byGame.get(p.getGame());
        return m == null ? null : m.get(p.getId());
    }

    synchronized void put(final Player p, final V value) {
        byGame.computeIfAbsent(p.getGame(), g -> new HashMap<>()).put(p.getId(), value);
    }

    synchronized void remove(final Player p) {
        final Map<Integer, V> m = byGame.get(p.getGame());
        if (m != null) {
            m.remove(p.getId());
        }
    }
}
