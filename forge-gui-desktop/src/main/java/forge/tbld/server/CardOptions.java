package forge.tbld.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import forge.game.GameActionUtil;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.spellability.OptionalCost;
import forge.game.spellability.OptionalCostValue;
import forge.game.spellability.SpellAbility;

/**
 * The ways a person can use a card from a button on it: cast it (normally or for an alternative cost: flashback, foretold,
 * escape, reflex, "you may cast it from exile" ...), play it as a land, use one of its abilities (cycling, channel, a
 * permanent's ability) or one of its mana abilities. The client is told each option's {@link #key}; a click names the key,
 * and {@link #find} looks it up among the card's options at that moment.
 * <p>
 * Why not the ability's id: the engine makes the alternative ways to cast a card afresh, with new ids, every time it is
 * asked, so the id the client was given never matches the next list (Brett, 2026-12-16: a foretold card's cost button did
 * nothing). Ids are also numbered across the whole server, so they differ when a saved game is rebuilt. The key is made only
 * from what the option is: the card's own ability it comes from (its face and text), how it is cast (the alternative cost,
 * the keyword, the effect that allows it) and what it costs.
 */
public final class CardOptions {
    private CardOptions() {
    }

    /** What the option is, the same every time the engine is asked while nothing about it changes. */
    public static String key(final SpellAbility sa) {
        final SpellAbility origin = sa.getOptionOrigin();
        final StringBuilder k = new StringBuilder();
        k.append(sa.isLandAbility() ? "land" : sa.isManaAbility() ? "mana" : sa.isSpell() ? "spell" : "ability");
        k.append('|').append(origin.getCardState() == null ? "" : origin.getCardState().getStateName());
        k.append('|').append(origin.getDescription());
        k.append('|').append(sa.getAlternativeCost() == null ? "" : sa.getAlternativeCost().name());
        k.append('|').append(sa.getKeyword() == null ? "" : sa.getKeyword().getOriginal());
        if (sa.getMayPlay() != null) {
            // The effect that lets the card be cast or played from where it is: its card and its parameters
            final Map<String, String> params = new TreeMap<>(sa.getMayPlay().getMapParams());
            k.append('|').append(sa.getMayPlay().getHostCard() == null ? -1 : sa.getMayPlay().getHostCard().getId()).append(params);
        }
        k.append('|').append(sa.getPayCosts() == null ? "" : sa.getPayCosts().toSimpleString());
        for (final OptionalCost cost : sa.getOptionalCosts()) {
            k.append('|').append(cost.name());
        }
        return Integer.toHexString(k.toString().hashCode());
    }

    /**
     * What clicking the card could do, with a spell that has optional costs listed once without them (when it can be cast so) and once
     * with each combination of them. Each settles those costs, so choosing one asks nothing more about them (Brett, 2026-12-30).
     */
    public static List<SpellAbility> uses(final Card card, final Player player) {
        final List<SpellAbility> uses = new ArrayList<>();
        for (final SpellAbility sa : card.getAllPossibleAbilities(player, true)) {
            final List<OptionalCostValue> costs = GameActionUtil.getOptionalCostValues(sa);
            if (costs.isEmpty()) {
                uses.add(sa);
                continue;
            }
            if (sa.canPlay()) {
                uses.add(GameActionUtil.decideOptionalCosts(sa, List.of()));
            }
            for (final List<OptionalCostValue> combination : GameActionUtil.optionalCostCombinations(costs)) {
                final SpellAbility way = GameActionUtil.decideOptionalCosts(sa, combination);
                if (way.canPlay()) {
                    uses.add(way);
                }
            }
        }
        return uses;
    }

    /** Every option the card offers this player now: its {@link #uses}, and its mana abilities that can be used. */
    public static List<SpellAbility> all(final Card card, final Player player) {
        final List<SpellAbility> all = uses(card, player);
        for (final SpellAbility sa : card.getManaAbilities()) {
            sa.setActivatingPlayer(player);
            if (!all.contains(sa) && sa.canPlay()) {
                all.add(sa);
            }
        }
        return all;
    }

    /** The card's option with this key, or null when the card doesn't offer it now. */
    public static SpellAbility find(final Card card, final Player player, final String key) {
        if (card == null || key == null || key.isEmpty()) {
            return null;
        }
        for (final SpellAbility sa : all(card, player)) {
            if (key.equals(key(sa))) {
                sa.setActivatingPlayer(player);
                return sa;
            }
        }
        return null;
    }
}
