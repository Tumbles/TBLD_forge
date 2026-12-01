package forge.game.tbld;

import java.util.Map;

import forge.game.Game;
import forge.game.ability.AbilityKey;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.zone.ZoneType;

/** TBLD Weather rule: "As a Weather enters, players sacrifice each Weather that doesn't share a color with it." */
public final class TbldWeather {
    private TbldWeather() {
    }

    public static boolean isWeather(final Card c) {
        return c.getType().hasSubtype("Weather");
    }

    /** Called once a permanent has entered the battlefield; sacrifices the Weathers that share no colour with it. */
    public static void entered(final Game game, final Card weather) {
        if (!isWeather(weather) || !weather.isInZone(ZoneType.Battlefield)) {
            return;
        }
        final CardCollection others = new CardCollection();
        for (final Card c : game.getCardsIn(ZoneType.Battlefield)) {
            if (c != weather && !c.equals(weather) && isWeather(c) && !c.sharesColorWith(weather)) {
                others.add(c);
            }
        }
        if (others.isEmpty()) {
            return;
        }
        final Map<AbilityKey, Object> params = AbilityKey.newMap();
        params.put(AbilityKey.LastStateBattlefield, game.copyLastStateBattlefield());
        game.getAction().sacrifice(others, null, false, params);
    }
}
