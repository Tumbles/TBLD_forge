package forge.player;

import java.util.List;

import forge.game.Game;
import forge.game.ability.AbilityUtils;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardCollectionView;
import forge.game.card.CardLists;
import forge.game.card.CardPredicates;
import forge.game.cost.Cost;
import forge.game.cost.CostDiscard;
import forge.game.cost.CostExile;
import forge.game.cost.CostGainLife;
import forge.game.cost.CostPart;
import forge.game.cost.CostPartMana;
import forge.game.cost.CostPayLife;
import forge.game.cost.CostPutCounter;
import forge.game.cost.CostSacrifice;
import forge.game.cost.CostTap;
import forge.game.cost.CostUntap;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.SpellAbilityRestriction;
import forge.game.staticability.StaticAbilityAdditionalActivations;
import forge.game.staticability.StaticAbilityCantBeCast;
import forge.game.staticability.StaticAbilityCantGainLosePayLife;
import forge.game.staticability.StaticAbilityCastWithFlash;
import forge.game.staticability.StaticAbilityNumLoyaltyAct;
import forge.game.zone.ZoneType;

/**
 * Whether a rule or effect forbids an option: summoning sickness, "can't be cast or activated", "can't sacrifice" (or
 * discard, exile, pay life, get counters) for something the cost asks for. An option that is only unaffordable (not enough
 * mana, nothing to sacrifice or discard, too little life) is not blocked (Brett, 2026-12-21: the option popups stripe the
 * blocked ones). Timing and an already tapped permanent don't count either.
 * <p>
 * An option is untimely when the rules don't allow it at this moment (sorcery speed, your turn or a phase only) or it has
 * used up its activations (once each turn, one loyalty ability, the land play): those are faded.
 * <p>
 * Separately, an option is short when a part of its cost that isn't mana can't be paid for any reason (nothing to discard or
 * sacrifice, too little energy, already tapped): those get a dashed border.
 */
public final class TbldBlockedOptions {
    private TbldBlockedOptions() {
    }

    public static boolean isBlocked(final SpellAbility sa, final Player player) {
        final Card source = sa.getHostCard();
        if (source == null) {
            return false;
        }
        if (sa.getActivatingPlayer() == null) {
            sa.setActivatingPlayer(player);
        }
        final Game game = player.getGame();
        if (sa.isLandAbility()) {
            return StaticAbilityCantBeCast.cantPlayLandAbility(sa, alternate(sa, source), player);
        }
        if (!sa.isManaAbility() && game.getStack().isSplitSecondOnStack()) {
            return true;
        }
        if (sa.isActivatedAbility() && (sa.isSuppressed() || source.isDetained())) {
            return true;
        }
        if (!sa.checkRestrictions(alternate(sa, source), player)) {
            return true;
        }
        final Cost cost = sa.getPayCosts();
        if (cost == null) {
            return false;
        }
        for (final CostPart part : cost.getCostParts()) {
            if (forbidden(part, sa, player, source)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isShort(final SpellAbility sa, final Player player) {
        if (sa.getHostCard() == null || sa.getPayCosts() == null || sa.isLandAbility()) {
            return false;
        }
        if (sa.getActivatingPlayer() == null) {
            sa.setActivatingPlayer(player);
        }
        for (final CostPart part : sa.getPayCosts().getCostParts()) {
            if (!(part instanceof CostPartMana) && !part.canPay(sa, player, false)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isUntimely(final SpellAbility sa, final Player player) {
        final Card source = sa.getHostCard();
        final SpellAbilityRestriction rules = sa.getRestrictions();
        // A spell whose costs are being chosen, or one an effect is casting, has its moment
        if (source == null || rules == null || source.isInZone(ZoneType.Stack) || sa.isCastFromPlayEffect()) {
            return false;
        }
        if (sa.getActivatingPlayer() == null) {
            sa.setActivatingPlayer(player);
        }
        final Card card = alternate(sa, source);
        if (sa.isLandAbility()) {
            return !player.canCastSorcery() && !sa.withFlash(card, player)
                    || player.getLandsPlayedThisTurn() >= player.getMaxLandPlays() && !player.getMaxLandPlaysInfinite();
        }
        if (!sa.canCastTiming(card, player) && !StaticAbilityCastWithFlash.anyWithFlashNeedsInfo(sa, card, player)
                || !rules.checkTimingRestrictions(card, sa)) {
            return true;
        }
        if (rules.getLimitToCheck() != null
                && sa.getActivationsThisTurn() >= AbilityUtils.calculateAmount(card, rules.getLimitToCheck(), sa)) {
            return true;
        }
        if (rules.getGameLimitToCheck() != null
                && sa.getActivationsThisGame() >= AbilityUtils.calculateAmount(card, rules.getGameLimitToCheck(), sa)) {
            return true;
        }
        if (sa.isPwAbility()) {
            final int used = card.getPlaneswalkerAbilityActivated();
            int limit = StaticAbilityNumLoyaltyAct.limitIncrease(card) ? 2 : 1;
            if (used >= limit) {
                limit += StaticAbilityNumLoyaltyAct.additionalActivations(card, sa)
                        - (limit == 1 || card.planeswalkerActivationLimitUsed() ? 0 : 1);
                return used >= limit;
            }
        } else if (sa.isBoast()) {
            return sa.getActivationsThisTurn() >= StaticAbilityAdditionalActivations.getLimit(card, sa, player);
        } else if (sa.isExhaust() || sa.isPowerUp()) {
            return sa.getActivationsThisGame() >= StaticAbilityAdditionalActivations.getLimit(card, sa, player);
        }
        return false;
    }

    /**
     * A blocked, untimely or short option that belongs in a list of this card's options: it is used from where the card is,
     * by this player.
     */
    static boolean belongs(final SpellAbility sa, final Player player) {
        final Card source = sa.getHostCard();
        final SpellAbilityRestriction rules = sa.getRestrictions();
        if (source == null || rules == null) {
            return false;
        }
        if (sa.isSpell() || sa.isLandAbility() ? source.isInPlay() : !rules.checkZoneRestrictions(source, sa)) {
            return false;
        }
        if (sa.isSpell() && !rules.checkZoneRestrictions(alternate(sa, source), sa)) {
            return false;
        }
        if (!rules.checkActivatorRestrictions(source, sa)) {
            return false;
        }
        return isBlocked(sa, player) || isUntimely(sa, player)
                || isShort(sa, player) && rules.checkOtherRestrictions(source, sa, player);
    }

    private static Card alternate(final SpellAbility sa, final Card source) {
        final Card other = sa.getAlternateHost(source);
        return other == null ? source : other;
    }

    private static boolean forbidden(final CostPart part, final SpellAbility sa, final Player player, final Card source) {
        if (part instanceof CostTap || part instanceof CostUntap) {
            return source.isInPlay() && source.isAbilitySick();
        }
        if (part instanceof CostSacrifice) {
            if ("OriginalHost".equals(part.getType())) {
                final Card equipment = sa.getOriginalHost();
                return equipment != null && equipment.isInPlay() && !equipment.canBeSacrificedBy(sa, false);
            }
            if (part.payCostFromSource()) {
                return source.isInPlay() && !source.canBeSacrificedBy(sa, false);
            }
            final CardCollectionView matching = matching(player.getCardsIn(ZoneType.Battlefield), part.getType(), sa, player);
            final int allowed = CardLists.filter(matching, CardPredicates.canBeSacrificedBy(sa, false)).size();
            return tooFew(part, sa, matching.size(), allowed);
        }
        if (part instanceof CostDiscard) {
            if (player.canDiscardBy(sa, false)) {
                return false;
            }
            return part.payCostFromSource() ? source.isInZone(ZoneType.Hand) : !player.getCardsIn(ZoneType.Hand).isEmpty();
        }
        if (part instanceof CostExile exile) {
            if ("All".equals(part.getType())) {
                return false;
            }
            final List<ZoneType> from = exile.getFrom();
            if (part.payCostFromSource()) {
                return from.stream().anyMatch(source::isInZone) && !source.canExiledBy(sa, false);
            }
            final CardCollectionView zone = exile.zoneRestriction != 1 ? player.getGame().getCardsIn(from) : player.getCardsIn(from);
            final CardCollectionView matching = matching(zone, part.getType().replace("FromTopGrave", ""), sa, player);
            final int allowed = CardLists.filter(matching, CardPredicates.canExiledBy(sa, false)).size();
            return tooFew(part, sa, matching.size(), allowed);
        }
        if (part instanceof CostPayLife) {
            return part.getAbilityAmount(sa) > 0 && (StaticAbilityCantGainLosePayLife.anyCantPayLife(player, false, sa)
                    || StaticAbilityCantGainLosePayLife.anyCantLoseLife(player));
        }
        if (part instanceof CostGainLife) {
            return !part.canPay(sa, player, false);
        }
        if (part instanceof CostPutCounter put && part.payCostFromSource()) {
            return source.isInPlay() && part.getAbilityAmount(sa) > 0 && !source.canReceiveCounters(put.getCounter());
        }
        return false;
    }

    private static CardCollectionView matching(final CardCollectionView cards, final String type, final SpellAbility sa,
            final Player player) {
        return type.contains("X") ? new CardCollection(cards)
                : CardLists.getValidCards(cards, type.split("\\+WithDifferentNames")[0].split(";"), player, sa.getHostCard(), sa);
    }

    /** Enough cards of the kind are there, and the rules let too few of them be used. */
    private static boolean tooFew(final CostPart part, final SpellAbility sa, final int there, final int allowed) {
        if ("All".equalsIgnoreCase(part.getAmount())) {
            return allowed < there;
        }
        final int needed = part.getAbilityAmount(sa);
        return allowed < needed && there >= needed;
    }
}
