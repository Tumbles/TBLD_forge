package forge.ai;

import forge.card.mana.ManaAtom;
import forge.card.mana.ManaCostShard;
import forge.game.card.Card;
import forge.game.card.CardUtil;
import forge.game.cost.Cost;
import forge.game.cost.CostDiscard;
import forge.game.cost.CostExile;
import forge.game.cost.CostReturn;
import forge.game.cost.CostSacrifice;
import forge.game.cost.CostTap;
import forge.game.mana.Mana;
import forge.game.mana.ManaCostBeingPaid;
import forge.game.player.Player;
import forge.game.spellability.AbilityManaPart;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * TBLD (Brett, 2026-12-22): whether a person could possibly pay a mana cost, by the rules alone. The mana solver picks one mana
 * ability for each source and never goes back, and leaves out abilities TumbleBot wouldn't use, so its "no" isn't proof: it
 * tapped Submerged Tower for {U} and never saw that sacrificing it pays a foretell's {2}, and auto-pass ended the turn.
 * <p>
 * Every usable mana ability of every source is tried here. Whatever can't be worked out counts in the player's favour, so an
 * uncertain cost stops auto-pass rather than passing.
 */
final class ManaPossibility {

    private ManaPossibility() {}

    /** {@code amount} mana, each of any type in {@code types} ({@link ManaAtom} bits). */
    private record Yield(int amount, int types, boolean snow) {}

    private static final ZoneType[] SOURCE_ZONES = {
            ZoneType.Battlefield, ZoneType.Hand, ZoneType.Command, ZoneType.Graveyard, ZoneType.Exile};

    /** More combinations of abilities than this are not searched: the answer is then "maybe". */
    private static final int MOST_COMBINATIONS = 2000;

    /** Stands for "as often as the player likes" (a mana ability that neither taps nor uses up its source). */
    private static final int REPEATS = 20;

    static boolean mightPay(final SpellAbility sa, final Player player, final int extraMana, final boolean effect) {
        try {
            final ManaCostBeingPaid cost = ComputerUtilMana.calculateManaCost(sa.getPayCosts(), sa, player, true, extraMana, effect);
            int lifeShards = 0;
            while (cost.containsPhyrexianMana() && ComputerUtilMana.canPayLifeForManaShard(player, sa, 2 * (lifeShards + 1))) {
                cost.payPhyrexian();
                lifeShards++;
            }
            final List<ManaCostShard> shards = new ArrayList<>();
            int generic = 0;
            for (final ManaCostShard shard : cost.getUnpaidShards()) {
                if (shard == ManaCostShard.GENERIC || shard == ManaCostShard.X) {
                    generic++;
                } else {
                    shards.add(shard);
                }
            }
            if (generic == 0 && shards.isEmpty()) {
                return true;
            }
            return search(sources(sa, player), 0, new ArrayList<>(pool(sa, player)), shards, generic, new int[] {MOST_COMBINATIONS});
        } catch (final RuntimeException e) {
            return true; // couldn't be worked out, so it might be possible
        }
    }

    private static List<Yield> pool(final SpellAbility sa, final Player player) {
        final List<Yield> pool = new ArrayList<>();
        for (final Mana m : player.getManaPool()) {
            if (m.meetsManaRestrictions(sa)) {
                pool.add(new Yield(1, m.getColor() == 0 ? ManaAtom.COLORLESS : m.getColor(), m.isSnow()));
            }
        }
        return pool;
    }

    /** For each card, what each of its usable mana abilities would give. */
    private static List<List<Yield>> sources(final SpellAbility sa, final Player player) {
        final Cost saCost = sa.getPayCosts();
        final boolean sourceTaps = sa.isActivatedAbility() && saCost.hasSpecificCostType(CostTap.class);
        final List<List<Yield>> sources = new ArrayList<>();
        for (final ZoneType zone : SOURCE_ZONES) {
            for (final Card c : player.getCardsIn(zone)) {
                // the card being cast can't pay for itself, nor can a permanent that the ability itself taps
                if (c.equals(sa.getHostCard()) && (sa.isSpell() || sourceTaps)) {
                    continue;
                }
                final List<Yield> yields = new ArrayList<>();
                for (final SpellAbility ability : c.getManaAbilities()) {
                    ability.setActivatingPlayer(player);
                    if (ability.canPlay()) {
                        final Yield y = yieldOf(ability, sa, player);
                        if (y != null && !yields.contains(y)) {
                            yields.add(y);
                        }
                    }
                }
                if (!yields.isEmpty()) {
                    sources.add(yields);
                }
            }
        }
        return sources;
    }

    private static Yield yieldOf(final SpellAbility ability, final SpellAbility paidFor, final Player player) {
        SpellAbility part = ability;
        while (part != null && part.getManaPart() == null) {
            part = part.getSubAbility();
        }
        final boolean snow = ability.getHostCard().isSnow();
        int amount = 1;
        int types = 0;
        if (part != null) {
            final AbilityManaPart mp = part.getManaPart();
            if (!mp.meetsManaRestrictions(paidFor)) {
                return null;
            }
            if (mp.choosesColorOnResolution(part)) {
                for (final int chosen : mp.amountsIfChosen(part)) {
                    amount = Math.max(amount, chosen);
                }
            } else {
                amount = part.amountOfManaGenerated(true);
            }
        }
        for (final String color : CardUtil.canProduce(6, ability, new HashSet<>())) {
            types |= ManaAtom.fromName(color);
        }
        if (ability.canProduce("C")) {
            types |= ManaAtom.COLORLESS;
        }
        try {
            // mana added by replacement effects and "tapped for mana" triggers
            final String predicted = ComputerUtilMana.predictMana(ability, player, ManaCostShard.GENERIC).trim();
            if (!predicted.isEmpty()) {
                final String[] produced = predicted.split(" ");
                amount = Math.max(amount, produced.length);
                for (final String mana : produced) {
                    types |= ManaAtom.fromName(mana);
                }
            }
        } catch (final RuntimeException e) {
            types = 0;
            amount = Math.max(amount, 2);
        }
        if (types == 0) {
            types = ManaAtom.ALL_MANA_TYPES; // unknown what it makes
        }
        final Cost cost = ability.getPayCosts();
        if (cost.hasManaCost()) {
            amount -= cost.getTotalMana().getCMC(); // a filter: what it adds over what it takes
        } else if (!cost.hasTapCost() && !usesUpItsSource(cost)) {
            amount *= REPEATS;
        }
        return amount > 0 ? new Yield(amount, types, snow) : null;
    }

    private static boolean usesUpItsSource(final Cost cost) {
        // sacrificed, exiled (the Player Two emblem), returned or discarded
        return cost.getCostParts().stream().anyMatch(p -> (p instanceof CostSacrifice || p instanceof CostExile
                || p instanceof CostReturn || p instanceof CostDiscard) && p.payCostFromSource());
    }

    /** Picks one ability for each source; {@code combinations} counts down the sets tried. */
    private static boolean search(final List<List<Yield>> sources, final int next, final List<Yield> chosen,
                                  final List<ManaCostShard> shards, final int generic, final int[] combinations) {
        if (next == sources.size()) {
            if (--combinations[0] < 0) {
                return true; // too many to try them all
            }
            final List<Yield> units = new ArrayList<>();
            for (final Yield y : chosen) {
                for (int i = 0; i < Math.min(y.amount(), 60); i++) {
                    units.add(y);
                }
            }
            return assign(units, new boolean[units.size()], 0, shards, 0, generic);
        }
        for (final Yield y : sources.get(next)) {
            chosen.add(y);
            final boolean found = search(sources, next + 1, chosen, shards, generic, combinations);
            chosen.remove(chosen.size() - 1);
            if (found) {
                return true;
            }
        }
        return false;
    }

    /** Whether the units can pay every shard and then the generic part. */
    private static boolean assign(final List<Yield> units, final boolean[] used, final int usedCount,
                                  final List<ManaCostShard> shards, final int index, final int generic) {
        if (index == shards.size()) {
            return units.size() - usedCount >= generic;
        }
        final ManaCostShard shard = shards.get(index);
        final List<Yield> tried = new ArrayList<>();
        for (int i = 0; i < used.length; i++) {
            final Yield unit = units.get(i);
            if (used[i] || tried.contains(unit) || !pays(unit, shard)) {
                continue;
            }
            tried.add(unit);
            used[i] = true;
            final boolean found = assign(units, used, usedCount + 1, shards, index + 1, generic);
            used[i] = false;
            if (found) {
                return true;
            }
        }
        // {2/W} paid with two of anything
        return shard.isOr2Generic() && assign(units, used, usedCount, shards, index + 1, generic + 2);
    }

    private static boolean pays(final Yield unit, final ManaCostShard shard) {
        if (shard.isSnow()) {
            return unit.snow();
        }
        for (final byte type : ManaAtom.MANATYPES) {
            if ((unit.types() & type) != 0 && shard.canBePaidWithManaOfColor(type)
                    && (!shard.isOr2Generic() || shard.isColor(type))) {
                return true;
            }
        }
        return false;
    }
}
