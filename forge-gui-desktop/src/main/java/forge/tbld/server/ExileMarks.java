package forge.tbld.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import forge.game.card.Card;
import forge.game.card.CardView;
import forge.game.zone.ZoneType;
import forge.game.card.CounterEnumType;
import forge.game.trigger.Trigger;

/**
 * What marks a card in the exile zone as one that isn't just gone (Brett, 2026-11-28): a rebound card waiting for its upkeep, a
 * foretold, suspended or plotted card, one on an adventure, one the player may play from exile, one exiled with another card.
 * Each mark is {kind, label}; the client shows a chip for it, with the label on hover.
 */
final class ExileMarks {
    private ExileMarks() {
    }

    private static void add(final JsonArray marks, final String kind, final String label) {
        final JsonObject m = new JsonObject();
        m.addProperty("kind", kind);
        m.addProperty("label", label);
        marks.add(m);
    }

    /**
     * What anyone may know about a face-down card in exile they may not look at: that it is foretold (public information), not
     * what it is (Brett, 2026-11-28).
     */
    static JsonArray publicOf(final CardView card) {
        final JsonArray marks = new JsonArray();
        if (card.getZone() == ZoneType.Exile && card.isForeTold()) {
            add(marks, "foretold", "Foretold: its owner may cast it for its foretell cost on a later turn");
        }
        return marks;
    }

    static JsonArray of(final Card card) {
        final JsonArray marks = new JsonArray();
        if (card == null || card.getGame() == null) {
            return marks;
        }
        // Rebound, or a card that comes back later: the delayed trigger says what will happen
        for (final Trigger t : card.getGame().getTriggerHandler().getDelayedTriggersRemembering(card)) {
            final String description = t.getParamOrDefault("TriggerDescription", "");
            add(marks, "delayed", description.isEmpty() ? "Something will happen to it later" : description.replace("CARDNAME", card.getName()));
        }
        if (card.isForetold()) {
            add(marks, "foretold", "Foretold: you may cast it for its foretell cost on a later turn");
        }
        if (card.isUploaded()) {
            add(marks, "uploaded", "Uploaded: its owner may pay 2 during their turn to download it into their hand");
        }
        if (card.isPlotted()) {
            add(marks, "plotted", "Plotted: you may cast it without paying its mana cost on a later turn");
        }
        if (card.hasSuspend()) {
            add(marks, "suspended", "Suspended with " + card.getCounters(CounterEnumType.TIME) + " time counter(s): it is cast when the last one is removed");
        }
        if (card.isOnAdventure()) {
            add(marks, "adventure", "On an adventure: you may cast it later as the creature");
        } else if (marks.isEmpty() && !card.getMayPlay().isEmpty()) {
            add(marks, "mayplay", "You may play it from exile");
        }
        // Only while the card it was exiled with is still on the battlefield: that is when the link means something (Lazav's exile,
        // a Hostage Taker). Exiled by a spell that is gone, or by the Player One emblem, is exiled like any other card (Brett, 2026-11-28).
        final Card host = host(card);
        if (marks.isEmpty() && host != null) {
            add(marks, "exiledwith", "Exiled with " + host.getName());
        }
        return marks;
    }

    /**
     * The permanent this card in exile is linked to by "exiled with", if that is still on the battlefield (and isn't an emblem):
     * the client shows the card small behind it (Brett, 2026-11-28: Lazav's exiled cards). Null for any other exiled card.
     */
    static Card host(final Card card) {
        if (card == null || card.getGame() == null) {
            return null;
        }
        if (card.getExiledWith() != null && !card.getExiledWith().equals(card)) {
            final Card with = card.getGame().findById(card.getExiledWith().getId());
            if (with != null && with.isInPlay() && !with.isEmblem() && refersToExiledCards(with)) {
                return with;
            }
        }
        // A permanent that lets its controller cast the card from exile (Emrakul's) stands for it there, whoever exiled it
        for (final forge.game.staticability.StaticAbility sta : card.getMayPlay().keySet()) {
            final Card source = sta.getHostCard() == null ? null : card.getGame().findById(sta.getHostCard().getId());
            if (source != null && source.isInPlay() && !source.isEmblem() && !source.equals(card)) {
                return source;
            }
        }
        return null;
    }

    /**
     * Whether the permanent's own text points back at the cards it exiled ("exiled with", "the exiled card": Lazav's, a Hostage
     * Taker's). The engine records an exiler for every exile, so a permanent whose text never mentions them (Rosy Oldwood's
     * trigger made the opponent exile from hand) has no link worth showing (Brett, 2026-12-01).
     */
    static boolean refersToExiledCards(final Card host) {
        for (final String v : host.getSVars().values()) {
            if (v.contains("ExiledWith")) {
                return true;
            }
        }
        final java.util.List<forge.game.CardTraitBase> traits = new java.util.ArrayList<>();
        traits.addAll(host.getSpellAbilities());
        traits.addAll(host.getTriggers());
        traits.addAll(host.getStaticAbilities());
        traits.addAll(host.getReplacementEffects());
        for (final forge.game.CardTraitBase t : traits) {
            for (final String v : t.getMapParams().values()) {
                if (v.contains("ExiledWith")) {
                    return true;
                }
            }
        }
        return false;
    }
}
