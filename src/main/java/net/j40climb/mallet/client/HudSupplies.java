package net.j40climb.mallet.client;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** All Block & Brush tools show shortages first, then spending and returns. Stock is server-authoritative. */
record HudSupplies(boolean creative, List<String> items, int more) {
    static int missing(int cost, int stock) {
        return cost <= 0 ? 0 : Math.max(0, cost - stock);
    }

    static Stream<String> orderedItems(boolean creative, Map<String, Integer> costs, Map<String, Integer> stock) {
        if (creative) return Stream.empty();
        return costs.keySet().stream().sorted(Comparator
                .<String>comparingInt(id -> missing(costs.get(id), stock.getOrDefault(id, 0))).reversed()
                .thenComparingInt(id -> -costs.get(id)).thenComparing(id -> id));
    }

    static HudSupplies of(boolean creative, Map<String, Integer> costs, Map<String, Integer> stock) {
        var items = orderedItems(creative, costs, stock).limit(3).toList();
        return new HudSupplies(creative, items, creative ? 0 : costs.size() - items.size());
    }

    int height() {
        return creative ? 0 : items.isEmpty() ? 12 : items.size() * 18 + (more > 0 ? 12 : 0);
    }
}
