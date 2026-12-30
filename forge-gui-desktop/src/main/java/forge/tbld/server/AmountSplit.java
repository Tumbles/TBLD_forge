package forge.tbld.server;

import com.google.gson.JsonElement;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Damage, counters, a shield or mana divided among several options (Forge's {@code assignGenericAmount}). Each option has a
 * most it can get, and with "at least one" every option gets one or more.
 */
final class AmountSplit {
    private AmountSplit() {
    }

    /** Whether there is nothing to ask the player. */
    static <T> boolean onlyOneWay(final Map<T, Integer> max, final int amount, final boolean atLeastOne) {
        return max.size() <= 1 || amount <= 0 || atLeastOne && amount <= max.size()
                || max.values().stream().mapToLong(Integer::intValue).sum() <= amount;
    }

    /**
     * The browser's answer, one amount for each option in the order offered. One that is missing or not allowed gives
     * {@link #inOrder}.
     */
    static <T> Map<T, Integer> decode(final Map<T, Integer> max, final int amount, final boolean atLeastOne, final JsonElement v) {
        if (v == null || !v.isJsonArray() || v.getAsJsonArray().size() != max.size()) {
            return inOrder(max, amount, atLeastOne);
        }
        final Map<T, Integer> result = new LinkedHashMap<>();
        int sum = 0;
        int i = 0;
        for (final Map.Entry<T, Integer> e : max.entrySet()) {
            final int n = v.getAsJsonArray().get(i++).getAsInt();
            if (n < (atLeastOne ? 1 : 0) || n > e.getValue()) {
                return inOrder(max, amount, atLeastOne);
            }
            result.put(e.getKey(), n);
            sum += n;
        }
        return sum == amount ? result : inOrder(max, amount, atLeastOne);
    }

    /** One each if required, then as much as each option can take, first to last. */
    static <T> Map<T, Integer> inOrder(final Map<T, Integer> max, final int amount, final boolean atLeastOne) {
        final Map<T, Integer> result = new LinkedHashMap<>();
        int left = amount;
        for (final T key : max.keySet()) {
            result.put(key, atLeastOne ? 1 : 0);
            left -= atLeastOne ? 1 : 0;
        }
        for (final Map.Entry<T, Integer> e : max.entrySet()) {
            final int more = Math.max(0, Math.min(left, e.getValue() - result.get(e.getKey())));
            result.put(e.getKey(), result.get(e.getKey()) + more);
            left -= more;
        }
        return result;
    }
}
