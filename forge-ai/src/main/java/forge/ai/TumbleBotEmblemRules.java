package forge.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import forge.game.Game;
import forge.game.card.Card;
import forge.game.combat.CombatUtil;
import forge.game.keyword.Keyword;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/**
 * TBLD (Brett, 2026-12-31): when TumbleBot may activate the Player Three emblem ("Exile this: take an extra turn after this one, and
 * skip your next normal turn"). It may only while at least one criterion of the list holds. Applies to every deck; a decklist can add
 * criteria of its own in {@link #decklistCriteria} (none yet), the same way the Galvanizer Combo decklist adds its own rules elsewhere.
 * Only TumbleBot's own decisions are affected, never a person's emblem or what is highlighted for them.
 */
public final class TumbleBotEmblemRules {

    public static final String EMBLEM = "Player Three";

    /** One way of satisfying the rule. Add new ones to {@link #GENERAL} (every deck) or {@link #decklistCriteria} (one decklist). */
    public record Criterion(String name, Predicate<Player> holds) {
    }

    /** TumbleBot already has an extra turn waiting to be taken. */
    public static final Criterion EXTRA_TURN_BANKED = new Criterion("an extra turn is banked",
            ai -> ai.getGame().getPhaseHandler().getExtraTurnsBanked(ai) >= 1);

    /**
     * Its own end step with an empty stack, it attacked this turn, and an extra turn started now would let it attack an opponent for
     * lethal straight away.
     */
    public static final Criterion END_STEP_LETHAL_EXTRA_TURN = new Criterion("end step, empty stack, attacked, extra turn would be lethal",
            ai -> {
                final Game game = ai.getGame();
                final PhaseHandler ph = game.getPhaseHandler();
                return ph.is(PhaseType.END_OF_TURN, ai) && game.getStack().isEmpty()
                        && !ai.getCreaturesAttackedThisTurn().isEmpty() && lethalAtStartOfExtraTurn(ai);
            });

    /** Criteria for every deck. At least one must hold. */
    private static final List<Criterion> GENERAL = List.of(EXTRA_TURN_BANKED, END_STEP_LETHAL_EXTRA_TURN);

    /** Criteria only some decklists add, on top of {@link #GENERAL}. None yet. */
    private static List<Criterion> decklistCriteria(final Player ai) {
        return List.of();
    }

    private TumbleBotEmblemRules() {
    }

    private static List<Criterion> criteria(final Player ai) {
        final List<Criterion> all = new ArrayList<>(GENERAL);
        all.addAll(decklistCriteria(ai));
        return all;
    }

    private static boolean isThePlayerThreeActivation(final SpellAbility sa) {
        final Card host = sa == null ? null : sa.getHostCard();
        return host != null && host.isEmblem() && EMBLEM.equals(host.getName()) && sa.isActivatedAbility();
    }

    /** Whether TumbleBot may not activate {@code sa} now (checked in AiController.canPlaySa). */
    public static boolean forbids(final Player ai, final SpellAbility sa) {
        if (!isThePlayerThreeActivation(sa) || !ComputerUtilMana.usesAiPolicy(ai)) {
            return false;
        }
        for (final Criterion c : criteria(ai)) {
            if (c.holds().test(ai)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ the lethal prediction

    /**
     * Whether, at the start of an extra turn taken now (after its untap step), TumbleBot's creatures that could attack would deal lethal
     * damage to some single opponent through that opponent's possible blockers. Public information only; the opponent's tapped
     * creatures stay tapped (they do not untap in TumbleBot's turn). Ignores pump that ends this turn, life gain, tricks and
     * damage prevention beyond what {@code damageIfUnblocked} counts.
     */
    static boolean lethalAtStartOfExtraTurn(final Player ai) {
        for (final Player opp : ai.getOpponents()) {
            if (opp.isInGame() && lethalAgainst(ai, opp)) {
                return true;
            }
        }
        return false;
    }

    private static boolean lethalAgainst(final Player ai, final Player opp) {
        final List<Card> attackers = new ArrayList<>();
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (!c.isCreature() || c.isPhasedOut()) {
                continue;
            }
            // untaps in the extra turn's untap step, unless something keeps it tapped; summoning sickness is over by then
            if (c.isTapped() && !c.canUntap(ai, true)) {
                continue;
            }
            if (CombatUtil.canAttackNextTurn(c, opp)) {
                attackers.add(c);
            }
        }
        final List<Card> blockers = new ArrayList<>();
        for (final Card b : opp.getCreaturesInPlay()) {
            if (CombatUtil.canBlock(b)) {
                blockers.add(b);
            }
        }
        final List<int[]> dmg = new ArrayList<>(); // {index in attackers, damage}
        int total = 0;
        for (int i = 0; i < attackers.size(); i++) {
            final int d = ComputerUtilCombat.damageIfUnblocked(attackers.get(i), opp, null, false);
            if (d > 0) {
                dmg.add(new int[] { i, d });
                total += d;
            }
        }
        if (total < opp.getLife()) {
            return false; // not even unblocked
        }
        // how many attackers each blocker could block: the least flexible blockers are used first
        final int[] flex = new int[blockers.size()];
        for (int b = 0; b < blockers.size(); b++) {
            for (final int[] a : dmg) {
                if (CombatUtil.canBlock(attackers.get(a[0]), blockers.get(b))) {
                    flex[b]++;
                }
            }
        }
        dmg.sort((x, y) -> y[1] - x[1]); // the opponent blocks the biggest attackers first
        final boolean[] used = new boolean[blockers.size()];
        int through = 0;
        for (final int[] a : dmg) {
            final Card attacker = attackers.get(a[0]);
            int needed = 0;
            for (int n = 1; n <= 3 && needed == 0; n++) {
                if (CombatUtil.canAttackerBeBlockedWithAmount(attacker, n, opp)) {
                    needed = n;
                }
            }
            final List<Integer> picks = new ArrayList<>();
            if (needed > 0) {
                for (int b = 0; b < blockers.size(); b++) {
                    if (!used[b] && CombatUtil.canBlock(attacker, blockers.get(b))) {
                        picks.add(b);
                    }
                }
                picks.sort((x, y) -> flex[x] - flex[y]);
            }
            if (needed == 0 || picks.size() < needed) {
                through += a[1]; // can't be blocked (or not enough blockers for it)
                continue;
            }
            int toughness = 0;
            for (int k = 0; k < needed; k++) {
                used[picks.get(k)] = true;
                toughness += Math.max(0, blockers.get(picks.get(k)).getNetToughness());
            }
            if (attacker.hasKeyword(Keyword.TRAMPLE)) {
                through += Math.max(0, a[1] - toughness);
            }
        }
        return through >= opp.getLife();
    }
}
