package forge.tbld.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import java.util.List;
import java.util.Map;

/**
 * An attacker blocked by several creatures (or with trample) divides its combat damage in the browser: the answer is one
 * amount for each blocker in order, then one for the defender. A wrong answer never loses damage: it all goes to the first
 * blocker.
 */
public class TbldDamageAssignmentTest {

    private static JsonElement json(final String s) {
        return JsonParser.parseString(s);
    }

    @Test
    public void theBrowsersDivisionIsUsed() {
        final Map<String, Integer> m = CombatDamageDivision.divide(List.of("A", "B"), 4, false, json("[1,3]"));
        AssertJUnit.assertEquals(2, m.size());
        AssertJUnit.assertEquals(1, (int) m.get("A"));
        AssertJUnit.assertEquals(3, (int) m.get("B"));
    }

    @Test
    public void damageForTheDefenderGoesToTheNullKey() {
        final Map<String, Integer> m = CombatDamageDivision.divide(List.of("A", "B"), 6, true, json("[2,0,4]"));
        AssertJUnit.assertEquals(2, (int) m.get("A"));
        AssertJUnit.assertFalse("a blocker assigned nothing is left out", m.containsKey("B"));
        AssertJUnit.assertEquals(4, (int) m.get(null));
    }

    @Test
    public void aWrongAnswerGivesAllDamageToTheFirstBlocker() {
        for (final String bad : List.of("[1,1]", "[5,-1]", "[1,2,3]", "\"x\"", "null")) {
            final Map<String, Integer> m = CombatDamageDivision.divide(List.of("A", "B"), 4, false, json(bad));
            AssertJUnit.assertEquals(bad, 1, m.size());
            AssertJUnit.assertEquals(bad, 4, (int) m.get("A"));
        }
        AssertJUnit.assertEquals("no answer at all", 4, (int) CombatDamageDivision.divide(List.of("A", "B"), 4, false, null).get("A"));
    }
}
