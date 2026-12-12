package forge.game;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * TBLD: the game log is read by people, so engine internals are taken out of it and the wording is TumbledMTG's
 * ("into play", not "onto the battlefield"). Applied to every entry as it is added; {@link #humanLines} also drops
 * the step headings that nothing happened in.
 */
public final class GameLogClean {
    private GameLogClean() {
    }

    /** a card's id after its name: "Quiet Space (41)" */
    private static final Pattern CARD_ID = Pattern.compile("(?<=[\\p{L}\\]'’.,!:])\\s\\(\\d+\\)");
    /** the engine's "(Targeting: [[Forge AI]])" on a stack description; the cast line already names the targets */
    private static final Pattern TARGETING = Pattern.compile("\\s*\\(Targeting: [^()]*\\)");
    /** the engine's "[Zone Changer: Rosy Oldwood]", "[Phase: ...]", "[Removed from: ...]" tails */
    private static final Pattern LABELLED_TAIL = Pattern.compile("\\s*\\[[A-Z][A-Za-z' ]*: [^\\[\\]]*\\]");
    private static final Pattern TO_PLAY = Pattern.compile("\\b(?:onto|into|to) the battlefield");
    /** a counter's code: "P1P1" is +1/+1 and "M1M1" is -1/-1 */
    private static final Pattern COUNTER_CODE = Pattern.compile("\\b([PM])(\\d)([PM])(\\d)\\b");
    private static final Pattern SPACES = Pattern.compile("[ \\t]{2,}");

    public static String clean(final String message) {
        if (message == null) {
            return null;
        }
        String s = CARD_ID.matcher(message).replaceAll("");
        s = TARGETING.matcher(s).replaceAll("");
        s = LABELLED_TAIL.matcher(s).replaceAll("");
        s = COUNTER_CODE.matcher(s).replaceAll(m -> (m.group(1).equals("P") ? "+" : "-") + m.group(2) + "/" + (m.group(3).equals("P") ? "+" : "-") + m.group(4));
        s = TO_PLAY.matcher(s).replaceAll("into play");
        s = s.replace("on the battlefield", "in play").replace("the battlefield", "play");
        return SPACES.matcher(s).replaceAll(" ").trim();
    }

    /**
     * The entries as lines for a person: a step or phase heading shows only when something happened in it.
     * @param max the most recent lines wanted, or 0 for all of them
     */
    public static List<String> humanLines(final List<GameLogEntry> entries, final int max) {
        final List<String> lines = new ArrayList<>();
        String pending = null;
        for (final GameLogEntry e : entries) {
            final GameLogEntryType t = e.type();
            if (t == GameLogEntryType.PHASE) {
                pending = e.message();
                continue;
            }
            if (t == GameLogEntryType.TURN) {
                pending = null;
            } else if (pending != null) {
                lines.add(pending);
                pending = null;
            }
            lines.add(e.message());
        }
        return max > 0 && lines.size() > max ? new ArrayList<>(lines.subList(lines.size() - max, lines.size())) : lines;
    }
}
