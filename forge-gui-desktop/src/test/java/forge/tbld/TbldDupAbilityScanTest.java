package forge.tbld;

import forge.game.card.Card;
import forge.game.spellability.SpellAbility;
import org.testng.annotations.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Scan: cards in hand whose playable list has more than one entry for the same text. */
public class TbldDupAbilityScanTest extends TbldCardTest {
    @Test
    public void scan() throws Exception {
        newGame();
        final List<String> out = new ArrayList<>();
        final String only = System.getProperty("scan.only");
        final File[] files = new File("../forge-gui/res/cardsfolder/tbld").listFiles();
        for (final File f : files) {
            final String n = f.getName();
            if (!n.endsWith(".txt")) continue;
            String name = null;
            for (final String line : java.nio.file.Files.readAllLines(f.toPath())) {
                if (line.startsWith("Name:")) { name = line.substring(5).trim(); break; }
            }
            if (name == null || (only != null && !name.equals(only))) continue;
            try {
                final Card c = hand(name, me);
                final List<SpellAbility> abs = c.getAllPossibleAbilities(me, false);
                final Map<String, Integer> seen = new TreeMap<>();
                for (final SpellAbility sa : abs) {
                    seen.merge(sa.toString(), 1, Integer::sum);
                }
                for (final Map.Entry<String, Integer> e : seen.entrySet()) {
                    if (e.getValue() > 1) {
                        out.add("DUP\t" + name + "\t" + e.getValue() + "\t" + n + "\t" + e.getKey());
                    }
                }
                if (only != null) {
                    for (final SpellAbility sa : abs) out.add("SA " + sa.getClass().getSimpleName() + " :: " + sa + " :: " + sa.getApi());
                }
            } catch (final Throwable t) {
                out.add("ERR\t" + name + "\t" + t);
            }
        }
        java.nio.file.Files.write(new File("target/dup-scan.txt").toPath(), out);
    }
}
