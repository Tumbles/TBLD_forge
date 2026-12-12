package forge.game.ability.effects;

import java.util.List;

import org.apache.commons.lang3.StringUtils;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Lists;

import forge.game.ability.SpellAbilityEffect;
import forge.game.card.Card;
import forge.game.card.CardLists;
import forge.game.cost.Cost;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.util.Lang;
import forge.util.Localizer;

public class ActivateAbilityEffect extends SpellAbilityEffect {

    /**
     * TBLD (Brett, 2026-12-12): Spirited lists the abilities with a button for choosing none, so the person isn't first asked
     * whether to use Spirited.
     */
    @Override
    public boolean choosingIncludesDeclining(final SpellAbility sa, final Player decider) {
        return sa.hasParam("Spirited") && decider.getController().choosingIncludesDeclining();
    }
    public static final String[] OPTIONAL_PARAMS = {
        "Defined", "ManaAbility", "Type", "Spirited", "Equip",
    };

    @Override
    protected String getStackDescription(SpellAbility sa) {
        final StringBuilder sb = new StringBuilder();

        final List<Player> tgtPlayers = getTargetPlayers(sa);

        sb.append(StringUtils.join(tgtPlayers, ", "));
        sb.append(" activates ");
        sb.append(Lang.nounWithAmount(1, sa.hasParam("ManaAbility") ? "mana ability" : "ability"));
        sb.append(" of each ").append(sa.getParamOrDefault("Type", "Card"));
        sb.append(" they control.");

        return sb.toString();
    }

    @Override
    public void resolve(SpellAbility sa) {
        if (sa.hasParam("Equip")) {
            resolveEquip(sa);
            return;
        }
        if (sa.hasParam("Spirited")) {
            resolveSpirited(sa);
            return;
        }
        final boolean isManaAb = sa.hasParam("ManaAbility");
        // TODO: improve ai and fix corner cases

        for (final Player p : getTargetPlayers(sa)) {
            if (!p.isInGame()) {
                continue;
            }

            List<Card> list = CardLists.getType(p.getCardsIn(ZoneType.Battlefield), sa.getParamOrDefault("Type", "Card"));
            for (Card c : list) {
                List<SpellAbility> possibleAb = c.getAllPossibleAbilities(p, true);
                if (isManaAb) {
                    possibleAb.retainAll(c.getManaAbilities());
                }
                if (possibleAb.isEmpty()) {
                    continue;
                }
                SpellAbility manaAb = p.getController().chooseSingleSpellForEffect(
                        possibleAb, sa, Localizer.getInstance().getMessage("lblChooseManaAbility"), ImmutableMap.of());
                p.getController().playChosenSpellAbility(manaAb);
            }
        }
    }


    /**
     * TBLD Spirited: the activating player may activate one of the host's activated abilities without paying its
     * cost (no mana, no tapping, sacrificing or other cost). The ability is activated as usual otherwise: it uses
     * the stack unless it is a mana ability, and its targets are chosen.
     */
    private void resolveSpirited(final SpellAbility sa) {
        final Player p = sa.getActivatingPlayer();
        final Card host = p.getGame().getCardState(sa.getHostCard());
        if (host == null || !host.isInPlay()) {
            return;
        }
        final List<SpellAbility> abilities = Lists.newArrayList();
        for (final SpellAbility ab : host.getSpellAbilities()) {
            if (ab.isActivatedAbility() && !ab.isSpell()) {
                abilities.add(ab);
            }
        }
        for (final SpellAbility ab : host.getManaAbilities()) {
            if (!abilities.contains(ab)) {
                abilities.add(ab);
            }
        }
        if (abilities.isEmpty()) {
            return;
        }
        final SpellAbility chosen = p.getController().chooseSingleSpellForEffect(abilities, sa,
                "Choose an ability of " + host.getName() + " to activate without paying its cost",
                sa.hasParam("Optional") ? ImmutableMap.of("Optional", Boolean.TRUE) : ImmutableMap.of());
        if (chosen == null) {
            return;
        }
        final SpellAbility copy = chosen.copyWithDefinedCost(new Cost("0", true));
        copy.setActivatingPlayer(p);
        if (copy.isManaAbility()) {
            p.getController().playSpellAbilityNoStack(copy, true);
            return;
        }
        if (!p.getController().isAI()) {
            p.getController().playSaFromPlayEffect(copy);
            return;
        }
        if (copy.usesTargeting() || hasTargetingSub(copy)) {
            if (!p.getController().chooseTargetsFor(copy)) {
                return;
            }
        }
        p.getGame().getStack().add(copy);
    }

    /**
     * TBLD (Nahiri Furious Lithomancer): the activating player may activate one of the equip abilities of the
     * Equipment named by {@code Defined}, paying its cost, at any time (Brett, 2026-12-03: not only when equip
     * could be activated normally).
     */
    private void resolveEquip(final SpellAbility sa) {
        final Player p = sa.getActivatingPlayer();
        for (final Card c : getDefinedCardsOrTargeted(sa)) {
            final Card host = p.getGame().getCardState(c);
            if (host == null || !host.isInPlay()) {
                continue;
            }
            final List<SpellAbility> equips = Lists.newArrayList();
            for (final SpellAbility ab : host.getSpellAbilities()) {
                if (ab.isEquip()) {
                    equips.add(ab);
                }
            }
            if (equips.isEmpty()) {
                continue;
            }
            final SpellAbility chosen = p.getController().chooseSingleSpellForEffect(equips, sa,
                    "Choose an equip ability of " + host.getName() + " to activate", ImmutableMap.of());
            if (chosen == null) {
                continue;
            }
            final SpellAbility copy = chosen.copy(host, p, false);
            copy.setRestrictions(new forge.game.spellability.SpellAbilityRestriction()); // any time: no sorcery-speed limit
            copy.setActivatingPlayer(p);
            if (!p.getController().isAI()) {
                p.getController().playSaFromPlayEffect(copy);
            } else if (!copy.usesTargeting() || p.getController().chooseTargetsFor(copy)) {
                // the AI plays an ability only once its targets are chosen
                p.getController().playChosenSpellAbility(copy);
            }
        }
    }

    private static boolean hasTargetingSub(final SpellAbility sa) {
        for (SpellAbility sub = sa.getSubAbility(); sub != null; sub = sub.getSubAbility()) {
            if (sub.usesTargeting()) {
                return true;
            }
        }
        return false;
    }
}
