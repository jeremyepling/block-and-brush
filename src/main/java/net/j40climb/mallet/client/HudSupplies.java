package net.j40climb.mallet.client;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** All Workshop tools show shortages first, then spending and returns. Stock is server-authoritative. */
record HudSupplies(boolean creative, List<String> items, int more) {
    static HudSupplies of(boolean creative, Map<String, Integer> costs, Map<String, Integer> stock) {
        if (creative) return new HudSupplies(true, List.of(), 0);
        var items = costs.keySet().stream().sorted(Comparator
                .<String>comparingInt(id -> Math.max(0, costs.get(id) - stock.getOrDefault(id, 0))).reversed()
                .thenComparingInt(id -> -costs.get(id)).thenComparing(id -> id))
                .limit(3).toList();
        return new HudSupplies(false, items, costs.size() - items.size());
    }

    int height() {
        return creative ? 0 : items.isEmpty() ? 12 : items.size() * 18 + (more > 0 ? 12 : 0);
    }
}
