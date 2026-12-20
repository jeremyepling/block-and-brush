package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.Direction;

public record BrushPreview(long id, String label, BrushSettings settings, Map<Point,String> blocks,
                           Map<String,Integer> costs, Map<String,Integer> stock,
                           boolean creative, String message, boolean open, Set<Point> blocked, boolean paletteLocked,
                           Set<BrushSettings.Shape> shapes, BrushSettings savedMix, boolean canLoadColors, Direction face, String source) {
    public BrushPreview(long id, String label, BrushSettings settings, Map<Point,String> blocks,
                        Map<String,Integer> costs, Map<String,Integer> stock,
                        boolean creative, String message, boolean open, Set<Point> blocked) {
        this(id,label,settings,blocks,costs,stock,creative,message,open,blocked,false,Set.of(),null,false,
                Direction.NORTH, "minecraft:air");
    }

    public BrushPreview(long id, String label, BrushSettings settings, Map<Point,String> blocks,
                        Map<String,Integer> costs, Map<String,Integer> stock,
                        boolean creative, String message, boolean open) {
        this(id,label,settings,blocks,costs,stock,creative,message,open,Set.of());
    }

    public boolean canLoad() {
        return savedMix != null;
    }

    public BrushPreview {
        shapes = Set.copyOf(shapes);
        blocks = Collections.unmodifiableMap(new LinkedHashMap<>(blocks));
        blocked = Collections.unmodifiableSet(new HashSet<>(blocked));
        costs = Map.copyOf(costs);
        stock = Map.copyOf(stock);
    }
}
