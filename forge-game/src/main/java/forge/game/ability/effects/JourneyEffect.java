package forge.game.ability.effects;

import java.util.EnumSet;
import java.util.Map;

import forge.game.Game;
import forge.game.ability.AbilityKey;
import forge.game.ability.AbilityUtils;
import forge.game.ability.SpellAbilityEffect;
import forge.game.card.Card;
import forge.game.card.CardZoneTable;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.trigger.Trigger;
import forge.game.trigger.TriggerHandler;
import forge.game.zone.ZoneType;

/**
 * TBLD Journey: exile the top card of your library ({@code Amount$ N}: the top N); it is journeyed. Whenever a creature
 * you control deals combat damage to an opponent, put a journeyed card you own into your hand. That rule is an effect
 * named "Journey" in the player's command zone, made the first time they journey.
 */
public class JourneyEffect extends SpellAbilityEffect {

    public static final String EFFECT_NAME = "Journey";

    @Override
    protected String getStackDescription(SpellAbility sa) {
        return sa.getActivatingPlayer() + " journeys.";
    }

    @Override
    public void resolve(SpellAbility sa) {
        final Player p = sa.getActivatingPlayer();
        final Game game = p.getGame();
        final Card host = sa.getHostCard();
        final int amount = sa.hasParam("Amount") ? AbilityUtils.calculateAmount(host, sa.getParam("Amount"), sa) : 1;

        ensureRule(sa, p);

        final Map<AbilityKey, Object> moveParams = AbilityKey.newMap();
        final CardZoneTable table = AbilityKey.addCardZoneTableParams(moveParams, sa);
        for (int i = 0; i < amount; i++) {
            final Card top = p.getCardsIn(ZoneType.Library).isEmpty() ? null : p.getCardsIn(ZoneType.Library).get(0);
            if (top == null) {
                break;
            }
            final Card moved = game.getAction().exile(top, sa, moveParams);
            if (moved != null && moved.isInZone(ZoneType.Exile)) {
                moved.setJourneyed(true);
            }
        }
        table.triggerChangesZoneAll(game, sa);
    }

    /** Puts the journey rule into the player's command zone unless it is there already. */
    public static void ensureRule(final SpellAbility sa, final Player p) {
        if (p.isCardInCommand(EFFECT_NAME)) {
            return;
        }
        final Game game = p.getGame();
        final Card eff = createEffect(null, sa.getHostCard(), p, EFFECT_NAME, null, game.getNextTimestamp());
        eff.setSVar("JourneyReturn", "DB$ ChangeZone | Origin$ Exile | Destination$ Hand | ChangeType$ Card.journeyed+YouOwn"
                + " | ChangeNum$ 1 | Hidden$ True | Mandatory$ True | ChangeTypeDesc$ journeyed card");
        final String trig = "Mode$ DamageDone | ValidSource$ Creature.YouCtrl | ValidTarget$ Opponent | CombatDamage$ True"
                + " | TriggerZones$ Command | IsPresent$ Card.journeyed+YouOwn | PresentZone$ Exile | Execute$ JourneyReturn"
                + " | TriggerDescription$ Whenever a creature you control deals combat damage to an opponent,"
                + " put a journeyed card into your hand.";
        final Trigger t = TriggerHandler.parseTrigger(trig, eff, true);
        t.setActiveZone(EnumSet.of(ZoneType.Command));
        eff.addTrigger(t);
        game.getAction().moveToCommand(eff, sa);
    }
}
