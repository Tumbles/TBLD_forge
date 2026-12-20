package forge.ai;

import java.util.function.Predicate;

import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/**
 * TBLD (Brett, 2026-12-18): how TumbleBot uses Combine Concourse while it controls one untapped.
 * <ol>
 *   <li>With four or more creatures, its draw ability comes before casting a spell of mana value less than 5
 *       ({@link #beforePlay}).</li>
 *   <li>A spell or ability that would leave less than six mana available is not played yet: Combine Concourse is
 *       tapped for mana first ({@link #beforePlay}); the play can follow.</li>
 *   <li>With two or more creatures, when TumbleBot would pass priority with the stack empty in its post-combat main
 *       phase (in either main phase while it controls a Myr Galvanizer), the draw ability is activated instead
 *       ({@link #instead}).</li>
 * </ol>
 */
public final class ConcourseAi {
    static final String CONCOURSE = "Combine Concourse";

    private ConcourseAi() {
    }

    private static boolean isAi(final Player ai) {
        return ai != null && ai.getController() instanceof PlayerControllerAi;
    }

    private static Card untappedConcourse(final Player ai) {
        for (final Card c : ai.getCardsIn(ZoneType.Battlefield)) {
            if (CONCOURSE.equals(c.getName()) && !c.isTapped()) {
                return c;
            }
        }
        return null;
    }

    private static SpellAbility draw(final Card concourse, final Player ai, final Predicate<SpellAbility> approve) {
        for (final SpellAbility sa : concourse.getSpellAbilities()) {
            if (sa.isActivatedAbility() && sa.getApi() == ApiType.Draw) {
                if (MyrPilotAi.smallLibrary(ai)) {
                    return null; // (Brett, 2026-12-20) the Bestial Uprising library size rule: creatures plus 4 > library
                }
                sa.setActivatingPlayer(ai);
                return approve.test(sa) ? sa : null;
            }
        }
        return null;
    }

    private static SpellAbility tap(final Card concourse, final Player ai, final Predicate<SpellAbility> approve) {
        for (final SpellAbility sa : concourse.getSpellAbilities()) {
            if (sa.isManaAbility()) {
                sa.setActivatingPlayer(ai);
                return approve.test(sa) ? sa : null;
            }
        }
        return null;
    }

    /** What comes before {@code chosen}, the play the AI settled on: the draw or the tap (the draw first), else null. */
    public static SpellAbility beforePlay(final Player ai, final SpellAbility chosen, final Predicate<SpellAbility> approve) {
        if (!isAi(ai) || chosen == null || chosen.isManaAbility() || chosen.getHostCard() == null
                || CONCOURSE.equals(chosen.getHostCard().getName())) {
            return null;
        }
        final Card concourse = untappedConcourse(ai);
        if (concourse == null) {
            return null;
        }
        if (chosen.isSpell() && !chosen.getHostCard().isLand() && chosen.getHostCard().getCMC() < 5
                && ai.getCreaturesInPlay().size() >= 4) {
            final SpellAbility draw = draw(concourse, ai, approve);
            if (draw != null) {
                return draw;
            }
        }
        if (chosen.getPayCosts() == null || chosen.getPayCosts().getTotalMana() == null) {
            return null;
        }
        final int cost = chosen.getPayCosts().getTotalMana().getCMC();
        if (cost <= 0 || ComputerUtilMana.getAvailableManaEstimate(ai) + ai.getManaPool().totalMana() - cost >= 6) {
            return null;
        }
        return tap(concourse, ai, approve);
    }

    /** The draw ability instead of passing priority, or null. */
    public static SpellAbility instead(final Player ai, final Predicate<SpellAbility> approve) {
        if (!isAi(ai) || !ai.getGame().getStack().isEmpty() || ai.getCreaturesInPlay().size() < 2) {
            return null;
        }
        final PhaseHandler ph = ai.getGame().getPhaseHandler();
        if (!ph.isPlayerTurn(ai)) {
            return null;
        }
        final PhaseType phase = ph.getRealPhase();
        final boolean galvanizer = ai.getCardsIn(ZoneType.Battlefield).anyMatch(c -> MyrComboAi.GALVANIZER.equals(c.getName()));
        if (phase != PhaseType.MAIN2 && !(galvanizer && phase == PhaseType.MAIN1)) {
            return null;
        }
        final Card concourse = untappedConcourse(ai);
        return concourse == null ? null : draw(concourse, ai, approve);
    }
}
