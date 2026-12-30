package forge.game.ability.effects;

import java.util.Map;

import forge.game.Game;
import forge.game.ability.AbilityKey;
import forge.game.ability.AbilityUtils;
import forge.game.ability.SpellAbilityEffect;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CardLists;
import forge.game.card.CardZoneTable;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

/**
 * TBLD Upload: exile cards (face up) and mark them uploaded; their owner may pay 2 during their own turn to
 * download one into their hand ({@link Card#getDownloadAbility()}).
 * <ul>
 * <li>{@code Defined$}/targets: those cards (a card already in exile is only marked).</li>
 * <li>{@code FromLibrary$ N}: the top N cards of the library of each {@code DefinedPlayer$} (default You).</li>
 * <li>{@code ChoiceZone$ Hand}: the cards in that zone of each {@code DefinedPlayer$} (default You).</li>
 * <li>{@code ChoiceType$}: only candidates of this type; {@code ChoiceAmount$ N} (with {@code UpTo$ True}: up to N): the
 * {@code Chooser$} (default the activating player) chooses that many of the candidates.</li>
 * <li>{@code Origin$}: only cards in that zone.</li>
 * <li>{@code RememberUploaded$ True}: remember the uploaded cards on the host.</li>
 * </ul>
 */
public class UploadEffect extends SpellAbilityEffect {

    @Override
    protected String getStackDescription(SpellAbility sa) {
        if (sa.hasParam("FromLibrary")) {
            return "Upload the top " + sa.getParam("FromLibrary") + " card(s) of the library.";
        }
        if (sa.hasParam("ChoiceZone") || sa.hasParam("ChoiceAmount")) {
            final String n = sa.hasParam("ChoiceAmount") ? sa.getParam("ChoiceAmount") : "";
            final String zone = sa.hasParam("ChoiceZone") ? " from the " + sa.getParam("ChoiceZone").toLowerCase() : "";
            return "Upload " + ("1".equals(n) ? "a card" : (sa.hasParam("UpTo") ? "up to " : "") + n + " cards") + zone + ".";
        }
        final java.util.List<Card> cards = getDefinedCardsOrTargeted(sa);
        if (cards.isEmpty()) {
            // the cards are only known when this resolves (a card a preceding Dig or search remembered)
            return "";
        }
        return "Upload " + forge.util.Lang.joinHomogenous(cards) + ".";
    }

    @Override
    public void resolve(SpellAbility sa) {
        final Card host = sa.getHostCard();
        final Game game = host.getGame();
        CardCollection cards = new CardCollection();
        if (sa.hasParam("FromLibrary")) {
            final int n = AbilityUtils.calculateAmount(host, sa.getParam("FromLibrary"), sa);
            for (final Player p : AbilityUtils.getDefinedPlayers(host, sa.getParamOrDefault("DefinedPlayer", "You"), sa)) {
                cards.addAll(p.getCardsIn(ZoneType.Library, n));
            }
        } else if (sa.hasParam("ChoiceZone")) {
            final ZoneType zone = ZoneType.smartValueOf(sa.getParam("ChoiceZone"));
            for (final Player p : AbilityUtils.getDefinedPlayers(host, sa.getParamOrDefault("DefinedPlayer", "You"), sa)) {
                cards.addAll(p.getCardsIn(zone));
            }
        } else {
            cards.addAll(getDefinedCardsOrTargeted(sa));
        }
        if (sa.hasParam("ChoiceType")) {
            cards = CardLists.getValidCards(cards, sa.getParam("ChoiceType"), sa.getActivatingPlayer(), host, sa);
        }
        if (sa.hasParam("ChoiceAmount")) {
            // the chooser picks that many of the candidates ("upload a card from your hand", "up to three")
            final Player chooser = sa.hasParam("Chooser")
                    ? AbilityUtils.getDefinedPlayers(host, sa.getParam("Chooser"), sa).get(0) : sa.getActivatingPlayer();
            final int n = Math.min(cards.size(), AbilityUtils.calculateAmount(host, sa.getParam("ChoiceAmount"), sa));
            final int min = sa.hasParam("UpTo") ? 0 : n;
            cards = new CardCollection(chooser.getController().chooseCardsForEffect(cards, sa,
                    "Upload " + forge.game.tbld.TbldAsk.range(min, n, cards.size(), "card"), min, n, min == 0, null));
        }

        final Map<AbilityKey, Object> moveParams = AbilityKey.newMap();
        final CardZoneTable table = AbilityKey.addCardZoneTableParams(moveParams, sa);
        for (final Card c : cards) {
            final Card gc = game.getCardState(c, null);
            if (gc == null) {
                continue;
            }
            // "upload this from your graveyard": only from that zone
            if (sa.hasParam("Origin") && !gc.isInZone(ZoneType.smartValueOf(sa.getParam("Origin")))) {
                continue;
            }
            Card moved = gc;
            if (!gc.isInZone(ZoneType.Exile)) {
                moved = game.getAction().exile(gc, sa, moveParams);
            }
            if (moved == null || !moved.isInZone(ZoneType.Exile)) {
                continue;
            }
            moved.setUploaded(true);
            if (sa.hasParam("RememberUploaded")) {
                host.addRemembered(moved);
            }
        }
        table.triggerChangesZoneAll(game, sa);
    }
}
