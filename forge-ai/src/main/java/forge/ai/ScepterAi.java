package forge.ai;

import java.util.function.Predicate;

import forge.game.Game;
import forge.game.ability.AbilityUtils;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/**
 * TBLD (Brett, 2026-12-19): how TumbleBot uses an Isochron Scepter that holds a counterspell, and the spells it never
 * counters. With an untapped Scepter whose imprinted card is a counterspell, TumbleBot activates it against an
 * opponent's spell of mana value 1 or more, as long as the counterspell can target that spell and the spell will be
 * countered ({@link #counter}); the copy is then cast whatever the usual chances to counter say ({@link #viaScepter}).
 */
public final class ScepterAi {
    private static final String SCEPTER = "Isochron Scepter";
    /** The name of the counterspell the Scepter was activated for, while that activation is on the stack. */
    private static final PlayerKeyed<String> ACTIVE = new PlayerKeyed<>();

    private ScepterAi() {
    }

    static void forget(final Player ai) {
        ACTIVE.remove(ai);
    }

    private static boolean isAi(final Player ai) {
        return ai != null && ai.getController() instanceof PlayerControllerAi;
    }

    /** The Scepter's activation against the opponent's spell on top of the stack, or null. */
    public static SpellAbility counter(final Player ai, final Predicate<SpellAbility> approve) {
        if (!isAi(ai)) {
            return null;
        }
        final Game game = ai.getGame();
        synchronized (ACTIVE) {
            final SpellAbility top = game.getStack().isEmpty() ? null : game.getStack().peekAbility();
            if (top == null || top.getHostCard() == null || !SCEPTER.equals(top.getHostCard().getName())
                    || !ai.equals(top.getActivatingPlayer())) {
                ACTIVE.remove(ai);
            }
        }
        if (game.getStack().isEmpty()) {
            return null;
        }
        final SpellAbility top = game.getStack().peekAbility();
        if (top == null || !top.isSpell() || top.getHostCard() == null || top.getActivatingPlayer() == null
                || !top.getActivatingPlayer().isOpponentOf(ai) || top.getHostCard().getCMC() < 1) {
            return null;
        }
        for (final Card scepter : ai.getCardsIn(ZoneType.Battlefield)) {
            if (!SCEPTER.equals(scepter.getName()) || scepter.isTapped()) {
                continue;
            }
            for (final Card imprinted : scepter.getImprintedCards()) {
                final SpellAbility counterSa = counterSpell(imprinted);
                if (counterSa == null || !willCounter(ai, counterSa, top)) {
                    continue;
                }
                for (final SpellAbility play : scepter.getSpellAbilities()) {
                    if (play.isActivatedAbility() && play.getApi() == ApiType.Play) {
                        play.setActivatingPlayer(ai);
                        if (approve.test(play)) {
                            synchronized (ACTIVE) {
                                ACTIVE.put(ai, imprinted.getName());
                            }
                            return play;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static SpellAbility counterSpell(final Card c) {
        for (final SpellAbility sa : c.getSpellAbilities()) {
            if (sa.isSpell() && sa.getApi() == ApiType.Counter && sa.usesTargeting()) {
                return sa;
            }
        }
        return null;
    }

    /** The counterspell can target the spell and the spell will be countered (a spell the opponent can pay for is not). */
    private static boolean willCounter(final Player ai, final SpellAbility counterSa, final SpellAbility top) {
        counterSa.setActivatingPlayer(ai);
        if (neverCounter(ai, top, true) || !top.isCounterableBy(counterSa) || !counterSa.canTargetSpellAbility(top)) {
            return false;
        }
        final String unless = counterSa.hasParam("UnlessCost") ? counterSa.getParam("UnlessCost").trim() : null;
        if (unless != null) {
            if (unless.endsWith(">") || "X".equals(unless)) {
                return false; // cannot tell what the opponent will have to pay
            }
            final int toPay;
            try {
                toPay = AbilityUtils.calculateAmount(counterSa.getHostCard(), unless, counterSa);
            } catch (final RuntimeException e) {
                return false;
            }
            if (toPay <= 0 || toPay <= ComputerUtilMana.getAvailableManaEstimate(top.getActivatingPlayer())) {
                return false;
            }
        }
        return true;
    }

    /** Whether the copy of {@code counterSa} being evaluated is the one the Scepter was activated for. */
    public static boolean viaScepter(final Player ai, final SpellAbility counterSa) {
        if (counterSa == null || counterSa.getApi() != ApiType.Counter || counterSa.getHostCard() == null) {
            return false;
        }
        synchronized (ACTIVE) {
            return counterSa.getHostCard().getName().equals(ACTIVE.get(ai));
        }
    }

    /**
     * Spells TumbleBot never counters (Brett, 2026-12-19): a permanent spell with mana value 0 and a mana ability, and a
     * sorcery of mana value 3 or less that makes mana as part of its effect.
     */
    public static boolean neverCounter(final Player ai, final SpellAbility spell, final boolean viaScepter) {
        final Card c = spell == null ? null : spell.getHostCard();
        if (c == null) {
            return false;
        }
        if (!spell.isSpell() && spell.isTrigger() && c.isLand() && ai.equals(c.getController())) {
            return true; // (Brett, 2026-12-19) the triggered ability of a land TumbleBot controls
        }
        if (!viaScepter && MyrPilotAi.counterNotWorthIt(ai, spell)) { // not for the Scepter (Brett, 2026-12-19)
            return true;
        }
        if (c.isPermanent() && c.getCMC() == 0 && !c.getManaAbilities().isEmpty()) {
            return true;
        }
        if (c.isSorcery() && c.getCMC() <= 3) {
            for (SpellAbility s = spell; s != null; s = s.getSubAbility()) {
                if (s.getApi() == ApiType.Mana || s.getApi() == ApiType.ManaReflected) {
                    return true;
                }
            }
        }
        return false;
    }
}
