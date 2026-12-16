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

    /**
     * Brett's cropped picture for a holder: "TBLD <holder> Marker.png", or "TBLD <holder> Marker_<artist>.png" when it has an
     * artist credit. Returns {file name, artist ("" for none)} or null. Looked up once, like every picture (restart after adding).
     */
    static String[] markerFile(final String holder) {
        final String[] found = MARKERS.computeIfAbsent(holder, h -> {
            final String start = "TBLD " + h + " Marker";
            final java.io.File[] files = new java.io.File(forge.localinstance.properties.ForgeConstants.RES_DIR, "tbld/pics").listFiles();
            if (files != null) {
                for (final java.io.File file : files) {
                    final String name = file.getName();
                    final String lower = name.toLowerCase(java.util.Locale.ROOT);
                    if (!name.startsWith(start) || !(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".webp"))) {
                        continue;
                    }
                    final String rest = name.substring(start.length(), name.lastIndexOf('.'));
                    if (rest.isEmpty()) {
                        return new String[] {name, ""};
                    }
                    if (rest.startsWith("_")) {
                        return new String[] {name, rest.substring(1).trim()};
                    }
                }
            }
            return NONE;
        });
        return found.length == 0 ? null : found;
    }

    private static void add(final JsonArray marks, final String kind, final String label) {
        final JsonObject m = new JsonObject();
        m.addProperty("kind", kind);
        m.addProperty("label", label);
        final String holder = HOLDERS.get(kind);
        if (holder != null) {
            m.addProperty("holder", holder);
            // The holder is an effect marker (Brett, 2026-12-15): his cropped "TBLD <holder> Marker" picture fills it as it is;
            // until there is one, the holder's card picture is cropped to the marker's art box
            String img = null;
            final String[] marker = markerFile(holder);
            if (marker != null) {
                img = TbldPictures.URL_PREFIX + java.net.URLEncoder.encode(marker[0], java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
                m.addProperty("holderPlain", true);
                if (!marker[1].isEmpty()) {
                    m.addProperty("holderArtist", marker[1]);
                }
            }
            if (img == null) {
                img = TbldPictures.urlFor(holder, 0);
            }

