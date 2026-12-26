package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.Direction;

public record BrushPreview(long id, String label, BrushSettings settings, Map<Point,String> blocks,
                           Map<String,Integer> costs, Map<String,Integer> stock,
                           boolean creative, String message, boolean open, Set<Point> blocked,
                           Direction face, String source, boolean supportsFalling, boolean requestPalette,
                           BrushPreset loaded) {
    public BrushPreview(long id, String label, BrushSettings settings, Map<Point,String> blocks,
                        Map<String,Integer> costs, Map<String,Integer> stock,
                        boolean creative, String message, boolean open, Set<Point> blocked,
                        Direction face, String source, boolean supportsFalling, boolean requestPalette) {
        this(id,label,settings,blocks,costs,stock,creative,message,open,blocked,face,source,
                supportsFalling,requestPalette,null);
    }

    public BrushPreview(long id, String label, BrushSettings settings, Map<Point,String> blocks,
                        Map<String,Integer> costs, Map<String,Integer> stock,
                        boolean creative, String message, boolean open, Set<Point> blocked) {
        this(id,label,settings,blocks,costs,stock,creative,message,open,blocked,
                Direction.NORTH, "minecraft:air", true, false);
    }

    public BrushPreview(long id, String label, BrushSettings settings, Map<Point,String> blocks,
                        Map<String,Integer> costs, Map<String,Integer> stock,
                        boolean creative, String message, boolean open) {
        this(id,label,settings,blocks,costs,stock,creative,message,open,Set.of());
    }

    public BrushPreview {
        blocks = Collections.unmodifiableMap(new LinkedHashMap<>(blocks));
        blocked = Collections.unmodifiableSet(new HashSet<>(blocked));
        costs = Map.copyOf(costs);
        stock = Map.copyOf(stock);
    }
}
