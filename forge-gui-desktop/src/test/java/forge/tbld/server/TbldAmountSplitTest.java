package forge.tbld.server;

import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.testng.AssertJUnit;
import org.testng.annotations.Test;

/** Damage, counters and mana are divided as the player answers, within what each option can take. */
public class TbldAmountSplitTest {
    @Test
    public void theAnswerIsUsedOnlyWhenItIsAllowed() {
        final Map<String, Integer> damage = new LinkedHashMap<>();
        damage.put("a", 4);
        damage.put("b", 4);
        AssertJUnit.assertEquals(List.of(1, 3), split(damage, 4, true, "[1,3]"));
        AssertJUnit.assertEquals("a target left without", List.of(3, 1), split(damage, 4, true, "[0,4]"));
        final Map<String, Integer> twoColors = new LinkedHashMap<>();
        twoColors.put("W", 1);
        twoColors.put("U", 1);
        twoColors.put("B", 1);
        AssertJUnit.assertEquals(List.of(0, 1, 1), split(twoColors, 2, false, "[0,1,1]"));
        AssertJUnit.assertEquals("two of one color", List.of(1, 1, 0), split(twoColors, 2, false, "[2,0,0]"));
        AssertJUnit.assertTrue(AmountSplit.onlyOneWay(damage, 2, true));
        AssertJUnit.assertFalse(AmountSplit.onlyOneWay(damage, 3, true));
    }

    private static List<Integer> split(final Map<String, Integer> max, final int amount, final boolean atLeastOne, final String v) {
        return List.copyOf(AmountSplit.decode(max, amount, atLeastOne, JsonParser.parseString(v)).values());
    }
}
