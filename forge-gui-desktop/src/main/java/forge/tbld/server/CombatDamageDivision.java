package forge.tbld.server;

import com.google.gson.JsonElement;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** An attacker's combat damage as the browser divided it among the blockers (and the defender, with trample). */
final class CombatDamageDivision {
    private CombatDamageDivision() {
    }

    /**
     * One amount for each blocker, in the order they were offered, and when the attacker may also assign to the defender
     * (trample) one more for it, which goes to the key null. An answer that is missing, malformed or doesn't add up to the
     * damage gives all of it to the first blocker, which is always legal.
     */
    static <T> Map<T, Integer> divide(final List<T> blockers, final int damage, final boolean hasDefender, final JsonElement v) {
        final Map<T, Integer> result = new LinkedHashMap<>();
        final int[] amounts = new int[blockers.size() + (hasDefender ? 1 : 0)];
        boolean valid = v != null && v.isJsonArray() && v.getAsJsonArray().size() == amounts.length;
        int sum = 0;
        for (int i = 0; valid && i < amounts.length; i++) {
            amounts[i] = v.getAsJsonArray().get(i).getAsInt();
            valid = amounts[i] >= 0;
            sum += amounts[i];
        }
        if (!valid || sum != damage) {
            if (!blockers.isEmpty()) {
                result.put(blockers.get(0), damage);
            }
            return result;
        }
        for (int i = 0; i < blockers.size(); i++) {
            if (amounts[i] > 0) {
                result.put(blockers.get(i), amounts[i]);
            }
        }
        if (hasDefender && amounts[blockers.size()] > 0) {
            result.put(null, amounts[blockers.size()]);
        }
        return result;
    }
}
