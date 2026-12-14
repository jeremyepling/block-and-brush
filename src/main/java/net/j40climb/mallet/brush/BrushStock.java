package net.j40climb.mallet.brush;

import java.util.*;

/** A large provider can expose far more items than the brush can display or send. */
public final class BrushStock {
    private BrushStock() {}

    public static Map<String,Integer> visible(Map<String,Integer> balances, Map<String,Integer> costs,
                                              boolean creative, List<String> shapes) {
        var result = new HashMap<String,Integer>();
        // Give the displayed plan priority over optional swatches within the preview packet bounds.
        for (var ids : List.of(costs.keySet(), Pigments.catalog(creative, BrushSettings.Shape.ALL), shapes)) {
            for (String id : ids) {
                if (result.size() == 1024) return result;
                int count = balances.getOrDefault(id, 0);
                if (count > 0 && id.length() <= 80) result.put(id, count);
            }
        }
        return result;
    }
}
