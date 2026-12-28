package forge.ai;

import forge.game.GameEntity;
import forge.game.card.Card;
import forge.game.card.CardLists;
import forge.game.card.CardView;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.spellability.TargetChoices;
import forge.game.spellability.TargetRestrictions;
import forge.game.zone.ZoneType;
import org.tinylog.Logger;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Collectors;

// Heuristic: does the player have any playable action this priority window?
// Bounded by timeoutMs; FP-safe on expiry — unvisited cards are marked actionable.
public final class AvailableActions {

    private AvailableActions() {}

    /** sortByCmc: cheap-cost-first so early-exit hits faster.
     *  Battlefield isn't sorted: activation costs are per-ability, not the permanent's CMC. */
    private record ZoneScan(ZoneType zone, boolean sortByCmc) {}

    private static final List<ZoneScan> SCANS = List.of(
            new ZoneScan(ZoneType.Hand,        true),
            new ZoneScan(ZoneType.Battlefield, false),
            new ZoneScan(ZoneType.Flashback,   true),
            // TBLD starting emblems have activated abilities in the command zone
            new ZoneScan(ZoneType.Command,     false));

    /** Boolean form: early-exits on the first actionable card. */
    public static boolean compute(Player player, long timeoutMs) {
        return withAiController(player, () -> !walk(player, timeoutMs, true).isEmpty());
    }

    /** Set form: walks every card so highlight consumers can mark the actionable subset. */
    public static Set<CardView> collectActionable(Player player, long timeoutMs) {
        return withAiController(player, () -> walk(player, timeoutMs, false));
    }

    /** Run the predictive sweep under an AI controller so cost-adjustment chooseX
     *  dispatches don't prompt (mirrors InputPayMana auto-pay). */
    private static <T> T withAiController(Player player, Supplier<T> body) {
        AtomicReference<T> result = new AtomicReference<>();
        player.runWithController(
                () -> result.set(body.get()),
                new PlayerControllerAi(player.getGame(), player, player.getOriginalLobbyPlayer()));
        return result.get();
    }

    // Nothing in the game changes during the walk, so the player's mana sources are worked out once for all the cards
    // (Brett, 2026-12-27: with a big hand and many Myr, each priority prompt took seconds)
    private static Set<CardView> walk(Player player, long timeoutMs, boolean earlyExit) {
        return ComputerUtilMana.withSourcesWorkedOutOnce(() -> walkNow(player, timeoutMs, earlyExit));
    }

    private static Set<CardView> walkNow(Player player, long timeoutMs, boolean earlyExit) {
        long deadlineNanos = System.nanoTime() + timeoutMs * 1_000_000L;
        Set<CardView> actionable = new HashSet<>();
        Set<CardView> visited = new HashSet<>();

        for (ZoneScan scan : SCANS) {
            Iterable<Card> cards = scan.sortByCmc()
                    ? sortedCardsIn(player, scan.zone())
                    : player.getCardsIn(scan.zone());
            for (Card card : cards) {
                if (checkTimeout(deadlineNanos, timeoutMs)) {
                    addUnvisited(actionable, visited, player);
                    return actionable;
                }
                CardView cv = card.getView();
                visited.add(cv);
                if (cardHasActionable(card, player)) {
                    actionable.add(cv);
                    if (earlyExit) return actionable;
                }
            }
        }
        // abilities that any player may activate, on the other players' permanents
        for (Player other : player.getAllOtherPlayers()) {
            for (Card card : other.getCardsIn(ZoneType.Battlefield)) {
                if (checkTimeout(deadlineNanos, timeoutMs)) {
                    actionable.add(card.getView());
                    return actionable;
                }
                if (cardHasActionable(card, player)) {
                    actionable.add(card.getView());
                    if (earlyExit) return actionable;
                }
            }
        }
        return actionable;
    }

    // Land plays come through with no cost, no targets; spells and activated abilities (incl.
    // hand-activations like Channel) all hit the same shape: not a mana ability, allowed (checkRestrictions: "can't cast" statics
    // such as Wealthy Prelate's, which canPlay() ignores), affordable, targetable.
    private static boolean cardHasActionable(Card card, Player player) {
        for (SpellAbility sa : card.getAllPossibleAbilities(player, true)) {
            if (!sa.isManaAbility() && sa.checkRestrictions(player) && canAfford(sa, player)
                    && ComputerUtilAbility.isFullyTargetable(sa)) {
                return true;
            }
        }
        return false;
    }

    /** Timeout fallback: mark only the cards we never got to evaluate (FP-safe).
     *  Cards we visited and ruled out keep their determination. */
    private static void addUnvisited(Set<CardView> actionable, Set<CardView> visited, Player player) {
        for (ZoneScan scan : SCANS) {
            for (Card c : player.getCardsIn(scan.zone())) {
                CardView cv = c.getView();
                if (!visited.contains(cv)) actionable.add(cv);
            }
        }
    }

    // Sort cheap cards first so cheap-to-validate matches early-exit
    private static Iterable<Card> sortedCardsIn(Player player, ZoneType zone) {
        return player.getCardsIn(zone).stream().sorted(CardLists.CmcComparator).collect(Collectors.toList());
    }

    private static boolean canAfford(SpellAbility sa, Player player) {
        if (sa.getPayCosts() == null || !sa.getPayCosts().hasManaCost()) {
            return true;
        }
        // TODO include RemoveDeck:All when they weren't used
        return ComputerUtilMana.canPayManaCostAsPerson(sa, player, 0, false) || canAffordWithTargets(sa, player);
    }

    /**
     * TBLD (Brett, 2026-11-28, Battlefield Thaumaturge): some cost reductions depend on what the spell targets ("costs 1 less for
     * each creature it targets"), and nothing is targeted while looking for plays. When the cost isn't payable as it is, try it as
     * if the most the spell can target were targeted, creatures first, so a spell that would be affordable once its targets are
     * chosen counts as a play (and is highlighted, and isn't passed over by auto-pass).
     */
    private static boolean canAffordWithTargets(SpellAbility sa, Player player) {
        if (!sa.usesTargeting() || sa.getTargetRestrictions() == null || sa.getActivatingPlayer() == null) {
            return false;
        }
        final TargetRestrictions tr = sa.getTargetRestrictions();
        final List<GameEntity> candidates = tr.getAllCandidates(sa);
        final int most = Math.min(candidates.size(), tr.getMaxTargets(sa.getHostCard(), sa));
        if (most < 1) {
            return false;
        }
        candidates.sort(Comparator.comparing((GameEntity e) -> !(e instanceof Card c && c.isCreature())));
        final TargetChoices before = sa.getTargets();
        try {
            sa.resetTargets();
            for (int i = 0; i < most; i++) {
                sa.getTargets().add(candidates.get(i));
            }
            return ComputerUtilMana.canPayManaCostAsPerson(sa, player, 0, false);
        } finally {
            sa.setTargets(before);
        }
    }

    private static boolean checkTimeout(long deadlineNanos, long timeoutMs) {
        if (System.nanoTime() < deadlineNanos) {
            return false;
        }
        Logger.warn("AvailableActions: heuristic timed out after {}ms; returning true.", timeoutMs);
        return true;
    }
}
