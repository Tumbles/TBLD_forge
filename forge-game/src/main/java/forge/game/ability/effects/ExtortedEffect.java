package forge.game.ability.effects;

import java.util.Map;

import forge.game.ability.AbilityKey;
import forge.game.ability.SpellAbilityEffect;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.TriggerType;

/**
 * TBLD: the last part of the extort trigger ("If you do, each opponent loses 1 life and you gain 1 life"). It runs
 * the {@code Extorted} trigger for the player who paid, so "Whenever you extort" (Tithe Drinker) sees each payment.
 */
public class ExtortedEffect extends SpellAbilityEffect {

    @Override
    protected String getStackDescription(SpellAbility sa) {
        return "";
    }

    @Override
    public void resolve(SpellAbility sa) {
        final Map<AbilityKey, Object> runParams = AbilityKey.mapFromPlayer(sa.getActivatingPlayer());
        runParams.put(AbilityKey.Card, sa.getHostCard());
        sa.getHostCard().getGame().getTriggerHandler().runTrigger(TriggerType.Extorted, runParams, false);
    }
}
