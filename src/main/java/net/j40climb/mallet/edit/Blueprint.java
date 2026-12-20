package net.j40climb.mallet.edit;

import java.util.*;
import static net.j40climb.mallet.edit.Plan.*;

/** An immutable pattern, never an instruction to remove its source. Air leaves the destination alone. */
public record Blueprint(Point first, Point second, Map<Point,Cell> cells) {
    public Blueprint {
        var bounds = SelectionBox.between(first,second);
        if (cells.isEmpty()) throw new IllegalStateException("Select at least one block");
        if (cells.size() > MAX_CELLS || cells.values().stream().anyMatch(c -> c.block().equals(AIR)))
            throw new IllegalArgumentException("Invalid blueprint blocks");
        cells = Map.copyOf(cells);
        for (var point : cells.keySet()) {
            var min = bounds.min();
            if (!inside(point.x(),min.x(),bounds.width()) || !inside(point.y(),min.y(),bounds.height())
                    || !inside(point.z(),min.z(),bounds.length()))
                throw new IllegalArgumentException("Block outside blueprint");
        }
    }

    private static boolean inside(int value, int start, int length) {
        return value >= start && (long)value - start < length;
    }

    public Blueprint independent(Map<Piece,Set<Point>> roofs) {
        var copy = new LinkedHashMap<Point,Cell>();
        var complete = new HashSet<Piece>();
        roofs.forEach((piece,members) -> {
            if (cells.keySet().containsAll(members)) complete.add(piece);
        });
        cells.forEach((p,c) -> copy.put(p,complete.contains(c.piece()) ? c : new Cell(c.block(),null)));
        return new Blueprint(first,second,copy);
    }
}
