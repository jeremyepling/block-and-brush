package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Predicate;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.edit.MalletPlanner.Settings;
import static net.j40climb.mallet.edit.Plan.*;

/** Bounded geometry for Mallet paths. Each cell belongs to its first visit along the path. */
public final class PathPlanner {
    private PathPlanner() {}

    public static final int MAX_VERTICES = MAX_CELLS;

    // The longest axis visits one new cell per step, including on 3D diagonals.
    static int segmentBlocks(Point start, Point end) {
        long dx = (long) end.x() - start.x();
        long dy = (long) end.y() - start.y();
        long dz = (long) end.z() - start.z();
        long steps = Math.max(Math.abs(dx),Math.max(Math.abs(dy),Math.abs(dz)));
        if (steps >= MAX_CELLS)
            throw new IllegalStateException("Path exceeds " + MAX_CELLS + " blocks");
        return (int) steps + 1;
    }

    public static Set<Point> line(List<Point> points, Tier tier) {
        if (points.isEmpty()) throw new IllegalStateException("Choose a starting point");
        // At the cap a final click may close the path at any earlier vertex.
        if (points.size() > MAX_VERTICES + 1 || points.size() == MAX_VERTICES + 1
                && !points.subList(0,MAX_VERTICES).contains(points.getLast()))
            throw new IllegalStateException("Choose up to " + MAX_VERTICES + " points");
        var cells = new LinkedHashSet<Point>();
        Point start = points.getFirst();
        cells.add(start);
        for (int i = 1; i < points.size(); i++) {
            Point end = points.get(i);
            int steps = segmentBlocks(start,end) - 1;
            int dx = end.x() - start.x();
            int dy = end.y() - start.y();
            int dz = end.z() - start.z();
            for (int step = 1; step <= steps; step++) {
                cells.add(start.offset(interpolate(dx,step,steps),interpolate(dy,step,steps),
                        interpolate(dz,step,steps)));
                checkSize(cells.size());
            }
            start = end;
        }
        return Collections.unmodifiableSet(cells);
    }

    // Every step advances a longest axis by exactly one cell. Test the one possible
    // step with the planner's rounding instead of walking the entire line per frame.
    static boolean onSegment(Point a, Point b, Point target) {
        int steps = segmentBlocks(a,b) - 1;
        if (steps == 0) return a.equals(target);
        long distance = Math.max(Math.abs((long)target.x() - a.x()),
                Math.max(Math.abs((long)target.y() - a.y()),Math.abs((long)target.z() - a.z())));
        if (distance > steps) return false;
        int step = (int)distance;
        return a.offset(interpolate(b.x()-a.x(),step,steps),interpolate(b.y()-a.y(),step,steps),
                interpolate(b.z()-a.z(),step,steps)).equals(target);
    }

    // Round half-block ties toward positive world coordinates, even when walking backwards.
    private static int interpolate(long delta, int step, long steps) {
        return (int) Math.floorDiv(delta * step + steps / 2,steps);
    }

    /** Height includes the path itself. Vertical segments can overlap later layers. */
    public static Set<Point> raised(Set<Point> base, int height, Tier tier) {
        return Collections.unmodifiableSet(layers(base,height).keySet());
    }

    private static Map<Point,Integer> layers(Set<Point> base, int height) {
        if (base.isEmpty()) throw new IllegalStateException("Choose a starting point");
        checkSize(base.size());
        if (height < 1 || height > MAX_HEIGHT)
            throw new IllegalStateException("Choose a height from 1 to " + MAX_HEIGHT);
        var cells = new LinkedHashMap<Point,Integer>();
        for (Point p : base) cells.put(p,0);
        // A vertical segment can overlap thousands of its own layers. Only newly
        // reached cells can contribute another cell above them on the next pass.
        Collection<Point> frontier = base;
        for (int layer = 1; layer < height; layer++) {
            var next = new ArrayList<Point>();
            for (Point p : frontier) {
                if (p.y() == Integer.MAX_VALUE)
                    throw new IllegalStateException("Wall outside world bounds");
                Point above = p.offset(0,1,0);
                if (cells.putIfAbsent(above,layer) == null) {
                    checkSize(cells.size());
                    next.add(above);
                }
            }
            frontier = next;
        }
        return cells;
    }

    public static MalletPlanner.Preview build(Set<Point> base, int height, String material,
                                              Tier tier, Predicate<Point> occupied) {
        var layers = layers(base,height);
        var size = new Settings(base.size(),height,1,0,0,0,0);
        return MalletPlanner.construction("line",size,tier,layers.keySet(),Piece.create(Role.LINE),
                material,occupied,Map.of(),layers::get);
    }

    public static int height(Map<Point,Cell> original) {
        return original.values().stream().mapToInt(Cell::lineLayer).max().orElse(-1) + 1;
    }

    /** Extend only above the old height. Openings and occupied cells skipped on earlier builds stay untouched. */
    public static MalletPlanner.Preview resize(Map<Point,Cell> original, int height, String material,
                                               Tier tier, Predicate<Point> occupied) {
        if (original.isEmpty())
            return MalletPlanner.invalid("line",Settings.DEFAULT,List.of(),"Choose a Mallet line or circle");
        var piece = original.values().iterator().next().piece();
        if (piece == null || !piece.role().layered())
            return MalletPlanner.invalid("line",Settings.DEFAULT,List.of(),"Choose a Mallet line or circle");
        String shape = piece.role() == Role.CIRCLE ? "circle" : "line";
        if (original.size() > MAX_CELLS)
            return MalletPlanner.invalid(shape,Settings.DEFAULT,List.of(),"Piece exceeds the preview bounds");
        int previous = height(original);
        var base = new LinkedHashSet<Point>();
        for (var entry : original.entrySet()) {
            Point p = entry.getKey();
            Cell cell = entry.getValue();
            if (!piece.equals(cell.piece()) || p.y() < Integer.MIN_VALUE + cell.lineLayer())
                return MalletPlanner.invalid(shape,Settings.DEFAULT,original.keySet(),"Choose a single Mallet piece");
            base.add(p.offset(0,-cell.lineLayer(),0));
        }
        var size = new Settings(base.size(),height,1,0,0,0,0);
        Map<Point,Integer> layers;
        try {
            layers = layers(base,height);
        } catch (IllegalStateException failure) {
            return MalletPlanner.invalid(shape,size,original.keySet(),failure.getMessage());
        }
        layers.entrySet().removeIf(entry -> entry.getValue() < previous && !original.containsKey(entry.getKey()));
        if (material == null && height > previous) material = MalletPlanner.dominant(original.values());
        return MalletPlanner.construction(shape,size,tier,layers.keySet(),piece,material,occupied,original,layers::get);
    }
}
