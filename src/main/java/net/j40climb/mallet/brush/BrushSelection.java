package net.j40climb.mallet.brush;

import java.util.*;
import java.util.function.*;
import net.j40climb.mallet.edit.SelectionBox;
import static net.j40climb.mallet.edit.Plan.*;

/** Locked surface snapshot. Unsupported cells are holes, never implicit replacements. */
public record BrushSelection(Map<Point,Cell> cells, Map<Point,Point> normals, Map<Point,Point> groups) {
    public BrushSelection {
        limit(cells.size());
        cells = Collections.unmodifiableMap(new LinkedHashMap<>(cells));
        normals = Collections.unmodifiableMap(new HashMap<>(normals));
        groups = Collections.unmodifiableMap(new HashMap<>(groups));
        if (cells.isEmpty() || !cells.keySet().equals(normals.keySet()) || !cells.keySet().equals(groups.keySet()))
            throw new IllegalStateException("No paintable blocks on that face");
    }

    public String label(boolean boxes) {
        var first = groups.values().iterator().next();
        boolean single = groups.values().stream().allMatch(first::equals);
        if (boxes) return single ? "Box" : "Boxes";
        return single ? "Surface" : "Surfaces";
    }

    /** Inspect all selected sources, including unchanged blocks and those hidden by the current filter. */
    public Set<BrushSettings.Shape> shapes() {
        var result = EnumSet.noneOf(BrushSettings.Shape.class);
        for (var cell : cells.values()) result.add(Pigments.shape(cell.block()));
        return Set.copyOf(result);
    }

    private static void limit(long n) {
        if (n > MAX_CELLS) throw new IllegalStateException("Select a smaller surface (maximum " + MAX_CELLS + ")");
    }

    /** Keep the original selection intact so cycling the filter can restore every surface. */
    public BrushSelection filtered(BrushSettings.Shape shape) {
        if (shape == BrushSettings.Shape.ALL) return this;
        return filtered(shape, p -> true);
    }

    public BrushSelection filtered(BrushSettings.Shape shape, Predicate<Point> eligible) {
        var selected = new LinkedHashMap<Point,Cell>();
        cells.forEach((p,c) -> {
            if (Pigments.matches(c.block(),shape) && eligible.test(p)) selected.put(p,c);
        });
        if (selected.isEmpty()) throw new IllegalStateException("No matching shapes in selection");
        var faces = new HashMap<>(normals);
        var membership = new HashMap<>(groups);
        faces.keySet().retainAll(selected.keySet());
        membership.keySet().retainAll(selected.keySet());
        return new BrushSelection(selected,faces,membership);
    }

    public BrushSelection plus(BrushSelection other) {
        var combined = new LinkedHashMap<>(cells);
        var faces = new LinkedHashMap<>(normals);
        var membership = new HashMap<>(groups);
        other.cells.forEach(combined::putIfAbsent);
        other.normals.forEach(faces::putIfAbsent);
        other.groups.forEach(membership::putIfAbsent);
        return new BrushSelection(combined,faces,membership);
    }

    /** A click on any selected block removes the surface that first added it. */
    public Optional<BrushSelection> deselect(Point hit) {
        Point removed = Objects.requireNonNull(groups.get(hit));
        var remaining = new LinkedHashMap<>(cells);
        var faces = new HashMap<>(normals);
        var membership = new HashMap<>(groups);
        membership.values().removeIf(removed::equals);
        if (membership.isEmpty()) return Optional.empty();
        remaining.keySet().retainAll(membership.keySet());
        faces.keySet().retainAll(membership.keySet());
        return Optional.of(new BrushSelection(remaining,faces,membership));
    }

    /** A distant edge is fine, but moving away from a whole stroke loses its authorization. */
    public void checkReach(Predicate<Point> near) {
        var pending = new HashSet<>(groups.values());
        for (var entry : groups.entrySet()) {
            if (near.test(entry.getKey())) pending.remove(entry.getValue());
            if (pending.isEmpty()) return;
        }
        throw new IllegalStateException("Move closer to the selected surfaces");
    }

    public void check(Function<Point,Cell> read) {
        for (var e : cells.entrySet()) if (!e.getValue().equals(read.apply(e.getKey())))
            throw new IllegalStateException("Surface changed. Select it again");
    }

    /** A box uses the first click for its group, sampling priority and orientation, even in reverse order. */
    public record Corner(long ticket, Point point, Cell source, Point face) {
        public Corner {
            if (ticket <= 0 || source.equals(EMPTY)) throw new IllegalStateException("Select a first corner");
        }

        public BrushSelection finish(Point end, Function<Point,Cell> read) {
            var cells = SelectionBox.between(point,end).cells(read);
            if (!source.equals(cells.get(point))) throw new IllegalStateException("First corner changed. Select again");
            var ordered = new LinkedHashMap<Point,Cell>();
            ordered.put(point,source);
            ordered.putAll(cells);
            return surface(ordered,face);
        }
    }

    /** Lock one ordered group without reading the world again. */
    public static BrushSelection surface(Map<Point,Cell> cells, Point face) {
        limit(cells.size());
        var normals = new HashMap<Point,Point>();
        var groups = new HashMap<Point,Point>();
        // The ordered scan starts with the clicked block. Clicking an existing member removes its group.
        Point group = cells.isEmpty() ? null : cells.keySet().iterator().next();
        for (var p : cells.keySet()) {
            normals.put(p,face);
            groups.put(p,group);
        }
        return new BrushSelection(cells,normals,groups);
    }
}
