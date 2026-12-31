package forge.tbld.server;

import forge.localinstance.properties.ForgeConstants;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pictures of TBLD cards, which the web server serves at {@code /pics/<file name>} from
 * {@code res/tbld/pics}, where the pool tool ({@code tbld-pool/TbldPool.java import}) puts them as
 * JPEG files. Files are named as in Brett's card files: "TBLD Searing Touch.jpg", and a split card
 * "Fire // Ice" is "TBLD Fire_Ice.jpg". A card with several versions in the TBLD set (each basic land
 * has 80) has one file per version, numbered by its art index: "TBLD Mountain69.jpg". New pictures and
 * changes to the token list are picked up while the server runs.
 */
public final class TbldPictures {

    public static final String URL_PREFIX = "/pics/";
    private static final List<String> EXTENSIONS = List.of(".png", ".jpg", ".jpeg", ".webp");
    /** Files found, which are not looked for again. */
    private static final Set<String> FOUND = ConcurrentHashMap.newKeySet();
    /** Files not found, by when: looked for again after a few seconds, so a new picture appears without a restart. */
    private static final Map<String, Long> MISSED = new ConcurrentHashMap<>();
    private static final long MISS_MILLIS = 5000;

    private TbldPictures() {
    }

    private static Path dir() {
        return Paths.get(ForgeConstants.RES_DIR, "tbld", "pics");
    }

    /**
     * The URL of the picture of a TBLD card's version {@code artIndex}: its own file if it has one,
     * otherwise the card's file without a number. Null if there is neither. Only the ".jpg" file is
     * used: it is the file the website imports and shows, so the game shows the same picture. Another
     * file of the same name (stray "TBLD Mountain37.png" copies on the server showed old art in games,
     * Brett 2026-12-13) is never used in its place.
     */
    public static String urlFor(final String name, final int artIndex) {
        final String base0 = "TBLD " + name.replace(" // ", "_");
        final List<String> bases = artIndex > 0 ? List.of(base0 + artIndex, base0) : List.of(base0);
        for (final String base : bases) {
            final String fileName = base + ".jpg";
            if (file(fileName) != null) {
                return URL_PREFIX + URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
            }
        }
        return null;
    }

    /** The picture file with this name, or null if there is none or the name is not a plain picture file name. */
    public static Path file(final String fileName) {
        final String lower = fileName.toLowerCase(Locale.ROOT);
        if (fileName.isEmpty() || fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")
                || EXTENSIONS.stream().noneMatch(lower::endsWith)) {
            return null;
        }
        final Path p;
        try {
            p = dir().resolve(fileName);
        } catch (final InvalidPathException e) {
            return null;
        }
        return found(fileName, p, System.currentTimeMillis()) ? p : null;
    }

    static boolean found(final String key, final Path p, final long now) {
        if (FOUND.contains(key)) {
            return true;
        }
        final Long missed = MISSED.get(key);
        if (missed != null && now - missed < MISS_MILLIS) {
            return false;
        }
        if (Files.isRegularFile(p)) {
            FOUND.add(key);
            MISSED.remove(key);
            return true;
        }
        MISSED.put(key, now);
        return false;
    }

    private static volatile Map<String, String> poolColors;

    /**
     * The colours the site's search sorts a card by: the colour field of the card pool ({@code res/tbld/pool/cards.txt}),
     * which is not the game's colour (a land has one, as does a hybrid card). {@code otherwise} for a card not in the pool.
     */
    static String siteColors(final String cardName, final String otherwise) {
        Map<String, String> colors = poolColors;
        if (colors == null) {
            colors = new HashMap<>();
            try {
                String name = null;
                for (final String line : Files.readAllLines(Paths.get(ForgeConstants.RES_DIR, "tbld", "pool", "cards.txt"), StandardCharsets.UTF_8)) {
                    if (line.startsWith("[") && line.endsWith("]")) {
                        name = line.substring(1, line.length() - 1);
                        colors.put(name, "");
                    } else if (name != null && line.startsWith("color=")) {
                        colors.put(name, sortedColors(line.substring(6)));
                    }
                }
            } catch (final Exception e) {
                // no pool here (a test without resources): cards sort by their own colours
            }
            poolColors = colors;
        }
        // Basic lands are listed per art ("Mountain1")
        final String found = colors.getOrDefault(cardName, colors.get(cardName + "1"));
        return found == null ? otherwise : found;
    }

    /** One of Brett's tokens from {@code res/tbld/pool/tokens.txt}: "Merfolk4" is version 4 of "Merfolk". */
    private record PoolToken(String name, String base, int number, String pt, String colors, java.util.Set<String> related) {
    }

    /**
     * The token list of one file, read again when the file changes. A file that is missing, half written or can't be read
     * leaves the list as it was and is tried again. Safe for games on several threads.
     */
    static final class TokenFile {
        private final Path file;
        private volatile List<PoolToken> good = List.of();
        private volatile String stamp = "";

        TokenFile(final Path file) {
            this.file = file;
        }

        private String stampNow() throws IOException {
            return Files.getLastModifiedTime(file).toMillis() + "/" + Files.size(file);
        }

        private List<PoolToken> tokens() {
            try {
                if (!stampNow().equals(stamp)) {
                    reload();
                }
            } catch (final IOException e) {
                // no file just now (or a test without resources): the last good list
            }
            return good;
        }

        private synchronized void reload() throws IOException {
            final String before = stampNow();
            if (before.equals(stamp)) {
                return;
            }
            final String text = Files.readString(file, StandardCharsets.UTF_8);
            final List<PoolToken> read = text.endsWith("\n") ? parse(text) : null;
            if (read != null && !read.isEmpty() && before.equals(stampNow())) {
                good = read;
                stamp = before;
            }
        }

        /** The names of the tokens listed. */
        List<String> names() {
            return tokens().stream().map(PoolToken::name).toList();
        }
    }

    /** The tokens of a token list, or null if a line of it is not one the list can have. */
    private static List<PoolToken> parse(final String text) {
        final List<PoolToken> result = new ArrayList<>();
        String name = null;
        final Map<String, String> fields = new HashMap<>();
        final List<String> lines = new ArrayList<>(text.lines().toList());
        lines.add("[]");
        for (final String line : lines) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                if (name != null && fields.getOrDefault("type", "").startsWith("Token")) {
                    final Matcher m = VERSION.matcher(name);
                    m.matches();
                    result.add(new PoolToken(name, m.group(1), m.group(2).isEmpty() ? 0 : Integer.parseInt(m.group(2)),
                            fields.getOrDefault("pt", ""), sortedColors(fields.getOrDefault("color", "")), relatedCards(fields.get("related"))));
                }
                name = line.substring(1, line.length() - 1);
                fields.clear();
            } else if (name != null && line.contains("=")) {
                fields.put(line.substring(0, line.indexOf('=')), line.substring(line.indexOf('=') + 1));
            } else {
                return null;
            }
        }
        result.sort(Comparator.comparingInt(PoolToken::number));
        return List.copyOf(result);
    }

    /** Made on first use: the resource folder is only known once the game has started up. */
    private static final class PoolFile {
        static final TokenFile TOKENS = new TokenFile(Paths.get(ForgeConstants.RES_DIR, "tbld", "pool", "tokens.txt"));
    }

    private static List<PoolToken> poolTokens() {
        return PoolFile.TOKENS.tokens();
    }

    private static final Pattern VERSION = Pattern.compile("(.*?)(\\d*)");

    private static String sortedColors(final String colors) {
        return colors.toUpperCase(Locale.ROOT).chars().filter(ch -> "WUBRG".indexOf(ch) >= 0).sorted()
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
    }

    /**
     * The URL of the picture of one of Brett's tokens for a token in the game, or null. The game's
     * token is named like "Merfolk Token"; Brett's tokens are "Merfolk", "Merfolk2" and so on (the
     * same token with other art). A token of the same name and colors is chosen, preferring one with
     * the same power and toughness ({@code pt} such as "1/1", null if not a creature), then the lowest
     * version.
     */
    public static String tokenUrlFor(final String name, final String pt, final String colors) {
        return tokenUrlFor(name, pt, colors, null);
    }

    /** A card name reduced to letters and digits, so "Hand // Mouth" and "Hand_Mouth" match. */
    private static String key(final String cardName) {
        return cardName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static java.util.Set<String> relatedCards(final String related) {
        final java.util.Set<String> result = new java.util.HashSet<>();
        if (related != null) {
            for (final String r : related.split("\\|")) {
                result.add(key(r));
            }
        }
        return result;
    }

    /**
     * As {@link #tokenUrlFor(String, String, String)}, but a token whose "related" cards in the pool
     * include {@code sourceCard} (the card that made the token) is preferred, so each card shows
     * its own art of a shared token such as Food (Brett, 2026-12-12).
     */
    public static String tokenUrlFor(final String name, final String pt, final String colors, final String sourceCard) {
        final String sourceKey = sourceCard == null ? null : key(sourceCard);
        final String base = name.endsWith(" Token") ? name.substring(0, name.length() - " Token".length()) : name;
        final String wanted = sortedColors(colors == null ? "" : colors);
        PoolToken best = null;
        for (final PoolToken t : poolTokens()) {
            if (!t.base().equalsIgnoreCase(base) || !t.colors().equals(wanted) || urlFor(t.name(), 0) == null) {
                continue;
            }
            if (sourceKey != null && t.related().contains(sourceKey)
                    && (best == null || !best.related().contains(sourceKey) || t.pt().equals(pt == null ? "" : pt) && !best.pt().equals(pt == null ? "" : pt))) {
                best = t;
                continue;
            }
            if (best != null && sourceKey != null && best.related().contains(sourceKey)) {
                continue;
            }
            if (best == null || t.pt().equals(pt == null ? "" : pt) && !best.pt().equals(pt == null ? "" : pt)) {
                best = t;
            }
        }
        return best == null ? null : urlFor(best.name(), 0);
    }

    /** The content type of a picture file. */
    public static String contentType(final String fileName) {
        final String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }
}
