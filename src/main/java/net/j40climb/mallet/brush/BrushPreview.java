package net.j40climb.mallet.brush;

import java.util.Map;
import net.j40climb.mallet.edit.Plan.Point;

public record BrushPreview(long id, String label, BrushSettings settings, Map<Point,String> blocks,
                           Map<String,Integer> costs, Map<String,Integer> stock,
                           boolean creative, String message, boolean open) {
    public BrushPreview {
        blocks = Map.copyOf(blocks);
        costs = Map.copyOf(costs);
        stock = Map.copyOf(stock);
    }
}
