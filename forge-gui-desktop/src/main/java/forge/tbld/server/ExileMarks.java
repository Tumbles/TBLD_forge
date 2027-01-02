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

    private static final java.util.Map<String, String[]> MARKERS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final String[] NONE = new String[0];

    // Brett cropped picture for a holder: TBLD (holder) Marker.png, or TBLD (holder) Marker_(artist).png when it has an artist credit.
    // Returns the file name and the artist (empty for none), or null. Looked up once, like every picture (restart after adding).
    static String[] markerFile(final String holder) {
        String[] found = MARKERS.get(holder);
        if (found == null) {
            found = findMarker(holder);
            MARKERS.put(holder, found);
        }
        return found.length == 0 ? null : found;
    }

    private static String[] findMarker(final String holder) {
        final String start = "TBLD " + holder + " Marker";
        final java.io.File[] files = new java.io.File(forge.localinstance.properties.ForgeConstants.RES_DIR, "tbld/pics").listFiles();
        if (files == null) {
            return NONE;
        }
        for (final java.io.File file : files) {
            final String name = file.getName();
            final String lower = name.toLowerCase(java.util.Locale.ROOT);
            if (!name.startsWith(start) || !(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".webp"))) {
                continue;
            }
            final String rest = name.substring(start.length(), name.lastIndexOf("."));
            if (rest.isEmpty()) {
                return new String[] {name, ""};
            }
            if (rest.startsWith("_")) {
                return new String[] {name, rest.substring(1).trim()};
            }
        }
        return NONE;
    }

    /**
     * The art of a holder kind as {picture URL, "plain" or null, artist or null}. The holder is an effect marker (Brett, 2026-12-15):
     * his cropped "TBLD <holder> Marker" picture fills it as it is; until there is one, the holder's card picture is cropped to the
     * marker's art box. Higure Exile uses Higure's own art (Brett, 2026-12-16).
     */
    static String[] holderArt(final String kind) {
        final String holder = HOLDERS.get(kind);
        final String[] out = new String[3];
        if (holder == null) {
            return out;
        }
        final String[] marker = markerFile(holder);
        if (marker != null) {
            out[0] = TbldPictures.URL_PREFIX + java.net.URLEncoder.encode(marker[0], java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
            out[1] = "plain";
            if (!marker[1].isEmpty()) {
                out[2] = marker[1];
            }
        }
        if (out[0] == null) {
            out[0] = TbldPictures.urlFor("ninjutsu".equals(kind) ? "Higure the Still Wind" : holder, 0);
            if ("ninjutsu".equals(kind)) {
                out[2] = "Christopher Moeller";
            }
        }
        return out;
    }

    /**
     * Rule effects that the engine puts in the command zone for a holder-backed mechanic, by effect name, with no card of their
     * own to take art from: they show the art of their holder (so does a trigger of one on the stack).
     */
    static final java.util.Map<String, String> RULE_EFFECT_HOLDERS = java.util.Map.of("Journey", "journeyed");

    private static void add(final JsonArray marks, final String kind, final String label) {
        final JsonObject m = new JsonObject();
        m.addProperty("kind", kind);
        m.addProperty("label", label);
        final String holder = HOLDERS.get(kind);
        if (holder != null) {
            m.addProperty("holder", holder);
            final String[] art = holderArt(kind);
            if (art[0] != null) {
                m.addProperty("holderImg", art[0]);
            }
            if (art[1] != null) {
                m.addProperty("holderPlain", true);
            }
            if (art[2] != null) {
                m.addProperty("holderArtist", art[2]);
            }
        }
        marks.add(m);
    }

    /**
     * Any card in exile that isn't simply gone is shown in play (Brett, 2026-12-11): attached to the permanent it belongs to
     * ({@link #host}), or else to a holder card of its kind, one per owner and kind, shown only while it holds cards, as cards
     * are attached to Emrakul. A holder is a picture in the client only, not a game object: nothing can target or count it.
     * Its picture is Brett's token of that name in {@code tokens.txt} and {@code res/tbld/pics}; until a kind has one, the
     * client shows the holder as the plain no-picture placeholder with its name.
     */
    static final java.util.Map<String, String> HOLDERS = java.util.Map.ofEntries(
            java.util.Map.entry("uploaded", "Uploaded Cards"),
            java.util.Map.entry("journeyed", "Journeyed Cards"),
            java.util.Map.entry("adventure", "On An Adventure"),
            java.util.Map.entry("plotted", "Plotted Cards"),
            java.util.Map.entry("foretold", "Foretold Cards"),
            java.util.Map.entry("rebound", "Rebounding Cards"),
            java.util.Map.entry("suspended", "Suspended Cards"),
            java.util.Map.entry("delayed", "Temporarily Exiled"),
            java.util.Map.entry("hierarch", "Exiled Until No Creatures"),
            java.util.Map.entry("ninjutsu", "Higure Exile"),
            java.util.Map.entry("mayplay", "Playable from Exile"));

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
        // A card on an adventure is held by the Adventure holder whatever else remembers it (Brett, 2026-12-12: Inkfathom Angler
        // showed under Temporarily Exiled)
        if (card.isOnAdventure()) {
            add(marks, "adventure", "On an adventure: you may cast it later as the creature");
            return marks;
        }
        // Rebound, or a card that comes back later: the delayed trigger says what will happen
        for (final Trigger t : card.getGame().getTriggerHandler().getDelayedTriggersRemembering(card)) {
            final String description = t.getParamOrDefault("TriggerDescription", "");
            add(marks, card.hasKeyword(forge.game.keyword.Keyword.REBOUND) ? "rebound" : "delayed", description.isEmpty() ? "Something will happen to it later" : description.replace("CARDNAME", card.getName()));
        }
        // Exiled by an effect that brings it back when something happens (Tribunal Hierarch's "until you control no creatures")
        final Card holder = rememberingEffect(card);
        if (holder != null && marks.isEmpty() && !timedMayPlayEffect(holder)) {
            // Tribunal Hierarch has its own holder (Brett, 2026-12-12); once exiled the card doesn't depend on the Hierarch
            add(marks, "Tribunal Hierarch".equals(holder.getEffectSource() == null ? "" : holder.getEffectSource().getName()) ? "hierarch" : "delayed",
                    "Temporarily exiled by " + holder.getName() + ": it comes back later");
        }
        if (card.isForetold()) {
            add(marks, "foretold", "Foretold: you may cast it for its foretell cost on a later turn");
        }
        if (card.isUploaded()) {
            add(marks, "uploaded", "Uploaded: its owner may pay 2 during their turn to download it into their hand");
        }
        if (card.isJourneyed()) {
            add(marks, "journeyed", "Journeyed: whenever a creature its owner controls deals combat damage to an opponent, they put a journeyed card into their hand");
        }
        if (card.isPlotted()) {
            add(marks, "plotted", "Plotted: you may cast it without paying its mana cost on a later turn");
        }
        if (card.hasSuspend()) {
            add(marks, "suspended", "Suspended with " + card.getCounters(CounterEnumType.TIME) + " time counter(s): it is cast when the last one is removed");
        }
        if (card.isNinjutsuFromExile()) {
            add(marks, "ninjutsu", "Exiled face down: its owner may activate its ninjutsu abilities as if it were in their hand");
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
            add(marks, "exiledwith", host.getUntilLeavesBattlefield().contains(card)
                    ? "Exiled by " + host.getName() + ": it returns when " + host.getName() + " leaves play"
                    : "Exiled with " + host.getName());
        }
        return marks;
    }

    /**
     * An effect card that lets its controller play the cards it remembers from exile for a limited time (Glowing Sunrise's "until
     * the end of your next turn", Abbot of Keral Keep's "until end of turn"). Those cards are held by the shared Playable from
     * Exile holder and the effect has no tile of its own (Brett, 2026-12-31); an effect that lasts "for as long as it remains
     * exiled" (Thief of Sanity, `Duration$ Permanent`) still attaches the cards to its permanent.
     */
    static boolean timedMayPlayEffect(final Card effect) {
        if (effect == null || !effect.isImmutable() || effect.isEmblem()) {
            return false;
        }
        boolean mayPlay = false;
        for (final forge.game.staticability.StaticAbility st : effect.getStaticAbilities()) {
            mayPlay |= st.hasParam("MayPlay");
        }
        if (!mayPlay) {
            return false;
        }
        final forge.game.spellability.SpellAbility made = effect.getEffectSourceAbility();
        return made == null || !"Permanent".equals(made.getParam("Duration"));
    }

    /** Whether this effect card is a limited-time may-play grant for cards that are in exile now (shown by the holder instead). */
    static boolean holderCoversEffect(final Card effect) {
        if (!timedMayPlayEffect(effect)) {
            return false;
        }
        boolean any = false;
        for (final Object o : effect.getRemembered()) {
            if (o instanceof Card c) {
                if (!c.isInZone(ZoneType.Exile)) {
                    return false;
                }
                any = true;
            }
        }
        return any;
    }

    /** The effect in a command zone that remembers this exiled card (it will bring it back), or null. */
    static Card rememberingEffect(final Card card) {
        for (final Card eff : card.getGame().getCardsIn(ZoneType.Command)) {
            if (eff.isImmutable() && !eff.isEmblem() && eff.isRemembered(card)) {
                return eff;
            }
        }
        return null;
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
        // Exiled Grails count toward the one in play (Brett, 2026-12-12); with none in play they sit in plain exile
        if ("The Grail".equals(card.getName())) {
            for (final Card perm : card.getGame().getCardsIn(ZoneType.Battlefield)) {
                if ("The Grail".equals(perm.getName()) && perm.getOwner().equals(card.getOwner())) {
                    return perm;
                }
            }
        }
        final Card hostsIt = hostRemembering(card);
        if (hostsIt != null) {
            return hostsIt;
        }
        // A permanent whose delayed trigger will bring the card back ("return it at the beginning of the next end step") holds it
        for (final Trigger t : card.getGame().getTriggerHandler().getDelayedTriggersRemembering(card)) {
            final Card source = inPlay(card, t.getHostCard());
            if (source != null) {
                return source;
            }
        }
        // A permanent that lets its controller play the card from exile (Emrakul's) stands for it there, whoever exiled it; so does
        // the permanent behind an effect that grants it ("for as long as it remains exiled": Thief of Sanity)
        for (final forge.game.staticability.StaticAbility sta : card.getMayPlay().keySet()) {
            final Card source = inPlay(card, sta.getHostCard());
            if (source != null) {
                return source;
            }
            if (timedMayPlayEffect(sta.getHostCard())) {
                continue; // "play it until end of turn" is held by the Playable from Exile holder, not by the permanent
            }
            final Card behind = effectSourceInPlay(card, sta.getHostCard());
            if (behind != null) {
                return behind;
            }
        }
        // An effect that remembers the card to bring it back or act on it later: the permanent that made it (not Tribunal Hierarch,
        // which has its own holder)
        final Card effect = rememberingEffect(card);
        if (effect != null && !timedMayPlayEffect(effect)) {
            final Card behind = effectSourceInPlay(card, effect);
            if (behind != null) {
                return behind;
            }
        }
        return null;
    }

    /**
     * The permanent in play that lets its controller play this card from the graveyard (Resurgent Dryad's lands), or null: the
     * client shows the card small behind that permanent, as for Emrakul's exiled cards, so it can be clicked there.
     */
    static Card graveyardPlayHost(final Card card) {
        if (card == null || card.getGame() == null || !card.isInZone(ZoneType.Graveyard)) {
            return null;
        }
        for (final forge.game.staticability.StaticAbility sta : card.getMayPlay().keySet()) {
            final Card source = inPlay(card, sta.getHostCard());
            if (source != null) {
                return source;
            }
            final Card behind = effectSourceInPlay(card, sta.getHostCard());
            if (behind != null) {
                return behind;
            }
        }
        return null;
    }

    private static Card inPlay(final Card card, final Card maybe) {
        final Card source = maybe == null ? null : card.getGame().findById(maybe.getId());
        return source != null && source.isInPlay() && !source.isEmblem() && !source.equals(card) ? source : null;
    }

    /** The permanent in play that made this effect, or null (an effect of a spell that is gone, or of Tribunal Hierarch). */
    private static Card effectSourceInPlay(final Card card, final Card effect) {
        if (effect == null || !effect.isImmutable() || effect.isEmblem() || effect.getEffectSource() == null) {
            return null;
        }
        final Card source = inPlay(card, effect.getEffectSource());
        return source == null || "Tribunal Hierarch".equals(source.getName()) ? null : source;
    }

    /**
     * A permanent in play that is holding this exiled card by its own bookkeeping: it exiled the card until it leaves play
     * (Armistice Angel, Banishing Light), remembers or imprints it (Blossoming Heath's face-down card, Isochron Scepter), or counts
     * it by a counter it carries (Zurgo's horde counters, Karn's silver counters). Null if there is none.
     */
    private static Card hostRemembering(final Card card) {
        final java.util.List<String> counters = new java.util.ArrayList<>();
        for (final forge.game.card.CounterType ct : card.getCounters().elementSet()) {
            if (card.getCounters(ct) > 0 && !ct.is(CounterEnumType.TIME)) {
                counters.add("_" + ct.getName().toLowerCase(java.util.Locale.ROOT));
            }
        }
        Card byCounter = null;
        for (final Card perm : card.getGame().getCardsIn(ZoneType.Battlefield)) {
            if (perm.isEmblem() || perm.equals(card)) {
                continue;
            }
            if (perm.getUntilLeavesBattlefield().contains(card) || perm.isRemembered(card) || perm.getImprintedCards().contains(card)) {
                return perm;
            }
            if (byCounter == null && !counters.isEmpty() && mentionsCounter(perm, counters)
                    && (perm.getController().equals(card.getOwner()) || perm.getOwner().equals(card.getOwner()))) {
                byCounter = perm;
            }
        }
        return byCounter;
    }

    /** Whether the permanent's text looks for exiled cards by a counter ("counters_GE1_HORDE"), as Zurgo's and Karn's do. */
    private static boolean mentionsCounter(final Card perm, final java.util.List<String> counters) {
        final java.util.List<String> texts = new java.util.ArrayList<>(perm.getSVars().values());
        final java.util.List<forge.game.CardTraitBase> traits = new java.util.ArrayList<>();
        traits.addAll(perm.getSpellAbilities());
        traits.addAll(perm.getTriggers());
        traits.addAll(perm.getStaticAbilities());
        traits.addAll(perm.getReplacementEffects());
        for (final forge.game.CardTraitBase t : traits) {
            texts.addAll(t.getMapParams().values());
        }
        for (final String v : texts) {
            final String lower = v.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("counters_")) {
                for (final String c : counters) {
                    if (lower.contains(c)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Whether the permanent's own text points back at the cards it exiled ("exiled with", "the exiled card": Lazav's, a Hostage
     * Taker's). The engine records an exiler for every exile, so a permanent whose text never mentions them (Rosy Oldwood's
     * trigger made the opponent exile from hand) has no link worth showing (Brett, 2026-12-01).
     */
    static boolean refersToExiledCards(final Card host) {
        for (final String v : host.getSVars().values()) {
            if (v.contains("ExiledWith") || v.contains("TbldNinjutsuFromExile")) {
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
                if (v.contains("ExiledWith") || "TbldNinjutsuFromExile".equals(v)) {
                    return true;
                }
            }
            if (t.getMapParams().containsKey("TbldNinjutsuFromExile")) {
                return true;
            }
        }
        return false;
    }
}
